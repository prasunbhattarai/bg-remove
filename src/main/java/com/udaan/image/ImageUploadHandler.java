package com.udaan.image;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HTTP endpoints:
 * <pre>
 *   POST /api/images[?upscale=lanczos|bicubic|ai|none&amp;factor=1|2|4]
 *                                    body = image bytes, or multipart/form-data with one file part
 *                                    → 200 image/png (processed), header X-Image-Id
 *   GET  /api/images/{id}            → processed PNG
 *   GET  /api/images/{id}/original   → the original upload, byte-for-byte
 * </pre>
 * Originals and results are stored separately ({@code storage/originals}, {@code storage/processed}); the
 * original upload is written once and never modified.
 */
final class ImageUploadHandler implements HttpHandler {

    private static final Logger LOG = Logger.getLogger(ImageUploadHandler.class.getName());
    private static final Pattern ID_PATH = Pattern.compile("^/api/images/([0-9a-f\\-]{36})(/original)?$");
    private static final Pattern BOUNDARY = Pattern.compile("boundary=\"?([^\";]+)\"?");

    private final ImageProcessingService service;
    private final Path originals;
    private final Path processed;

    ImageUploadHandler(ImageProcessingService service, Path storageDir) throws IOException {
        this.service = service;
        this.originals = Files.createDirectories(storageDir.resolve("originals"));
        this.processed = Files.createDirectories(storageDir.resolve("processed"));
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try (ex) {
            String path = ex.getRequestURI().getPath();
            LOG.info(() -> ex.getRequestMethod() + " " + ex.getRequestURI() + " from " + ex.getRemoteAddress()
                    + " origin=" + ex.getRequestHeaders().getFirst("Origin"));
            // Allow the upload page to be used from another origin (e.g. opened as a local file).
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            ex.getResponseHeaders().set("Access-Control-Expose-Headers", "X-Image-Id, X-Image-Size, X-Processing-Time-Ms");
            if ("OPTIONS".equals(ex.getRequestMethod())) {          // CORS preflight
                ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
                ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
                ex.sendResponseHeaders(204, -1);
                return;
            }
            if ("POST".equals(ex.getRequestMethod()) && path.equals("/api/images")) {
                upload(ex);
            } else if ("GET".equals(ex.getRequestMethod())) {
                Matcher m = ID_PATH.matcher(path);
                if (!m.matches()) {
                    error(ex, 404, "NOT_FOUND", "Unknown path.");
                } else {
                    download(ex, m.group(1), m.group(2) != null);
                }
            } else {
                error(ex, 405, "METHOD_NOT_ALLOWED", "Use POST /api/images or GET /api/images/{id}.");
            }
        } catch (Throwable t) { // never let one request take the server down
            LOG.log(Level.SEVERE, "Unhandled error", t);
            try {
                error(ex, 500, "INTERNAL_ERROR", "Unexpected server error.");
            } catch (IOException | RuntimeException ignored) {
                // response may already be committed
            }
        }
    }

    private void upload(HttpExchange ex) throws IOException {
        long limit = service.config().maxUploadBytes() + 64 * 1024; // allowance for multipart framing
        byte[] body = readLimited(ex.getRequestBody(), limit);
        if (body == null) {
            error(ex, 413, "FILE_TOO_LARGE", "Upload exceeds " + service.config().maxUploadBytes() + " bytes.");
            return;
        }
        String contentType = ex.getRequestHeaders().getFirst("Content-Type");
        byte[] image = body;
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) {
            image = extractFilePart(body, contentType);
            if (image == null) {
                error(ex, 400, "INVALID_REQUEST", "No file part found in the multipart body.");
                return;
            }
        }
        PipelineConfig.UpscaleMethod method = service.config().upscaleMethod();
        int factor = service.config().upscaleFactor();
        try {   // optional ?upscale=lanczos|bicubic|ai|none&factor=1|2|4
            String q = ex.getRequestURI().getRawQuery();
            if (q != null) {
                for (String kv : q.split("&")) {
                    String[] p = kv.split("=", 2);
                    if (p.length != 2) continue;
                    if (p[0].equals("upscale")) method = PipelineConfig.UpscaleMethod.valueOf(p[1].toUpperCase(Locale.ROOT));
                    if (p[0].equals("factor")) factor = Integer.parseInt(p[1]);
                }
            }
            if (factor != 1 && factor != 2 && factor != 4) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            error(ex, 400, "INVALID_REQUEST", "upscale must be lanczos, bicubic, ai or none; factor must be 1, 2 or 4.");
            return;
        }
        ImageProcessingService.ProcessedImage result;
        try {
            result = service.process(image, method, factor);
        } catch (ImageProcessingException e) {
            if (e.reason() == ImageProcessingException.Reason.PROCESSING_FAILED) LOG.log(Level.WARNING, "Processing failed", e);
            error(ex, e.reason().httpStatus, e.reason().name(), e.getMessage());
            return;
        }
        String id = UUID.randomUUID().toString();
        String ext = result.sourceFormat().equals("jpeg") ? "jpg" : result.sourceFormat();
        Files.write(originals.resolve(id + "." + ext), image, StandardOpenOption.CREATE_NEW);
        Files.write(processed.resolve(id + ".png"), result.png(), StandardOpenOption.CREATE_NEW);
        LOG.info(() -> String.format("%s %s %dx%d -> %dx%d timings=%s", id, result.sourceFormat(),
                result.sourceWidth(), result.sourceHeight(), result.width(), result.height(), result.timingsMs()));

        ex.getResponseHeaders().set("Content-Type", "image/png");
        ex.getResponseHeaders().set("X-Image-Id", id);
        ex.getResponseHeaders().set("X-Image-Size", result.width() + "x" + result.height());
        ex.getResponseHeaders().set("X-Processing-Time-Ms",
                String.valueOf(result.timingsMs().values().stream().mapToLong(Long::longValue).sum()));
        send(ex, 200, result.png());
    }

    private void download(HttpExchange ex, String id, boolean original) throws IOException {
        Path file;
        if (original) {
            try (var files = Files.list(originals)) {
                file = files.filter(p -> p.getFileName().toString().startsWith(id + ".")).findFirst().orElse(null);
            }
        } else {
            file = processed.resolve(id + ".png");
        }
        if (file == null || !Files.isRegularFile(file)) {
            error(ex, 404, "NOT_FOUND", "No image with id " + id + ".");
            return;
        }
        String name = file.getFileName().toString();
        ex.getResponseHeaders().set("Content-Type", name.endsWith(".png") ? "image/png"
                : name.endsWith(".webp") ? "image/webp" : "image/jpeg");
        send(ex, 200, Files.readAllBytes(file));
    }

    /** Reads at most {@code limit} bytes; returns null when the body is larger. */
    static byte[] readLimited(InputStream in, long limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[64 * 1024];
        long total = 0;
        for (int n; (n = in.read(buf)) > 0; ) {
            total += n;
            if (total > limit) return null;
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** Returns the content of the first part that carries a filename (or is named "file"). */
    static byte[] extractFilePart(byte[] body, String contentType) {
        Matcher m = BOUNDARY.matcher(contentType);
        if (!m.find()) return null;
        byte[] delimiter = ("--" + m.group(1)).getBytes(StandardCharsets.ISO_8859_1);
        byte[] headerEnd = "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);
        int pos = indexOf(body, delimiter, 0);
        while (pos >= 0) {
            int headersStart = pos + delimiter.length + 2;               // skip delimiter + CRLF
            int headersEnd = indexOf(body, headerEnd, headersStart);
            if (headersEnd < 0) return null;
            int next = indexOf(body, delimiter, headersEnd + 4);
            if (next < 0) return null;
            String headers = new String(body, headersStart, headersEnd - headersStart, StandardCharsets.ISO_8859_1)
                    .toLowerCase(Locale.ROOT);
            if (headers.contains("filename=") || headers.contains("name=\"file\"")) {
                int start = headersEnd + 4, end = next - 2;              // part content ends with CRLF
                if (end < start) return new byte[0];
                byte[] part = new byte[end - start];
                System.arraycopy(body, start, part, 0, part.length);
                return part;
            }
            pos = next;
        }
        return null;
    }

    private static int indexOf(byte[] data, byte[] pattern, int from) {
        outer:
        for (int i = Math.max(0, from); i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) if (data[i + j] != pattern[j]) continue outer;
            return i;
        }
        return -1;
    }

    private static void error(HttpExchange ex, int status, String code, String message) throws IOException {
        LOG.info(() -> "-> " + status + " " + code + ": " + message);
        String json = "{\"error\":\"" + code + "\",\"message\":\"" + message.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
        ex.getResponseHeaders().set("Content-Type", "application/json");
        send(ex, status, json.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int status, byte[] body) throws IOException {
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(body);
        }
    }
}

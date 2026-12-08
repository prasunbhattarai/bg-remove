package com.udaan.image;

import com.sun.net.httpserver.HttpServer;
import com.udaan.image.PipelineConfig.UpscaleMethod;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * Entry point.
 * <pre>
 *   java -jar image-pipeline-all.jar serve
 *   java -jar image-pipeline-all.jar process &lt;input&gt; &lt;output.png&gt; [--upscale=lanczos|bicubic|ai|none] [--factor=2|4]
 * </pre>
 * Configuration: see {@link PipelineConfig} (system properties {@code -Dpipeline.*} or {@code -Dpipeline.config=file}).
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        String command = args.length == 0 ? "serve" : args[0];
        PipelineConfig config = PipelineConfig.load();
        switch (command) {
            case "serve" -> serve(config);
            case "process" -> process(config, args);
            default -> {
                System.err.println("Usage: serve | process <input> <output.png> [--upscale=lanczos|bicubic|ai|none] [--factor=2|4]");
                System.exit(2);
            }
        }
    }

    private static void serve(PipelineConfig config) throws Exception {
        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress(config.port()), 0);
        } catch (java.net.BindException e) {
            System.err.printf("Port %d is already in use by another program. Stop it, or start with a different port:%n"
                    + "  java -Dpipeline.port=9090 -jar target/image-pipeline-1.0.0-all.jar serve%n", config.port());
            System.exit(1);
            return;
        }
        ImageProcessingService service = new ImageProcessingService(config);
        server.createContext("/api/images", new ImageUploadHandler(service, config.storageDir()));
        byte[] page;
        try (var in = Main.class.getResourceAsStream("/static/index.html")) {
            page = in.readAllBytes();
        }
        server.createContext("/", ex -> {   // the upload page
            try (ex) {
                boolean ok = "GET".equals(ex.getRequestMethod()) && ex.getRequestURI().getPath().equals("/");
                byte[] body = ok ? page : "Not found".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                ex.getResponseHeaders().set("Content-Type", ok ? "text/html; charset=utf-8" : "text/plain");
                ex.sendResponseHeaders(ok ? 200 : 404, body.length);
                ex.getResponseBody().write(body);
            }
        });
        // Inference is CPU-bound and already multi-threaded; extra requests wait in the queue.
        server.setExecutor(Executors.newFixedThreadPool(config.maxConcurrentRequests()));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(2);
            service.close();
        }));
        server.start();
        System.out.printf("Open http://localhost:%d/  (API: /api/images, model=%s, default upscale=%s x%d)%n",
                config.port(), config.segmentationModel(), config.upscaleMethod(), config.upscaleFactor());
    }

    private static void process(PipelineConfig config, String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("Usage: process <input> <output.png> [--upscale=...] [--factor=...]");
            System.exit(2);
        }
        UpscaleMethod method = config.upscaleMethod();
        int factor = config.upscaleFactor();
        for (int i = 3; i < args.length; i++) {
            if (args[i].startsWith("--upscale=")) method = UpscaleMethod.valueOf(args[i].substring(10).toUpperCase(Locale.ROOT));
            else if (args[i].startsWith("--factor=")) factor = Integer.parseInt(args[i].substring(9));
        }
        Path output = Path.of(args[2]);
        if (Path.of(args[1]).toAbsolutePath().normalize().equals(output.toAbsolutePath().normalize())) {
            System.err.println("Refusing to overwrite the original file; choose a different output path.");
            System.exit(2);
        }
        try (ImageProcessingService service = new ImageProcessingService(config)) {
            ImageProcessingService.ProcessedImage r = service.process(Files.readAllBytes(Path.of(args[1])), method, factor);
            Files.write(output, r.png());
            System.out.printf("%s %dx%d -> %dx%d (scale %.2f, background removed: %s) timings=%s%n",
                    r.sourceFormat(), r.sourceWidth(), r.sourceHeight(), r.width(), r.height(), r.scale(),
                    r.backgroundRemoved(), r.timingsMs());
        } catch (ImageProcessingException e) {
            System.err.println(e.reason() + ": " + e.getMessage());
            System.exit(1);
        }
    }
}

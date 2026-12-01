package com.udaan.image;

import com.udaan.image.ImageProcessingException.Reason;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.AlphaComposite;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.w3c.dom.Node;

/**
 * Validates and decodes uploaded bytes into a TYPE_INT_ARGB image.
 *
 * <p>Dimensions are read from the file header and checked <em>before</em> pixel data is decoded, so a
 * decompression bomb (tiny file, huge dimensions) is rejected without allocating its pixels.
 */
final class ImageDecoder {

    static final Set<String> SUPPORTED_FORMATS = Set.of("jpeg", "png", "webp");

    /** Decoded image plus what we learned about the source. */
    record DecodedImage(BufferedImage image, String format, boolean hasTransparency) {
    }

    private final PipelineConfig config;

    ImageDecoder(PipelineConfig config) {
        this.config = config;
    }

    DecodedImage decode(byte[] data) {
        if (data == null || data.length == 0) {
            throw new ImageProcessingException(Reason.EMPTY_FILE, "The uploaded file is empty.");
        }
        if (data.length > config.maxUploadBytes()) {
            throw new ImageProcessingException(Reason.FILE_TOO_LARGE,
                    "File is " + data.length + " bytes; the limit is " + config.maxUploadBytes() + " bytes.");
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                String sniffed = sniffFormat(data);
                if (sniffed != null) {
                    throw new ImageProcessingException(Reason.UNSUPPORTED_FORMAT,
                            "Unsupported image format: " + sniffed + ". Supported: JPEG, PNG, WebP.");
                }
                throw new ImageProcessingException(Reason.INVALID_IMAGE, "The file is not a recognised image.");
            }
            ImageReader reader = readers.next();
            try {
                String format = normaliseFormat(reader.getFormatName());
                if (!SUPPORTED_FORMATS.contains(format)) {
                    throw new ImageProcessingException(Reason.UNSUPPORTED_FORMAT,
                            "Unsupported image format: " + format + ". Supported: JPEG, PNG, WebP.");
                }
                reader.setInput(in, true, false);
                int width;
                int height;
                try {
                    width = reader.getWidth(0);
                    height = reader.getHeight(0);
                } catch (IOException | RuntimeException e) {
                    throw new ImageProcessingException(Reason.CORRUPTED_IMAGE, "Cannot read the image header.", e);
                }
                checkDimensions(width, height);

                List<String> warnings = new ArrayList<>();
                reader.addIIOReadWarningListener((source, warning) -> warnings.add(warning));
                BufferedImage raw;
                try {
                    raw = reader.read(0);
                } catch (IOException | RuntimeException e) {
                    throw new ImageProcessingException(Reason.CORRUPTED_IMAGE,
                            "The image data is corrupted or uses an unsupported encoding: " + e.getMessage(), e);
                }
                if (!warnings.isEmpty()) { // e.g. "Premature end of JPEG file" for truncated uploads
                    throw new ImageProcessingException(Reason.CORRUPTED_IMAGE,
                            "The image data is incomplete or corrupted: " + warnings.get(0));
                }
                int orientation = "jpeg".equals(format) ? exifOrientation(reader) : 1;
                BufferedImage argb = applyOrientation(toArgb(raw), orientation);
                return new DecodedImage(argb, format, raw.getColorModel().hasAlpha() && hasTransparency(argb));
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new ImageProcessingException(Reason.INVALID_IMAGE, "Cannot read the uploaded file.", e);
        }
    }

    private void checkDimensions(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new ImageProcessingException(Reason.CORRUPTED_IMAGE, "Invalid image dimensions " + width + "x" + height + ".");
        }
        if (width > config.maxInputDimension() || height > config.maxInputDimension()
                || (long) width * height > config.maxInputPixels()) {
            throw new ImageProcessingException(Reason.IMAGE_TOO_LARGE, "Image is " + width + "x" + height
                    + "; the limit is " + config.maxInputDimension() + " px per side and "
                    + config.maxInputPixels() + " pixels in total.");
        }
        if (width < config.minInputDimension() || height < config.minInputDimension()) {
            throw new ImageProcessingException(Reason.IMAGE_TOO_SMALL, "Image is " + width + "x" + height
                    + "; the minimum is " + config.minInputDimension() + " px per side.");
        }
    }

    private static String normaliseFormat(String name) {
        String f = name.toLowerCase(Locale.ROOT);
        return f.equals("jpg") ? "jpeg" : f;
    }

    /** Names a few common formats we do not accept, so the error message is helpful. */
    private static String sniffFormat(byte[] d) {
        if (startsWith(d, "GIF8")) return "GIF";
        if (startsWith(d, "BM")) return "BMP";
        if (startsWith(d, "II*\0") || startsWith(d, "MM\0*")) return "TIFF";
        if (d.length > 12 && new String(d, 4, 4, StandardCharsets.ISO_8859_1).equals("ftyp")) return "HEIC/AVIF";
        if (startsWith(d, "%PDF")) return "PDF";
        if (startsWith(d, "<svg") || startsWith(d, "<?xml")) return "SVG";
        return null;
    }

    private static boolean startsWith(byte[] d, String prefix) {
        if (d.length < prefix.length()) return false;
        for (int i = 0; i < prefix.length(); i++) if (d[i] != (byte) prefix.charAt(i)) return false;
        return true;
    }

    static BufferedImage toArgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_ARGB) return src;
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }

    /** True when a meaningful share (>= 0.1%) of pixels is not fully opaque. */
    static boolean hasTransparency(BufferedImage argb) {
        int[] px = Resampler.pixels(argb);
        long threshold = Math.max(1, px.length / 1000);
        long count = 0;
        for (int p : px) {
            if ((p >>> 24) < 255 && ++count >= threshold) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- EXIF orientation (JPEG only)

    private static int exifOrientation(ImageReader reader) {
        try {
            IIOMetadata meta = reader.getImageMetadata(0);
            Node root = meta.getAsTree("javax_imageio_jpeg_image_1.0");
            byte[] exif = findApp1Exif(root);
            return exif == null ? 1 : parseOrientation(exif);
        } catch (Exception e) {
            return 1; // metadata problems must never fail an otherwise valid image
        }
    }

    private static byte[] findApp1Exif(Node node) {
        if ("unknown".equals(node.getNodeName()) && node.getAttributes() != null) {
            Node tag = node.getAttributes().getNamedItem("MarkerTag");
            if (tag != null && "225".equals(tag.getNodeValue())
                    && node instanceof javax.imageio.metadata.IIOMetadataNode m
                    && m.getUserObject() instanceof byte[] b && startsWith(b, "Exif\0\0")) {
                return b;
            }
        }
        for (Node c = node.getFirstChild(); c != null; c = c.getNextSibling()) {
            byte[] found = findApp1Exif(c);
            if (found != null) return found;
        }
        return null;
    }

    /** Minimal TIFF/IFD0 walk for tag 0x0112 (Orientation). */
    static int parseOrientation(byte[] exif) {
        int t = 6; // TIFF header starts after "Exif\0\0"
        if (exif.length < t + 8) return 1;
        boolean le = exif[t] == 'I';
        int ifd = t + u32(exif, t + 4, le);
        if (ifd + 2 > exif.length) return 1;
        int entries = u16(exif, ifd, le);
        for (int i = 0; i < entries; i++) {
            int e = ifd + 2 + i * 12;
            if (e + 12 > exif.length) return 1;
            if (u16(exif, e, le) == 0x0112) {
                int v = u16(exif, e + 8, le);
                return v >= 1 && v <= 8 ? v : 1;
            }
        }
        return 1;
    }

    private static int u16(byte[] b, int o, boolean le) {
        int a = b[o] & 0xFF, c = b[o + 1] & 0xFF;
        return le ? a | (c << 8) : (a << 8) | c;
    }

    private static int u32(byte[] b, int o, boolean le) {
        return le ? u16(b, o, true) | (u16(b, o + 2, true) << 16) : (u16(b, o, false) << 16) | u16(b, o + 2, false);
    }

    static BufferedImage applyOrientation(BufferedImage src, int orientation) {
        if (orientation <= 1 || orientation > 8) return src;
        int w = src.getWidth(), h = src.getHeight();
        boolean swap = orientation >= 5;
        int ow = swap ? h : w, oh = swap ? w : h;
        BufferedImage dst = new BufferedImage(ow, oh, BufferedImage.TYPE_INT_ARGB);
        int[] in = Resampler.pixels(src), out = Resampler.pixels(dst);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int nx, ny;
                switch (orientation) {
                    case 2: nx = w - 1 - x; ny = y; break;             // mirror horizontal
                    case 3: nx = w - 1 - x; ny = h - 1 - y; break;     // rotate 180
                    case 4: nx = x; ny = h - 1 - y; break;             // mirror vertical
                    case 5: nx = y; ny = x; break;                     // transpose
                    case 6: nx = h - 1 - y; ny = x; break;             // rotate 90 CW
                    case 7: nx = h - 1 - y; ny = w - 1 - x; break;     // transverse
                    default: nx = y; ny = w - 1 - x; break;            // 8: rotate 90 CCW
                }
                out[ny * ow + nx] = in[y * w + x];
            }
        }
        return dst;
    }
}

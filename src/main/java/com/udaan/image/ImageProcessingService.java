package com.udaan.image;

import com.udaan.image.PipelineConfig.UpscaleMethod;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The pipeline: validate → decode → remove background → transparent foreground → upscale → PNG.
 *
 * <p>Order matters: the matte is predicted and applied at the original resolution (the model sees the real
 * photo, and the colours are cleaned before any filtering), and upscaling then works on clean RGBA in
 * premultiplied space, so no halos, black fringes or white backgrounds are introduced. The input byte array is
 * never modified.
 *
 * <p>Thread-safe; create one instance per application and share it.
 */
public final class ImageProcessingService implements AutoCloseable {

    /** Result of processing one upload. */
    public record ProcessedImage(byte[] png, int width, int height, String sourceFormat, int sourceWidth,
                                 int sourceHeight, double scale, boolean backgroundRemoved,
                                 Map<String, Long> timingsMs) {
    }

    private final PipelineConfig config;
    private final ImageDecoder decoder;
    private final BackgroundRemovalService backgroundRemoval;
    private final ImageUpscalingService upscaling;

    public ImageProcessingService(PipelineConfig config) {
        this.config = config;
        this.decoder = new ImageDecoder(config);
        this.backgroundRemoval = new BackgroundRemovalService(config.segmentationModel(), config.modelsDir(),
                config.inferenceThreads());
        this.upscaling = new ImageUpscalingService(config.modelsDir(), config.inferenceThreads(), config.aiTileSize());
    }

    public PipelineConfig config() {
        return config;
    }

    public ProcessedImage process(byte[] upload) {
        return process(upload, config.upscaleMethod(), config.upscaleFactor());
    }

    public ProcessedImage process(byte[] upload, UpscaleMethod method, int factor) {
        Map<String, Long> timings = new LinkedHashMap<>();
        long t = System.nanoTime();

        ImageDecoder.DecodedImage decoded = decoder.decode(upload);
        BufferedImage image = decoded.image();
        t = lap(timings, "decode", t);

        // Keep only what is needed from the decode result, so no extra full-size copy stays reachable.
        String format = decoded.format();
        boolean alreadyTransparent = decoded.hasTransparency();
        int srcW = image.getWidth(), srcH = image.getHeight();
        decoded = null;

        boolean removed;
        try {
            // The decoded image belongs to this request, so the RGBA result is written into it in place
            // (each output pixel depends only on its own input pixel plus a small precomputed grid).
            int[] px = Resampler.pixels(image);
            float[] alpha;
            if (alreadyTransparent && config.skipRemovalIfTransparent()) {
                // Already cut out: keep its alpha; only give invisible pixels sensible colours for resampling.
                alpha = new float[px.length];
                for (int i = 0; i < px.length; i++) alpha[i] = (px[i] >>> 24) / 255f;
                removed = false;
            } else {
                alpha = backgroundRemoval.predictAlpha(image);
                removed = true;
            }
            ForegroundColors.compose(px, alpha, srcW, srcH, removed, px);
            alpha = null;
            t = lap(timings, "backgroundRemoval", t);

            double scale = effectiveScale(image.getWidth(), image.getHeight(), method == UpscaleMethod.NONE ? 1 : factor);
            int outW = (int) Math.round(image.getWidth() * scale);
            int outH = (int) Math.round(image.getHeight() * scale);
            if (outW != image.getWidth() || outH != image.getHeight()) {
                image = upscaling.upscale(image, method, outW, outH, factor);
            }
            t = lap(timings, "upscale", t);

            byte[] png = encodePng(image);
            lap(timings, "encode", t);
            return new ProcessedImage(png, image.getWidth(), image.getHeight(), format, srcW, srcH, scale, removed, timings);
        } catch (ImageProcessingException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ImageProcessingException(ImageProcessingException.Reason.PROCESSING_FAILED,
                    "Image processing failed: " + e.getMessage(), e);
        }
    }

    /** Requested factor, reduced (uniformly, so proportions are kept) to respect {@code maxOutputPixels}. */
    double effectiveScale(int w, int h, int factor) {
        double maxScale = Math.sqrt((double) config.maxOutputPixels() / ((long) w * h));
        return Math.max(1.0, Math.min(factor, maxScale));
    }

    static byte[] encodePng(BufferedImage argb) {
        try {
            if (argb.getType() == BufferedImage.TYPE_INT_ARGB) {
                return PngEncoder.encode(Resampler.pixels(argb), argb.getWidth(), argb.getHeight());
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(argb, "png", out)) throw new IOException("No PNG writer available");
            return out.toByteArray();
        } catch (IOException e) {
            throw new ImageProcessingException(ImageProcessingException.Reason.PROCESSING_FAILED, "PNG encoding failed.", e);
        }
    }

    private static long lap(Map<String, Long> timings, String step, long start) {
        long now = System.nanoTime();
        timings.put(step, (now - start) / 1_000_000);
        return now;
    }

    @Override
    public void close() {
        backgroundRemoval.close();
        upscaling.close();
    }
}

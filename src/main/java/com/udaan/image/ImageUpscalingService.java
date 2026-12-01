package com.udaan.image;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import com.udaan.image.PipelineConfig.UpscaleMethod;

import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Upscales RGBA images by an integer factor.
 *
 * <ul>
 *   <li>BICUBIC / LANCZOS: resampled in premultiplied-alpha space (no dark or light fringes).</li>
 *   <li>AI: Real-ESRGAN x2plus / x4plus (RRDBNet, BSD-3) on RGB in overlapping tiles; the alpha channel is
 *       upscaled separately with Lanczos and recombined, because the model has no alpha input.</li>
 * </ul>
 * Real-ESRGAN sessions are loaded lazily on first use, so deployments that never use AI pay nothing for it.
 */
public final class ImageUpscalingService implements AutoCloseable {

    private static final int TILE_PAD = 16;   // context pixels around each tile, discarded after inference

    private final Path modelsDir;
    private final int threads;
    private final int tileSize;
    private OrtSession x2;
    private OrtSession x4;

    public ImageUpscalingService(Path modelsDir, int threads, int tileSize) {
        this.modelsDir = modelsDir;
        this.threads = threads;
        this.tileSize = Math.max(32, tileSize);
    }

    public BufferedImage upscale(BufferedImage argb, UpscaleMethod method, int outWidth, int outHeight, int factor) {
        return switch (method) {
            case NONE -> argb;
            case BICUBIC -> Resampler.resizeArgb(argb, outWidth, outHeight, Resampler.Filter.BICUBIC);
            case LANCZOS -> Resampler.resizeArgb(argb, outWidth, outHeight, Resampler.Filter.LANCZOS3);
            case AI -> upscaleAi(argb, outWidth, outHeight, factor);
        };
    }

    private BufferedImage upscaleAi(BufferedImage argb, int outWidth, int outHeight, int factor) {
        int w = argb.getWidth(), h = argb.getHeight();
        int modelFactor = factor >= 4 ? 4 : 2;
        int[] src = Resampler.pixels(argb);

        // 1. RGB through the network, tile by tile (colours of transparent pixels were already filled with the
        //    nearby foreground colour by ForegroundColors, so the old background cannot bleed into edges).
        BufferedImage rgbUp = new BufferedImage(w * modelFactor, h * modelFactor, BufferedImage.TYPE_INT_ARGB);
        int[] dst = Resampler.pixels(rgbUp);
        int sw = w * modelFactor;
        OrtSession session = session(modelFactor);
        String inputName = session.getInputNames().iterator().next();
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        for (int ty = 0; ty < h; ty += tileSize) {
            for (int tx = 0; tx < w; tx += tileSize) {
                int x0 = tx, y0 = ty, x1 = Math.min(w, tx + tileSize), y1 = Math.min(h, ty + tileSize);
                int px0 = Math.max(0, x0 - TILE_PAD), py0 = Math.max(0, y0 - TILE_PAD);
                int px1 = Math.min(w, x1 + TILE_PAD), py1 = Math.min(h, y1 + TILE_PAD);
                int pw = px1 - px0, ph = py1 - py0, plane = pw * ph;
                float[] chw = new float[3 * plane];
                for (int y = 0; y < ph; y++) {
                    for (int x = 0; x < pw; x++) {
                        int c = src[(py0 + y) * w + px0 + x];
                        chw[y * pw + x] = ((c >> 16) & 0xFF) / 255f;
                        chw[plane + y * pw + x] = ((c >> 8) & 0xFF) / 255f;
                        chw[2 * plane + y * pw + x] = (c & 0xFF) / 255f;
                    }
                }
                try (OnnxTensor in = OnnxTensor.createTensor(env, FloatBuffer.wrap(chw), new long[]{1, 3, ph, pw});
                     OrtSession.Result result = session.run(Map.of(inputName, in))) {
                    FloatBuffer out = ((OnnxTensor) result.get(0)).getFloatBuffer();
                    int ow = pw * modelFactor, oplane = ow * ph * modelFactor;
                    for (int y = (y0 - py0) * modelFactor; y < (y1 - py0) * modelFactor; y++) {
                        for (int x = (x0 - px0) * modelFactor; x < (x1 - px0) * modelFactor; x++) {
                            int i = y * ow + x;
                            int r = Resampler.clamp255(out.get(i) * 255f);
                            int g = Resampler.clamp255(out.get(oplane + i) * 255f);
                            int b = Resampler.clamp255(out.get(2 * oplane + i) * 255f);
                            dst[(py0 * modelFactor + y) * sw + px0 * modelFactor + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                        }
                    }
                } catch (OrtException e) {
                    throw new ImageProcessingException(ImageProcessingException.Reason.PROCESSING_FAILED,
                            "AI upscaling inference failed.", e);
                }
            }
        }
        // Output size may be smaller than the model's fixed factor when the output-pixel cap applies.
        if (rgbUp.getWidth() != outWidth || rgbUp.getHeight() != outHeight) {
            rgbUp = Resampler.resizeArgb(rgbUp, outWidth, outHeight, Resampler.Filter.LANCZOS3);
            dst = Resampler.pixels(rgbUp);
        }

        // 2. Alpha separately with Lanczos, then recombine.
        float[] alpha = new float[w * h];
        for (int i = 0; i < alpha.length; i++) alpha[i] = src[i] >>> 24;
        float[] alphaUp = Resampler.resizePlane(alpha, w, h, outWidth, outHeight, Resampler.Filter.LANCZOS3);
        BufferedImage result = new BufferedImage(outWidth, outHeight, BufferedImage.TYPE_INT_ARGB);
        int[] res = Resampler.pixels(result);
        for (int i = 0; i < res.length; i++) {
            int a = Resampler.clamp255(alphaUp[i]);
            res[i] = a == 0 ? 0 : (a << 24) | (dst[i] & 0xFFFFFF);
        }
        return result;
    }

    private synchronized OrtSession session(int factor) {
        try {
            if (factor == 4) {
                if (x4 == null) x4 = load("real_esrgan_x4.onnx");
                return x4;
            }
            if (x2 == null) x2 = load("real_esrgan_x2.onnx");
            return x2;
        } catch (OrtException e) {
            throw new IllegalStateException("Cannot load Real-ESRGAN model", e);
        }
    }

    private OrtSession load(String fileName) throws OrtException {
        Path file = modelsDir.resolve(fileName);
        if (!Files.isRegularFile(file)) {
            throw new ImageProcessingException(ImageProcessingException.Reason.PROCESSING_FAILED,
                    "AI upscaling is configured but the model is missing: " + file.toAbsolutePath());
        }
        return OnnxSessions.create(file, threads);
    }

    @Override
    public synchronized void close() {
        for (OrtSession s : new OrtSession[]{x2, x4}) {
            if (s != null) {
                try {
                    s.close();
                } catch (OrtException ignored) {
                    // shutting down
                }
            }
        }
    }
}

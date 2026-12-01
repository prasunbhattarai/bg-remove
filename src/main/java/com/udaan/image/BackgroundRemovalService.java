package com.udaan.image;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;

import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Removes the background with a pretrained salient-object segmentation model (ONNX Runtime, CPU).
 *
 * <p>Flow: original RGB → resize to the model's fixed input size → normalise → infer → min-max normalise the
 * probability map → resize the mask back to the <em>original</em> resolution → alpha. Colours are never resized:
 * the output keeps every original pixel, only the alpha channel comes from the model.
 */
public final class BackgroundRemovalService implements AutoCloseable {

    private static final float MASK_LOW = 0.02f;
    private static final float MASK_HIGH = 0.98f;

    private final SegmentationModel model;
    private final OrtSession session;
    private final String inputName;
    private final int inputWidth;
    private final int inputHeight;

    public BackgroundRemovalService(SegmentationModel model, Path modelsDir, int threads) {
        this.model = model;
        Path file = modelsDir.resolve(model.fileName);
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("Segmentation model not found: " + file.toAbsolutePath()
                    + " (see README: Model setup)");
        }
        try {
            this.session = OnnxSessions.create(file, threads);
            Map.Entry<String, NodeInfo> input = session.getInputInfo().entrySet().iterator().next();
            long[] shape = ((TensorInfo) input.getValue().getInfo()).getShape();
            if (shape.length != 4 || shape[1] != 3 || shape[2] <= 0 || shape[3] <= 0) {
                throw new IllegalStateException("Unexpected input shape for " + file + ": " + java.util.Arrays.toString(shape)
                        + " (expected [N,3,H,W] with fixed H and W)");
            }
            this.inputName = input.getKey();
            this.inputHeight = (int) shape[2];
            this.inputWidth = (int) shape[3];
        } catch (OrtException e) {
            throw new IllegalStateException("Cannot load segmentation model " + file, e);
        }
    }

    public SegmentationModel model() {
        return model;
    }

    /**
     * Predicts the foreground matte in [0,1] at the image's own resolution. Pixels that are transparent in the
     * input are composited over white first (models expect opaque RGB).
     */
    public float[] predictAlpha(BufferedImage argb) {
        int w = argb.getWidth(), h = argb.getHeight();
        int[] px = Resampler.pixels(argb);
        int plane = inputWidth * inputHeight;
        float[] mean = model.mean, std = model.std;
        float[] chw = new float[3 * plane];
        Resampler.resize(w, h, 3, inputWidth, inputHeight, Resampler.Filter.LANCZOS3,
                (y, row) -> {
                    for (int x = 0, p = y * w; x < w; x++, p++) {
                        int c = px[p];
                        float a = (c >>> 24) / 255f, white = 255f * (1 - a);
                        row[x * 3] = ((c >> 16) & 0xFF) * a + white;
                        row[x * 3 + 1] = ((c >> 8) & 0xFF) * a + white;
                        row[x * 3 + 2] = (c & 0xFF) * a + white;
                    }
                },
                (y, row) -> {
                    for (int x = 0; x < inputWidth; x++) {
                        for (int ch = 0; ch < 3; ch++) {
                            float v = Math.max(0f, Math.min(255f, row[x * 3 + ch])) / 255f;
                            chw[ch * plane + y * inputWidth + x] = (v - mean[ch]) / std[ch];
                        }
                    }
                });

        float[] mask;
        int maskW, maskH;
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        try (OnnxTensor tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(chw), new long[]{1, 3, inputHeight, inputWidth});
             OrtSession.Result result = session.run(Map.of(inputName, tensor))) {
            OnnxTensor out = (OnnxTensor) result.get(0);
            long[] shape = out.getInfo().getShape();          // [1,1,H,W] for all supported models
            maskH = (int) shape[shape.length - 2];
            maskW = (int) shape[shape.length - 1];
            mask = new float[maskW * maskH];
            out.getFloatBuffer().get(mask);
        } catch (OrtException e) {
            throw new ImageProcessingException(ImageProcessingException.Reason.PROCESSING_FAILED,
                    "Background-removal inference failed.", e);
        }

        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (float v : mask) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        float range = max - min;
        for (int i = 0; i < mask.length; i++) mask[i] = range > 1e-6f ? (mask[i] - min) / range : 0f;

        float[] alpha = Resampler.resizePlane(mask, maskW, maskH, w, h, Resampler.Filter.BICUBIC);
        for (int i = 0; i < alpha.length; i++) {
            // Levels: the model emits ~0.997 inside solid objects and ~0.005 haze in the background. Snap those to
            // fully opaque / fully transparent; the stretch in between is only 4%, so soft edges are kept.
            float a = Math.max(0f, Math.min(1f, (alpha[i] - MASK_LOW) / (MASK_HIGH - MASK_LOW)));
            alpha[i] = a * ((px[i] >>> 24) / 255f);          // never make transparent input pixels visible
        }
        return alpha;
    }

    /** Full background removal: matte prediction + edge-colour clean-up. Returns a new TYPE_INT_ARGB image. */
    public BufferedImage removeBackground(BufferedImage argb) {
        float[] alpha = predictAlpha(argb);
        return compose(argb, alpha, true);
    }

    /** Applies {@code alpha} to the image colours, removing background colour from soft edges when asked. */
    static BufferedImage compose(BufferedImage argb, float[] alpha, boolean solveEdges) {
        int w = argb.getWidth(), h = argb.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        ForegroundColors.compose(Resampler.pixels(argb), alpha, w, h, solveEdges, Resampler.pixels(out));
        return out;
    }

    @Override
    public void close() {
        try {
            session.close();
        } catch (OrtException ignored) {
            // nothing useful to do on shutdown
        }
    }
}

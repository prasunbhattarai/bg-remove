package com.udaan.image;

import com.udaan.image.PipelineConfig.UpscaleMethod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ImageUpscalingServiceTest {

    @ParameterizedTest
    @ValueSource(ints = {2, 4})
    void aiUpscalingKeepsTransparencyAndDimensions(int factor) {
        assumeTrue(TestSupport.hasModel("real_esrgan_x" + factor + ".onnx"), "Real-ESRGAN model not downloaded");
        // 80x70 cut-out with a tile size of 32 so several tiles (and tile seams) are exercised.
        BufferedImage cutout = SyntheticImages.transparentProduct(80, 70);
        int[] px = Resampler.pixels(cutout);
        float[] a = new float[px.length];
        for (int i = 0; i < px.length; i++) a[i] = (px[i] >>> 24) / 255f;
        BufferedImage prepared = BackgroundRemovalService.compose(cutout, a, false);

        try (ImageUpscalingService svc = new ImageUpscalingService(TestSupport.modelsDir(), 4, 32)) {
            BufferedImage out = svc.upscale(prepared, UpscaleMethod.AI, 80 * factor, 70 * factor, factor);
            assertEquals(80 * factor, out.getWidth());
            assertEquals(70 * factor, out.getHeight());
            float[] expectedAlpha = SyntheticImages.alphaOf(Resampler.resizeArgb(cutout, 80 * factor, 70 * factor, Resampler.Filter.LANCZOS3));
            assertTrue(SyntheticImages.mae(SyntheticImages.alphaOf(out), expectedAlpha) < 0.002, "alpha must come from Lanczos");
            assertEquals(0, out.getRGB(0, 0) >>> 24);
            // product colour (20,90,200) survives the network on opaque pixels
            int c = out.getRGB(40 * factor, 55 * factor);
            assertEquals(255, c >>> 24);
            assertTrue(Math.abs((c & 0xFF) - 200) < 25 && Math.abs(((c >> 16) & 0xFF) - 20) < 25, Integer.toHexString(c));
        }
    }

    @Test
    void classicMethodsNeedNoModel() {
        try (ImageUpscalingService svc = new ImageUpscalingService(java.nio.file.Path.of("does-not-exist"), 1, 256)) {
            BufferedImage img = SyntheticImages.transparentProduct(50, 40);
            assertEquals(200, svc.upscale(img, UpscaleMethod.LANCZOS, 200, 160, 4).getWidth());
            assertEquals(100, svc.upscale(img, UpscaleMethod.BICUBIC, 100, 80, 2).getWidth());
            assertEquals(50, svc.upscale(img, UpscaleMethod.NONE, 50, 40, 1).getWidth());
        }
    }
}

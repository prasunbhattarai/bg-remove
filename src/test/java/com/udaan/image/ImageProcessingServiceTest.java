package com.udaan.image;

import com.udaan.image.ImageProcessingException.Reason;
import com.udaan.image.ImageProcessingService.ProcessedImage;
import com.udaan.image.PipelineConfig.UpscaleMethod;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * End-to-end tests with the real ISNet model (skipped if {@code models/isnet-general-use.onnx} is absent).
 * Thresholds were set from measured results with margin, see README "Evaluation results".
 */
class ImageProcessingServiceTest {

    private static ImageProcessingService service;

    @BeforeAll
    static void setUp() {
        assumeTrue(TestSupport.hasModel(SegmentationModel.ISNET_GENERAL.fileName), "ISNet model not downloaded");
        service = new ImageProcessingService(PipelineConfig.defaults().withModelsDir(TestSupport.modelsDir()));
    }

    @AfterAll
    static void tearDown() {
        if (service != null) service.close();
    }

    // 1. Plain background --------------------------------------------------------------------------------------

    @Test
    void plainBackgroundIsRemovedAccurately() {
        SyntheticImages.Scene scene = SyntheticImages.plain(800, 800);
        ProcessedImage r = service.process(SyntheticImages.encode(scene.image(), "png"), UpscaleMethod.NONE, 1);
        BufferedImage out = TestSupport.decodePng(r.png());
        float[] alpha = SyntheticImages.alphaOf(out);

        assertTrue(r.backgroundRemoved());
        assertEquals(800, out.getWidth());
        assertTrue(SyntheticImages.iou(alpha, scene.truth()) > 0.97, "IoU " + SyntheticImages.iou(alpha, scene.truth()));
        assertTrue(SyntheticImages.mae(alpha, scene.truth()) < 0.01);
        assertEquals(0, out.getRGB(5, 5) >>> 24, "corner must be transparent");
        assertEquals(255, out.getRGB(400, 600) >>> 24, "product body must be opaque");
    }

    @Test
    void realProductOnPlainBackground() {
        ProcessedImage r = service.process(TestSupport.sampleBytes("plain_perfume_bottle.jpg"), UpscaleMethod.NONE, 1);
        BufferedImage out = TestSupport.decodePng(r.png());
        assertEquals(0, out.getRGB(20, 20) >>> 24);
        assertEquals(0, out.getRGB(out.getWidth() - 20, out.getHeight() - 20) >>> 24);
        assertEquals(255, out.getRGB(out.getWidth() / 2, out.getHeight() / 2) >>> 24);
        double fg = foregroundFraction(out);
        assertTrue(fg > 0.25 && fg < 0.65, "foreground fraction " + fg);
    }

    // 2. Complex background ------------------------------------------------------------------------------------

    /**
     * Synthetic clutter is deliberately adversarial (high-contrast shapes touching the product). ISNet keeps the
     * whole product but also keeps some clutter touching it (measured IoU 0.76 for this scene), so we assert the
     * product is intact and bound the false positives. See README "Known limitations".
     */
    @Test
    void complexBackgroundKeepsProduct() {
        SyntheticImages.Scene scene = SyntheticImages.complex(800, 800, 11);
        ProcessedImage r = service.process(SyntheticImages.encode(scene.image(), "png"), UpscaleMethod.NONE, 1);
        float[] alpha = SyntheticImages.alphaOf(TestSupport.decodePng(r.png()));
        double recall = SyntheticImages.recallIn(alpha, scene.truth(), 800, 0, 0, 800, 800);
        assertTrue(recall > 0.98, "product recall " + recall);
        assertTrue(SyntheticImages.iou(alpha, scene.truth()) > 0.7, "IoU " + SyntheticImages.iou(alpha, scene.truth()));
    }

    @Test
    void realProductOnComplexBackground() {
        ProcessedImage r = service.process(TestSupport.sampleBytes("complex_sneakers.jpg"), UpscaleMethod.NONE, 1);
        BufferedImage out = TestSupport.decodePng(r.png());
        // floor tiles in all four corners are removed; the shoe in the middle is kept
        int w = out.getWidth(), h = out.getHeight();
        for (int[] c : new int[][]{{30, 30}, {w - 30, 30}, {30, h - 30}, {w - 30, h - 30}}) {
            assertEquals(0, out.getRGB(c[0], c[1]) >>> 24, "corner " + Arrays.toString(c));
        }
        assertEquals(255, out.getRGB(w / 2, h / 2) >>> 24);
    }

    // 3. Transparent PNG input ---------------------------------------------------------------------------------

    @Test
    void transparentPngKeepsItsAlphaAndIsUpscaled() {
        BufferedImage cutout = SyntheticImages.transparentProduct(300, 300);
        ProcessedImage r = service.process(SyntheticImages.encode(cutout, "png"), UpscaleMethod.LANCZOS, 2);
        BufferedImage out = TestSupport.decodePng(r.png());

        assertFalse(r.backgroundRemoved(), "already transparent input should not be re-segmented");
        assertEquals(600, out.getWidth());
        assertEquals(600, out.getHeight());
        float[] expected = SyntheticImages.alphaOf(Resampler.resizeArgb(cutout, 600, 600, Resampler.Filter.LANCZOS3));
        assertTrue(SyntheticImages.mae(SyntheticImages.alphaOf(out), expected) < 0.002);
        // No black/white fringe: visible edge pixels keep the product colour. (Below alpha ~64 the 8-bit input
        // itself is quantised by Java2D's anti-aliasing, e.g. alpha 22 is stored as (23,93,197), so it is not used.)
        for (int p : Resampler.pixels(out)) {
            int a = p >>> 24;
            if (a >= 64) {
                assertTrue(Math.abs(((p >> 16) & 0xFF) - 20) <= 3 && Math.abs(((p >> 8) & 0xFF) - 90) <= 3
                        && Math.abs((p & 0xFF) - 200) <= 3, "colour drift at alpha " + a + ": " + Integer.toHexString(p));
            }
        }
    }

    @Test
    void webpWithAlphaIsSupported() {
        ProcessedImage r = service.process(TestSupport.sampleBytes("webp_lossless_alpha.webp"), UpscaleMethod.LANCZOS, 2);
        assertEquals("webp", r.sourceFormat());
        assertEquals(r.sourceWidth() * 2, r.width());
        assertTrue(ImageDecoder.hasTransparency(TestSupport.decodePng(r.png())));
    }

    // 4. Low-resolution image -------------------------------------------------------------------------------

    @Test
    void lowResolutionImageIsUpscaled4x() {
        ProcessedImage r = service.process(TestSupport.sampleBytes("lowres_headphones.jpg"), UpscaleMethod.LANCZOS, 4);
        BufferedImage out = TestSupport.decodePng(r.png());
        assertEquals(233 * 4, out.getWidth());
        assertEquals(263 * 4, out.getHeight());
        assertTrue(r.backgroundRemoved());
        assertEquals(0, out.getRGB(10, 10) >>> 24);
    }

    // 5. High-resolution image ------------------------------------------------------------------------------

    @Test
    void highResolutionImageRespectsOutputCapAndAspectRatio() {
        ProcessedImage r = service.process(TestSupport.sampleBytes("highres_perfume_bottle.jpg"), UpscaleMethod.LANCZOS, 2);
        assertEquals(4013, r.sourceWidth());
        assertEquals(3783, r.sourceHeight());
        assertTrue((long) r.width() * r.height() <= service.config().maxOutputPixels() * 1.001);
        assertTrue(r.scale() > 1 && r.scale() < 2);
        double aspectIn = 4013.0 / 3783, aspectOut = (double) r.width() / r.height();
        assertEquals(aspectIn, aspectOut, aspectIn * 0.001, "proportions must be preserved");
    }

    @Test
    void imagesAboveTheInputLimitAreRejected() {
        Properties p = new Properties();
        p.setProperty("pipeline.maxInputPixels", "10000000");
        p.setProperty("pipeline.modelsDir", TestSupport.modelsDir().toString());
        try (ImageProcessingService strict = new ImageProcessingService(PipelineConfig.load(p))) {
            ImageProcessingException e = assertThrows(ImageProcessingException.class,
                    () -> strict.process(TestSupport.sampleBytes("highres_perfume_bottle.jpg")));
            assertEquals(Reason.IMAGE_TOO_LARGE, e.reason());
        }
    }

    // 6. Fine edges and details -----------------------------------------------------------------------------

    @Test
    void fineDetailsAndEdgeColoursArePreserved() {
        SyntheticImages.Scene scene = SyntheticImages.plain(1024, 1024);
        ProcessedImage r = service.process(SyntheticImages.encode(scene.image(), "png"), UpscaleMethod.NONE, 1);
        BufferedImage out = TestSupport.decodePng(r.png());
        float[] alpha = SyntheticImages.alphaOf(out);
        double recall = PipelineEvaluation.fineRecall(alpha, scene.truth(), 1024, 1024);
        assertTrue(recall > 0.9, "thin string / 1px antenna recall " + recall);

        // Halo check: on soft edge pixels compare the output colour with the TRUE product colour, and with what a
        // naive "keep the original pixel colour" cut-out would give (which still contains the grey background).
        int[] px = Resampler.pixels(out), in = Resampler.pixels(scene.image()), truthFg = Resampler.pixels(scene.foreground());
        double cleanErr = 0, naiveErr = 0;
        int n = 0;
        for (int i = 0; i < px.length; i++) {
            int a = px[i] >>> 24, ta = truthFg[i] >>> 24;
            if (a > 25 && a < 230 && ta > 25 && ta < 230) {
                cleanErr += colourDistance(px[i], truthFg[i]);
                naiveErr += colourDistance(in[i], truthFg[i]);
                n++;
            }
        }
        assertTrue(n > 100, "edge pixels " + n);
        cleanErr /= n;
        naiveErr /= n;
        assertTrue(cleanErr < naiveErr * 0.5,
                String.format("edge colour error %.1f vs naive %.1f (background bleeding / halo)", cleanErr, naiveErr));
    }

    private static double colourDistance(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF), dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF), db = (a & 0xFF) - (b & 0xFF);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    // 7. Invalid and corrupted files ------------------------------------------------------------------------

    @Test
    void invalidAndCorruptedFilesProduceMeaningfulErrors() {
        byte[] jpeg = TestSupport.sampleBytes("plain_perfume_bottle.jpg");
        assertReason(Reason.EMPTY_FILE, new byte[0]);
        assertReason(Reason.INVALID_IMAGE, "not an image".getBytes());
        assertReason(Reason.CORRUPTED_IMAGE, Arrays.copyOf(jpeg, jpeg.length / 3));
        assertReason(Reason.UNSUPPORTED_FORMAT, "GIF89a.......".getBytes());
    }

    // General guarantees ------------------------------------------------------------------------------------

    @Test
    void originalBytesAreNeverModified() throws Exception {
        byte[] upload = TestSupport.sampleBytes("fine_headphones_cable.jpg");
        byte[] before = MessageDigest.getInstance("SHA-256").digest(upload);
        service.process(upload, UpscaleMethod.LANCZOS, 2);
        assertArrayEquals(before, MessageDigest.getInstance("SHA-256").digest(upload));
    }

    @Test
    void outputIsPngWithAlphaAndTimings() {
        ProcessedImage r = service.process(TestSupport.sampleBytes("lowres_headphones.jpg"), UpscaleMethod.BICUBIC, 2);
        assertEquals((byte) 0x89, r.png()[0]);
        assertEquals('P', r.png()[1]);
        assertTrue(TestSupport.decodePng(r.png()).getColorModel().hasAlpha());
        assertTrue(r.timingsMs().keySet().containsAll(java.util.List.of("decode", "backgroundRemoval", "upscale", "encode")));
    }

    private static double foregroundFraction(BufferedImage img) {
        int[] px = Resampler.pixels(img);
        long n = Arrays.stream(px).filter(p -> (p >>> 24) > 127).count();
        return (double) n / px.length;
    }

    private static void assertReason(Reason expected, byte[] data) {
        ImageProcessingException e = assertThrows(ImageProcessingException.class, () -> service.process(data));
        assertEquals(expected, e.reason(), e.getMessage());
    }
}

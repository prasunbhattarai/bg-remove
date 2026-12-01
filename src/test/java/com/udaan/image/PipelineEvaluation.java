package com.udaan.image;

import com.udaan.image.PipelineConfig.UpscaleMethod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Slow comparative evaluation, not part of the normal build:
 * <pre>mvn test -Dtest=PipelineEvaluation -Deval=true</pre>
 * Writes {@code target/eval/report.md} plus comparison images.
 */
@EnabledIfSystemProperty(named = "eval", matches = "true")
class PipelineEvaluation {

    private static final Path OUT = Path.of("target", "eval");
    private static final String[] SAMPLES = {"plain_perfume_bottle.jpg", "fine_headphones_cable.jpg",
            "complex_sneakers.jpg", "complex_coffee.jpg", "lowres_headphones.jpg"};
    private final StringBuilder report = new StringBuilder();

    @Test
    void segmentationModels() throws IOException {
        Files.createDirectories(OUT);
        Path models = TestSupport.modelsDir();
        report.append("# Segmentation model comparison\n\n")
                .append("Synthetic scenes have exact ground truth (1024x1024). IoU at alpha>0.5; MAE = mean |alpha-truth|; ")
                .append("string recall = thin (6 px) string + 1 px antenna region.\n\n")
                .append("| model | scene | IoU | MAE | fine-detail recall | ms (mean of 3) |\n|---|---|---|---|---|---|\n");
        SyntheticImages.Scene plain = SyntheticImages.plain(1024, 1024);
        SyntheticImages.Scene c1 = SyntheticImages.complex(1024, 1024, 7);
        SyntheticImages.Scene c2 = SyntheticImages.complex(1024, 1024, 11);
        StringBuilder realTable = new StringBuilder("\n| model | real sample | ms |\n|---|---|---|\n");
        for (SegmentationModel model : SegmentationModel.values()) {
            if (!Files.exists(models.resolve(model.fileName))) continue;
            try (BackgroundRemovalService svc = new BackgroundRemovalService(model, models, Runtime.getRuntime().availableProcessors())) {
                svc.predictAlpha(plain.image());                           // warm-up
                for (var e : new Object[][]{{"plain", plain}, {"complex #1", c1}, {"complex #2", c2}}) {
                    SyntheticImages.Scene s = (SyntheticImages.Scene) e[1];
                    long t = System.nanoTime();
                    float[] a = null;
                    for (int i = 0; i < 3; i++) a = svc.predictAlpha(s.image());
                    long ms = (System.nanoTime() - t) / 3_000_000;
                    report.append(String.format(Locale.ROOT, "| %s | %s | %.3f | %.4f | %.3f | %d |%n", model, e[0],
                            SyntheticImages.iou(a, s.truth()), SyntheticImages.mae(a, s.truth()),
                            fineRecall(a, s.truth(), 1024, 1024), ms));
                    writeCutout(svc, s.image(), "seg_" + model + "_" + ((String) e[0]).replace(" #", ""));
                }
                for (String sample : SAMPLES) {
                    BufferedImage img = TestSupport.sample(sample);
                    long t = System.nanoTime();
                    BufferedImage cut = svc.removeBackground(img);
                    realTable.append(String.format(Locale.ROOT, "| %s | %s | %d |%n", model, sample, (System.nanoTime() - t) / 1_000_000));
                    ImageIO.write(onBackground(img, cut), "png", OUT.resolve("seg_" + model + "_" + sample.replace(".jpg", ".png")).toFile());
                }
            }
        }
        report.append(realTable);

        // Edge colour (halo) metric: colour distance to the true product colour on soft edge pixels.
        report.append("\n| edge colours (ISNet, plain scene) | mean RGB distance to true product colour |\n|---|---|\n");
        try (BackgroundRemovalService svc = new BackgroundRemovalService(SegmentationModel.ISNET_GENERAL, models,
                Runtime.getRuntime().availableProcessors())) {
            float[] a = svc.predictAlpha(plain.image());
            int[] clean = Resampler.pixels(BackgroundRemovalService.compose(plain.image(), a, true));
            int[] in = Resampler.pixels(plain.image()), truth = Resampler.pixels(plain.foreground());
            double ce = 0, ne = 0;
            int n = 0;
            for (int i = 0; i < in.length; i++) {
                int ta = truth[i] >>> 24, oa = clean[i] >>> 24;
                if (ta > 25 && ta < 230 && oa > 25 && oa < 230) {
                    ce += dist(clean[i], truth[i]);
                    ne += dist(in[i], truth[i]);
                    n++;
                }
            }
            report.append(String.format(Locale.ROOT, "| naive (keep original pixel colour) | %.1f |%n| with edge-colour estimation | %.1f |%n| pixels measured | %d |%n", ne / n, ce / n, n));
        }
        Files.writeString(OUT.resolve("report-segmentation.md"), report.toString());
    }

    @Test
    void upscalingMethods() throws IOException {
        Files.createDirectories(OUT);
        report.append("# Upscaling comparison\n\n")
                .append("Ground-truth test: a 512x512 crop of a real photo is downscaled by the factor (Lanczos, anti-aliased), ")
                .append("then upscaled back with each method and compared to the original crop. ")
                .append("PSNR (dB, higher = closer to truth). Sharpness = mean gradient magnitude relative to the original (1.0 = as sharp as truth).\n\n")
                .append("| image | factor | method | PSNR | sharpness | ms |\n|---|---|---|---|---|---|\n");
        Path models = TestSupport.modelsDir();
        try (ImageUpscalingService up = new ImageUpscalingService(models, Runtime.getRuntime().availableProcessors(), 256)) {
            for (String sample : new String[]{"plain_perfume_bottle.jpg", "fine_headphones_cable.jpg", "complex_sneakers.jpg"}) {
                BufferedImage full = TestSupport.sample(sample);
                BufferedImage truth = crop(full, full.getWidth() / 2 - 256, full.getHeight() / 2 - 256, 512, 512);
                for (int factor : new int[]{2, 4}) {
                    BufferedImage low = Resampler.resizeArgb(truth, 512 / factor, 512 / factor, Resampler.Filter.LANCZOS3);
                    BufferedImage[] results = new BufferedImage[4];
                    UpscaleMethod[] methods = {UpscaleMethod.BICUBIC, UpscaleMethod.LANCZOS, UpscaleMethod.AI};
                    for (int m = 0; m < methods.length; m++) {
                        if (methods[m] == UpscaleMethod.AI) up.upscale(low, methods[m], 512, 512, factor); // warm-up/load
                        long t = System.nanoTime();
                        BufferedImage r = up.upscale(low, methods[m], 512, 512, factor);
                        long ms = (System.nanoTime() - t) / 1_000_000;
                        results[m] = r;
                        report.append(String.format(Locale.ROOT, "| %s | x%d | %s | %.2f | %.2f | %d |%n", sample, factor,
                                methods[m], psnr(truth, r), gradient(r) / gradient(truth), ms));
                    }
                    results[3] = truth;
                    ImageIO.write(strip(results, 256), "png",
                            OUT.resolve("upscale_x" + factor + "_" + sample.replace(".jpg", ".png")).toFile());
                }
            }
            // Cost on a realistic product cut-out (the actual pipeline input to the upscaler)
            report.append("\nCost on a real cut-out (background already removed):\n\n| input | factor | method | output | ms |\n|---|---|---|---|---|\n");
            try (BackgroundRemovalService bg = new BackgroundRemovalService(SegmentationModel.ISNET_GENERAL, models,
                    Runtime.getRuntime().availableProcessors())) {
                BufferedImage cut = bg.removeBackground(Resampler.resizeArgb(TestSupport.sample("plain_perfume_bottle.jpg"),
                        640, 758, Resampler.Filter.LANCZOS3));
                for (int factor : new int[]{2, 4}) {
                    for (UpscaleMethod m : new UpscaleMethod[]{UpscaleMethod.BICUBIC, UpscaleMethod.LANCZOS, UpscaleMethod.AI}) {
                        long t = System.nanoTime();
                        BufferedImage r = up.upscale(cut, m, 640 * factor, 758 * factor, factor);
                        report.append(String.format(Locale.ROOT, "| 640x758 | x%d | %s | %dx%d | %d |%n", factor, m,
                                r.getWidth(), r.getHeight(), (System.nanoTime() - t) / 1_000_000));
                        ImageIO.write(onBackground(null, crop(r, (int) (r.getWidth() * 0.1), (int) (r.getHeight() * 0.62),
                                        r.getWidth() / 4, r.getHeight() / 5)), "png",
                                OUT.resolve("cutout_x" + factor + "_" + m + ".png").toFile());
                    }
                }
            }
        }
        Files.writeString(OUT.resolve("report-upscaling.md"), report.toString());
    }

    // ------------------------------------------------------------------ helpers

    static double fineRecall(float[] a, float[] truth, int w, int h) {
        int s = Math.min(w, h), cx = w / 2;
        double string = SyntheticImages.recallIn(a, truth, w, cx + (int) (s * 0.19), (int) (h * 0.30), cx + (int) (s * 0.34), (int) (h * 0.63));
        double antenna = SyntheticImages.recallIn(a, truth, w, cx - (int) (s * 0.06), (int) (h * 0.04), cx + 1, (int) (h * 0.135));
        return (string + antenna) / 2;
    }

    private void writeCutout(BackgroundRemovalService svc, BufferedImage img, String name) throws IOException {
        ImageIO.write(onBackground(img, svc.removeBackground(img)), "png", OUT.resolve(name + ".png").toFile());
    }

    /** Original (if given) next to the cut-out composited on a dark blue background (halos show up clearly). */
    static BufferedImage onBackground(BufferedImage original, BufferedImage cut) {
        int w = cut.getWidth(), h = cut.getHeight(), n = original == null ? 1 : 2;
        BufferedImage out = new BufferedImage(w * n, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        if (original != null) g.drawImage(original, 0, 0, null);
        g.setColor(new Color(20, 40, 90));
        g.fillRect((n - 1) * w, 0, w, h);
        g.drawImage(cut, (n - 1) * w, 0, null);
        g.dispose();
        return out;
    }

    private static BufferedImage strip(BufferedImage[] imgs, int crop) {
        BufferedImage out = new BufferedImage(crop * imgs.length, crop, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        for (int i = 0; i < imgs.length; i++) {
            g.drawImage(imgs[i], i * crop, 0, (i + 1) * crop, crop, 128, 128, 128 + crop, 128 + crop, null);
        }
        g.dispose();
        return out;
    }

    static BufferedImage crop(BufferedImage img, int x, int y, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(img, -x, -y, null);
        g.dispose();
        return out;
    }

    private static double dist(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF), dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF), db = (a & 0xFF) - (b & 0xFF);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    static double psnr(BufferedImage a, BufferedImage b) {
        int[] pa = Resampler.pixels(a), pb = Resampler.pixels(b);
        double se = 0;
        for (int i = 0; i < pa.length; i++) {
            for (int sh = 0; sh <= 16; sh += 8) {
                double d = ((pa[i] >> sh) & 0xFF) - ((pb[i] >> sh) & 0xFF);
                se += d * d;
            }
        }
        double mse = se / (pa.length * 3.0);
        return 10 * Math.log10(255 * 255 / Math.max(mse, 1e-9));
    }

    static double gradient(BufferedImage img) {
        int[] p = Resampler.pixels(img);
        int w = img.getWidth(), h = img.getHeight();
        double s = 0;
        for (int y = 0; y < h - 1; y++) {
            for (int x = 0; x < w - 1; x++) {
                int l = luma(p[y * w + x]);
                s += Math.abs(luma(p[y * w + x + 1]) - l) + Math.abs(luma(p[(y + 1) * w + x]) - l);
            }
        }
        return s / ((w - 1.0) * (h - 1.0));
    }

    private static int luma(int c) {
        return (((c >> 16) & 0xFF) * 299 + ((c >> 8) & 0xFF) * 587 + (c & 0xFF) * 114) / 1000;
    }
}

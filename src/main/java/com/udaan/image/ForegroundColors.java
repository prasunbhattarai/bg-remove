package com.udaan.image;

/**
 * Builds the final RGBA pixels from the original colours and an alpha matte, without background colour bleeding.
 *
 * <p>A semi-transparent edge pixel is a mix {@code I = a*F + (1-a)*B} of foreground F and background B. Keeping
 * I as the colour (what a naive "copy alpha" does) leaves a halo of the old background around the product once
 * it is placed on a new background. Here B and F are estimated as local averages of confidently-background and
 * confidently-foreground pixels, and F is solved for. Fully transparent pixels get the nearby foreground colour, so later filtering (Lanczos or
 * Real-ESRGAN on RGB) never pulls the old background colour into the edge.
 *
 * <p>The local averages are smooth by nature, so they are computed on a downsampled grid (max 512 px), which
 * keeps memory and time small regardless of the input size.
 */
final class ForegroundColors {

    private static final int GRID = 512;
    private static final int BLUR_RADIUS = 6;   // in grid pixels, i.e. ~1.2% of the long image side
    private static final float CONFIDENT = 0.15f; // alpha within this distance of 0/1 counts as pure bg/fg

    private ForegroundColors() {
    }

    /**
     * @param rgb        original pixels (alpha byte ignored)
     * @param alpha      matte in [0,1], same size
     * @param solveEdges true to un-mix background colour from partially transparent pixels; false only fills
     *                   colours of fully transparent pixels (used for inputs that were already cut out)
     * @return non-premultiplied ARGB pixels
     */
    static int[] compose(int[] rgb, float[] alpha, int w, int h, boolean solveEdges) {
        return compose(rgb, alpha, w, h, solveEdges, new int[w * h]);
    }

    /** As above, writing into {@code out} (e.g. the pixel array of the result image, avoiding a full-size copy). */
    static int[] compose(int[] rgb, float[] alpha, int w, int h, boolean solveEdges, int[] out) {
        double s = Math.min(1.0, (double) GRID / Math.max(w, h));
        int gw = Math.max(1, (int) Math.round(w * s));
        int gh = Math.max(1, (int) Math.round(h * s));

        // 8 channels: I*wF (3), wF, I*wB (3), wB — area-averaged onto the grid. Only confident pixels contribute
        // (wF: alpha near 1, wB: alpha near 0); mixed edge pixels would otherwise contaminate both estimates.
        float[] grid = new float[gw * gh * 8];
        Resampler.resize(w, h, 8, gw, gh, Resampler.Filter.BILINEAR,
                (y, row) -> {
                    for (int x = 0, p = y * w; x < w; x++, p++) {
                        float a = alpha[p];
                        float b = Math.max(0f, Math.min(1f, (CONFIDENT - a) / CONFIDENT));
                        a = Math.max(0f, Math.min(1f, (a - (1 - CONFIDENT)) / CONFIDENT));
                        float r = (rgb[p] >> 16) & 0xFF, g = (rgb[p] >> 8) & 0xFF, bl = rgb[p] & 0xFF;
                        int o = x * 8;
                        row[o] = r * a; row[o + 1] = g * a; row[o + 2] = bl * a; row[o + 3] = a;
                        row[o + 4] = r * b; row[o + 5] = g * b; row[o + 6] = bl * b; row[o + 7] = b;
                    }
                },
                (y, row) -> System.arraycopy(row, 0, grid, y * gw * 8, gw * 8));
        boxBlur(grid, gw, gh, 8, BLUR_RADIUS);

        // Rows are independent (each pixel reads only its own input and the read-only grid), so they run in
        // parallel bands; this is also safe when out == rgb (in-place).
        int bands = Math.max(1, Math.min(h, Runtime.getRuntime().availableProcessors() * 4));
        java.util.stream.IntStream.range(0, bands).parallel().forEach(band -> {
            float[] f = new float[8];
            int yEnd = (int) ((long) h * (band + 1) / bands);
            for (int y = (int) ((long) h * band / bands); y < yEnd; y++) {
                composeRow(rgb, alpha, w, h, y, solveEdges, grid, gw, gh, f, out);
            }
        });
        return out;
    }

    private static void composeRow(int[] rgb, float[] alpha, int w, int h, int y, boolean solveEdges,
                                   float[] grid, int gw, int gh, float[] f, int[] out) {
        for (int x = 0, p = y * w; x < w; x++, p++) {
                float a = Math.max(0f, Math.min(1f, alpha[p]));
                int ai = Math.round(a * 255);
                int c = rgb[p];
                if (ai == 255) {
                    out[p] = 0xFF000000 | (c & 0xFFFFFF);
                    continue;
                }
                float r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                sample(grid, gw, gh, (x + 0.5f) * gw / w - 0.5f, (y + 0.5f) * gh / h - 0.5f, f);
                boolean haveF = f[3] > 1e-3f;
                float fr = haveF ? f[0] / f[3] : r, fg = haveF ? f[1] / f[3] : g, fb = haveF ? f[2] / f[3] : b;
                if (ai == 0) {                                 // invisible: extend nearby foreground colour
                    out[p] = (Resampler.clamp255(fr) << 16) | (Resampler.clamp255(fg) << 8) | Resampler.clamp255(fb);
                    continue;
                }
                if (!solveEdges) {
                    out[p] = (ai << 24) | (c & 0xFFFFFF);
                    continue;
                }
                float sr = r, sg = g, sb = b;
                if (f[7] > 1e-3f) {                            // solve I = aF + (1-a)B for F
                    float k = 1 - a;
                    sr = (r - k * f[4] / f[7]) / a;
                    sg = (g - k * f[5] / f[7]) / a;
                    sb = (b - k * f[6] / f[7]) / a;
                }
                // Division by small alpha amplifies noise: lean on the smooth estimate for faint pixels.
                float t = smoothstep(0.1f, 0.5f, a);
                if (!haveF) t = 1;
                out[p] = (ai << 24)
                        | (Resampler.clamp255(fr + t * (clamp(sr) - fr)) << 16)
                        | (Resampler.clamp255(fg + t * (clamp(sg) - fg)) << 8)
                        | Resampler.clamp255(fb + t * (clamp(sb) - fb));
        }
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    /** Bilinear sample of all channels at grid coordinate (gx, gy). */
    private static void sample(float[] grid, int gw, int gh, float gx, float gy, float[] out) {
        gx = Math.max(0, Math.min(gw - 1, gx));
        gy = Math.max(0, Math.min(gh - 1, gy));
        int x0 = (int) gx, y0 = (int) gy;
        int x1 = Math.min(gw - 1, x0 + 1), y1 = Math.min(gh - 1, y0 + 1);
        float fx = gx - x0, fy = gy - y0;
        for (int c = 0; c < 8; c++) {
            float top = grid[(y0 * gw + x0) * 8 + c] * (1 - fx) + grid[(y0 * gw + x1) * 8 + c] * fx;
            float bot = grid[(y1 * gw + x0) * 8 + c] * (1 - fx) + grid[(y1 * gw + x1) * 8 + c] * fx;
            out[c] = top * (1 - fy) + bot * fy;
        }
    }

    /**
     * Separable box blur (sum, not mean: only ratios of channels are used) with clamped edges. Uses a sliding
     * window sum (O(1) per pixel instead of O(r)); rows, then columns, are processed in parallel.
     */
    private static void boxBlur(float[] d, int w, int h, int ch, int r) {
        java.util.stream.IntStream.range(0, h).parallel().forEach(y ->
                slidingSum(d, y * w * ch, ch, w, ch, r));               // one row: stride = ch
        java.util.stream.IntStream.range(0, w).parallel().forEach(x ->
                slidingSum(d, x * ch, w * ch, h, ch, r));               // one column: stride = w*ch
    }

    /** In-place window sum of radius r along a line of n samples (each of ch channels) starting at base. */
    private static void slidingSum(float[] d, int base, int stride, int n, int ch, int r) {
        float[] line = new float[n * ch];
        for (int i = 0; i < n; i++) System.arraycopy(d, base + i * stride, line, i * ch, ch);
        for (int c = 0; c < ch; c++) {
            double acc = 0;
            for (int k = -r; k <= r; k++) acc += line[Math.max(0, Math.min(n - 1, k)) * ch + c];
            for (int i = 0; i < n; i++) {
                d[base + i * stride + c] = (float) acc;
                acc += line[Math.min(n - 1, i + r + 1) * ch + c] - line[Math.max(0, i - r) * ch + c];
            }
        }
    }
}

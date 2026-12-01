package com.udaan.image;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForegroundColorsTest {

    /** Red disc on a green background with a soft 8-px edge; edge pixels are true mixes of red and green. */
    @Test
    void removesBackgroundColourFromSoftEdges() {
        int w = 200, h = 200;
        int[] rgb = new int[w * h];
        float[] alpha = new float[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double d = Math.hypot(x - 100, y - 100);
                float a = (float) Math.max(0, Math.min(1, (60 - d) / 8 + 0.5));
                alpha[y * w + x] = a;
                int r = Math.round(220 * a + 20 * (1 - a)), g = Math.round(20 * a + 200 * (1 - a)), b = 30;
                rgb[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
        int[] out = ForegroundColors.compose(rgb, alpha, w, h, true);

        double naiveGreen = 0, cleanGreen = 0;
        int n = 0;
        for (int i = 0; i < out.length; i++) {
            if (alpha[i] > 0.15f && alpha[i] < 0.85f) {
                naiveGreen += (rgb[i] >> 8) & 0xFF;
                cleanGreen += (out[i] >> 8) & 0xFF;
                assertEquals(Math.round(alpha[i] * 255), out[i] >>> 24);
                n++;
            }
        }
        naiveGreen /= n;
        cleanGreen /= n;
        assertTrue(n > 100);
        assertTrue(cleanGreen < 40, "edge pixels still green-contaminated: mean G=" + cleanGreen + " (naive " + naiveGreen + ")");
    }

    @Test
    void opaquePixelsAreUnchangedAndTransparentPixelsGetForegroundColour() {
        int w = 64, h = 64;
        int[] rgb = new int[w * h];
        float[] alpha = new float[w * h];
        for (int i = 0; i < rgb.length; i++) {
            boolean fg = (i % w) < 32;
            rgb[i] = fg ? 0xFF1E5AC8 : 0xFF00FF00;
            alpha[i] = fg ? 1f : 0f;
        }
        int[] out = ForegroundColors.compose(rgb, alpha, w, h, true);
        for (int i = 0; i < out.length; i++) {
            if (alpha[i] == 1f) assertEquals(0xFF1E5AC8, out[i]);
            else assertEquals(0, out[i] >>> 24);
        }
        // a transparent pixel next to the edge takes the foreground colour, not the old green background
        int nearEdge = out[10 * w + 33];
        assertTrue(((nearEdge >> 8) & 0xFF) < 120, Integer.toHexString(nearEdge));
    }
}

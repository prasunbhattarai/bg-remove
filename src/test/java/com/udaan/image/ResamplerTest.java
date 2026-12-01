package com.udaan.image;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResamplerTest {

    @Test
    void producesRequestedDimensions() {
        BufferedImage src = new BufferedImage(37, 21, BufferedImage.TYPE_INT_ARGB);
        for (Resampler.Filter f : Resampler.Filter.values()) {
            BufferedImage up = Resampler.resizeArgb(src, 148, 84, f);
            assertEquals(148, up.getWidth());
            assertEquals(84, up.getHeight());
            BufferedImage down = Resampler.resizeArgb(src, 10, 6, f);
            assertEquals(10, down.getWidth());
            assertEquals(6, down.getHeight());
        }
    }

    @Test
    void constantImageStaysConstant() {
        BufferedImage src = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        java.util.Arrays.fill(Resampler.pixels(src), 0xFF336699);
        for (int px : Resampler.pixels(Resampler.resizeArgb(src, 80, 80, Resampler.Filter.LANCZOS3))) {
            assertEquals(0xFF336699, px);
        }
    }

    /**
     * Opaque red next to fully transparent pixels whose (invisible) colour is green. Straight-alpha filtering
     * would bleed green into the red edge; premultiplied filtering must not.
     */
    @Test
    void noColourBleedFromTransparentPixels() {
        BufferedImage src = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int[] p = Resampler.pixels(src);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) p[y * 16 + x] = x < 8 ? 0xFFFF0000 : 0x0000FF00;
        for (Resampler.Filter f : Resampler.Filter.values()) {
            BufferedImage up = Resampler.resizeArgb(src, 64, 64, f);
            for (int px : Resampler.pixels(up)) {
                if ((px >>> 24) > 8) {
                    assertTrue(((px >> 8) & 0xFF) <= 2, "green bled into visible pixel: " + Integer.toHexString(px) + " with " + f);
                }
            }
        }
    }

    @Test
    void transparencyIsPreserved() {
        BufferedImage src = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB); // fully transparent
        for (int px : Resampler.pixels(Resampler.resizeArgb(src, 40, 40, Resampler.Filter.LANCZOS3))) {
            assertEquals(0, px >>> 24);
        }
    }

    @Test
    void downscalingAveragesInsteadOfAliasing() {
        // 1-px black/white stripes downscaled 8x must become mid-grey, not random black or white.
        BufferedImage src = new BufferedImage(256, 8, BufferedImage.TYPE_INT_ARGB);
        int[] p = Resampler.pixels(src);
        for (int i = 0; i < p.length; i++) p[i] = (i % 2 == 0) ? 0xFF000000 : 0xFFFFFFFF;
        int[] out = Resampler.pixels(Resampler.resizeArgb(src, 32, 1, Resampler.Filter.LANCZOS3));
        for (int x = 3; x < 29; x++) {          // border pixels see clamped (repeated) edge taps
            int v = out[x] & 0xFF;
            assertTrue(Math.abs(v - 128) <= 3, "expected mid grey, got " + v);
        }
    }
}

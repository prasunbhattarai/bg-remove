package com.udaan.image;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Random;
import java.util.zip.Adler32;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PngEncoderTest {

    /** Sizes cover a single pixel, one band, and many bands with odd widths (several parallel zlib segments). */
    @ParameterizedTest
    @CsvSource({"1,1", "17,3", "300,200", "1501,907", "4001,300"})
    void decodesBackToExactlyTheSamePixels(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] px = Resampler.pixels(img);
        Random r = new Random(w * 31L + h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = x % 7 == 0 ? 0 : (x * 255 / Math.max(1, w - 1));               // fully transparent columns + gradient
                int rgb = ((x * 3) & 0xFF) << 16 | ((y * 5) & 0xFF) << 8 | (r.nextInt(4) == 0 ? r.nextInt(256) : 128);
                px[y * w + x] = (a << 24) | rgb;
            }
        }
        byte[] png = PngEncoder.encode(px, w, h);
        BufferedImage back = ImageDecoder.toArgb(ImageIO.read(new ByteArrayInputStream(png)));
        assertEquals(w, back.getWidth());
        assertEquals(h, back.getHeight());
        int[] got = Resampler.pixels(back);
        for (int i = 0; i < px.length; i++) {
            int expected = (px[i] >>> 24) == 0 ? 0 : px[i];   // invisible pixels are normalised to 0
            if (expected != got[i]) {
                throw new AssertionError("pixel " + i + ": expected " + Integer.toHexString(expected) + " got " + Integer.toHexString(got[i]));
            }
        }
    }

    @Test
    void adlerCombineMatchesDirectChecksum() {
        byte[] a = new byte[100_000], b = new byte[77_777];
        new Random(1).nextBytes(a);
        new Random(2).nextBytes(b);
        Adler32 whole = new Adler32();
        whole.update(a);
        whole.update(b);
        Adler32 aa = new Adler32(), bb = new Adler32();
        aa.update(a);
        bb.update(b);
        assertEquals(whole.getValue(), PngEncoder.adler32Combine(aa.getValue(), bb.getValue(), b.length));
        assertEquals(aa.getValue(), PngEncoder.adler32Combine(1, aa.getValue(), a.length));
    }
}

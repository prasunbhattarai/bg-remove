package com.udaan.image;

import com.udaan.image.ImageProcessingException.Reason;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;
import java.util.Properties;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageDecoderTest {

    private final ImageDecoder decoder = new ImageDecoder(PipelineConfig.defaults());

    @Test
    void decodesJpeg() {
        ImageDecoder.DecodedImage d = decoder.decode(TestSupport.sampleBytes("plain_perfume_bottle.jpg"));
        assertEquals("jpeg", d.format());
        assertEquals(1280, d.image().getWidth());
        assertEquals(BufferedImage.TYPE_INT_ARGB, d.image().getType());
        assertFalse(d.hasTransparency());
    }

    @Test
    void decodesPngWithAndWithoutTransparency() {
        byte[] transparent = SyntheticImages.encode(SyntheticImages.transparentProduct(100, 100), "png");
        assertTrue(decoder.decode(transparent).hasTransparency());

        BufferedImage opaque = new BufferedImage(50, 50, BufferedImage.TYPE_INT_ARGB);
        Arrays.fill(Resampler.pixels(opaque), 0xFF808080);
        ImageDecoder.DecodedImage d = decoder.decode(SyntheticImages.encode(opaque, "png"));
        assertEquals("png", d.format());
        assertFalse(d.hasTransparency(), "an RGBA PNG whose alpha is all 255 is not 'already transparent'");
    }

    @Test
    void decodesWebpLossyLosslessAndAlpha() {
        ImageDecoder.DecodedImage lossy = decoder.decode(TestSupport.sampleBytes("webp_lossy.webp"));
        assertEquals("webp", lossy.format());
        assertEquals(550, lossy.image().getWidth());
        assertFalse(lossy.hasTransparency());
        assertTrue(decoder.decode(TestSupport.sampleBytes("webp_lossless_alpha.webp")).hasTransparency());
        assertTrue(decoder.decode(TestSupport.sampleBytes("webp_lossy_alpha.webp")).hasTransparency());
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertReason(Reason.EMPTY_FILE, new byte[0]);
        Properties p = new Properties();
        p.setProperty("pipeline.maxUploadBytes", "1000");
        ImageDecoder small = new ImageDecoder(PipelineConfig.load(p));
        ImageProcessingException e = assertThrows(ImageProcessingException.class,
                () -> small.decode(TestSupport.sampleBytes("plain_perfume_bottle.jpg")));
        assertEquals(Reason.FILE_TOO_LARGE, e.reason());
    }

    @Test
    void rejectsNonImages() {
        assertReason(Reason.INVALID_IMAGE, "hello, I am a text file".getBytes(StandardCharsets.UTF_8));
        byte[] random = new byte[4096];
        new Random(1).nextBytes(random);
        assertReason(Reason.INVALID_IMAGE, random);
    }

    @Test
    void rejectsUnsupportedFormatsWithClearReason() throws IOException {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        for (String fmt : new String[]{"gif", "bmp"}) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, fmt, out);
            ImageProcessingException e = assertThrows(ImageProcessingException.class, () -> decoder.decode(out.toByteArray()));
            assertEquals(Reason.UNSUPPORTED_FORMAT, e.reason(), fmt);
        }
        byte[] heic = new byte[64];
        System.arraycopy("ftypheic".getBytes(StandardCharsets.ISO_8859_1), 0, heic, 4, 8);
        assertReason(Reason.UNSUPPORTED_FORMAT, heic);
    }

    @Test
    void rejectsTruncatedJpeg() {
        byte[] jpeg = TestSupport.sampleBytes("plain_perfume_bottle.jpg");
        assertReason(Reason.CORRUPTED_IMAGE, Arrays.copyOf(jpeg, jpeg.length / 2));
    }

    @Test
    void rejectsTruncatedAndGarbledPng() {
        byte[] png = SyntheticImages.encode(SyntheticImages.plain(300, 300).image(), "png");
        assertReason(Reason.CORRUPTED_IMAGE, Arrays.copyOf(png, png.length / 2));
        byte[] garbled = png.clone();
        // keep signature + IHDR intact, corrupt the compressed data
        for (int i = 100; i < garbled.length - 20; i += 7) garbled[i] ^= 0x5A;
        assertReason(Reason.CORRUPTED_IMAGE, garbled);
    }

    /** Decompression-bomb style PNG: valid header claiming 30000x30000, almost no data. */
    @Test
    void rejectsHugeDimensionsBeforeDecoding() {
        byte[] png = SyntheticImages.encode(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), "png");
        ByteBuffer b = ByteBuffer.wrap(png);
        b.putInt(16, 30000).putInt(20, 30000);            // IHDR width/height
        CRC32 crc = new CRC32();
        crc.update(png, 12, 17);                          // "IHDR" + 13 data bytes
        b.putInt(29, (int) crc.getValue());
        long before = usedMemory();
        assertReason(Reason.IMAGE_TOO_LARGE, png);
        assertTrue(usedMemory() - before < 200L * 1024 * 1024, "decoder must not allocate the bomb's pixels");
    }

    @Test
    void rejectsTooSmallImages() {
        assertReason(Reason.IMAGE_TOO_SMALL, SyntheticImages.encode(new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB), "png"));
    }

    @Test
    void appliesExifOrientation() throws IOException {
        // 40x20: left half red, right half blue. EXIF orientation 6 = rotate 90° clockwise for display.
        BufferedImage img = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 20; y++) for (int x = 0; x < 40; x++) img.setRGB(x, y, x < 20 ? 0xFF0000 : 0x0000FF);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "jpeg", out);
        byte[] jpeg = withExifOrientation(out.toByteArray(), 6);

        BufferedImage d = decoder.decode(jpeg).image();
        assertEquals(20, d.getWidth());
        assertEquals(40, d.getHeight());
        int top = d.getRGB(10, 5), bottom = d.getRGB(10, 35);
        assertTrue(((top >> 16) & 0xFF) > 200 && (top & 0xFF) < 60, "top should be red: " + Integer.toHexString(top));
        assertTrue((bottom & 0xFF) > 200 && ((bottom >> 16) & 0xFF) < 60, "bottom should be blue");
    }

    @Test
    void orientationTransformsMatchSpec() {
        BufferedImage img = new BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB);
        int[] p = Resampler.pixels(img);
        for (int i = 0; i < 6; i++) p[i] = 0xFF000000 | i;      // 0 1 2 / 3 4 5
        assertEquals(java.util.List.of(3, 0, 4, 1, 5, 2), values(ImageDecoder.applyOrientation(img, 6))); // 90° CW
        assertEquals(java.util.List.of(2, 5, 1, 4, 0, 3), values(ImageDecoder.applyOrientation(img, 8))); // 90° CCW
        assertEquals(java.util.List.of(5, 4, 3, 2, 1, 0), values(ImageDecoder.applyOrientation(img, 3))); // 180°
        assertEquals(java.util.List.of(2, 1, 0, 5, 4, 3), values(ImageDecoder.applyOrientation(img, 2))); // mirror
    }

    private static java.util.List<Integer> values(BufferedImage img) {
        return Arrays.stream(Resampler.pixels(img)).map(v -> v & 0xFF).boxed().toList();
    }

    /** Inserts an APP1 Exif segment (big-endian TIFF, IFD0 with only the Orientation tag) after the APP0 segment. */
    static byte[] withExifOrientation(byte[] jpeg, int orientation) {
        ByteBuffer tiff = ByteBuffer.allocate(6 + 8 + 2 + 12 + 4);
        tiff.put("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1));
        tiff.put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(8);
        tiff.putShort((short) 1);
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
        tiff.putInt(0);
        byte[] payload = tiff.array();
        int app0End = 2 + 2 + (((jpeg[4] & 0xFF) << 8) | (jpeg[5] & 0xFF));   // SOI + APP0 marker + length
        ByteBuffer out = ByteBuffer.allocate(jpeg.length + 4 + payload.length);
        out.put(jpeg, 0, app0End);
        out.put((byte) 0xFF).put((byte) 0xE1).putShort((short) (payload.length + 2)).put(payload);
        out.put(jpeg, app0End, jpeg.length - app0End);
        return out.array();
    }

    private void assertReason(Reason expected, byte[] data) {
        ImageProcessingException e = assertThrows(ImageProcessingException.class, () -> decoder.decode(data));
        assertEquals(expected, e.reason(), e.getMessage());
    }

    private static long usedMemory() {
        Runtime r = Runtime.getRuntime();
        return r.totalMemory() - r.freeMemory();
    }
}

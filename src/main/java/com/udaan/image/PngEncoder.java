package com.udaan.image;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.zip.Adler32;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Multi-threaded PNG encoder for TYPE_INT_ARGB pixels (8-bit RGBA output).
 *
 * <p>ImageIO's PNG writer compresses on one thread and was ~40% of the total pipeline time for large images.
 * Here the image is split into horizontal bands that are filtered and deflated in parallel. The bands are joined
 * into one valid zlib stream the same way pigz does it: each band ends with a SYNC_FLUSH (byte-aligned, not final),
 * only the last band finishes the stream, each band is primed with the previous 32 KB as its dictionary so
 * back-references across band borders keep working, and the per-band Adler-32 checksums are combined.
 *
 * <p>Fully transparent pixels are written as 0x00000000: they are invisible, and constant bytes compress far better
 * than the extended edge colours kept in memory for resampling.
 */
final class PngEncoder {

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int WINDOW = 32 * 1024;
    private static final int LEVEL = 4;           // measured: about the same size as ImageIO, much faster than 6+
    private static final int BAND_BYTES = 1 << 20; // ~1 MB of raw data per parallel band

    private PngEncoder() {
    }

    static byte[] encode(int[] argb, int width, int height) {
        int stride = width * 4 + 1;                                   // filter byte + RGBA
        int rowsPerBand = Math.max(1, BAND_BYTES / stride);
        int bands = (height + rowsPerBand - 1) / rowsPerBand;
        int dictRows = (WINDOW + stride - 1) / stride;

        @SuppressWarnings("unchecked")
        CompletableFuture<byte[]>[] compressed = new CompletableFuture[bands];
        long[] adler = new long[bands];
        long[] rawLength = new long[bands];
        for (int b = 0; b < bands; b++) {
            final int band = b;
            compressed[b] = CompletableFuture.supplyAsync(() -> {
                int y0 = band * rowsPerBand, y1 = Math.min(height, y0 + rowsPerBand);
                byte[] raw = filterRows(argb, width, y0, y1);
                Adler32 a = new Adler32();
                a.update(raw);
                adler[band] = a.getValue();
                rawLength[band] = raw.length;

                Deflater d = new Deflater(LEVEL, true);                // raw deflate; zlib wrapper written below
                try {
                    if (band > 0) {                                   // previous band's last 32 KB as dictionary
                        byte[] prev = filterRows(argb, width, Math.max(0, y0 - dictRows), y0);
                        int n = Math.min(WINDOW, prev.length);
                        d.setDictionary(prev, prev.length - n, n);
                    }
                    d.setInput(raw);
                    boolean last = band == bands - 1;
                    if (last) d.finish();
                    ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length / 3 + 64);
                    byte[] buf = new byte[64 * 1024];
                    while (true) {
                        int n = last ? d.deflate(buf) : d.deflate(buf, 0, buf.length, Deflater.SYNC_FLUSH);
                        out.write(buf, 0, n);
                        if (last ? d.finished() : (n < buf.length && d.needsInput())) break;
                    }
                    return out.toByteArray();
                } finally {
                    d.end();
                }
            });
        }

        ByteArrayOutputStream png = new ByteArrayOutputStream();
        png.writeBytes(SIGNATURE);
        byte[] ihdr = new byte[13];
        putInt(ihdr, 0, width);
        putInt(ihdr, 4, height);
        ihdr[8] = 8;   // bit depth
        ihdr[9] = 6;   // colour type RGBA; compression, filter, interlace = 0
        chunk(png, "IHDR", new byte[][]{ihdr});

        // One IDAT per band: zlib header + band streams + combined Adler-32 (decoders concatenate IDAT data).
        long combined = 1;
        for (int b = 0; b < bands; b++) {
            byte[] data = compressed[b].join();
            combined = adler32Combine(combined, adler[b], rawLength[b]);
            byte[] head = b == 0 ? new byte[]{0x78, 0x5E} : new byte[0];        // CMF/FLG for level 2-5
            byte[] tail = new byte[0];
            if (b == bands - 1) {
                tail = new byte[4];
                putInt(tail, 0, (int) combined);
            }
            chunk(png, "IDAT", new byte[][]{head, data, tail});
        }
        chunk(png, "IEND", new byte[][]{});
        return png.toByteArray();
    }

    /** Filters rows [y0, y1) with the per-row heuristic used by libpng (min sum of absolute filtered values). */
    private static byte[] filterRows(int[] argb, int width, int y0, int y1) {
        int bpr = width * 4;
        byte[] out = new byte[(y1 - y0) * (bpr + 1)];
        byte[] prev = new byte[bpr], cur = new byte[bpr];
        if (y0 > 0) rgba(argb, width, y0 - 1, prev);
        byte[][] candidates = new byte[5][bpr];
        for (int y = y0; y < y1; y++) {
            rgba(argb, width, y, cur);
            long best = Long.MAX_VALUE;
            int bestType = 0;
            for (int type = 0; type < 5; type++) {
                byte[] f = candidates[type];
                long sum = 0;
                for (int i = 0; i < bpr; i++) {
                    int a = i >= 4 ? cur[i - 4] & 0xFF : 0, b = prev[i] & 0xFF, c = i >= 4 ? prev[i - 4] & 0xFF : 0;
                    int x = cur[i] & 0xFF;
                    int v = switch (type) {
                        case 0 -> x;
                        case 1 -> x - a;
                        case 2 -> x - b;
                        case 3 -> x - ((a + b) >> 1);
                        default -> x - paeth(a, b, c);
                    };
                    f[i] = (byte) v;
                    sum += Math.abs((byte) v);
                    if (sum >= best) break;                               // cannot win any more
                }
                if (sum < best) {
                    best = sum;
                    bestType = type;
                }
            }
            int o = (y - y0) * (bpr + 1);
            out[o] = (byte) bestType;
            if (bestType == 0) System.arraycopy(cur, 0, out, o + 1, bpr);
            else {
                // recompute fully: the loop above may have stopped early for this filter
                byte[] f = candidates[bestType];
                for (int i = 0; i < bpr; i++) {
                    int a = i >= 4 ? cur[i - 4] & 0xFF : 0, b = prev[i] & 0xFF, c = i >= 4 ? prev[i - 4] & 0xFF : 0;
                    int x = cur[i] & 0xFF;
                    f[i] = (byte) switch (bestType) {
                        case 1 -> x - a;
                        case 2 -> x - b;
                        case 3 -> x - ((a + b) >> 1);
                        default -> x - paeth(a, b, c);
                    };
                }
                System.arraycopy(f, 0, out, o + 1, bpr);
            }
            byte[] t = prev;
            prev = cur;
            cur = t;
        }
        return out;
    }

    private static void rgba(int[] argb, int width, int y, byte[] row) {
        for (int x = 0, p = y * width, i = 0; x < width; x++, p++, i += 4) {
            int c = argb[p];
            int a = c >>> 24;
            if (a == 0) {
                row[i] = row[i + 1] = row[i + 2] = row[i + 3] = 0;
            } else {
                row[i] = (byte) (c >> 16);
                row[i + 1] = (byte) (c >> 8);
                row[i + 2] = (byte) c;
                row[i + 3] = (byte) a;
            }
        }
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        return pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
    }

    /** zlib's adler32_combine: checksum of A followed by B, from adler(A), adler(B) and length(B). */
    static long adler32Combine(long adler1, long adler2, long len2) {
        final long base = 65521;
        long rem = len2 % base;
        long sum1 = adler1 & 0xFFFF;
        long sum2 = (rem * sum1) % base;
        sum1 += (adler2 & 0xFFFF) + base - 1;
        sum2 += ((adler1 >>> 16) & 0xFFFF) + ((adler2 >>> 16) & 0xFFFF) + base - rem;
        if (sum1 >= base) sum1 -= base;
        if (sum1 >= base) sum1 -= base;
        if (sum2 >= (base << 1)) sum2 -= (base << 1);
        if (sum2 >= base) sum2 -= base;
        return sum1 | (sum2 << 16);
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[][] parts) {
        int len = 0;
        for (byte[] p : parts) len += p.length;
        byte[] lenBytes = new byte[4];
        putInt(lenBytes, 0, len);
        out.writeBytes(lenBytes);
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        out.writeBytes(typeBytes);
        for (byte[] p : parts) {
            crc.update(p);
            out.writeBytes(p);
        }
        byte[] crcBytes = new byte[4];
        putInt(crcBytes, 0, (int) crc.getValue());
        out.writeBytes(crcBytes);
    }

    private static void putInt(byte[] b, int o, int v) {
        b[o] = (byte) (v >>> 24);
        b[o + 1] = (byte) (v >>> 16);
        b[o + 2] = (byte) (v >>> 8);
        b[o + 3] = (byte) v;
    }
}

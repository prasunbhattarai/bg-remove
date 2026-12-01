package com.udaan.image;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Separable image resampling (bilinear, bicubic, Lanczos-3) that works for both up- and down-scaling.
 *
 * <p>Rows are streamed: only a small ring buffer of horizontally resampled rows is kept in memory, so
 * resizing never needs a full-size floating-point copy of the image. ARGB images are resampled in
 * premultiplied-alpha space, which is what prevents dark/light halos around transparent edges.
 */
final class Resampler {

    enum Filter {
        BILINEAR(1.0), BICUBIC(2.0), LANCZOS3(3.0);

        final double support;

        Filter(double support) {
            this.support = support;
        }

        double weight(double x) {
            x = Math.abs(x);
            switch (this) {
                case BILINEAR:
                    return x < 1 ? 1 - x : 0;
                case BICUBIC: { // Keys cubic, a = -0.5 (same as PIL)
                    final double a = -0.5;
                    if (x < 1) return ((a + 2) * x - (a + 3)) * x * x + 1;
                    if (x < 2) return ((a * x - 5 * a) * x + 8 * a) * x - 4 * a;
                    return 0;
                }
                default: {
                    if (x < 1e-9) return 1;
                    if (x >= 3) return 0;
                    double px = Math.PI * x;
                    return 3 * Math.sin(px) * Math.sin(px / 3) / (px * px);
                }
            }
        }
    }

    /** Supplies input row {@code y} as {@code width * channels} interleaved floats. Must be thread-safe. */
    interface RowSource {
        void read(int y, float[] row);
    }

    /** Receives output row {@code y}. Called concurrently for different rows. */
    interface RowSink {
        void write(int y, float[] row);
    }

    private Resampler() {
    }

    /** Pre-computed filter taps for one axis. Indices are clamped to the image (edge extension). */
    private static final class Taps {
        final int taps;
        final int[] index;
        final float[] weight;
        final int[] count;

        Taps(int inSize, int outSize, Filter filter) {
            double scale = (double) outSize / inSize;
            double filterScale = Math.min(scale, 1.0);          // widen the kernel when shrinking (anti-aliasing)
            double support = filter.support / filterScale;
            taps = (int) Math.ceil(support * 2) + 1;
            index = new int[outSize * taps];
            weight = new float[outSize * taps];
            count = new int[outSize];
            for (int o = 0; o < outSize; o++) {
                double center = (o + 0.5) / scale;               // pixel centres are at i + 0.5
                int lo = (int) Math.floor(center - support);
                int hi = (int) Math.ceil(center + support);
                double sum = 0;
                int n = 0;
                for (int i = lo; i <= hi && n < taps; i++) {
                    double w = filter.weight((i + 0.5 - center) * filterScale);
                    if (w == 0) continue;
                    index[o * taps + n] = Math.max(0, Math.min(inSize - 1, i));
                    weight[o * taps + n] = (float) w;
                    sum += w;
                    n++;
                }
                if (n == 0 || sum == 0) {                         // degenerate: nearest neighbour
                    index[o * taps] = Math.max(0, Math.min(inSize - 1, (int) center));
                    weight[o * taps] = 1;
                    n = 1;
                    sum = 1;
                }
                for (int k = 0; k < n; k++) weight[o * taps + k] /= (float) sum;
                count[o] = n;
            }
        }
    }

    static void resize(int width, int height, int channels, int outWidth, int outHeight, Filter filter,
                       RowSource source, RowSink sink) {
        Taps tx = new Taps(width, outWidth, filter);
        Taps ty = new Taps(height, outHeight, filter);
        int bands = Math.max(1, Math.min(Runtime.getRuntime().availableProcessors(), outHeight / 32));
        IntStream.range(0, bands).parallel().forEach(band -> {
            int yStart = (int) ((long) outHeight * band / bands);
            int yEnd = (int) ((long) outHeight * (band + 1) / bands);
            int ring = ty.taps + 2;
            float[][] cache = new float[ring][outWidth * channels];
            int[] tag = new int[ring];
            Arrays.fill(tag, -1);
            float[] in = new float[width * channels];
            float[] out = new float[outWidth * channels];
            for (int y = yStart; y < yEnd; y++) {
                Arrays.fill(out, 0f);
                for (int k = 0; k < ty.count[y]; k++) {
                    int r = ty.index[y * ty.taps + k];
                    float wy = ty.weight[y * ty.taps + k];
                    int slot = r % ring;
                    if (tag[slot] != r) {
                        source.read(r, in);
                        horizontal(in, cache[slot], tx, channels, outWidth);
                        tag[slot] = r;
                    }
                    float[] h = cache[slot];
                    for (int i = 0; i < out.length; i++) out[i] += wy * h[i];
                }
                sink.write(y, out);
            }
        });
    }

    private static void horizontal(float[] in, float[] out, Taps tx, int channels, int outWidth) {
        for (int x = 0; x < outWidth; x++) {
            int base = x * tx.taps;
            for (int c = 0; c < channels; c++) {
                float acc = 0;
                for (int k = 0; k < tx.count[x]; k++) {
                    acc += tx.weight[base + k] * in[tx.index[base + k] * channels + c];
                }
                out[x * channels + c] = acc;
            }
        }
    }

    /** Resizes a non-premultiplied TYPE_INT_ARGB image, filtering in premultiplied space. */
    static BufferedImage resizeArgb(BufferedImage src, int outWidth, int outHeight, Filter filter) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] in = pixels(src);
        BufferedImage dst = new BufferedImage(outWidth, outHeight, BufferedImage.TYPE_INT_ARGB);
        int[] out = pixels(dst);
        resize(w, h, 4, outWidth, outHeight, filter,
                (y, row) -> {
                    for (int x = 0, p = y * w; x < w; x++, p++) {
                        int c = in[p];
                        float a = c >>> 24;
                        float f = a / 255f;
                        row[x * 4] = a;
                        row[x * 4 + 1] = ((c >> 16) & 0xFF) * f;
                        row[x * 4 + 2] = ((c >> 8) & 0xFF) * f;
                        row[x * 4 + 3] = (c & 0xFF) * f;
                    }
                },
                (y, row) -> {
                    for (int x = 0, p = y * outWidth; x < outWidth; x++, p++) {
                        int a = clamp255(row[x * 4]);
                        if (a == 0) {
                            out[p] = 0;
                            continue;
                        }
                        // Divide by the exact filtered alpha (not rounded, not clamped): rounding skews faint edge
                        // colours by up to 1/(2a), clamping an overshoot (>255) would brighten colours by the same ratio.
                        float inv = 255f / row[x * 4];
                        out[p] = (a << 24)
                                | (clamp255(row[x * 4 + 1] * inv) << 16)
                                | (clamp255(row[x * 4 + 2] * inv) << 8)
                                | clamp255(row[x * 4 + 3] * inv);
                    }
                });
        return dst;
    }

    /** Resizes a single-channel float plane. Values are not clamped (callers clamp when needed). */
    static float[] resizePlane(float[] src, int w, int h, int outWidth, int outHeight, Filter filter) {
        float[] out = new float[outWidth * outHeight];
        resize(w, h, 1, outWidth, outHeight, filter,
                (y, row) -> System.arraycopy(src, y * w, row, 0, w),
                (y, row) -> System.arraycopy(row, 0, out, y * outWidth, outWidth));
        return out;
    }

    static int clamp255(float v) {
        int i = Math.round(v);
        return i < 0 ? 0 : Math.min(i, 255);
    }

    static int[] pixels(BufferedImage img) {
        if (img.getType() != BufferedImage.TYPE_INT_ARGB) {
            throw new IllegalArgumentException("Expected TYPE_INT_ARGB, got type " + img.getType());
        }
        return ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    }
}

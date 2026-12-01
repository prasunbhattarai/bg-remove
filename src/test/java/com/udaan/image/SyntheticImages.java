package com.udaan.image;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

/** Test scenes with an exactly known foreground mask (ground truth). */
final class SyntheticImages {

    /** A rendered scene, its ground-truth alpha in [0,1] and the product layer alone (true foreground colours). */
    record Scene(BufferedImage image, float[] truth, BufferedImage foreground) {
    }

    private SyntheticImages() {
    }

    /** Product silhouette: bottle body + neck + cap, a thin hanging string and a 1px antenna (fine details). */
    static Shape productShape(int w, int h) {
        double s = Math.min(w, h);
        double cx = w / 2.0;
        Area a = new Area(new RoundRectangle2D.Double(cx - s * 0.18, h * 0.38, s * 0.36, h * 0.50, s * 0.12, s * 0.12));
        a.add(new Area(new RoundRectangle2D.Double(cx - s * 0.06, h * 0.22, s * 0.12, h * 0.18, s * 0.03, s * 0.03)));
        a.add(new Area(new RoundRectangle2D.Double(cx - s * 0.08, h * 0.14, s * 0.16, h * 0.09, s * 0.02, s * 0.02)));
        // thin string (fine edge) looping from the neck
        CubicCurve2D string = new CubicCurve2D.Double(cx + s * 0.06, h * 0.30, cx + s * 0.30, h * 0.32,
                cx + s * 0.32, h * 0.55, cx + s * 0.25, h * 0.66);
        a.add(new Area(new BasicStroke((float) Math.max(2, s * 0.006)).createStrokedShape(string)));
        a.add(new Area(new Ellipse2D.Double(cx + s * 0.22, h * 0.64, s * 0.07, s * 0.07)));   // tag on the string
        // 1px antenna on the cap
        a.add(new Area(new BasicStroke(1f).createStrokedShape(
                new java.awt.geom.Line2D.Double(cx, h * 0.14, cx - s * 0.05, h * 0.05))));
        return a;
    }

    static Scene plain(int w, int h) {
        return render(w, h, false, 1);
    }

    static Scene complex(int w, int h, long seed) {
        return render(w, h, true, seed);
    }

    private static Scene render(int w, int h, boolean clutter, long seed) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (!clutter) {
            g.setColor(new Color(242, 242, 240));
            g.fillRect(0, 0, w, h);
        } else {
            Random r = new Random(seed);
            g.setPaint(new GradientPaint(0, 0, new Color(120, 140, 90), w, h, new Color(170, 120, 80)));
            g.fillRect(0, 0, w, h);
            for (int i = 0; i < 60; i++) {   // cluttered scene: tiles, blobs and lines
                g.setColor(new Color(r.nextInt(256), r.nextInt(256), r.nextInt(256), 120 + r.nextInt(136)));
                int x = r.nextInt(w), y = r.nextInt(h), sw = 10 + r.nextInt(w / 4), sh = 10 + r.nextInt(h / 4);
                switch (i % 3) {
                    case 0 -> g.fillRect(x, y, sw, sh);
                    case 1 -> g.fillOval(x, y, sw, sh);
                    default -> {
                        g.setStroke(new BasicStroke(1 + r.nextInt(6)));
                        g.drawLine(x, y, r.nextInt(w), r.nextInt(h));
                    }
                }
            }
        }
        // The product is rendered on its own transparent layer: its alpha is the ground-truth matte and its colours
        // are the true foreground colours F of every (also semi-transparent) pixel.
        Shape shape = productShape(w, h);
        BufferedImage fg = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D f = fg.createGraphics();
        f.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        f.setPaint(new GradientPaint((float) (w * 0.3), 0, new Color(200, 30, 40), (float) (w * 0.7), 0, new Color(110, 10, 20)));
        f.fill(shape);
        f.setComposite(java.awt.AlphaComposite.SrcAtop);   // label only where the product already is
        f.setColor(new Color(250, 235, 200));
        f.fillRect(0, (int) (h * 0.52), w, (int) (h * 0.16));
        f.setColor(new Color(30, 30, 30));
        f.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(8, h / 22)));
        f.drawString("UDAAN", (int) (w * 0.40), (int) (h * 0.62));
        f.dispose();
        g.drawImage(fg, 0, 0, null);
        g.dispose();

        int[] fp = Resampler.pixels(fg);
        float[] truth = new float[w * h];
        for (int i = 0; i < truth.length; i++) truth[i] = (fp[i] >>> 24) / 255f;
        return new Scene(img, truth, fg);
    }

    /** Product already cut out: transparent background, antialiased edges. */
    static BufferedImage transparentProduct(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(20, 90, 200));
        g.fill(productShape(w, h));
        g.dispose();
        return img;
    }

    static byte[] encode(BufferedImage img, String format) {
        try {
            BufferedImage toWrite = img;
            if (format.equals("jpg") || format.equals("jpeg")) {        // JPEG has no alpha
                toWrite = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = toWrite.createGraphics();
                g.drawImage(img, 0, 0, Color.WHITE, null);
                g.dispose();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(toWrite, format, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Intersection-over-union of alpha > 0.5 against truth > 0.5. */
    static double iou(float[] alpha, float[] truth) {
        long inter = 0, union = 0;
        for (int i = 0; i < truth.length; i++) {
            boolean a = alpha[i] > 0.5f, t = truth[i] > 0.5f;
            if (a && t) inter++;
            if (a || t) union++;
        }
        return union == 0 ? 1 : (double) inter / union;
    }

    /** Mean absolute alpha error. */
    static double mae(float[] alpha, float[] truth) {
        double s = 0;
        for (int i = 0; i < truth.length; i++) s += Math.abs(alpha[i] - truth[i]);
        return s / truth.length;
    }

    /** Recall of the thin string: fraction of truth pixels inside {@code region} that are predicted foreground. */
    static double recallIn(float[] alpha, float[] truth, int w, int x0, int y0, int x1, int y1) {
        long hit = 0, total = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int i = y * w + x;
                if (truth[i] > 0.5f) {
                    total++;
                    if (alpha[i] > 0.5f) hit++;
                }
            }
        }
        return total == 0 ? 1 : (double) hit / total;
    }

    static float[] alphaOf(BufferedImage argb) {
        int[] px = Resampler.pixels(ImageDecoder.toArgb(argb));
        float[] a = new float[px.length];
        for (int i = 0; i < px.length; i++) a[i] = (px[i] >>> 24) / 255f;
        return a;
    }
}

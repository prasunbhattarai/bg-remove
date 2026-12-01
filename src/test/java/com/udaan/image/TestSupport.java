package com.udaan.image;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class TestSupport {

    private TestSupport() {
    }

    /** Models directory (set by surefire to {@code <project>/models}). */
    static Path modelsDir() {
        return Path.of(System.getProperty("pipeline.modelsDir", "models"));
    }

    static boolean hasModel(String fileName) {
        return Files.isRegularFile(modelsDir().resolve(fileName));
    }

    static byte[] sampleBytes(String name) {
        try (InputStream in = TestSupport.class.getResourceAsStream("/samples/" + name)) {
            if (in == null) throw new IllegalArgumentException("Missing sample " + name);
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static BufferedImage sample(String name) {
        try {
            return ImageDecoder.toArgb(ImageIO.read(new java.io.ByteArrayInputStream(sampleBytes(name))));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static BufferedImage decodePng(byte[] png) {
        try {
            return ImageDecoder.toArgb(ImageIO.read(new java.io.ByteArrayInputStream(png)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

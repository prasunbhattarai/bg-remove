package com.udaan.image;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/**
 * Pipeline settings. Values come from (lowest to highest precedence): defaults, the properties file named by
 * {@code -Dpipeline.config=...}, then individual {@code -Dpipeline.*} system properties.
 */
public record PipelineConfig(
        Path modelsDir,
        SegmentationModel segmentationModel,
        UpscaleMethod upscaleMethod,
        int upscaleFactor,
        long maxUploadBytes,
        int maxInputDimension,
        long maxInputPixels,
        int minInputDimension,
        long maxOutputPixels,
        boolean skipRemovalIfTransparent,
        int aiTileSize,
        int inferenceThreads,
        Path storageDir,
        int port,
        int maxConcurrentRequests) {

    public enum UpscaleMethod { NONE, BICUBIC, LANCZOS, AI }

    public PipelineConfig {
        if (upscaleFactor != 1 && upscaleFactor != 2 && upscaleFactor != 4) {
            throw new IllegalArgumentException("pipeline.upscaleFactor must be 1, 2 or 4");
        }
    }

    public static PipelineConfig defaults() {
        return load(new Properties());
    }

    /** Loads defaults, then {@code -Dpipeline.config} file, then {@code -Dpipeline.*} overrides. */
    public static PipelineConfig load() {
        Properties p = new Properties();
        String file = System.getProperty("pipeline.config");
        if (file != null) {
            try (InputStream in = Files.newInputStream(Path.of(file))) {
                p.load(in);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read config file " + file, e);
            }
        }
        for (String key : System.getProperties().stringPropertyNames()) {
            if (key.startsWith("pipeline.")) p.setProperty(key, System.getProperty(key));
        }
        return load(p);
    }

    static PipelineConfig load(Properties p) {
        return new PipelineConfig(
                Path.of(p.getProperty("pipeline.modelsDir", "models")),
                SegmentationModel.valueOf(p.getProperty("pipeline.segmentationModel", "ISNET_GENERAL").toUpperCase(Locale.ROOT)),
                UpscaleMethod.valueOf(p.getProperty("pipeline.upscaleMethod", "LANCZOS").toUpperCase(Locale.ROOT)),
                Integer.parseInt(p.getProperty("pipeline.upscaleFactor", "2")),
                Long.parseLong(p.getProperty("pipeline.maxUploadBytes", String.valueOf(20L * 1024 * 1024))),
                Integer.parseInt(p.getProperty("pipeline.maxInputDimension", "8000")),
                Long.parseLong(p.getProperty("pipeline.maxInputPixels", "25000000")),
                Integer.parseInt(p.getProperty("pipeline.minInputDimension", "16")),
                Long.parseLong(p.getProperty("pipeline.maxOutputPixels", String.valueOf(4096L * 4096))),
                Boolean.parseBoolean(p.getProperty("pipeline.skipRemovalIfTransparent", "true")),
                Integer.parseInt(p.getProperty("pipeline.aiTileSize", "256")),
                Integer.parseInt(p.getProperty("pipeline.inferenceThreads",
                        String.valueOf(Runtime.getRuntime().availableProcessors()))),
                Path.of(p.getProperty("pipeline.storageDir", "storage")),
                Integer.parseInt(p.getProperty("pipeline.port", "8090")),
                Integer.parseInt(p.getProperty("pipeline.maxConcurrentRequests", "2")));
    }

    public PipelineConfig withUpscale(UpscaleMethod method, int factor) {
        return new PipelineConfig(modelsDir, segmentationModel, method, factor, maxUploadBytes, maxInputDimension,
                maxInputPixels, minInputDimension, maxOutputPixels, skipRemovalIfTransparent, aiTileSize,
                inferenceThreads, storageDir, port, maxConcurrentRequests);
    }

    public PipelineConfig withSegmentationModel(SegmentationModel model) {
        return new PipelineConfig(modelsDir, model, upscaleMethod, upscaleFactor, maxUploadBytes, maxInputDimension,
                maxInputPixels, minInputDimension, maxOutputPixels, skipRemovalIfTransparent, aiTileSize,
                inferenceThreads, storageDir, port, maxConcurrentRequests);
    }

    public PipelineConfig withModelsDir(Path dir) {
        return new PipelineConfig(dir, segmentationModel, upscaleMethod, upscaleFactor, maxUploadBytes, maxInputDimension,
                maxInputPixels, minInputDimension, maxOutputPixels, skipRemovalIfTransparent, aiTileSize,
                inferenceThreads, storageDir, port, maxConcurrentRequests);
    }
}

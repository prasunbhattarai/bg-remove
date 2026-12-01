package com.udaan.image;

/**
 * Supported pretrained background-removal (salient-object segmentation) models.
 *
 * <p>Input/output tensor shapes are read from the ONNX file at load time. The normalisation is not stored in
 * the graph, so it is recorded here from each model's reference preprocessing code:
 * <ul>
 *   <li>ISNet (xuebinqin/DIS, Apache-2.0): {@code x/255}, mean 0.5, std 1.0, input 1024x1024.</li>
 *   <li>U2Net / U2NetP (xuebinqin/U-2-Net, Apache-2.0): {@code x/255}, ImageNet mean/std, input 320x320.</li>
 *   <li>RMBG-1.4 (briaai, BRIA non-commercial licence): {@code x/255}, mean 0.5, std 1.0, input 1024x1024.</li>
 * </ul>
 * All four emit a sigmoid probability map as their first output; it is min-max normalised like the references do.
 */
public enum SegmentationModel {
    ISNET_GENERAL("isnet-general-use.onnx", new float[]{0.5f, 0.5f, 0.5f}, new float[]{1f, 1f, 1f}),
    U2NET("u2net.onnx", new float[]{0.485f, 0.456f, 0.406f}, new float[]{0.229f, 0.224f, 0.225f}),
    U2NETP("u2netp.onnx", new float[]{0.485f, 0.456f, 0.406f}, new float[]{0.229f, 0.224f, 0.225f}),
    RMBG_1_4("rmbg-1.4.onnx", new float[]{0.5f, 0.5f, 0.5f}, new float[]{1f, 1f, 1f});

    public final String fileName;
    final float[] mean;
    final float[] std;

    SegmentationModel(String fileName, float[] mean, float[] std) {
        this.fileName = fileName;
        this.mean = mean;
        this.std = std;
    }
}

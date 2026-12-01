package com.udaan.image;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import java.nio.file.Path;

/** Creates CPU ONNX Runtime sessions with consistent settings. Sessions are thread-safe for {@code run()}. */
final class OnnxSessions {

    private OnnxSessions() {
    }

    static OrtSession create(Path model, int threads) throws OrtException {
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        options.setIntraOpNumThreads(Math.max(1, threads));
        // Inputs vary in size (Real-ESRGAN edge tiles); the arena would keep the largest allocation forever.
        options.setCPUArenaAllocator(false);
        return OrtEnvironment.getEnvironment().createSession(model.toString(), options);
    }
}

package nz.oi.listen;

import java.util.Map;
import ai.onnxruntime.*;

/** Streaming Silero v5. Keep recurrent state and the last 64 samples between frames. */
final class Silero implements AutoCloseable {
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final float[][] input = new float[1][576];
    private float[][][] state = new float[2][1][128];

    Silero(byte[] model) throws OrtException {
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(1);
            options.setInterOpNumThreads(1);
            session = env.createSession(model, options);
        }
    }

    float score(short[] pcm) throws OrtException {
        for (int i = 0; i < 512; i++) input[0][i + 64] = pcm[i] / 32768f;
        try (OnnxTensor x = OnnxTensor.createTensor(env, input);
             OnnxTensor h = OnnxTensor.createTensor(env, state);
             OnnxTensor rate = OnnxTensor.createTensor(env, 16000L);
             OrtSession.Result out = session.run(Map.of("input", x, "state", h, "sr", rate))) {
            state = (float[][][]) out.get(1).getValue();
            System.arraycopy(input[0], 512, input[0], 0, 64);
            return ((float[][]) out.get(0).getValue())[0][0];
        }
    }

    public void close() throws OrtException { session.close(); }
}

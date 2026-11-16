import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;

/** Embed <model> <raw uint8 RGB 224x224 file> <count> <out float32 file>: one face per run, as the app will. */
public class Embed {
    static final float[] MEAN = {0.48145466f, 0.4578275f, 0.40821073f};
    static final float[] STD = {0.26862954f, 0.26130258f, 0.27577711f};
    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[2]), s = 224;
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(4);
        o.setCPUArenaAllocator(false);
        o.setMemoryPatternOptimization(false);
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        OrtSession sess = env.createSession(a[0], o);
        byte[] px = new byte[s * s * 3];
        float[] d = new float[3 * s * s];
        long total = 0;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(a[1]), 1 << 20));
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(a[3])))) {
            for (int k = 0; k < n; k++) {
                in.readFully(px);
                for (int i = 0; i < s * s; i++)
                    for (int c = 0; c < 3; c++) d[c * s * s + i] = ((px[i * 3 + c] & 0xFF) / 255f - MEAN[c]) / STD[c];
                try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(d), new long[]{1, 3, s, s})) {
                    long t0 = System.nanoTime();
                    try (OrtSession.Result r = sess.run(Collections.singletonMap("pixel_values", t))) {
                        total += System.nanoTime() - t0;
                        FloatBuffer fb = ((OnnxTensor) r.get("image_embeds").get()).getFloatBuffer();
                        while (fb.hasRemaining()) out.writeFloat(fb.get());
                    }
                }
            }
        }
        System.out.println("done " + n + " mean ms " + total / 1000000 / n);
        sess.close();
    }
}

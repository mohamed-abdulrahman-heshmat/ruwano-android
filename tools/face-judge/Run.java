import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;

/** Run <model> <side> <threads> <raw uint8 RGB HWC file> <count> <out float32 file>: one image per run, floats 0..1 NCHW. */
public class Run {
    public static void main(String[] a) throws Exception {
        int s = Integer.parseInt(a[1]), th = Integer.parseInt(a[2]), n = Integer.parseInt(a[4]);
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(th);
        o.setCPUArenaAllocator(false);
        o.setMemoryPatternOptimization(false);
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        OrtSession sess = env.createSession(a[0], o);
        String in = sess.getInputNames().iterator().next();
        byte[] px = new byte[s * s * 3];
        float[] d = new float[3 * s * s];
        long total = 0;
        try (DataInputStream f = new DataInputStream(new BufferedInputStream(new FileInputStream(a[3]), 1 << 20));
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(a[5])))) {
            for (int k = 0; k < n; k++) {
                f.readFully(px);
                for (int i = 0; i < s * s; i++)
                    for (int c = 0; c < 3; c++) d[c * s * s + i] = (px[i * 3 + c] & 0xFF) / 255f;
                try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(d), new long[]{1, 3, s, s})) {
                    long t0 = System.nanoTime();
                    try (OrtSession.Result r = sess.run(Collections.singletonMap(in, t))) {
                        total += System.nanoTime() - t0;
                        FloatBuffer fb = ((OnnxTensor) r.get(0)).getFloatBuffer();
                        while (fb.hasRemaining()) out.writeFloat(fb.get());
                    }
                }
            }
        }
        System.out.println("done " + n + " mean ms " + total / 1000000.0 / n);
        sess.close();
    }
}

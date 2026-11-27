import ai.onnxruntime.*;
import java.nio.*;
import java.util.*;

/** Bench <model> <side> <threads> <runs> [ortOpt]: random 1x3xSxS input, ms per run (mean, median, p90). */
public class Bench {
    public static void main(String[] a) throws Exception {
        int s = Integer.parseInt(a[1]), th = Integer.parseInt(a[2]), n = Integer.parseInt(a[3]);
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(th);
        o.setCPUArenaAllocator(false);
        o.setMemoryPatternOptimization(false);
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        OrtSession sess = env.createSession(a[0], o);
        String in = sess.getInputNames().iterator().next();
        float[] d = new float[3 * s * s];
        Random r = new Random(1);
        for (int i = 0; i < d.length; i++) d[i] = (float) r.nextGaussian();
        long[] t = new long[n];
        for (int k = 0; k < n + 3; k++) {
            try (OnnxTensor x = OnnxTensor.createTensor(env, FloatBuffer.wrap(d), new long[]{1, 3, s, s})) {
                long t0 = System.nanoTime();
                try (OrtSession.Result res = sess.run(Collections.singletonMap(in, x))) { }
                if (k >= 3) t[k - 3] = System.nanoTime() - t0;
            }
        }
        Arrays.sort(t);
        long sum = 0; for (long v : t) sum += v;
        System.out.printf("%s side=%d th=%d mean=%.1f med=%.1f p90=%.1f ms%n", a[0], s, th, sum / 1e6 / n, t[n / 2] / 1e6, t[(int) (n * 0.9)] / 1e6);
        sess.close();
    }
}

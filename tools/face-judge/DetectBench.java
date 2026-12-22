import ai.onnxruntime.*;
import java.nio.*;
import java.util.*;
/** DetectBench <runs> <model:engine:threads:WxH>...: time and processor time of a run, 0.15 s apart. Engines: ort, ortspin, ortspinstop, xnn. */
public class DetectBench {
    static long cpu() throws Exception { return (Long) Class.forName("android.os.Process").getMethod("getElapsedCpuTime").invoke(null); }
    static OrtSession open(OrtEnvironment env, String m, String eng, int th) throws Exception {
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        if (eng.startsWith("xnn")) { o.setIntraOpNumThreads(1); o.addXnnpack(Collections.singletonMap("intra_op_num_threads", "" + th)); }
        else o.setIntraOpNumThreads(th);
        o.addConfigEntry("session.intra_op.allow_spinning", eng.contains("spin") ? "1" : "0");
        if (eng.contains("stop")) o.addConfigEntry("session.force_spinning_stop", "1");
        o.setCPUArenaAllocator(false); o.setMemoryPatternOptimization(false);
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        return env.createSession(m, o);
    }
    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[0]);
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        for (int q = 1; q < a.length; q++) {
            String[] p = a[q].split(":");
            int w = Integer.parseInt(p[3].split("x")[0]), h = Integer.parseInt(p[3].split("x")[1]);
            try (OrtSession s = open(env, p[0], p[1], Integer.parseInt(p[2]))) {
                float[] d = new float[3 * w * h]; Random r = new Random(1);
                for (int i = 0; i < d.length; i++) d[i] = r.nextInt(256);
                String in = s.getInputNames().iterator().next();
                long[] t = new long[n]; long c0 = 0;
                for (int k = 0; k < n + 2; k++) try (OnnxTensor x = OnnxTensor.createTensor(env, FloatBuffer.wrap(d), new long[]{1, 3, h, w})) {
                    long t0 = System.nanoTime();
                    try (OrtSession.Result res = s.run(Collections.singletonMap(in, x))) { }
                    if (k >= 2) t[k - 2] = System.nanoTime() - t0;
                    Thread.sleep(150);
                    if (k == 1) c0 = cpu();
                }
                Arrays.sort(t);
                long cpu = (cpu() - c0) / n;
                System.out.printf("%-62s cpu=" + cpu + " med=%.0f p90=%.0f%n", a[q], t[n / 2] / 1e6, t[(int) (n * 0.9)] / 1e6);
            } catch (Exception e) { System.out.println(a[q] + " FAIL " + e.getMessage().split("\n")[0]); }
        }
    }
}

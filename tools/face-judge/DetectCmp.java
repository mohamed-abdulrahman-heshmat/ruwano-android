import ai.onnxruntime.*;
import java.io.*; import java.nio.*; import java.util.*;
/** DetectCmp <pages> <model:engine:threads>... (needs bg.raw of pages.py and pack_clean.raw of pack.py): real faces of known size on pages, how many each model finds, by size, and false ones. */
public class DetectCmp {
    static final int W = 288, H = 640;
    static List<float[]> find(OrtEnvironment env, OrtSession s, float[] d, float min) throws Exception {
        List<float[]> out = new ArrayList<>();
        try (OnnxTensor x = OnnxTensor.createTensor(env, FloatBuffer.wrap(d), new long[]{1, 3, H, W}); OrtSession.Result r = s.run(Collections.singletonMap("input", x))) {
            for (int i = 0; i < 3; i++) {
                int st = 8 << i, cells = W / st;
                FloatBuffer c = ((OnnxTensor) r.get(i)).getFloatBuffer(), o = ((OnnxTensor) r.get(i + 3)).getFloatBuffer(), b = ((OnnxTensor) r.get(i + 6)).getFloatBuffer();
                for (int j = 0; j < c.remaining(); j++) {
                    float sc = (float) Math.sqrt(Math.max(0, Math.min(1, c.get(j))) * Math.max(0, Math.min(1, o.get(j))));
                    if (sc < min) continue;
                    float cx = (j % cells + b.get(j * 4)) * st, cy = (j / cells + b.get(j * 4 + 1)) * st;
                    float w = (float) Math.exp(b.get(j * 4 + 2)) * st, h = (float) Math.exp(b.get(j * 4 + 3)) * st;
                    out.add(new float[]{cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, sc});
                }
            }
        }
        out.sort((p, q) -> Float.compare(q[4], p[4]));
        List<float[]> kept = new ArrayList<>();
        for (float[] p : out) { boolean ok = true; for (float[] q : kept) if (iou(p, q) > 0.3) ok = false; if (ok) kept.add(p); }
        return kept;
    }
    static double iou(float[] a, float[] b) {
        double i = Math.max(0, Math.min(a[2], b[2]) - Math.max(a[0], b[0])) * Math.max(0, Math.min(a[3], b[3]) - Math.max(a[1], b[1]));
        return i / ((a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - i);
    }
    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[0]); int m = a.length - 1;
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession[] s = new OrtSession[m];
        for (int i = 0; i < m; i++) { String[] p = a[i + 1].split(":"); s[i] = DetectBench.open(env, p[0], p[1], Integer.parseInt(p[2])); }
        byte[] bg = new byte[24 * W * H * 3]; try (DataInputStream f = new DataInputStream(new FileInputStream("bg.raw"))) { f.readFully(bg); }
        RandomAccessFile faces = new RandomAccessFile("../ob/pack_clean.raw", "r");
        int[] sizes = {12, 16, 20, 26, 34, 48, 70}; // side of the face itself: about 0.62 of the picture pasted
        float[] mins = {0.5f, 0.6f};
        int[] all = new int[sizes.length]; int[][][] hit = new int[m][2][sizes.length]; int[][] wrong = new int[m][2]; double[] over = new double[m]; int[] both = new int[m]; long[] ns = new long[m];
        Random r = new Random(7); byte[] px = new byte[128 * 128 * 3];
        for (int k = 0; k < n; k++) {
            float[] d = new float[3 * W * H]; int off = (k % 24) * W * H * 3;
            for (int i = 0; i < W * H; i++) for (int c = 0; c < 3; c++) d[(2 - c) * W * H + i] = bg[off + i * 3 + c] & 255;
            List<float[]> put = new ArrayList<>(); List<Integer> kind = new ArrayList<>();
            for (int t = 0; t < 40 && put.size() < 7; t++) {
                int z = put.size(); int side = Math.round(sizes[z] / 0.62f); int x0 = r.nextInt(W - side), y0 = r.nextInt(H - side);
                float[] box = {x0, y0, x0 + side, y0 + side};
                boolean free = true; for (float[] q : put) if (iou(box, q) > 0) free = false;
                if (!free) continue;
                faces.seek((long) r.nextInt(1500) * px.length); faces.readFully(px);
                for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) for (int c = 0; c < 3; c++) {
                    int u0 = x * 128 / side, u1 = Math.max(u0 + 1, (x + 1) * 128 / side), v0 = y * 128 / side, v1 = Math.max(v0 + 1, (y + 1) * 128 / side), sum = 0;
                    for (int v = v0; v < v1; v++) for (int u = u0; u < u1; u++) sum += px[(v * 128 + u) * 3 + c] & 255;
                    d[(2 - c) * W * H + (y0 + y) * W + x0 + x] = (float) sum / ((u1 - u0) * (v1 - v0));
                }
                put.add(box); all[z]++;
            }
            List<float[]> first = null;
            for (int i = 0; i < m; i++) {
                long t0 = System.nanoTime(); List<float[]> f = find(env, s[i], d, 0.5f); ns[i] += System.nanoTime() - t0;
                for (int g = 0; g < 2; g++) {
                    boolean[] got = new boolean[put.size()];
                    for (float[] q : f) { if (q[4] < mins[g]) continue; int at = -1; float cx = (q[0] + q[2]) / 2, cy = (q[1] + q[3]) / 2;
                        for (int z = 0; z < put.size(); z++) { float[] p = put.get(z); if (cx > p[0] && cx < p[2] && cy > p[1] && cy < p[3]) at = z; }
                        if (at < 0) wrong[i][g]++; else got[at] = true; }
                    for (int z = 0; z < got.length; z++) if (got[z]) hit[i][g][z]++;
                }
                if (i == 0) first = f; else for (float[] q : f) for (float[] p : first) if (iou(p, q) > 0.2) { over[i] += iou(p, q); both[i]++; break; }
            }
        }
        System.out.print("faces "); for (int z = 0; z < sizes.length; z++) System.out.print(" " + sizes[z] + "px:" + all[z]); System.out.println();
        for (int i = 0; i < m; i++) for (int g = 0; g < 2; g++) {
            System.out.printf("%-22s >%.1f ", a[i + 1], mins[g]);
            for (int z = 0; z < sizes.length; z++) System.out.printf(" %3d%%", 100 * hit[i][g][z] / Math.max(1, all[z]));
            System.out.printf("  false=%d  %dms  same box=%.2f%n", wrong[i][g], ns[i] / n / 1000000, both[i] == 0 ? 0 : over[i] / both[i]);
        }
    }
}

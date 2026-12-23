import ai.onnxruntime.*; import android.graphics.*; import java.io.*; import java.nio.*; import java.util.*;
import com.ruwano.launcher.core.*;
/** EndToEnd <pages> <first face> <answers.csv>: labelled faces on pages of 360 x 800, found, cut and judged with the app's own classes and models. */
public class EndToEnd {
    static OrtEnvironment env = OrtEnvironment.getEnvironment();
    static OrtSession open(String f) throws Exception { OrtSession.SessionOptions o = new OrtSession.SessionOptions(); o.setIntraOpNumThreads(4); o.setCPUArenaAllocator(false); o.setMemoryPatternOptimization(false); return env.createSession(f, o); }
    static List<CoverArea> find(OrtSession s, Bitmap frame, FaceFinder.Region rg) throws Exception {
        int w = Math.min(rg.getW(), frame.getWidth() - rg.getX()), h = Math.min(rg.getH(), frame.getHeight() - rg.getY());
        int sw = Math.min(640, Math.round(w * rg.getScale())), sh = Math.min(640, Math.round(h * rg.getScale()));
        int pw = FaceFinder.INSTANCE.padded(sw), ph = FaceFinder.INSTANCE.padded(sh);
        Bitmap b = Bitmap.createScaledBitmap(Bitmap.createBitmap(frame, rg.getX(), rg.getY(), w, h), sw, sh, true);
        int[] px = new int[sw * sh]; b.getPixels(px, 0, sw, 0, 0, sw, sh); float[] d = new float[3 * pw * ph]; int pl = pw * ph;
        for (int y = 0; y < sh; y++) for (int x = 0; x < sw; x++) { int p = px[y * sw + x], i = y * pw + x; d[i] = p & 255; d[pl + i] = (p >> 8) & 255; d[2 * pl + i] = (p >> 16) & 255; }
        try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(d), new long[]{1, 3, ph, pw}); OrtSession.Result r = s.run(Collections.singletonMap(s.getInputNames().iterator().next(), t))) {
            List<List<float[]>> all = new ArrayList<>();
            for (int g = 0; g < 3; g++) { List<float[]> l = new ArrayList<>(); for (int i = 0; i < 3; i++) { FloatBuffer f = ((OnnxTensor) r.get(g * 3 + i)).getFloatBuffer(); float[] v = new float[f.remaining()]; f.get(v); l.add(v); } all.add(l); }
            return FaceFinder.INSTANCE.toAreas(FaceFinder.INSTANCE.decode(all.get(0), all.get(1), all.get(2), pw, 0.5f), rg, frame.getWidth(), frame.getHeight());
        }
    }
    static Bitmap last; static ClipText text;
    static float clip(OrtSession s) throws Exception {
        Bitmap big = Bitmap.createScaledBitmap(last, 224, 224, true); int[] px = new int[224 * 224]; big.getPixels(px, 0, 224, 0, 0, 224, 224); float[] d = new float[3 * px.length]; ClipInput.INSTANCE.normalize(px, d, 0);
        try (OnnxTensor x = OnnxTensor.createTensor(env, FloatBuffer.wrap(d), new long[]{1, 3, 224, 224}); OrtSession.Result r = s.run(Collections.singletonMap("pixel_values", x))) {
            FloatBuffer b = ((OnnxTensor) r.get("image_embeds").get()).getFloatBuffer(); float[] e = new float[b.remaining()]; b.get(e); return text.femaleFrom(e, false); }
    }
    /** FaceJudgeModel.MARGIN: that class needs a Context, so its cut is repeated here. */
    static final float MARGIN = 0.05f;
    static Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    static float[] judge(OrtSession s, Bitmap frame, CoverArea a) throws Exception {
        float fw = frame.getWidth(), fh = frame.getHeight(), side = Math.max(a.getWidth() * fw, a.getHeight() * fh) * (1 + 2 * MARGIN);
        float l = (a.getLeft() + a.getRight()) / 2 * fw - side / 2, t = (a.getTop() + a.getBottom()) / 2 * fh - side / 2;
        float il = Math.max(0, l), it = Math.max(0, t), ir = Math.min(fw, l + side), ib = Math.min(fh, t + side), k = 128 / side;
        int x0 = Math.round(il), y0 = Math.round(it); Bitmap out = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(out); c.drawColor(Color.BLACK);
        c.drawBitmap(frame, new Rect(x0, y0, Math.max(x0 + 1, Math.round(ir)), Math.max(y0 + 1, Math.round(ib))), new RectF((il - l) * k, (it - t) * k, (ir - l) * k, (ib - t) * k), paint);
        last = out; int[] px = new int[128 * 128]; out.getPixels(px, 0, 128, 0, 0, 128, 128); int n = px.length; float[] d = new float[3 * n];
        for (int i = 0; i < n; i++) { int p = px[i]; d[i] = ((p >> 16) & 255) / 255f; d[n + i] = ((p >> 8) & 255) / 255f; d[2 * n + i] = (p & 255) / 255f; }
        try (OnnxTensor x = OnnxTensor.createTensor(env, FloatBuffer.wrap(d), new long[]{1, 3, 128, 128}); OrtSession.Result r = s.run(Collections.singletonMap(s.getInputNames().iterator().next(), x))) {
            FloatBuffer b = ((OnnxTensor) r.get(0)).getFloatBuffer(); float w = b.get(); return new float[]{w, b.get() + b.get()};
        }
    }
    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[0]); OrtSession det = open("det.onnx"), jd = open("face_judge.onnx"), cl = open("clip_vision_int8.onnx"); text = ClipText.Companion.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("clip_text.txt"))));
        byte[] bg = new byte[24 * 288 * 640 * 3]; try (DataInputStream f = new DataInputStream(new FileInputStream("bg.raw"))) { f.readFully(bg); }
        RandomAccessFile faces = new RandomAccessFile("pack_clean.raw", "r"); int[] sizes = {32, 45, 60, 90, 130}; Random r = new Random(77); byte[] fb = new byte[128 * 128 * 3];
        PrintStream out = new PrintStream(new FileOutputStream(a[2])); int next = Integer.parseInt(a[1]); long td = 0, tj = 0; int nj = 0, nc = 0; long tc = 0; int[] extra = new int[2];
        for (int k = 0; k < n; k++) {
            int[] p = new int[288 * 640]; int off = (k % 24) * p.length * 3; for (int i = 0; i < p.length; i++) p[i] = 0xff000000 | (bg[off + i * 3] & 255) << 16 | (bg[off + i * 3 + 1] & 255) << 8 | (bg[off + i * 3 + 2] & 255);
            Bitmap frame = Bitmap.createScaledBitmap(Bitmap.createBitmap(p, 288, 640, Bitmap.Config.ARGB_8888), 360, 800, true).copy(Bitmap.Config.ARGB_8888, true); Canvas c = new Canvas(frame);
            List<int[]> put = new ArrayList<>();
            for (int t = 0; t < 200 && put.size() < sizes.length; t++) {
                int s = sizes[sizes.length - 1 - put.size()], x = r.nextInt(360 - s), y = 20 + r.nextInt(780 - s); boolean free = true;
                for (int[] q : put) if (x < q[0] + q[2] + 6 && q[0] < x + s + 6 && y < q[1] + q[2] + 6 && q[1] < y + s + 6) free = false; if (!free) continue;
                int id = next++ % 1500; faces.seek((long) id * fb.length); faces.readFully(fb); int[] f = new int[128 * 128]; for (int i = 0; i < f.length; i++) f[i] = 0xff000000 | (fb[i * 3] & 255) << 16 | (fb[i * 3 + 1] & 255) << 8 | (fb[i * 3 + 2] & 255);
                Bitmap fbmp = Bitmap.createBitmap(f, 128, 128, Bitmap.Config.ARGB_8888); while (fbmp.getWidth() / 2 >= s) fbmp = Bitmap.createScaledBitmap(fbmp, fbmp.getWidth() / 2, fbmp.getWidth() / 2, true);
                c.drawBitmap(Bitmap.createScaledBitmap(fbmp, s, s, true), x, y, null); put.add(new int[]{x, y, s, id});
            }
            for (int look = 1; look < 2; look++) {
                long t0 = System.nanoTime(); List<CoverArea> got = new ArrayList<>();
                if (look == 0) got = find(det, frame, FaceFinder.INSTANCE.whole(360, 800)); else for (FaceFinder.Region g : FaceFinder.INSTANCE.bands(360, 800)) for (CoverArea x : find(det, frame, g)) { boolean dup = false; for (CoverArea q : got) if (CoverRules.INSTANCE.overlap(q, x) > 0.3f) dup = true; if (!dup) got.add(x); }
                td += System.nanoTime() - t0; boolean[] used = new boolean[got.size()];
                for (int[] q : put) { CoverArea best = null; for (int i = 0; i < got.size(); i++) { CoverArea x = got.get(i); float cx = (x.getLeft() + x.getRight()) * 180, cy = (x.getTop() + x.getBottom()) * 400; if (cx > q[0] && cx < q[0] + q[2] && cy > q[1] && cy < q[1] + q[2]) { used[i] = true; if (best == null || x.getScore() > best.getScore()) best = x; } }
                    if (best == null) { out.println(look + "," + q[3] + "," + q[2] + ",,,"); continue; }
                    long t1 = System.nanoTime(); float[] j = judge(jd, frame, best); tj += System.nanoTime() - t1; nj++; float w = j[0]; if (PeopleJudge.INSTANCE.unsure(j[0], j[1])) { long t2 = System.nanoTime(); w = PeopleJudge.INSTANCE.secondLook(j[0], clip(cl)); tc += System.nanoTime() - t2; nc++; } out.println(look + "," + q[3] + "," + q[2] + "," + w + "," + j[1] + "," + best.getWidth() * 360 + "," + j[0]); }
                for (boolean u : used) if (!u) extra[look]++;
            }
        }
        out.close(); System.out.println("pages " + n + " detect ms " + td / 1000000 / n + " judge ms " + tj / 1000000 / Math.max(1, nj) + " asked again " + nc + "/" + nj + " at ms " + tc / 1000000 / Math.max(1, nc) + " false " + extra[0] + "/" + extra[1]);
    }
}

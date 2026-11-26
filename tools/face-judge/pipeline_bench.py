"""End to end on synthetic screens: detect faces -> judge woman/man -> would the cover do the right thing?
A = Ruwano today (BlazeFace tile scan, margin 0.5, CLIP int8-equivalent q4 + shipped head)
B = YuNet 2-pass + small CNN (margin m)  /  C = YuNet 2-pass + CLIP + refit head
Reports for the 'cover women' mode: women covered, men wrongly covered, by face size."""
import io, sys, glob, math, random, time
import numpy as np, pandas as pd, onnxruntime as ort
from PIL import Image
import det_bench as D
D.bgs = [Image.open(D.SS + '/' + n + '.png').convert('RGB').resize((D.W, D.HH), Image.BILINEAR) for n in ['hbx_1', 'list', 'set', 'b', 'd1', 'k0']]  # the held-out screens

H = sys.argv[1]
CNN = sys.argv[2] if len(sys.argv) > 2 else "mnv3l128.onnx"
N = int(sys.argv[3]) if len(sys.argv) > 3 else 200
random.seed(5); np.random.seed(5)
W, HH = D.W, D.HH

ff = pd.read_parquet(sorted(glob.glob(H + "/ff/validation-*.parquet"))[0]).sample(n=400, random_state=5).reset_index(drop=True)
fimgs = [Image.open(io.BytesIO(r["bytes"])).convert("RGB") for r in ff.image]
fgen = ff.gender.to_numpy()  # 0 male 1 female
SIZES = [28, 40, 56, 80, 120, 180]


def make(n):
    items = []
    for _ in range(n):
        bg = random.choice(D.bgs).copy(); gts = []
        for _k in range(random.choice([1, 2, 3])):
            s = random.choice(SIZES)
            for _try in range(30):
                x = random.randint(0, W - s); y = random.randint(0, HH - s)
                if all(abs(x - gx) > (gs + s) * 0.7 or abs(y - gy) > (gs + s) * 0.7 for gx, gy, gs, _g in gts): break
            j = random.randrange(len(fimgs)); bg.paste(fimgs[j].resize((s, s), Image.LANCZOS), (x, y)); gts.append((x, y, s, int(fgen[j])))
        items.append((np.asarray(bg), gts))
    return items


def gtb(g):
    x, y, s, _ = g; m = 0.15 * s
    return (x + m, y + m, x + s - m, y + s - m)


# ---- judges
cnn = ort.InferenceSession(f"{H}/{CNN}", providers=["CPUExecutionProvider"])
so = ort.SessionOptions(); so.intra_op_num_threads = 4
clip = ort.InferenceSession(H + "/clip_vision_q4.onnx", so, providers=["CPUExecutionProvider"])
vec = {}
for line in open("D:/مشروعى/ruwano-android/app/src/main/assets/models/clip_text.txt", encoding="utf-8"):
    if line.startswith("#") or not line.strip(): continue
    k, *v = line.split(); vec[k] = np.array([float(x) for x in v])
from sklearn.linear_model import LogisticRegression
Xt = np.load(H + "/emb_train.npy").astype(np.float64); Xt /= np.linalg.norm(Xt, axis=1, keepdims=True)
refit = LogisticRegression(C=10, max_iter=3000).fit(Xt, np.load(H + "/emby_train.npy")[:, 1])
MEAN = np.array([0.48145466, 0.4578275, 0.40821073], np.float32); STD = np.array([0.26862954, 0.26130258, 0.27577711], np.float32)


def crop_sq(img, box, margin, size, cover=False):
    x0, y0, x1, y1 = box[:4]; w = x1 - x0; h = y1 - y0
    l, t, r, b = x0 - margin * w, y0 - margin * h, x1 + margin * w, y1 + margin * h
    l, t, r, b = max(0, l), max(0, t), min(W, r), min(HH, b)
    if cover:  # short side fills the square, middle kept (the app's CLIP crop)
        side = min(r - l, b - t); cx, cy = (l + r) / 2, (t + b) / 2
        l, t, r, b = cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2
    else:  # square around the centre with the long side
        side = max(r - l, b - t); cx, cy = (l + r) / 2, (t + b) / 2
        l, t, r, b = cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2
    l, t = int(round(l)), int(round(t)); side = max(2, int(round(side)))
    pad = np.zeros((HH + 2 * side, W + 2 * side, 3), np.uint8); pad[side:side + HH, side:side + W] = img
    c = pad[t + side:t + 2 * side, l + side:l + 2 * side]
    return Image.fromarray(c).resize((size, size), Image.BILINEAR)


def judge_cnn(img, box, margin):
    a = np.asarray(crop_sq(img, box, margin, 128), np.float32).transpose(2, 0, 1)[None] / 255
    return float(cnn.run(None, {"x": a})[0][0, 0])


def judge_clip(img, box, margin, head):
    a = ((np.asarray(crop_sq(img, box, margin, 224, cover=True), np.float32) / 255 - MEAN) / STD).transpose(2, 0, 1)[None]
    e = [o for o in clip.run(None, {"pixel_values": a}) if o.ndim == 2][-1][0].astype(np.float64)
    n = np.linalg.norm(e)
    if head == "shipped": return 1 / (1 + math.exp(-(e @ vec["faceW"] / n + vec["faceB"][0])))
    return float(refit.predict_proba((e / n)[None])[0, 1])


def evaluate(name, detect, judge, items, thrs=(0.3, 0.4, 0.5, 0.6, 0.7)):
    rows = []  # (gender, size, fem or None)
    for img, gts in items:
        dets = detect(img)
        for g in gts:
            gb = gtb(g)
            cands = [d for d in dets if D.iou(gb, d[:4]) > 0.3]
            fem = judge(img, max(cands, key=lambda d: d[4])) if cands else None
            rows.append((g[3], g[2], fem))
    women = [r for r in rows if r[0] == 1]; men = [r for r in rows if r[0] == 0]
    det = sum(r[2] is not None for r in rows) / len(rows)
    print(f"{name}: detected {det:.3f} (n={len(rows)})")
    for t in thrs:
        cw = sum(r[2] is not None and r[2] >= t for r in women) / len(women)
        mw = sum(r[2] is not None and r[2] >= t for r in men) / len(men)
        print(f"   thr {t}: women covered {cw:.3f}  men wrongly {mw:.3f}", flush=True)


if __name__ == "__main__":
    items = make(N)
    blaze = lambda img: [d for d in D.det_blaze_full(img) if d[4] >= 0.5]
    y2 = lambda img: D.det_yunet_2(img, 0.5)
    evaluate("A today: blaze full+CLIP shipped m.5", blaze, lambda i, d: judge_clip(i, d, 0.5, "shipped"), items)
    evaluate("C yunet2+CLIP refit m.5", y2, lambda i, d: judge_clip(i, d, 0.5, "refit"), items)
    for m in (0.15, 0.3):
        evaluate(f"B yunet2+CNN m{m}", y2, lambda i, d, m=m: judge_cnn(i, d, m), items)

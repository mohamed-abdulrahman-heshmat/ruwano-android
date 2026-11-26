"""Face recall on synthetic screens: FairFace faces pasted at known sizes onto real UI screenshots (360x800, the cover's
half-size capture). Compares Ruwano's current BlazeFace tile scan with YuNet one-pass / two-pass."""
import io, sys, glob, time, math, random
import numpy as np, pandas as pd, onnxruntime as ort
from PIL import Image
import mediapipe as mp
from mediapipe.tasks import python as mpp
from mediapipe.tasks.python import vision

H = sys.argv[1]
SS = "C:/Users/moham/AppData/Local/Temp/claude/51138401fd4571dc/d251c277-2354-4e87-b3b1-092d20674a81/scratchpad"
W, HH = 360, 800
random.seed(3); np.random.seed(3)

# ---------- test set
bgs = [SS + "/" + n for n in ["w0.png", "hb_a.png", "hbx_1.png", "now.png", "home.png", "list.png", "apps.png", "set.png", "a.png", "b.png", "c.png", "d1.png", "e1.png", "k0.png"]]
bgs = [Image.open(p).convert("RGB").resize((W, HH), Image.BILINEAR) for p in bgs if glob.glob(p)]
ff = pd.read_parquet(sorted(glob.glob(H + "/ff/validation-*.parquet"))[0]).sample(n=400, random_state=5).reset_index(drop=True)
faces = [Image.open(io.BytesIO(r["bytes"])).convert("RGB") for r in ff.image]
SIZES = [28, 40, 56, 80, 120, 180]


def make(n_img=360):
    items = []
    for i in range(n_img):
        bg = random.choice(bgs).copy()
        k = random.choice([1, 2, 3])
        gts = []
        for _ in range(k):
            s = random.choice(SIZES)
            for _try in range(30):
                x = random.randint(0, W - s); y = random.randint(0, HH - s)
                if all(abs(x - gx) > (gs + s) * 0.7 or abs(y - gy) > (gs + s) * 0.7 for gx, gy, gs in gts):
                    break
            f = random.choice(faces).resize((s, s), Image.LANCZOS)
            bg.paste(f, (x, y)); gts.append((x, y, s))
        items.append((np.asarray(bg), gts))
    return items


# GT face box = the central 70% of the pasted square
def gtbox(g):
    x, y, s = g; m = 0.15 * s
    return (x + m, y + m, x + s - m, y + s - m)


def iou(a, b):
    ix = max(0, min(a[2], b[2]) - max(a[0], b[0])); iy = max(0, min(a[3], b[3]) - max(a[1], b[1]))
    i = ix * iy; u = (a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - i
    return i / u if u > 0 else 0


# ---------- detector A: MediaPipe BlazeFace, tiles exactly like CoverTiles
opts = vision.FaceDetectorOptions(
    base_options=mpp.BaseOptions(model_asset_path=H + "/face_detector.tflite"),
    running_mode=vision.RunningMode.IMAGE, min_detection_confidence=0.2, min_suppression_threshold=0.45)
blaze = vision.FaceDetector.create_from_options(opts)


def starts(length, side, overlap=0.25):
    if length <= side: return [0]
    step = side * (1 - overlap); count = math.ceil((length - side) / step) + 1
    return [round((length - side) * i / (count - 1)) for i in range(count)]


def tiles(w, h, side):
    return [(x, y, side) for y in starts(h, side) for x in starts(w, side)]


def blaze_on(img, tile=None):
    if tile is None: piece = img; ox = oy = 0
    else:
        x, y, s = tile; piece = img[y:y + s, x:x + s]; ox, oy = x, y
    r = blaze.detect(mp.Image(image_format=mp.ImageFormat.SRGB, data=np.ascontiguousarray(piece)))
    out = []
    for d in r.detections:
        b = d.bounding_box
        out.append((b.origin_x + ox, b.origin_y + oy, b.origin_x + b.width + ox, b.origin_y + b.height + oy, d.categories[0].score))
    return out


def det_blaze_quick(img):
    out = blaze_on(img)
    for t in tiles(W, HH, min(W, HH)): out += blaze_on(img, t)
    return out


def det_blaze_full(img):
    out = det_blaze_quick(img)
    for t in tiles(W, HH, min(W, HH) // 2): out += blaze_on(img, t)
    return out


# ---------- detector B: YuNet (OpenCV Zoo, MIT)
yn = ort.InferenceSession(H + "/yunet/face_detection_yunet_2023mar.onnx", providers=["CPUExecutionProvider"])


def nms(boxes, thr=0.3):
    boxes = sorted(boxes, key=lambda b: -b[4]); keep = []
    for b in boxes:
        if all(iou(b, k) < thr for k in keep): keep.append(b)
    return keep


def yunet_raw(rgb640, thr):
    x = rgb640[:, :, ::-1].astype(np.float32).transpose(2, 0, 1)[None]  # BGR, 0..255 like OpenCV
    o = yn.run(None, {"input": x})
    cls, obj, bb = o[0:3], o[3:6], o[6:9]
    out = []
    for i, st in enumerate((8, 16, 32)):
        n = 640 // st
        c = cls[i][0, :, 0]; ob = obj[i][0, :, 0]; b = bb[i][0]
        sc = np.sqrt(np.clip(c, 0, 1) * np.clip(ob, 0, 1))
        idx = np.nonzero(sc >= thr)[0]
        for j in idx:
            r, col = divmod(j, n)
            cx = (col + b[j, 0]) * st; cy = (r + b[j, 1]) * st; w = math.exp(b[j, 2]) * st; h = math.exp(b[j, 3]) * st
            out.append((cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, float(sc[j])))
    return out


def yunet_region(img, x0, y0, rw, rh, scale, thr):
    """Run YuNet on the region (x0,y0,rw,rh) scaled by `scale`, padded to 640x640; boxes back in frame pixels."""
    reg = Image.fromarray(img[y0:y0 + rh, x0:x0 + rw]).resize((max(1, round(rw * scale)), max(1, round(rh * scale))), Image.BILINEAR)
    canvas = np.zeros((640, 640, 3), np.uint8); a = np.asarray(reg); canvas[:a.shape[0], :a.shape[1]] = a
    return [(b[0] / scale + x0, b[1] / scale + y0, b[2] / scale + x0, b[3] / scale + y0, b[4]) for b in yunet_raw(canvas, thr)]


def det_yunet_1(img, thr=0.6):  # whole screen in one pass, 0.8x
    return nms(yunet_region(img, 0, 0, W, HH, 0.8, thr))


def det_yunet_2(img, thr=0.6):  # two halves at 1.6x: small faces twice as big
    out = yunet_region(img, 0, 0, W, 410, 1.5, thr) + yunet_region(img, 0, 390, W, 410, 1.5, thr)
    return nms(out)


def det_yunet_3(img, thr=0.6):  # three bands at 1.6x
    out = []
    for y0 in (0, 270, 540):
        out += yunet_region(img, 0, y0, W, 260, 1.7, thr)
    return nms(out)


def run(name, fn, items, minscore):
    hit = {s: [0, 0] for s in SIZES}; fp = 0; t = 0
    for img, gts in items:
        t0 = time.time(); dets = [d for d in fn(img) if d[4] >= minscore]; t += time.time() - t0
        used = set()
        for g in gts:
            gb = gtbox(g)
            ok = any(iou(gb, d[:4]) > 0.3 for d in dets)
            hit[g[2]][0] += ok; hit[g[2]][1] += 1
        for d in dets:
            if all(iou(gtbox(g), d[:4]) <= 0.1 for g in gts): fp += 1
    rec = {s: round(h[0] / max(1, h[1]), 3) for s, h in hit.items()}
    tot = sum(h[0] for h in hit.values()) / sum(h[1] for h in hit.values())
    print(f"{name:22s} recall {tot:.3f} {rec}  FP/img {fp/len(items):.2f}  pc ms/img {1000*t/len(items):.0f}", flush=True)


if __name__ == "__main__":
    items = make(int(sys.argv[2]) if len(sys.argv) > 2 else 240)
    for sc in (0.2, 0.5):
        run(f"blaze quick s>={sc}", det_blaze_quick, items, sc)
        run(f"blaze full  s>={sc}", det_blaze_full, items, sc)
    for thr in (0.5, 0.7, 0.85):
        run(f"yunet 1-pass thr{thr}", lambda i: det_yunet_1(i, thr), items, 0)
        run(f"yunet 2-pass thr{thr}", lambda i: det_yunet_2(i, thr), items, 0)
        run(f"yunet 3-pass thr{thr}", lambda i: det_yunet_3(i, thr), items, 0)

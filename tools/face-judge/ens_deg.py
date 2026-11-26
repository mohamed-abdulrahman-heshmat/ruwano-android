import sys, glob, numpy as np, pandas as pd, onnxruntime as ort
from PIL import Image
from sklearn.linear_model import LogisticRegression
H, onnx_path = sys.argv[1], sys.argv[2]
d = pd.concat([pd.read_parquet(f, columns=["age", "gender", "race"]) for f in sorted(glob.glob(H + "/ff/validation-*.parquet"))])
idx = d.sample(n=1500, random_state=7).index.to_numpy()
X = np.load(H + "/val_x.npy", mmap_mode="r"); y = np.load(H + "/embdeg_y.npy")[:, 1]
assert (y == np.load(H + "/val_y.npy")[idx][:, 1]).all()
sess = ort.InferenceSession(onnx_path, providers=["CPUExecutionProvider"])
nrm = lambda a: a / np.linalg.norm(a, axis=1, keepdims=True)
lr = LogisticRegression(C=10, max_iter=3000).fit(nrm(np.load(H + "/emb_train.npy").astype(np.float64)), np.load(H + "/emby_train.npy")[:, 1])
lg = lambda p: np.log(np.clip(p, 1e-4, 1 - 1e-4) / (1 - np.clip(p, 1e-4, 1 - 1e-4)))
for s in (24, 32, 48):
    cnn = []
    for i in idx:
        im = Image.fromarray(np.asarray(X[i])).resize((s, s), Image.LANCZOS).resize((128, 128), Image.BILINEAR)
        cnn.append(sess.run(None, {"x": np.asarray(im, np.float32).transpose(2, 0, 1)[None] / 255})[0][0, 0])
    cnn = np.array(cnn)
    clip = lr.predict_proba(nrm(np.load(f"{H}/embdeg{s}.npy").astype(np.float64)))[:, 1]
    acc = lambda p: ((p >= .5) == y).mean()
    out = [f"s{s}: cnn {acc(cnn):.4f} clip {acc(clip):.4f}"]
    for w in (0.5, 0.7):
        out.append(f"avg w{w} {acc(1/(1+np.exp(-(w*lg(cnn)+(1-w)*lg(clip))))):.4f}")
    print("  ".join(out), flush=True)

import sys, glob, numpy as np, pandas as pd, onnxruntime as ort
from sklearn.linear_model import LogisticRegression
H, onnx_path = sys.argv[1], sys.argv[2]
d = pd.concat([pd.read_parquet(f, columns=["age", "gender", "race"]) for f in sorted(glob.glob(H + "/ff/validation-*.parquet"))])
idx = d.sample(n=4000, random_state=1).index.to_numpy()
X = np.load(H + "/val_x.npy", mmap_mnt=None) if False else np.load(H + "/val_x.npy", mmap_mode="r")
Y = np.load(H + "/emby_validation.npy")
assert (Y[:, 1] == np.load(H + "/val_y.npy")[idx][:, 1]).all(), "sample order mismatch"
sess = ort.InferenceSession(onnx_path, providers=["CPUExecutionProvider"])
cnn = np.array([sess.run(None, {"x": (np.asarray(X[i], np.float32).transpose(2, 0, 1)[None] / 255)})[0][0, 0] for i in idx])
nrm = lambda a: a / np.linalg.norm(a, axis=1, keepdims=True)
Xt = nrm(np.load(H + "/emb_train.npy").astype(np.float64)); yt = np.load(H + "/emby_train.npy")[:, 1]
lr = LogisticRegression(C=10, max_iter=3000).fit(Xt, yt)
clip = lr.predict_proba(nrm(np.load(H + "/emb_validation.npy").astype(np.float64)))[:, 1]
y = Y[:, 1]
lg = lambda p: np.log(np.clip(p, 1e-4, 1 - 1e-4) / (1 - np.clip(p, 1e-4, 1 - 1e-4)))
acc = lambda p: ((p >= .5) == y).mean()
print(f"cnn {acc(cnn):.4f}  clip(refit) {acc(clip):.4f}")
for w in (0.3, 0.5, 0.7):
    p = 1 / (1 + np.exp(-(w * lg(cnn) + (1 - w) * lg(clip))))
    print(f"avg logit w_cnn={w}: {acc(p):.4f}")
for a in (0.15, 0.25, 0.35):
    unsure = np.abs(cnn - .5) < a
    p = np.where(unsure, 1 / (1 + np.exp(-(0.5 * lg(cnn) + 0.5 * lg(clip)))), cnn)
    print(f"cascade |p-.5|<{a}: clip asked for {unsure.mean():.2%} of faces, acc {acc(p):.4f}")

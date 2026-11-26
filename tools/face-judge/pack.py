import sys, numpy as np
from PIL import Image
H = sys.argv[1]; px = 128
X = np.load(f"{H}/val_x.npy", mmap_mode="r"); Y = np.load(f"{H}/val_y.npy")
rng = np.random.default_rng(11); idx = rng.choice(len(X), 1500, replace=False)
np.save(f"{H}/pack_idx.npy", idx)
for name, s in (("clean", 128), ("s32", 32)):
    with open(f"{H}/pack_{name}.raw", "wb") as f:
        for i in idx:
            a = X[i]
            if s != 128: a = np.asarray(Image.fromarray(np.asarray(a)).resize((s, s), Image.LANCZOS).resize((px, px), Image.BILINEAR))
            f.write(np.ascontiguousarray(a).tobytes())
print("ok")

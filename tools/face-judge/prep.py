"""FairFace parquet -> uint8 arrays (N,S,S,3) + labels, once, so training reads from memory."""
import io, sys, glob
import numpy as np, pandas as pd
from PIL import Image
from multiprocessing import Pool

S = 128
HERE = sys.argv[1]


def dec(b):
    img = Image.open(io.BytesIO(b)).convert("RGB").resize((S, S), Image.BILINEAR)
    return np.asarray(img, np.uint8)


def run(files, name):
    imgs, lab = [], []
    with Pool(6) as p:
        for f in files:
            d = pd.read_parquet(f)
            imgs.append(np.stack(p.map(dec, [x["bytes"] for x in d.image], chunksize=64)))
            lab.append(d[["age", "gender", "race"]].to_numpy(np.int16))
            print(name, f, len(d), flush=True)
    np.save(f"{HERE}/{name}_x.npy", np.concatenate(imgs))
    np.save(f"{HERE}/{name}_y.npy", np.concatenate(lab))


if __name__ == "__main__":
    run(sorted(glob.glob(HERE + "/ff/validation-*.parquet")), "val")
    run(sorted(glob.glob(HERE + "/ff/train-*.parquet")), "train")
    print("done")

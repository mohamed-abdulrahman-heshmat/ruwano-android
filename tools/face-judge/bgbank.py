import numpy as np, glob
from PIL import Image
import os
SS = os.environ.get("SCREENS", "screens") + "/"  # a folder of screen shots of the app, as PNG files named below
TR = ["w0", "hb_a", "now", "home", "apps", "a", "c", "e1"]
VA = ["hbx_1", "list", "set", "b", "d1", "k0"]
rng = np.random.default_rng(0)
def bank(names, per):
    out = []
    for n in names:
        im = Image.open(SS + n + ".png").convert("RGB").resize((360, 800), Image.BILINEAR); a = np.asarray(im)
        for _ in range(per):
            s = int(rng.integers(40, 361)); x = int(rng.integers(0, 361 - s)); y = int(rng.integers(0, 801 - s))
            out.append(np.asarray(Image.fromarray(a[y:y + s, x:x + s]).resize((128, 128), Image.BILINEAR)))
    return np.stack(out)
np.save("bg_train.npy", bank(TR, 400)); np.save("bg_val.npy", bank(VA, 400)); print("ok")

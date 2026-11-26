import sys, numpy as np
H, tag = sys.argv[1], sys.argv[2]
Y = np.load(f"{H}/val_y.npy"); idx = np.load(f"{H}/pack_idx.npy"); y = Y[idx]
for p in ("clean", "s32"):
    o = np.fromfile(f"{H}/out_{tag}_{p}.bin", dtype=">f4").reshape(-1, 10)
    fem = o[:, 0]; age = o[:, 1:]
    acc = ((fem >= .5) == y[:, 1]).mean()
    c = age[:, 0] + age[:, 1]
    print(f"{tag} {p}: gender acc {acc:.4f}  child0-9 recall {(c[y[:,0]<=1]>=.5).mean():.3f} adult-as-child {(c[y[:,0]>=3]>=.5).mean():.4f}  women@.5 {(fem[y[:,1]==1]>=.5).mean():.3f} men-wrong {(fem[y[:,1]==0]>=.5).mean():.3f}")

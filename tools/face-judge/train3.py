"""Small face classifiers (gender + age bin) on FairFace, with screen-like augmentation (small faces, blur, zoom).
usage: python train.py <lab> <timm_name> <input_px> <epochs> <tag>"""
import tvstub
import sys, time, math, json
import numpy as np, torch, torch.nn as nn, torch.nn.functional as F, timm

H, NAME, PX, EP, TAG = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
dev = "cuda" if torch.cuda.is_available() else "cpu"
torch.manual_seed(0)
Xtr = torch.from_numpy(np.load(f"{H}/train_x.npy")); Ytr = torch.from_numpy(np.load(f"{H}/train_y.npy")).long()
Xva = torch.from_numpy(np.load(f"{H}/val_x.npy")); Yva = torch.from_numpy(np.load(f"{H}/val_y.npy")).long()
BGT = torch.from_numpy(np.load(f"{H}/bg_train.npy")).to(dev); BGV = torch.from_numpy(np.load(f"{H}/bg_val.npy")).to(dev)
MEAN = torch.tensor([0.485, 0.456, 0.406], device=dev).view(1, 3, 1, 1)
STD = torch.tensor([0.229, 0.224, 0.225], device=dev).view(1, 3, 1, 1)


def norm(x):  # x float 0..1 (B,3,H,W)
    return ((x - MEAN) / STD).contiguous()


def to_t(xb):  # uint8 (B,S,S,3) -> float (B,3,S,S)
    return xb.to(dev, non_blocking=True).permute(0, 3, 1, 2).contiguous().float() / 255


def degrade(x, lo, hi):
    """Down to a random size then back up, as a small face on a captured screen."""
    B, _, S, _ = x.shape
    out = torch.empty_like(x)
    sizes = torch.exp(torch.empty(B).uniform_(math.log(lo), math.log(hi))).round().long().clamp(12, S)
    for s in sizes.unique():
        m = (sizes == s).nonzero().squeeze(1)
        d = F.interpolate(x[m], size=(int(s), int(s)), mode="bilinear", antialias=True, align_corners=False)
        out[m] = F.interpolate(d, size=(S, S), mode="bilinear", align_corners=False)
    return out


FACE_FRAC = 0.667  # FairFace (padding 0.25): the face is about two thirds of the picture


def _theta(B, side, tx, ty, ang, flip):
    th = torch.zeros(B, 2, 3, device=dev)
    th[:, 0, 0] = side * torch.cos(ang) * flip; th[:, 0, 1] = -side * torch.sin(ang); th[:, 0, 2] = tx
    th[:, 1, 0] = side * torch.sin(ang) * flip; th[:, 1, 1] = side * torch.cos(ang); th[:, 1, 2] = ty
    return th


def view(x, m, bank, rand=True):
    """The face as the app would crop it: the detector's box widened by m each side, on whatever the screen has around it."""
    B = x.shape[0]
    if rand:
        side = FACE_FRAC * (1 + 2 * m) * torch.empty(B, device=dev).uniform_(0.9, 1.1)
        tx = torch.empty(B, device=dev).uniform_(-0.06, 0.06); ty = torch.empty(B, device=dev).uniform_(-0.06, 0.06)
        ang = torch.empty(B, device=dev).uniform_(-0.2, 0.2); flip = (torch.rand(B, device=dev) < 0.5).float() * 2 - 1
    else:
        side = torch.full((B,), FACE_FRAC * (1 + 2 * m), device=dev); tx = ty = ang = torch.zeros(B, device=dev); flip = torch.ones(B, device=dev)
    th = _theta(B, side, tx, ty, ang, flip)
    grid = F.affine_grid(th, x.shape, align_corners=False)
    v = F.grid_sample(x, grid, padding_mode="zeros", align_corners=False)
    mask = F.grid_sample(torch.ones_like(x[:, :1]), grid, padding_mode="zeros", align_corners=False)
    # what is around the face: a piece of a real screen, or a piece of someone else's picture
    g = torch.Generator(device="cpu"); g.manual_seed(0) if not rand else None
    ib = torch.randint(0, len(bank), (B,), generator=None if rand else g).to(dev)
    bg = bank[ib].permute(0, 3, 1, 2).float() / 255
    other = x.roll(1, 0)
    th2 = _theta(B, torch.empty(B, device=dev).uniform_(0.3, 0.6) if rand else torch.full((B,), 0.45, device=dev),
                 torch.empty(B, device=dev).uniform_(-0.4, 0.4) if rand else torch.zeros(B, device=dev),
                 torch.empty(B, device=dev).uniform_(-0.4, 0.4) if rand else torch.zeros(B, device=dev), torch.zeros(B, device=dev), torch.ones(B, device=dev))
    bg2 = F.grid_sample(other, F.affine_grid(th2, x.shape, align_corners=False), padding_mode="reflection", align_corners=False)
    use2 = (torch.rand(B, device=dev) < 0.2).float().view(B, 1, 1, 1) if rand else torch.zeros(B, 1, 1, 1, device=dev)
    bg = bg * (1 - use2) + bg2 * use2
    return v * mask + bg * (1 - mask)


def augment(x):
    B = x.shape[0]
    m = torch.empty(B, 1, 1, 1, device=dev).uniform_(0.05, 0.65)
    # per-sample margin: run view in 4 margin groups to keep it simple
    out = torch.empty_like(x)
    edges = torch.linspace(0.05, 0.65, 5)
    grp = torch.randint(0, 4, (B,))
    for k in range(4):
        sel = (grp == k).nonzero().squeeze(1).to(dev)
        if len(sel):
            mm = float(torch.empty(1).uniform_(float(edges[k]), float(edges[k + 1])))
            out[sel] = view(x[sel], mm, BGT)
    x = out
    kk = torch.rand(B) < 0.65
    if kk.any():
        x[kk.to(dev)] = degrade(x[kk.to(dev)], 24, 128)
    b = torch.empty(B, 1, 1, 1, device=dev).uniform_(0.7, 1.3); c = torch.empty(B, 1, 1, 1, device=dev).uniform_(0.7, 1.3)
    mu = x.mean((1, 2, 3), keepdim=True)
    x = ((x - mu) * c + mu) * b
    x = x + torch.randn_like(x) * 0.02 * (torch.rand(B, 1, 1, 1, device=dev) < 0.3)
    return x.clamp(0, 1)


class Net(nn.Module):
    def __init__(self):
        super().__init__()
        self.b = timm.create_model(NAME, pretrained=True, num_classes=0)
        self.b.eval()
        with torch.no_grad():
            n = self.b(torch.zeros(2, 3, PX, PX)).shape[1]
        self.b.train()
        self.g = nn.Linear(n, 2)
        self.a = nn.Linear(n, 9)

    def forward(self, x):
        f = self.b(x)
        return self.g(f), self.a(f)


torch.backends.cudnn.benchmark = True
net = Net().to(dev)
import copy
ema = copy.deepcopy(net).eval()
for p_ in ema.parameters(): p_.requires_grad_(False)
EMA_DECAY = 0.9985
BS = 128
steps = EP * (len(Xtr) // BS)
opt = torch.optim.AdamW(net.parameters(), lr=6e-4, weight_decay=0.01)
sched = torch.optim.lr_scheduler.OneCycleLR(opt, max_lr=6e-4, total_steps=steps, pct_start=0.15)
scaler = torch.amp.GradScaler()


def resize(x):
    return x if x.shape[-1] == PX else F.interpolate(x, size=(PX, PX), mode="bilinear", antialias=True, align_corners=False)


@torch.no_grad()
def evaluate(degraded=None, margin=None):
    ema.eval(); G = []; A = []
    for i in range(0, len(Xva), 512):
        x = to_t(Xva[i:i + 512])
        if margin is not None:
            x = view(x, margin, BGV, rand=False)
        if degraded:
            x = degrade(x, degraded, degraded)
        with torch.autocast(dev, enabled=dev == "cuda"):
            g, a = ema(norm(resize(x)))
        G.append(F.softmax(g.float(), 1)[:, 1].cpu()); A.append(F.softmax(a.float(), 1).cpu())
    net.train()
    return torch.cat(G), torch.cat(A)


t0 = time.time(); step = 0
for ep in range(EP):
    perm = torch.randperm(len(Xtr))
    for i in range(0, len(perm) - BS + 1, BS):
        idx = perm[i:i + BS]
        x = augment(to_t(Xtr[idx])); y = Ytr[idx].to(dev)
        with torch.autocast(dev, enabled=dev == "cuda"):
            g, a = net(norm(resize(x)))
            loss = F.cross_entropy(g, y[:, 1], label_smoothing=0.05) + 0.5 * F.cross_entropy(a, y[:, 0], label_smoothing=0.05)
        opt.zero_grad(set_to_none=True); scaler.scale(loss).backward(); scaler.step(opt); scaler.update(); sched.step(); step += 1
        with torch.no_grad():
            d_ = min(EMA_DECAY, (1 + step) / (10 + step))
            for pe, pn in zip(ema.parameters(), net.parameters()): pe.mul_(d_).add_(pn.detach(), alpha=1 - d_)
            for be, bn in zip(ema.buffers(), net.buffers()): be.copy_(bn)
    g, a = evaluate(); g3, _ = evaluate(None, 0.3)
    acc = ((g >= 0.5).long() == Yva[:, 1]).float().mean().item(); acc3 = ((g3 >= 0.5).long() == Yva[:, 1]).float().mean().item()
    print(f"ep{ep+1}/{EP} loss {loss.item():.3f} val gender acc {acc:.4f} in-context(m.3) {acc3:.4f} t={time.time()-t0:.0f}s", flush=True)

res = {"name": NAME, "px": PX, "epochs": EP}
for tag, dg in (("clean", None), ("s48", 48), ("s32", 32), ("s24", 24)):
    g, a = evaluate(dg)
    y = Yva
    res[f"gender_{tag}"] = round(((g >= 0.5).long() == y[:, 1]).float().mean().item(), 4)
    if tag == "clean":
        pred = (g >= 0.5).long()
        res["by_race"] = {int(r): round((pred[y[:, 2] == r] == y[y[:, 2] == r, 1]).float().mean().item(), 4) for r in y[:, 2].unique()}
        res["by_age"] = {int(r): round((pred[y[:, 0] == r] == y[y[:, 0] == r, 1]).float().mean().item(), 4) for r in y[:, 0].unique()}
        c09 = a[:, 0] + a[:, 1]
        res["child09_recall"] = round((c09[y[:, 0] <= 1] >= 0.5).float().mean().item(), 4)
        res["adult_as_child"] = round((c09[y[:, 0] >= 3] >= 0.5).float().mean().item(), 4)
        res["women_covered@.5"] = round((g[y[:, 1] == 1] >= 0.5).float().mean().item(), 4)
        res["men_wrongly@.5"] = round((g[y[:, 1] == 0] >= 0.5).float().mean().item(), 4)
        res["women_covered@.42"] = round((g[y[:, 1] == 1] >= 0.42).float().mean().item(), 4)
        res["men_wrongly@.42"] = round((g[y[:, 1] == 0] >= 0.42).float().mean().item(), 4)
for mg in (0.15, 0.3, 0.5):
    for tag, dg in (("clean", None), ("s48", 48), ("s32", 32)):
        g, a = evaluate(dg, mg); y = Yva
        res[f"ctx_m{mg}_{tag}"] = round(((g >= 0.5).long() == y[:, 1]).float().mean().item(), 4)
        if tag == "clean":
            res[f"ctx_m{mg}_women@.5"] = round((g[y[:, 1] == 1] >= 0.5).float().mean().item(), 4)
            res[f"ctx_m{mg}_men_wrong@.5"] = round((g[y[:, 1] == 0] >= 0.5).float().mean().item(), 4)
print(json.dumps(res))
json.dump(res, open(f"{H}/res_{TAG}.json", "w"))
torch.save(ema.state_dict(), f"{H}/net_{TAG}.pt")
net = ema.cpu().eval()
dummy = torch.zeros(1, 3, PX, PX)


class Wrap(nn.Module):  # input uint8-like float 0..1 (1,3,PX,PX); outputs [female prob, age probs(9)]
    def __init__(self, n):
        super().__init__(); self.n = n

    def forward(self, x):
        g, a = self.n(norm_cpu(x))
        return torch.cat([F.softmax(g, 1)[:, 1:2], F.softmax(a, 1)], 1)


MEANc = torch.tensor([0.485, 0.456, 0.406]).view(1, 3, 1, 1); STDc = torch.tensor([0.229, 0.224, 0.225]).view(1, 3, 1, 1)
norm_cpu = lambda x: (x - MEANc) / STDc
torch.onnx.export(Wrap(net).eval(), dummy, f"{H}/{TAG}.onnx", input_names=["x"], output_names=["y"], opset_version=17, dynamo=False)
print("exported", TAG)

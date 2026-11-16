"""Compares the 8-bit CLIP file's answers with the 4-bit file's on a folder of face pictures.

The 8-bit answers should come from an ARM phone (Embed.java), because x86 processors without VNNI add up
uint8 x int8 products in 16 bits and saturate, which ARM processors do not; on such a PC the 8-bit file gives
wrong answers that say nothing about the phone.

    python check_int8.py <clip_vision_q4.onnx> <clip_text.txt> <faces folder> <phone embeddings .bin> [count]

The phone file holds `count` embeddings (512 big-endian float32 each) for the first `count` pictures of the
folder sorted by name, made by Embed.java from faces.raw (see pack_faces below). Prints the embedding cosine,
how many face answers change at each level, and, as the yardstick, how many change when the 4-bit file sees the
same faces cut 2-3 pixels further over (what happens between two screen frames anyway).
"""
import os
import sys

import numpy as np
import onnxruntime as ort
from PIL import Image

MEAN = np.array([0.48145466, 0.4578275, 0.40821073], np.float32)
STD = np.array([0.26862954, 0.26130258, 0.27577711], np.float32)
LEVELS = (("relaxed", 0.6), ("balanced", 0.5), ("strict", 0.42))


def square(img, dx=0, dy=0, scale=1.0):
    w, h = img.size
    s = int(min(w, h) * scale)
    left, top = (w - s) // 2 + dx, (h - s) // 2 + dy
    return img.crop((left, top, left + s, top + s)).resize((224, 224), Image.BILINEAR)


def pack_faces(folder, out, count):
    """faces.raw for Embed.java: 224 x 224 x RGB bytes per face, prepared as the app does."""
    files = sorted(os.listdir(folder))[:count]
    with open(out, "wb") as f:
        for name in files:
            f.write(np.asarray(square(Image.open(os.path.join(folder, name)).convert("RGB")), np.uint8).tobytes())


def heads(e, text):
    e = e / np.linalg.norm(e, axis=1, keepdims=True)
    face = 1 / (1 + np.exp(-(e @ text["faceW"] + text["faceB"][0])))
    child = 1 / (1 + np.exp(-(e @ text["childW"] + text["childB"][0])))
    return face, child


def changed(ref, other):
    (fr, cr), (fo, co) = ref, other
    out = []
    for name, t in LEVELS:
        a = (fr >= t) & (cr < 0.5)
        b = (fo >= t) & (co < 0.5)
        out.append("%s %d (%+d)" % (name, int((a != b).sum()), int(b.sum() - a.sum())))
    return ", ".join(out)


def main(q4, text_file, folder, phone_bin, count=None):
    text = {}
    for line in open(text_file):
        if not line.startswith("#"):
            k, *v = line.split()
            text[k] = np.array(v, np.float32)
    phone = np.fromfile(phone_bin, dtype=">f4").reshape(-1, 512)
    n = int(count) if count else len(phone)
    phone = phone[:n]
    imgs = [Image.open(os.path.join(folder, f)).convert("RGB") for f in sorted(os.listdir(folder))[:n]]
    sess = ort.InferenceSession(q4, providers=["CPUExecutionProvider"])

    def run(cut):
        x = np.stack([((np.asarray(cut(i), np.float32) / 255 - MEAN) / STD).transpose(2, 0, 1) for i in imgs])
        return np.concatenate([sess.run(["image_embeds"], {"pixel_values": x[k:k + 32]})[0] for k in range(0, n, 32)])

    ref = run(square)
    cos = np.sum(ref * phone, 1) / np.linalg.norm(ref, axis=1) / np.linalg.norm(phone, axis=1)
    print("faces %d, 8-bit on the phone vs 4-bit: cosine mean %.4f, lowest %.4f" % (n, cos.mean(), cos.min()))
    print("  answers changed:", changed(heads(ref, text), heads(phone, text)))
    for label, cut in (("2 px over", lambda i: square(i, 2, 2)), ("3 px over", lambda i: square(i, -3, 1))):
        print("  yardstick, 4-bit with the face cut %s:" % label, changed(heads(ref, text), heads(run(cut), text)))


if __name__ == "__main__":
    if sys.argv[1] == "pack":
        # python check_int8.py pack <faces folder> <faces.raw> <count>
        pack_faces(sys.argv[2], sys.argv[3], int(sys.argv[4]))
    else:
        main(*sys.argv[1:])

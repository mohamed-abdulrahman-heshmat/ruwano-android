"""Builds app/src/main/assets/models/clip_vision_int8.onnx from Xenova's 4-bit CLIP ViT-B/32 image model.

Why: the 4-bit file runs its matrix products in float math. A phone with Cortex-A53 cores (no fast float math,
no int8 dot product) needed 730-957 ms a face; the 8-bit file needs 337-388 ms on the same phone (Infinix
X650C, Helio P35, ONNX Runtime 1.22, 4 threads, one face a run; the spread is the phone's own, run to run).

How:
1. Every 4-bit weight is turned back into the exact float value it stands for.
2. SmoothQuant (alpha 0.5): the layer norms feeding q/k/v and fc1 have a few channels up to ~90 while the rest
   stay near 3, which 8-bit activations cannot hold together. Each channel j is divided by s_j in the layer
   norm's weight and bias and multiplied back into row j of the weights that read it. Exact in float math.
   s_j comes from the largest values seen on the calibration faces.
3. Dynamic 8-bit quantization (ONNX Runtime): int8 weights per output channel, uint8 activations per run.
   fc2 of layers 0 and 9 stay 4-bit: alone they moved the answers most (cosine 0.9952 and 0.9988).

Checked on the phone with Embed.java and check_int8.py, 1515 FairFace validation faces, against the 4-bit file:
embeddings cosine 0.998 (lowest 0.993); face answers changed on 7, 4 and 9 faces at Relaxed, Balanced and Strict,
child answers on none. The 4-bit file itself changes on 33-60 of them when each face is cut 2-3 pixels further
over (what happens between two screen frames).

Run (Python 3.12, onnx, onnxruntime >= 1.22, numpy, pillow):
    python make_int8.py <clip_vision_q4.onnx> <folder of face pictures for calibration> <out.onnx>
The 64 calibration faces are every 24th picture of the folder, sorted by name.
"""
import os
import sys

import numpy as np
import onnx
import onnxruntime as ort
from onnx import helper, numpy_helper
from onnxruntime.quantization import QuantType, quantize_dynamic
from PIL import Image

ALPHA = 0.5
KEEP_4BIT = ("layers.0/mlp/fc2", "layers.9/mlp/fc2")
MEAN = np.array([0.48145466, 0.4578275, 0.40821073], np.float32)
STD = np.array([0.26862954, 0.26130258, 0.27577711], np.float32)


def clip_input(path):
    """The app's preparation: the middle square, 224 x 224 bilinear, CLIP's mean and deviation."""
    img = Image.open(path).convert("RGB")
    w, h = img.size
    s = min(w, h)
    img = img.crop(((w - s) // 2, (h - s) // 2, (w - s) // 2 + s, (h - s) // 2 + s)).resize((224, 224), Image.BILINEAR)
    return ((np.asarray(img, np.float32) / 255 - MEAN) / STD).transpose(2, 0, 1)


def unpack_4bit(node, inits):
    """The float [K, N] weight a MatMulNBits node stands for (4 bits, no zero points: zero point 8)."""
    a = {x.name: helper.get_attribute_value(x) for x in node.attribute}
    k, n, bs = a["K"], a["N"], a["block_size"]
    assert a["bits"] == 4 and len(node.input) == 3, node.name
    q = numpy_helper.to_array(inits[node.input[1]])
    scales = numpy_helper.to_array(inits[node.input[2]]).reshape(n, -1)
    vals = np.stack([q & 0x0F, q >> 4], axis=-1).reshape(n, q.shape[1], bs).astype(np.float32)
    return np.ascontiguousarray(((vals - 8.0) * scales[:, :, None]).reshape(n, -1)[:, :k].T)


def main(src, faces_dir, out):
    m = onnx.load(src)
    g = m.graph
    inits = {i.name: i for i in g.initializer}
    weights, nodes, dropped = {}, [], set()
    for node in g.node:
        if node.op_type != "MatMulNBits" or any(k in node.name for k in KEEP_4BIT):
            nodes.append(node)
            continue
        name = node.input[1].replace("_Q4", "_W")
        mm = helper.make_node("MatMul", [node.input[0], name], list(node.output), name=node.name + "_f32")
        weights[mm.name] = (name, unpack_4bit(node, inits))
        dropped.update(node.input[1:])
        nodes.append(mm)
    del g.node[:]
    g.node.extend(nodes)

    def write_weights():
        names = {v[0] for v in weights.values()}
        rest = [i for i in g.initializer if i.name not in dropped and i.name not in names]
        del g.initializer[:]
        g.initializer.extend(rest + [numpy_helper.from_array(w, n) for n, w in weights.values()])

    write_weights()
    ln_out = ["/vision_model/encoder/layers.%d/layer_norm%d/Add_1_output_0" % (layer, k) for layer in range(12) for k in (1, 2)]
    probe = onnx.ModelProto()
    probe.CopyFrom(m)
    for o in ln_out:
        probe.graph.output.extend([helper.make_tensor_value_info(o, onnx.TensorProto.FLOAT, None)])
    tmp = out + ".tmp.onnx"
    onnx.save(probe, tmp)
    files = sorted(os.listdir(faces_dir))[::24][:64]
    x = np.stack([clip_input(os.path.join(faces_dir, f)) for f in files])
    acts = ort.InferenceSession(tmp, providers=["CPUExecutionProvider"]).run(ln_out, {"pixel_values": x})
    xmax = {o: np.abs(a.reshape(-1, a.shape[-1])).max(0) for o, a in zip(ln_out, acts)}
    by_name = {i.name: i for i in g.initializer}

    def divide(init_name, s):
        arr = numpy_helper.to_array(by_name[init_name]) / s
        by_name[init_name].CopyFrom(numpy_helper.from_array(arr.astype(np.float32), init_name))

    for layer in range(12):
        for k, block, users in ((1, "self_attn", ("q_proj", "k_proj", "v_proj")), (2, "mlp", ("fc1",))):
            names = ["/vision_model/encoder/layers.%d/%s/%s/MatMul_Q4_f32" % (layer, block, u) for u in users]
            wmax = np.max([np.abs(weights[n][1]).max(1) for n in names], axis=0)
            act = xmax["/vision_model/encoder/layers.%d/layer_norm%d/Add_1_output_0" % (layer, k)]
            s = np.clip(act ** ALPHA / np.maximum(wmax, 1e-5) ** (1 - ALPHA), 1e-2, 1e4).astype(np.float32)
            divide("vision_model.encoder.layers.%d.layer_norm%d.weight" % (layer, k), s)
            divide("vision_model.encoder.layers.%d.layer_norm%d.bias" % (layer, k), s)
            for n in names:
                wn, w = weights[n]
                weights[n] = (wn, (w * s[:, None]).astype(np.float32))
    write_weights()
    onnx.save(m, tmp)
    quantize_dynamic(tmp, out, per_channel=True, weight_type=QuantType.QInt8, nodes_to_quantize=list(weights),
                     extra_options={"MatMulConstBOnly": True})
    os.remove(tmp)
    print("%s: %d products in 8 bits, %d kept in 4 bits, %.1f MB" % (out, len(weights), len(KEEP_4BIT), os.path.getsize(out) / 1e6))


if __name__ == "__main__":
    main(*sys.argv[1:4])

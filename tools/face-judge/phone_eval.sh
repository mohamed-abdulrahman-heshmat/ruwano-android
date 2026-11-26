#!/bin/bash
# phone_eval.sh <model.onnx> <tag> <threads>   (model in lab dir); runs clean + s32 packs, pulls outputs
# LAB: this lab folder; ADB: the adb binary
L=${LAB:-.}; A=${ADB:-adb}; export MSYS_NO_PATHCONV=1
"$A" push $L/classes.dex /data/local/tmp/ob/ >/dev/null
"$A" push $L/$1 /data/local/tmp/ob/ >/dev/null
for p in clean s32; do
  [ -f $L/.pushed_$p ] || { "$A" push $L/pack_$p.raw /data/local/tmp/ob/ >/dev/null; touch $L/.pushed_$p; }
  "$A" shell "cd /data/local/tmp/ob && CLASSPATH=classes.dex app_process -Djava.library.path=/data/local/tmp/ob /data/local/tmp/ob Run $1 128 $3 pack_$p.raw 1500 out_$2_$p.bin" 2>&1 | grep "mean ms"
  "$A" pull /data/local/tmp/ob/out_$2_$p.bin $L/out_$2_$p.bin >/dev/null
done

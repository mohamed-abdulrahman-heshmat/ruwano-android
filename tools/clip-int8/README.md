# CLIP in 8-bit integer math

The app no longer uses this file: since 2026-12-23 `people_judge.onnx` does its work (see `tools/face-judge`). Kept for the
record and because the phone tools here are still used.

`app/src/main/assets/models/clip_vision_int8.onnx` is made from Xenova's 4-bit build of OpenAI's CLIP
ViT-B/32 image model (`clip_vision_q4.onnx`, MIT, the file Ruwano for Windows uses) by `make_int8.py`.
Why and how are written at the top of that file.

## Rebuild

```bash
python make_int8.py clip_vision_q4.onnx <face pictures> clip_vision_int8.onnx
```

`clip_vision_q4.onnx` left the repository in 0.6.7; take it from the last commit that has it:

```bash
git show cc9ee7c:app/src/main/assets/models/clip_vision_q4.onnx > clip_vision_q4.onnx
```

The 64 calibration faces were FairFace validation pictures (CC BY 4.0, 1515 adults downloaded for the 0.4.x
comparison). With the same pictures the result is the same file byte for byte (checked: sha256 fb11ea73...).

## Check on a phone

The check must run on an ARM phone (see `check_int8.py` for why a PC without VNNI gives wrong 8-bit answers).
With USB debugging on and the ONNX Runtime Android AAR unpacked into `aar/`:

```bash
python check_int8.py pack <faces> faces.raw 1515
javac -source 8 -target 8 -cp aar/classes.jar -d out Embed.java
d8 --min-api 26 --output . out/Embed.class aar/classes.jar
adb shell mkdir -p /data/local/tmp/ob
adb push classes.dex aar/jni/arm64-v8a/libonnxruntime.so aar/jni/arm64-v8a/libonnxruntime4j_jni.so \
    clip_vision_int8.onnx faces.raw /data/local/tmp/ob/
adb shell "cd /data/local/tmp/ob && CLASSPATH=classes.dex app_process -Djava.library.path=/data/local/tmp/ob \
    /data/local/tmp/ob Embed clip_vision_int8.onnx faces.raw 1515 emb.bin"
adb pull /data/local/tmp/ob/emb.bin
adb shell rm -r /data/local/tmp/ob
python check_int8.py clip_vision_q4.onnx ../../app/src/main/assets/models/clip_text.txt <faces> emb.bin
```

## Results (Infinix X650C, Helio P35, Android 9, ONNX Runtime 1.22, 4 threads)

See `CHANGELOG.md` 0.6.7 for the numbers measured when this file was adopted.

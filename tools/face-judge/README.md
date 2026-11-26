# The face judge and the face detector

`app/src/main/assets/models/face_judge.onnx` tells a woman's face from a man's and a child's from an adult's;
`face_detector_yunet.onnx` finds the faces. This folder is how they were chosen, trained and measured, so the
numbers in CHANGELOG can be reproduced. Python 3.12; the phone steps need USB debugging and the ONNX Runtime
Android AAR (see `tools/clip-int8/README.md` for how `Embed.java` is built and run: `Bench.java` and `Run.java`
here are built and run the same way).

## What the owner's phone is

Infinix X650C: Helio P35, eight Cortex-A53 cores, no fast float math, no int8 dot product, a GPU that LiteRT and
MediaPipe cannot use. Everything runs on the CPU, so the number of multiply-adds is what counts. CLIP ViT-B/32
(the judge before) takes 357 ms a face in ONNX Runtime with four threads; MobileNetV3-Large at 128 x 128 takes
66-70 ms; MobileNetV3-Small 28 ms; MobileNetV4-Conv-Small 31 ms.

## The judge

1. `prep.py <lab>`: FairFace (HuggingFaceM4/FairFace, config `0.25`, CC BY 4.0) to uint8 arrays at 128 x 128.
2. `bgbank.py`: crops of real screen shots (a folder of screens of the app; edit the paths in the file) as the
   backgrounds a face is shown on. Half the screens train, the other half only test.
3. `train3.py <lab> <timm model> 128 <epochs> <tag>`: a timm network with two heads (woman / man, nine age groups
   of FairFace), ImageNet weights, AdamW, one-cycle schedule, weight averaging. Every picture is cut as the app cuts
   a face (the detector's box widened by a random margin, so the face sits in two thirds of the picture or in a
   third), put on a random piece of a screen, made small and soft (down to 24 pixels, then up), and given random
   light and noise. `tvstub.py` is only there because torchvision cannot load on this machine and timm wants to
   import it. Needs a CUDA PyTorch 2.6 build (the machine's driver is old: cu118).
4. The script exports `<tag>.onnx`: input 1 x 3 x 128 x 128 floats 0..1, output `[woman, 9 age groups]`.

A child is the first two age groups (0-9): `FaceJudgeModel` adds them.

## The checks

- `det_bench.py <lab>`: FairFace faces pasted at known sizes onto screens (360 x 800, the cover's capture): how many
  the detectors find, per size, and false faces a picture. BlazeFace as the app used it (whole, large and small
  squares) against YuNet in one, two and three passes. Needs `mediapipe`, `onnxruntime`.
- `pipeline_bench.py <lab> <judge.onnx> <pictures>`: the same screens end to end: detect, cut, judge. How many
  women get a cover and how many men get one by mistake, at each threshold, for the old pipeline (BlazeFace, CLIP
  and its fitted layers), YuNet with CLIP and layers fitted again, and YuNet with this judge.
- `pack.py`, `phone_eval.sh`, `phone_score.py`: the judge's answers on the phone itself for 1500 FairFace faces,
  clean and at 32 pixels, with the time of each run.
- `Bench.java <model> <side> <threads> <runs>`: time of one model on the phone, random input.

## Detector

YuNet (OpenCV Zoo `face_detection_yunet_2023mar.onnx`, MIT, 232 KB) takes 640 x 640. It is run in two bands of the
screen at 1.5 times (about 2 x 200 ms on the phone) for a full look, and on the whole screen at 0.8 for a quick
one. The 8-bit file of the same model runs in 149 ms a pass where the 32-bit one takes 200 ms; its accuracy was not
checked (a PC without VNNI gives wrong 8-bit answers, see `tools/clip-int8`), so the 32-bit file is used.

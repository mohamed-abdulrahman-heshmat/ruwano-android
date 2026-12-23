# The face judge and the face detector

`app/src/main/assets/models/face_judge.onnx` tells a woman's face from a man's and a child's from an adult's;
`face_detector_yunet_int8.onnx` finds the faces. This folder is how they were chosen, trained and measured, so the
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

A child is the first two age groups (0-9): `JudgeModel` adds them.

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
- `EndToEnd.java <pages> <first face> <answers.csv>`, then `end_to_end.py <answers.csv> <bar of Highest>`: the whole way
  on the phone with the app's own classes: labelled faces on pages of 360 x 800, found, cut, judged, and asked again.
  Put `app/build/tmp/kotlin-classes/debug/com/ruwano/launcher/core/*.class` into the same dex. About 1.4 s a page.
- `margin_cut.py`, `margin_run.py`: the same pages on a computer, each face cut with nine margins.
- `look_pairs.py`: how often a man and a woman pass for each other by their look alone (`FaceLook`), and how often the same face
  is known again when its box is a few pixels off; what `JudgeMemory.recognise` and its search beside a place rest on.

## Women and men on the phone (2026-12-23)

The first numbers of the judge were measured on FairFace pictures as they are. The app cuts the face itself, and that cut
was wrong: YuNet's box is as high as a whole FairFace picture (width 0.80, height 1.02 of it; the box is as large on real
photos), and 0.3 more was added on each side. The face came out smaller than any the network was trained on.

| margin | -0.05 | 0 | 0.05 | 0.10 | 0.15 | 0.30 (before) |
|---|---|---|---|---|---|---|
| right, in 100 (1,467 faces found) | 93.7 | 93.3 | 93.3 | 93.1 | 93.1 | 90.4 |

What the face model is unsure of (one face in ten, six in ten of its mistakes) is asked again of CLIP, and the mean of
both counts. On faces cut exactly, over ten years old, sharp and at 32 pixels (1,288), that takes the mistakes from 5.9 to
4.9 in 100 (95 % interval of the gain: 0.7 to 1.9). On those faces, chosen ones covered / others covered by mistake, the
mean of "Women" and "Men": Low 92 / 4, High 94 / 4, Highest 96 / 10. "Highest" had a bar of 0.42 and covered hardly anyone
more than "High"; it is 0.25 now.

End to end on the owner's phone (180 pages, 900 faces, of which 500 the same before and after):

| | before | after |
|---|---|---|
| found | 97.6 in 100 | 97.3 |
| told right, of those found | 90.7 | 94.9 |
| the same 411 people over ten, told right | 88.8 | 95.4 (29 corrected, 2 newly wrong) |
| High, "Women": women covered / men too | 88.8 / 8.7 | 90.5 / 2.7 |
| High, "Men": men covered / women too | 86.5 / 7.0 | 90.5 / 6.0 |
| Highest, "Women" | 89.9 / 10.3 | 94.3 / 10.2 |
| Highest, "Men" | 87.7 / 8.4 | 91.3 / 12.2 |
| time: face model, asked again | 74 ms, - | 77 ms, 439 ms for one face in ten |

What is not covered at High is a face that was not found, one taken for a child (13 in 100 of those from 10 to 19 are), or
one told wrong. Not measured: real feeds.

## A larger judge trained for this (2026-12-23, `people/`)

CLIP answered for people whose face does not count and for faces the small model is unsure of. Its place is taken by
`people_judge.onnx`: the picture half of TinyCLIP ViT-M/32 (`timm/vit_medium_patch32_clip_224.tinyclip_laion400m`, MIT), trained
further here. Input 1 x 3 x 224 x 224 floats 0..1, output as the face judge's.

What it learned from: FairFace's training faces, and the faces and whole people of Open Images' training pictures with their
MIAP labels, each cut as the app cuts it (`cut.py`, `cutb.py`) and shown as a screen shows it (`data.py`). Everything below was
measured on pictures it never saw: FairFace's validation faces, MIAP's validation and test pictures, and 286 women in a
veil and men in a turban from Wikimedia Commons (used for measuring only).

Steps, in one folder with the pictures: `miap_get.py` (fetches), `cut.py`, `cutb.py`, `cutv.py` (cut), `probe.py` (which open model already
knows the most), `go_train.sh` (trains with `train.py`, goes on after a stop), `expt.py` (to ONNX), `quant.py` (8 bits), `sets.py`
and `compare.py` (scores), `logits.py` and `bars.py` (the bars), `pack224.py` and `phone_cmp.py` (the 8-bit file on the phone itself).

Told right, in 100, the same pictures before and after:

| | before (small judge, CLIP) | after (small judge, new model) |
|---|---|---|
| 1,500 whole people (MIAP test) | 82.7 (women 78.2, men 88.1) | 87.3 (women 86.1, men 88.8) |
| 1,500 faces in ordinary photos (MIAP test) | 90.3 | 91.5 (women 88.8, men 94.3) |
| 1,500 portraits at 32 pixels (FairFace) | 95.5 | 96.0 |
| 286 faces in a veil or a turban | 98.3 | 98.3 |

The answers of the 8-bit file on the owner's phone differ from the 32-bit one's on 5 of 1,000 pictures; one takes 168 ms (CLIP 439).

The bars (chosen ones covered / others covered by mistake, the mean of "Women" and "Men", `bars.py`):

| | Low | High | Highest |
|---|---|---|---|
| a person without a face, bar | 0.7 | 0.5 | 0.3 |
| the same 1,500 people | 79.6 / 8.0 | 87.5 / 12.5 | 92.0 / 20.4 |
| CLIP before, at 0.7, 0.6, 0.45 | 54.7 / 2.9 | 70.0 / 8.7 | 87.6 / 21.7 |
| faces in ordinary photos, bar 0.6, 0.5, 0.25 | 88.1 / 6.1 | 91.5 / 8.5 | 95.9 / 17.5 |

A face is asked again when the small judge is less than 0.92 sure (0.82 before): one in five portraits, one in three faces in
ordinary photos. Both answers count the same (the mean of the log-odds).

End to end on the owner's phone, the same 900 faces on 180 pages as above (`EndToEnd.java`; run with a weight of 0.7 for the
larger model, the last column worked out from the same answers):

| | CLIP | new, 0.7 | new, 0.5 (in the app) |
|---|---|---|---|
| told right, of those found | 94.9 | 93.6 | 94.3 |
| High, "Women": women covered / men too | 90.5 / 2.7 | 90.0 / 5.0 | 90.8 / 4.5 |
| High, "Men": men covered / women too | 90.5 / 6.0 | 88.3 / 6.2 | 88.8 / 5.4 |
| Highest, "Women" | 94.3 / 10.2 | 94.0 / 9.0 | 94.6 / 9.5 |
| Highest, "Men" | 91.3 / 12.2 | 90.8 / 13.6 | 91.3 / 14.4 |

These pages are the new model's weak spot: FairFace's own small pictures end at the hair, and it leans on what is around a face.
On 1,260 faces cut the same way from other pages, on a computer: small judge alone 93.6, with CLIP 94.4, with the new one 93.7. Text around the
picture does not matter to the new one (96.0 with and without, 350 faces), a picture that ends at the hair does (94.0), and a
tighter cut by the app makes it worse.

Tried and not taken:

- HGNetV2 B4 at 224 (behind TinyCLIP at the same point of the training).
- The model in the app trained further, with 3 in 10 portraits cut at the hair and the chin and more real screens around the faces, to
  mend that weak spot. By itself it is a little better on such pages (91.8 against 90.7), but not in the answer the app uses, which counts
  the small judge too: 94.1 against 93.7 on 1,260 faces on pages (between 0.2 worse and 1.0 better), 94.2, 94.5 and 94.4 against 94.3,
  94.4 and 94.4 on light, dark and text pages, 91.0 against 91.5 on the 1,500 test faces in ordinary photos, 85.5 against 85.7 on
  people. The mean of the two models' weights: the same, no difference larger than chance.
- The small judge trained the same way: stopped at 70 in 100, behind the one in the app on portraits cut tight.
- A wider cut for the larger judge (margin 0.45, the small one kept at 0.05), which costs no time: on 9,000 faces in photos 185
  more right and 114 fewer. On 2,400 faces cut close by the edge of a card 24 more right and 36 fewer, and a point fewer women
  found. Margin 0.30: 146 and 95, on cards 26 and 27. Better only where the photo goes on around the face; left as it was.
- A second cut (mirrored, or shifted) for faces that both judges leave in doubt (one in ten): 64 in 100 of them right in place
  of 62 with both judges mirrored, 69 with a wider and shifted cut, which has the fault above, for 0.25 s and more each.

## Detector

YuNet (OpenCV Zoo `face_detection_yunet_2023mar_int8.onnx`, MIT, 100 KB) takes 640 x 640; `yunet_dyn.py` lets it take
a picture of any size. It is run in two bands of the screen at 1.5 times for a full look, and on the whole screen at 0.8
for a quick one. Up to 2026-12-23 the 32-bit file was used, as the accuracy of the 8-bit one was not checked (a PC without
VNNI gives wrong 8-bit answers, see `tools/clip-int8`). Checked on the owner's phone itself, with `DetectBench.java` and
`DetectCmp.java`:

| | 32-bit, XNNPACK (before) | 8-bit, plain engine |
|---|---|---|
| quick look, 288 x 640 | 308 ms | 109 ms |
| processor time of it | 446 ms | 392 ms |
| faces found of 12, 16, 20, 26, 34, 48, 70 pixels (90 each) | 41, 74, 83, 93, 98, 98, 95 in 100 | 41, 73, 84, 93, 98, 98, 96 in 100 |
| false faces on 90 pages | 3 | 2 |

The accuracy of the 32-bit file was measured on the plain engine. Threads that spin between the parts of a run
(`session.intra_op.allow_spinning`) save 100 ms on the 32-bit file for twice the processor time, and nothing on the 8-bit
one.

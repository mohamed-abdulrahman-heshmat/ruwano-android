---
target: Ruwano launcher (LauncherScreen.kt + core screens)
total_score: 24
max_score: 36
na_heuristics: 7
p0_count: 0
p1_count: 2
target_identity: "file:C:\\Users\\moham\\OneDrive\\Documents\\Craft Anything\\ruwano-android\\app\\src\\main\\java\\com\\ruwano\\launcher\\LauncherScreen.kt"
target_fingerprint: "sha256:668033b52af9dadf198c964ce37beeebfb0b1ff479514dcdb5a83d84dd92da63"
target_path: "C:\\Users\\moham\\OneDrive\\Documents\\Craft Anything\\ruwano-android\\app\\src\\main\\java\\com\\ruwano\\launcher\\LauncherScreen.kt"
timestamp: 2026-11-07T23-20-32Z
slug: ava-com-ruwano-launcher-launcherscreen-kt-10cc109b
closed: true
---
Method: design review only (detector not applicable, native platform)

Total: 24/36 (Acceptable, 67%; heuristic 7 n/a)

Priority issues:
P1 Long-press interactions have no screen-reader path (AppRow/favorites in LauncherScreen.kt use raw pointerInput, no semantics; DigitPad/ModeCard correctly use clickable/selectable)
P1 Settings link and Protection long-press are the two most important actions and the least discoverable
P2 Up to three amber banners can stack with identical weight, no severity cue
P2 "Browser" pinned entry visually indistinguishable from a favorite app
P3 Clock text (72sp, softWrap=false) has no fallback for large system font scale

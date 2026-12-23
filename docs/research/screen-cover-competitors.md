# Screen cover: how open-source apps do it, at code level

Written 2026-12-22 from the source of each app, cloned that day. Nothing here was measured on a device: the table says
what the code does. Paths are inside each repository; the commit is the one read.

**Licences.** Shade and HaramBlurbyHiel are AGPL-3.0, Perde and Hisn GPL-3.0, Ghadd MIT, Dechainer Apache-2.0. The
others have no licence file, so all rights are reserved. Ruwano takes ideas and the order of steps only. The code in
Ruwano is its own; no line was copied from any of them.

## The one problem behind most complaints

A cover is a window, and a picture of the whole screen shows it. Once a face is covered, the next picture shows the
cover, not the face. The app cannot tell whether the face is still there. It must guess: keep the cover too long (a
cover over nothing) or take it down to look (the face shows for a moment). Ruwano did this guessing with the pixels
around each cover, and everyone who captures the whole screen has the same problem.

The Android version decides what can be done about it:

| Android | Picture of the screen | Own covers in it | Cover of an ordinary app window |
|---|---|---|---|
| 8 to 10 | Screen sharing (MediaProjection) only | Yes | Hides fully |
| 11 | also `AccessibilityService.takeScreenshot` | Yes | Hides fully |
| 12 to 13 | the same | Yes | 80% at most when touches pass through, or touches are stopped |
| 14 and later | also `takeScreenshotOfWindow` | **No** | the same |
| 14 (some), 15 and later | also sharing one app | No, but the person must pick the app each time | the same |

A window of an accessibility service hides fully on every version. This is why the same app looks good on one phone
and weak on another.

## What each app does

| App (commit) | Picture | Own cover in the picture | Cover window | While scrolling | Between looks |
|---|---|---|---|---|---|
| **Shade** `b9aa194` | Screen sharing, new frame dropped while one is processed (`service/ScreenCaptureService.kt:263`) | Recommends sharing one app, which leaves the cover out. Whole-screen mode is called experimental and compares a 38 x 38 grid outside the boxes | One full-screen accessibility window (`service/ShadeAccessibilityService.kt:117`), pixel blocks | Boxes cleared on a system window, a rotation, app hidden | One YOLO-type model per frame, GPU or XNNPACK |
| **Hisn** `3e5a943` | Android 14+: picture of the app's window (`accessibility/core/StandaloneVisionAiDelegate.kt:184`), no screen-share prompt. Else screen sharing (`ai/service/ScreenFrameStreamManager.kt:265`) | **Left out** on 14+; in the picture below that | Accessibility window, app window as fallback (`ai/overlay/ScreenBlurOverlayManager.kt:272`) | Adds up scroll distances from accessibility events; optical flow on shared frames | Covers stay 400 ms; error codes set the pace |
| **Dechainer** `2b8dc4b` | Android 14+: picture of each window while its cover is up (`DechainerAccessibilityService.kt:2223`), else the screen (`:1724`) | **Left out** on 14+ | Accessibility window | Scans again | Results turned into window coordinates |
| **yl1nbjaww Guard** `9685f1d` | Screen (`capture/ScreenCapturer.kt:279`); a window picture on 14+ only to ask whether it is secure (`:204`) | In the picture | Accessibility window (`overlay/BlurOverlayController.kt:149`) | Scans again | Own time limit: the callback sometimes never came |
| **Perde** `6414635` | Android 11+: screen by accessibility (`A11yCapturer.kt:121`), else screen sharing (`ScreenCapturer.kt:52`) | In the picture | App window (`OverlayManager.kt:41`), so see-through on 12+ | Scans again | Own time limit of 2 s, old frames refused, black frames noticed |
| **Ghadd** `06d3742` | Android 11+: screen by accessibility (`GuardAccessibilityService.kt:424`); 9 and 10: screen sharing (`ProjectionCaptureEngine.kt:107`) | In the picture | App window (`OverlayController.kt:61`) | Waits 400 ms for calm | Again every 1.2 s; 5 s watchdog |
| **AmniBlur** `cbf4922` | Screen sharing (`HaramBlurProjectionService.kt:220`) and accessibility (`AmnGazeAccessibilityService.kt:593`) | In the picture; compares the edge of each region with a clean earlier frame | Accessibility window, app window as fallback (`BlurOverlayManager.kt:404`) | Moves regions by the scroll distance of accessibility events | One more scan to confirm once still |
| **Veila** `1577815` | Screen by accessibility (`VeilaAccessibilityService.kt:351`), 340 ms apart at least | In the picture | Accessibility window (`VeilOverlay.kt:84`) | Takes covers down at once and scans again | Reads the places of images from the screen's content tree; remembers verdicts by picture hash |
| **HaramBlurbyHiel** `d7d9be5` | Screen by accessibility (`accessibility/ScreenCaptureManager.kt:234`); nothing below Android 11 | In the picture | Accessibility windows (`accessibility/BlurOverlayManager.kt:464`) | Scans again | Whole-screen or per region |
| **mustafe0** `d63c850` | Screen by accessibility every 600 ms (`SafeVisionAccessibilityService.kt:125`) | In the picture | Accessibility window (`:74`) | Scans again | |
| **uric321 Veil** `95f3561` | Screen by accessibility, 900 ms apart (`screen/ImageScanner.kt:91`) | In the picture | Accessibility window, app window as fallback (`screen/OverlayController.kt:31`) | Verdicts dropped | One verdict per rectangle until a scroll |
| **Tazkia-2** `1e9f17e` | Screen sharing, 2 frames a second (`service/ScreenCaptureService.kt:220`) | In the picture | App window (`service/OverlayService.kt:23`) | Scans again | |
| **Halalify-pro** `de208fc` | Screen sharing (`capture/ScreenCaptureManager.kt:58`) | In the picture | App window (`overlay/SystemOverlayManager.kt:255`) | Boxes smoothed | Boxes live 8 looks without being found |
| **paiflo124** `3e8768e` | Screen sharing (`service/ScreenCensorService.kt:256`) | In the picture | App window (`:218`) | Holds boxes, no look while the page moves fast | |
| **THESIS-R** `8ed255c` | Screen sharing every 180 ms (`Overlays/OverlayFunctions.java:157`) | In the picture | One app window per box (`Overlays/DynamicView.java:213`) | Scans again | Boxes stay 2 s |
| **Ruwano before** | Screen sharing, 8 ticks a second | In the picture; guessed from the pixels around each cover | App window; accessibility window only when the Settings guard is on | Moves covers by accessibility scroll distance, then by pixels | Rules in `core/CoverRules.kt` |

HaramBlurAndroid_version, HaramBlur-app-dev, SinShield and tpeapp were opened too: the first three have no capture code
in what was cloned, and tpeapp is a monitoring app, not a cover.

## What the comparison says

1. **Only Hisn and Dechainer solve the main problem without extra work for the person**, both the same way: a picture
   of the app's window on Android 14+. Android's own text for that call recommends it for exactly this case.
2. **Shade's answer (share one app) is also clean**, but the person picks the app every time and the cover ends with
   it. The owner decided against it for Ruwano: the cover works across all chosen apps with one prompt.
3. **Below Android 14 nobody has a clean picture.** `takeScreenshot` (Perde, Ghadd, Veila and others) contains the covers
   too. It would not make Ruwano better on Android 11 to 13.
4. **The see-through cover on Android 12+** is solved by every app that uses an accessibility window. Perde, Ghadd,
   Tazkia-2, Halalify, paiflo124 and THESIS-R still have it. Ruwano had it for everyone without the Settings guard.
5. **Taking covers down on every scroll** (Veila) shows the face each time. Moving them with the page (AmniBlur, Hisn,
   Ruwano) is better, and Ruwano already does it from two sources.
6. **The capture may never answer** (Guard, Perde): a time limit of its own is needed.

## What Ruwano does now

| Idea | Seen in | In Ruwano |
|---|---|---|
| Picture of the app's window, covers left out (Android 14+) | Hisn, Dechainer | `data/screen/ClearView.kt`, rules in `core/ClearLook.kt` |
| Which window, and does its picture fit the screen | Hisn, Dechainer | `ClearWindows.pick` and `place`; not used for dialogs, split screen or a see-through window |
| Own time limit, a longer pause after each failure | Perde, Guard, Hisn | `ScreenCoverService.askClear` (0.8 s), `ClearPacing` |
| Ask the system whether a window is secure | Guard | `SecureCover.next(unseen)`: the whole-screen cover need not come down to look |
| Covers in an accessibility window (Android 12+) | Shade, Hisn, Veila and others | `CoverHost`: the cover helper draws them when the Settings guard is off |
| All covers drawn in one clear window as large as the screen | Shade | `CoverWindows.Sheet`, while the Settings guard or the cover helper runs. Without them each cover is still a small window of its own |
| Shared screen as the fast source, clean picture as the judge | none does both | Android allows one window picture in a third of a second; the shared screen reacts in between and follows scrolls |

Ruwano also fixes a fault of its own that the comparison brought up. When a film filled the screen and moved all the time,
every frame counted as "the page moved" and the running look was thrown away. On a phone whose look takes longer than
one tick, nobody in the film was covered. Now at most one look in a row is thrown away (`LateLooks`).

## Limits that stay

- **Android 9 to 13:** the picture still contains Ruwano's covers, so the old rules decide there. These phones gain the
  film fix, and Android 12 and 13 gain covers that hide fully with the cover helper on.
- The clean picture needs the cover helper on and a separate yes in Ruwano. Without them Android 14+ works as before.
- The app that is open makes the picture itself. An app that hangs gives none; the ordinary look takes over.
- **Possible later:** on Android 14+ the cover could run without the screen-share prompt at all, as Hisn does. It would
  react slower (three pictures a second at most) and needs the owner's decision.

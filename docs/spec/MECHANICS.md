# MECHANICS.md

Sources, in order of trust:
- **code** = read from the original's code (Dalvik methods). The person lifted the no-decompiling rule for this pass. The code is only read; nothing is copied. "Address" below is the method plus its bytecode offset, because an Android app has no machine addresses.
- **manifest** = the declared manifest. **olauncher** = the open-source launcher. **design** = our own choice. **estimated** = looked for in the code, not found.

The original is a Kotlin/Java app (one 7.6 MB DEX), so the native-code tools do not apply; the Android class/method tools were used instead.

## Found in the original's code

| Rule | Value | Address (class -> method @ offset) |
|---|---|---|
| Ring value is a percent | 0-100 float; exactly 100 draws a full circle, otherwise an arc | `ui.home.CirclePortionView.onDraw` @0008-0017 (compares with 100.0) |
| Ring sweep | percent x 3.6 degrees | `CirclePortionView.getCircleSweepAngle` @0000 (constant 0x40666666 = 3.6) |
| Ring start angle | -90 degrees (top) | `CirclePortionView.onDraw` @003a (0xc2b40000 = -90.0) |
| Ring spark (charging) | moves around the ring, linear, repeats; one lap = 20000 ms x percent / 100 | `CirclePortionView.getCurrentAnimationDuration` @0000-0009 (0x4e20 = 20000); `b(J)` sets repeat -1, linear |
| Ring value comes from | an integer posted by a view-model observer (the battery level) | `lb.k.b` case 0 @0100-0105 -> `setCirclePortion` |
| Time formats (4) | `H:mm`, `h:mm aa`, `H:mm:ss`, `h:mm:ss aa` | `ui.model.TimeFormatType.<clinit>` @0003-002b |
| Date formats (7) | DEFAULT, SYSTEM_DEFAULT, US_FORMAT_DAY, US_FORMAT_SHORT, FORMAT_SHORT, DAY_ONLY, ISO_DATE | `ui.model.DateFormatType.<clinit>` @0000-008b |
| Date: DEFAULT | English: `EEEE, d<st/nd/rd/th> MMMM` (11-13 use "th"); Japanese: `MMMM d日, EEEE`; others: `EEEE, d MMMM` | `DateFormatType._init_$lambda$0` @0000-0094 |
| Date: other six | system short date; `EEEE, MMMM d`; `MMM d`; `d MMM`; `EEEE`; `yyyy-MM-dd` | `DateFormatType._init_$lambda$1..6` |
| Font sizes (4) | SMALL, MEDIUM, LARGE, X_LARGE (each maps to a text-style resource; pixel values not in code) | `ui.model.FontSize.<clinit>` @0000-003f |
| Double-tap lock, order | if the feature is off, show a dialog to enable it; else if API >= 28 and the accessibility service is connected, use the global lock action (8); else if device admin is active, lock now; else only log "Tried locking without being activated!" | `lb.n.onDoubleTap` @002b-00c4 |
| Lock API threshold | 28 | `ui.home.MDeviceAdminReceiver.<clinit>` @000c-000e (0x1c) |
| Pause/block suggestions | apps whose recent use is at least 10 minutes (1 minute in one mode), own app excluded, sorted | `ui.blockapp.BlockAppFragment.<clinit>` @0000-0010; `o()` @00b4-0127 |
| Background watcher | A foreground service that throws if usage-stats access is missing, polls the foreground app on its own thread (first poll after 5000 ms), and listens to the accessibility service's connection flags | `ui.inapptimereminder.BlockingAndReminderService.onCreate` @009e-00e7 (0x1388 = 5000) |
| Accessibility service | on connect it adds a flag (value 2) to its service info and publishes "connected = true" | `MinimalistPhoneAccessibilityService.onServiceConnected` @000d-002b |
| OEM list the watcher treats specially | ALCATEL, TCL, LGE, OPPO, HUAWEI, REALME, HONOR, TECNO, INFINIX, ZTE, GIONEE | `BlockingAndReminderService.onCreate` @003a-0054 |
| "Recently installed" input | each app keeps a first-seen time; the list threshold itself was not found in the paths read | `ui.model.ApplicationElement.firstSeenTime` (field) |
| Folders | a favorites folder concept exists (folder name per app) | `lb.k.b` case 1/0 @0048-008e |

## Used from other sources

| Name | Value | Source |
|---|---|---|
| Original package / version / SDK | com.qqlabs.minimalistlauncher, 1.22.2 (230), 23 to 36 | manifest |
| Favorite slots | 8 stored, 4 shown by default | olauncher Prefs |
| Calm-pause delay | 60 s (10-300 adjustable) | design |
| Pause durations offered | 15 min, 1 h, 1 d, 7 d, 30 d | design (30 days from the person's screenshots) |
| Removal delay | 60 s normal, 24 h in child mode | design |
| Guardian PIN session | 120 s; default PIN 1234 (prototype only) | design |
| Undo window | 10 s | design |
| Protection ring | 4 checks, 25 percent each, drawn with the original's ring geometry | design + code |

## Still estimated (looked for, not found in what was read)

| Name | Value |
|---|---|
| Swipe distance | 60 px |
| Long-press time | 0.6 s |
| "Recently installed" shown | up to 3 |
| Text-size scale per step | 0.85 / 1.0 / 1.2 / 1.4 |
| Block duration picker maximum (30 days) | from screenshots, not yet seen in code |
| Which path blocks use (usage-stats polling vs accessibility events) for each launch route | code shows both exist; per-route coverage needs a device |

Build note: the build no longer needs the blocked helper programs for winapi (its link list is declared in a local copy) and uses older compatible versions of a few libraries; see the local copies in the vendor folder.

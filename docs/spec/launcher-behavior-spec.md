# launcher-behavior-spec.md

Honest status: this session had **no device and no screenshots attached**. Facts come from (a) the person's screenshot list in the request ("SHOT-claim"), (b) the package's declared manifest ("MANIFEST"), (c) the open-source Olauncher where a comparison helps ("OLAUNCHER"). Nothing was decompiled. Screenshot filenames are placeholders to fill in when captures are made: `shots/<feature>-NN.png`.
Tags: OBSERVED / INFERRED / UNKNOWN. Anything not seen on a device or in the manifest is never OBSERVED.

## 1. Home
| Item | Spec | Tag | Shot |
|---|---|---|---|
| Purpose | Calm black screen, glance at time, open few apps | OBSERVED (SHOT-claim) | home-01.png |
| Elements | Large clock, date, battery ring, text-only favorites, phone + camera corners | OBSERVED (SHOT-claim) | home-01.png |
| Tap clock | Opens alarms (manifest declares SET_ALARM) | OBSERVED claim; permission OBSERVED | home-02.png |
| Swipe down | Opens notification shade (EXPAND_STATUS_BAR declared) | OBSERVED claim; permission OBSERVED | home-03.png |
| Clock formats | 4 patterns: H:mm, h:mm aa, H:mm:ss, h:mm:ss aa | OBSERVED in code (TimeFormatType) | — |
| Date formats | 7 types: default (English adds 1st/2nd/3rd/th), system, US day, US short, short, day only, ISO | OBSERVED in code (DateFormatType) | — |
| Battery ring | A percent 0-100, sweep 3.6 degrees per percent from the top, full circle at 100, moving spark while charging (lap = 20 s x percent / 100) | OBSERVED in code (CirclePortionView) | — |
| Ring colour thresholds, favorites limit, swipe distance | — | UNKNOWN | — |
| Double-tap lock | Feature off: dialog to enable. On: if Android 9+ (API 28) and the accessibility service is connected, uses its global lock action; else if device admin is active, locks directly; else only logs a warning | OBSERVED in code (lb.n.onDoubleTap, MDeviceAdminReceiver) | — |
| Edge cases | Landscape, 24h vs 12h, font scale, battery saver | UNKNOWN | — |
| **Ruwano change** | Ring replaced by a **protection-status indicator** (on / partly on / off, with reason). Phone, emergency, settings always reachable | design | — |

## 2. App list
| Item | Spec | Tag |
|---|---|---|
| Layout | Text list, search, alphabet scroller incl. an Arabic letter, "Recently installed" section | OBSERVED (SHOT-claim) |
| Order | UNKNOWN (assume alphabetical per script) | UNKNOWN |
| Recently-installed duration/count | UNKNOWN | UNKNOWN |
| Search | Prefix vs contains, Arabic normalization (alef/hamza, taa marbuta, diacritics), auto-launch on one match | UNKNOWN |
| Keyboard auto-open | Olauncher: on by default | OLAUNCHER; original UNKNOWN |
| 200+ apps performance | UNKNOWN | UNKNOWN |
| **Ruwano** | Search is contains + normalised Arabic/Latin; single match highlights but never auto-launches a paused/blocked app; child mode lists the allowlist only and **new installs stay hidden until a guardian approves** | design |

## 3. Long-press menu
Items (OBSERVED, SHOT-claim): time reminder toggle, favorites, block, rename, hide, folder, uninstall, app info.
| Action | Effect/persistence/undo | Tag |
|---|---|---|
| Favorite | UNKNOWN persistence; Olauncher stores slots in prefs | UNKNOWN |
| Hide | Moves app to a hidden list; the manifest has a Hidden-apps screen | INFERRED |
| Rename | Local label override (Olauncher: per package) | INFERRED |
| Uninstall | System uninstall prompt (REQUEST_DELETE_PACKAGES declared) | INFERRED |
| App info | System app-info page | INFERRED |
| Block | See §4 | — |
| Folder, time reminder toggle | UNKNOWN | UNKNOWN |
| **Ruwano** | Every action shows an "Undo" for 10 s (design); in child mode the menu is guardian-only for hide/unhide/uninstall | design |

## 4. Block
| Item | Spec | Tag |
|---|---|---|
| Duration picker up to 30 days | Claimed by the person | OBSERVED (SHOT-claim) |
| Screens | A block-setup activity and a "shown when blocked" activity exist | OBSERVED names, behaviour INFERRED |
| Mechanism | A foreground service that needs usage-stats access polls the foreground app (first poll 5 s after start); the accessibility service reports its connection; the overlay screen is shown by block activities | OBSERVED in code (BlockingAndReminderService.onCreate); per-route coverage UNKNOWN |
| Launch-path coverage | See `launch-path-coverage-matrix.md` | UNKNOWN |
| **Ruwano** | "Block" becomes a **calm pause**: soft screen, breathing text, how long it lasts, and to continue the guardian enters a PIN **or** waits a delay (default 60 s, configurable). Pause cannot be bypassed from list, notification, Recents or deep link | design |

## 5. Wellbeing features
| Feature | What we know | Tag |
|---|---|---|
| In-app time reminder (+ "precision mode") | Settings + permission activities and a background service exist | OBSERVED existence; rules UNKNOWN |
| Mindful launch delay | Claimed only by the request; no manifest evidence | UNKNOWN |
| Notification filter | Notification-listener service declared (needs special access) | OBSERVED service; rules UNKNOWN |
| Monochrome mode | Own activity + service; WRITE_SECURE_SETTINGS declared | OBSERVED; mechanism INFERRED |
| Block short videos | Section exists in settings (SHOT-claim); accessibility is the likely means | INFERRED |
| Blocking schedules | Own settings activity with intro screens | OBSERVED existence; rules UNKNOWN |
| Failure behaviour, OEM differences | UNKNOWN | UNKNOWN |

## 6. Default-home flow
| Item | Spec | Tag |
|---|---|---|
| Entry | MainActivity has HOME + LAUNCHER categories, so it can hold the Home role | OBSERVED |
| Setup screen | A dedicated "set default launcher" activity exists | OBSERVED name |
| Disabled aliases | Two activities (a fake home and a no-home launcher) ship disabled; enabling/disabling lets the app make Android re-ask which Home to use | OBSERVED existence; purpose INFERRED |
| "Just once", other launcher chosen, reboot/update | After an app update a receiver fires (MY_PACKAGE_REPLACED) — likely to remind the person to set it again | OBSERVED trigger; behaviour INFERRED; rest UNKNOWN |
| Not default | What it shows: UNKNOWN | UNKNOWN |
| **Ruwano** | Use the Home role request; if not default show the protection indicator as "not protecting" and a one-tap fix | design |

## 7. Settings
Sections (SHOT-claim, OBSERVED): time reminder, blocking schedules, notification filter, monochrome, short-video blocking, home screen, display, gestures, more. Separate About, payments and login activities exist (out of scope).
**Ruwano** adds: Child mode, PIN, pause length, delayed Exit, language (English/Arabic).

## 8. Resilience
| Item | Fact | Tag |
|---|---|---|
| Backup | `allowBackup=false`: settings are not restored by Android backup | OBSERVED |
| Boot | No boot receiver declared | OBSERVED |
| Battery optimisation | A dedicated "ignore battery optimisation" screen and the permission exist | OBSERVED |
| Force-stop, reboot, Samsung/Xiaomi behaviour, "Exit" path | UNKNOWN | UNKNOWN |
| **Ruwano "Exit"** | Delayed removal: request → visible countdown (default 24 h in child mode, 60 s otherwise) → can be cancelled; protection stays active during the countdown | design |

## 9. Cost, 10. Accessibility and i18n
24 h battery, RAM, cold/warm start, TalkBack labels, font scaling, Arabic names, mixed-script search, RTL: all **UNKNOWN** (need a device). The listing carries an Arabic letter in the scroller (SHOT-claim). Ruwano: every control has a spoken label; layout mirrors in Arabic; font scale up to 200%.

## Test matrix to run
Two physical devices from different OEMs (e.g. Samsung + Xiaomi), Android 11–15, English and Arabic; record per the matrix in `launch-path-coverage-matrix.md`.

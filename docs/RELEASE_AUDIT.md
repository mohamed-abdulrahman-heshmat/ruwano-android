# Release audit (2026-12-02, main @ fff85ad, 0.6.13)

Two council rounds (8 read-only reviews) plus a verification pass. Every item below was either checked in the code
by the lead reviewer ("verified") or confirmed by a second reviewer ("2nd"). Items marked "device" need a phone test
before the fix is designed. Paths are relative to `app/src/main/java/com/ruwano/launcher/` unless they start with a
top-level folder.

Status column: `[ ]` open, `[x]` fixed, `[-]` won't fix (reason given).

## Status after the fixes (branch `fix/release-audit`, 0.6.14, versionCode 22)

Fixed in code or docs and checked by ktlint, detekt, Android lint and the unit tests. **Nothing below was tested on a
phone.** Every `[x]` that changes runtime behaviour still needs the phone test in B10.

- Partly done:
  - B3: disclosure dialog, Play declaration text and privacy wording are done. Still open on a phone: does
    `scrollDeltaY` arrive with `canRetrieveWindowContent="false"`? (`store/play-console-answers.md`, section 2).
  - D3: done in part (see the row).
- Won't fix now, with the reason:
  - B4: device owner stays strict in Self-lock too. It is set only by an adult with adb, and "Finish turning off"
    releases it. The Play answers disclose it and name the fallback: limit it to Guardian mode if review objects.
  - B7: the accessibility overlay for the cover stays. It is disclosed in the Play answers, and
    `CoverHost.ACCESSIBILITY_COVERS_FROM` turns it off if review objects.
  - R9: deferred to after launch. A safe fix needs a phone that switches between Wi-Fi and mobile data; today a
    failed resolver address rests and is tried again later, so the filter recovers, only more slowly.
  - D6: `BootReceiver` stays as it is. It acts only on `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`, which only Android can send, and the
    receiver ignores every other action. Changing it would put the after-boot start at risk with no phone test.
  - D7: toolchain upgrade. It is not a launch risk, and it waits for its own branch.
- Needs a phone before a fix is designed: G7, G11, G16, G18. G6 is disclosed in the Guardian text; a phone test
  decides whether more is needed.
- Owner: B9 (keys, listing, closed test), B10 (release build on a phone), the public privacy policy address.
- Still open, lower priority: U14, U15, U22-U25, F2-F4, F6-F8, F10, F12, D8.

## P0. Play blockers (the release cannot be submitted)

| ID | Item | Evidence | Fix |
|---|---|---|---|
| B1 [x] | Privacy policy is a 0.6.8 draft and still describes the removed DNS for Family check (`dnsforfamily.com`) and "Your list". Owner name, email, date and URL are NEEDS OWNER. (verified) | `store/privacy-policy.md:3-4,29,93` | Rewrite from the code: one recipient (Cloudflare DoH). Add the scroll service, quiet notifications, per-mode VPN wording. Owner fills name, email, URL. |
| B2 [x] | Other Play docs describe the removed online check and disagree with each other (Data safety "Collected: No" vs "Yes"). | `store/network-requests.md:12,18,48`, `store/play-console-answers.md:53,56`, `docs/play-console.md:21-26`, `go-live-checklist.md:58` | One source of truth. Remove DNS for Family. Data safety: web browsing (domain names) sent to Cloudflare, not stored by Ruwano. |
| B3 [x] | `CoverScrollService` (second accessibility service) has no prominent disclosure dialog, is missing from the Play declaration and video, and holds `canRetrieveWindowContent="true"` while the texts say "It cannot read the screen". (3 reviewers) | `res/xml/cover_scroll.xml:8`, `ui/launcher/CoverApps.kt:173-186`, `res/values/strings.xml:183,186,321` | DisclosureDialog with Continue before the Accessibility screen. Device: test whether scroll deltas arrive without the flag; drop it if so, else "does not read" and declare it. Add to declaration and video. |
| B4 [-] | Device-owner `harden()` blocks uninstall, Force stop, safe mode and forces Home in Self-lock too. Play Malware policy: "blocking removal by the user". (verified) | `data/DeviceProtection.kt:61-87`, called at `ui/ProtectionViewModel.kt:149` | Apply uninstall block, APPS_CONTROL and SAFE_BOOT only in Guardian mode. Document device owner in the store docs. |
| B5 [x] | "The VPN can always be disconnected" is false in Guardian mode and under device owner. | `store/play-console-answers.md:42,132`, `store/privacy-policy.md:~68`, `data/DeviceProtection.kt:86-108`, `data/StrongLayer.kt:523` | Per-mode wording everywhere (policy, declaration, in-app). |
| B6 [x] | Settings Guard disclosure and declaration still claim it covers in-app browser tabs (removed in e2e3136) and say "receives only". | `res/values/strings.xml:191-192`, `store/play-console-answers.md:77,83` | Remove the tab claim; "uses only". Resubmit the declaration. |
| B7 [-] | Accessibility overlay used to get past Android 12+'s 80% overlay opacity cap. Policy: must not work around platform security controls. | `data/screen/CoverHost.kt:9-13,36-39`, `data/screen/CoverWindows.kt:57` | First submission: disable (80% covers). Revisit after approval. |
| B8 [x] | Test-key guard reads typed task names; `gradlew bR` or an IDE task can make a "-TEST-ONLY" bundle, and Play would register the test key as upload key. (verified) | `app/build.gradle.kts:171` | Check the task graph (`gradle.taskGraph.whenReady`). |
| B9 [ ] | Owner tasks: upload key and `RUWANO_UPLOAD_*`, signed AAB, store listing text and graphics (512 icon, feature graphic, screenshots), Health apps declaration, closed test (12 testers x 14 days for new personal accounts), confirm account type. | `store/play-console-answers.md:22,131,175,195,205` | Owner. |
| B10 [ ] | R8 release build not phone-tested since 0.6.8 (YuNet, face judge, scroll service, quiet notifications, counter added). | `KNOWN_ISSUES.md` section 1 | Install test-only release on arm64 (Android 9 and 14+); run filter, guard, watcher, cover, quiet notifications. |
| B11 [x] | CI `release` job has no `needs: build`. | `.github/workflows/build.yml:58-96` | Add `needs: build`. |

## P1. Guardian bypasses and protection gaps

| ID | Item | Evidence | Fix |
|---|---|---|---|
| G1 [x] | Any `android.settings.*` intent from MainActivity grants SystemScreenPass (whole Settings app for 120 s, past hide/pause/limit/approval). PIN-free triggers: Step away "Settings", Quiet notifications Continue, Help buttons. (verified, 3 reviewers) | `MainActivity.kt:37-42`, `LauncherScreen.kt:349`, `ui/launcher/SettingsPage.kt:131-139`, `ui/launcher/InfoPages.kt:89-107` | Allowlist of permission-step actions (no ACTION_SETTINGS). In Guardian mode grant only while the Protection session is unlocked. Step away Settings uses the normal open decision. Pure `SystemPass.grants(action, mode, pinOpen)` + test. |
| G2 [x] | Accessibility GuardPass (3 min) is not revoked on Home or resume; only UsageAccess is. (verified) | `ui/ProtectionViewModel.kt:638-641` | Revoke Accessibility in `onHome()` and on resume too. |
| G3 [x] | Usage-access pass is revoked at once when Protection composes (ON_RESUME replays), so the Guardian "enter PIN" path loops back to the not-available page. | `ui/protection/ProtectionScreens.kt:774-777`, `ui/RootRouter.kt:105-118` | Skip the first ON_RESUME. Device: confirm. |
| G4 [x] | Other users, Guest, Private Space, work profile escape everything. | `data/DeviceProtection.kt:61-87`, `core/StrongLayerPolicy.kt:66-72` | Device owner: DISALLOW_ADD_USER, USER_SWITCH, ADD_MANAGED_PROFILE, ADD_PRIVATE_PROFILE, CONFIG_DATE_TIME, CONFIG_PRIVATE_DNS, DEBUGGING_FEATURES (clear in release()). Non-owner: guard UserSettings / private space screens. Disclose. |
| G5 [x] | Gate ignores a detected DNS bypass; DoH host list is short; FilterCheck runs only while Ruwano is in front. | `core/AccessPolicy.kt:21-23`, `core/DnsRules.kt:63-67`, `ui/RootRouter.kt:74-83` | `Gate.healthy(dnsWanted, vpnRunning, lookups)` closes on `lookups == false` in Guardian mode. Extend DoH list. Run FilterCheck from the watcher/worker. Routing public resolver IPs was reverted on purpose (CHANGELOG:103). |
| G6 [ ] | SubSettings: on AOSP-like phones Accessibility/VPN/Private DNS pages opened from Settings home are not matched. Known, not disclosed to guardians. | `core/StrongLayerPolicy.kt:66-72,108-113`, `OWNER_DECISIONS.md:34` | Disclose in guardian disclosure and Help. Device: Pixel test; consider window title. |
| G7 [ ] | Force stop removes the accessibility services for good (AOSP), nothing restores or reports it when only device admin is active. (device) | `data/StrongLayer.kt:99-113`, `data/VpnController.kt:101-116` | Guardian: guard off = gate closed + persistent alert from ProtectionStarter/CheckpointWorker. Guard the App info page of Ruwano. |
| G8 [x] | Admin disable / safe mode leave no durable record. | `data/RuwanoAdminReceiver.kt:14-16`, `data/ProtectionHealth.kt` | Persist `adminOffAt`, show on Protection, health reason. Safe-mode line in guardian limits text. |
| G9 [x] | Eligible Guardian removal cannot be cancelled even with the PIN; anyone can Finish later via Forgot PIN; mode switch refused forever. (verified, 3 reviewers) | `core/LockEngine.kt:180,229-242`, `ui/protection/ProtectionScreens.kt:340-347`, `ui/ProtectionViewModel.kt:449,562` | `cancelRemoval(pin)`; show Keep protection on to the guardian. Test. |
| G10 [x] | Step away is enforced only on Ruwano's home; apps open from Recents/notifications. Text promises only Phone, Camera, Settings. | `LauncherScreen.kt:343`, `res/values/strings.xml:149` | Paused-like verdict in ForegroundPolicy while the break runs. Test. |
| G11 [ ] | Picture-in-picture keeps a paused/limited app playing; PiP time not counted. | `data/StrongLayer.kt:334-345`, `data/UsageToday.kt:101-105` | Device: PAUSED-without-STOPPED heuristic; count it; relaunch to exit PiP. |
| G12 [x] | Time zone change starts a new day: daily limits reset. | `data/UsageToday.kt:37-51`, manifest TimeSetReceiver | Listen to TIMEZONE_CHANGED; record the offset change in CalendarMark. Test. |
| G13 [x] | Self-lock: disable/enable or reinstall an app clears hide, pause, limits (`prune`). (verified) | `core/AppPrefs.kt:267-276`, `LauncherScreen.kt:232-239` | Prune only favorites, seen, allowed. Keep restrictions. Update tests. |
| G14 [x] | A later confirmation turns an earlier missed or date-back wait into Confirmed. (verified) | `data/LooseningConfirm.kt:24-35` | Confirmed only if `dueAt <= confirmedAt <= dueAt + WINDOW`; clear on new wait; settleAll in CheckpointWorker. Test. |
| G15 [x] | Unlisted user apps (no launcher activity) are never closed in Guardian mode. | `core/StrongLayerPolicy.kt:42` | Guardian: unlisted non-system package = NotAvailable (allowlist IME, permission controller). Test. |
| G16 [ ] | Cover: FLAG_SECURE windows (incognito tabs) capture black, nothing is covered. | `data/screen/ScreenCoverService.kt:959-968` | Chosen app + near-black frame for N ms: cover whole screen or notice. |
| G17 [x] | Cover: FrontApp and loop timing use wall clock; setting the date back freezes front-app tracking and the loop. (verified) | `data/screen/FrontApp.kt:53,62,87,108-126`, `data/screen/ScreenCoverService.kt:208,220,762`, `data/screen/PeopleModels.kt:366-420` | elapsedRealtime for every interval; reset FrontApp on a backward jump. |
| G18 [ ] | Cover: PiP / split screen over Home or another app is not covered. | `data/screen/ScreenCoverService.kt:731`, `data/screen/OwnScreens.kt` | Use the guard's windows (isInPictureInPictureMode, bounds). |
| G19 [x] | Journal lock turns off without the phone lock (counter lock does it right). (verified) | `ui/protection/ProtectionScreens.kt:614-619` | `rememberPhoneLockGate` like CounterLockRow. |
| G20 [x] | Unlocked journal stays open after Recents/screen off; Home discards the typed entry. | `LauncherScreen.kt:444,471`, `ui/launcher/JournalPage.kt:139-150` | On ON_STOP close the journal; save draft on dispose. |
| G21 [x] | Guardian one-tap: filter off, watcher off, remove from approved, quiet notifications off. | `ui/protection/ProtectionScreens.kt:853,964-967`, `ui/launcher/AppDialogs.kt:297`, `ui/launcher/SettingsPage.kt:147-151` | Confirm dialogs. |

## P2. Crashes, data loss, reliability

| ID | Item | Evidence | Fix |
|---|---|---|---|
| R1 [x] | QuietNotificationService runs `loadApps` and LockEngine load on the main thread with no try; a throw kills launcher + VPN + guard. (verified) | `data/QuietNotificationService.kt:25-41` | Single background executor + runCatching; catalog only. |
| R2 [x] | `CoverWindows.small()` catches RuntimeException only; OutOfMemoryError on main kills the process. (verified) | `data/screen/CoverWindows.kt:161-182`, `CoverBlur.kt:27` | Catch Throwable/OOM, plain fill. |
| R3 [x] | stopService racing a pending startForegroundService crashes ("did not then call startForeground"). | `data/StrongLayer.kt:155-166`, `data/VpnController.kt:27-52` | One executor for start/stop, or stop via ACTION_STOP through the service. |
| R4 [x] | VPN `handle()` parsing and reply outside the try; watcher fallback startActivity unguarded. | `data/RuwanoVpnService.kt:175-191`, `data/StrongLayer.kt:387-391` | Catch-all. |
| R5 [x] | Cover `begin()` stops before startForeground on failure: crash. | `data/screen/ScreenCoverService.kt:240-253` | Retry startForeground before stopSelf. |
| R6 [x] | `releaseProtection` not crash-safe; partial run leaves dnsEnabled with wanted=false forever. | `ui/ProtectionViewModel.kt:570-583`, `data/DeviceProtection.kt:116-137` | Catch per step; one source of truth for wanted. |
| R7 [x] | Journal: no fsync before rename; transient Keystore error marks the journal unreadable for the whole process and new entries vanish silently. (verified) | `data/JournalStore.kt:55-85` | AtomicFile (+.bak fallback); retry load on Keystore errors; show save failures. |
| R8 [x] | DoH: any non-200 rests the address for 15 s; a repeated malformed query takes the phone's DNS down. (verified) | `core/DohClient.kt:89-123` | 4xx fails only that query; rest only on connect/TLS/timeout/5xx; validate opcode and counts. Test. |
| R9 [-] | DoH: no recovery on network change; all addresses resting means instant failures. | `core/DohClient.kt:77` | Try the oldest-failed address; clear on default-network change. |
| R10 [x] | FilterCheck counts any UnknownHostException (timeouts too) as bypass; flag never expires. | `data/FilterCheck.kt:27-30` | Only EAI_NODATA/NONAME; retry once; expire. |
| R11 [x] | CoverSettingsStore read-modify-write without a lock; per-package threads lose suggested apps. | `data/screen/CoverSettingsStore.kt:35-80`, `data/AppCatalog.kt:61-76` | @Synchronized; single executor. |
| R12 [x] | Corrupt `ruwano_lock.xml` reads as first run: Guardian phone back to setup. | `data/AndroidLockSupport.kt:42-47` | Second "setup done" marker in another file. |
| R13 [x] | `AppPrefsStore.init` sets appContext before decoding; a parallel caller reads defaults. | `data/AppPrefsStore.kt:29-35` | Assign last. |
| R14 [x] | NTP/NITZ corrections recorded as manual date jumps; limit day boundary shifts. | `data/CalendarTime.kt:77-91` | AUTO_TIME on: treat as set right. |
| R15 [x] | Cover failures are silent (model load, acquireLatestImage, copyPixelsFromBuffer, overlay revoked) while capture keeps burning battery. | `data/screen/PeopleDetector.kt:36-82`, `ScreenCoverService.kt:960-971` | Count failures; past a threshold notify and stop. |
| R16 [x] | `copyPixelsFromBuffer` assumes rowStride*h bytes; fails every frame on some OEMs. | `ScreenCoverService.kt:963-966` | Row-by-row copy when short. |
| R17 [x] | Native leak when a look starts after close. | `PeopleDetector.kt:287-291`, `LookRunner.kt:33-61` | `closed` flag. |
| R18 [x] | VPN shutdown from two threads; stale status after stop; pool refilled after close. | `data/RuwanoVpnService.kt:300-360`, `core/DohClient.kt:138-182` | @Synchronized shutdown; closed flag. |
| R19 [x] | `keepEssentials` marks done on failure. | `data/AppPrefsStore.kt:56-59` | No-op and no flag for an empty set. Test. |
| R20 [x] | PinHasher trusts stored iteration count (hang under lock). | `core/PinHasher.kt:56,68` | Reject outside 10k..1M. |
| R21 [x] | UnhideWaits first load and mutations unsynchronized. | `data/UnhideWaits.kt:26-44` | Synchronize. |

## P3. Logic and UX bugs

| ID | Item | Evidence | Fix |
|---|---|---|---|
| U1 [x] | Relapse with fewer than 10 days leaves a permanent deficit (worse than a reversal). (verified) | `core/AppPrefs.kt:204-215` | `maxOf(days, ...)`; recovering() matches and ignores a future start. Tests for 1..10. |
| U2 [x] | "Change the start day" preselects today: confirming without a change resets the count to 0. Relapse is one tap. DST offset taken at UTC midnight. No year range. (verified) | `ui/launcher/SupportPages.kt:176-198,236-258` | Preselect counterStart; confirm when the new start is later; confirm Relapse; offset at local midnight; yearRange. |
| U3 [x] | "Finish turning off" ends protection in one tap. (verified) | `ui/protection/ProtectionScreens.kt:345` | Route through the confirm dialog. |
| U4 [x] | Recap never shows a save failure. | `ui/setup/SetupScreens.kt:204-238` | SaveFailedNote. |
| U5 [x] | Test to "Protect yourself with waits" switches at once with no delay choice (48 h kept). | `ui/protection/ProtectionScreens.kt:591-595` | Recap/DelayChoice step. |
| U6 [x] | BlockedActivity tells Self-lock users they can show a hidden app now (it waits 90 min). | `BlockedActivity.kt:153` | Self-lock string. |
| U7 [x] | gate_closed points to a filter control that no longer exists; disagrees with the guardian text. | `ui/launcher/AppDialogs.kt:80-86` | Fix text; add a "Turn on the filter" button. |
| U8 [x] | Lockout during a PIN session: Change PIN / Turn off silently go Home. | `ui/ProtectionViewModel.kt:270-275,544` | Disable or show the lock message. |
| U9 [x] | Lockout shows raw seconds ("30720 seconds"). | `ui/protection/ProtectionScreens.kt:140` | durationText above 60 s. |
| U10 [x] | 7/30-day pause and Hide apply on tap; Test mode cannot end a pause. | `ui/launcher/AppDialogs.kt:188-212` | Confirm long pauses and hide; Resume in Test. |
| U11 [x] | Protection request lost while the VM is loading. | `ui/RootRouter.kt:97-103` | Consume only when route is Launcher. |
| U12 [x] | Forgot PIN page ignores Eligible; `done()` brings ForgotPin back after Home. | `ui/protection/ProtectionScreens.kt:197-243`, `ui/ProtectionViewModel.kt:284-288,463` | Handle Eligible; keep Launcher after leaving. |
| U13 [x] | `keepProtection()` ignores StoreFailed. | `ui/ProtectionViewModel.kt:553-560` | Handle like cancelRemoval. |
| U14 [ ] | Cover apps: pending removals not shown; stale `pendingAt`; keep-one toast while starting. | `ui/launcher/CoverApps.kt:248-258,340`, `ui/launcher/SettingsPage.kt:304` | Show upcoming state; key on refresh. |
| U15 [ ] | Dialog/step state in `remember`; phone-lock gate loses its action on API < 30 after recreation. | SupportPages, AppDialogs, AppPages, SettingsPage, `ui/launcher/JournalLock.kt:103` | rememberSaveable; saveable gate intent. |
| U16 [x] | Copy contradicts behaviour: setup_child_desc and away_body promise Phone/Camera/Settings; AR uses Latin "Ruwano"/"Android" in two lock hints; "Switch to on my own" casing; "cover page" does not exist; stale AppInfo comment. | `res/values*/strings.xml` | Align copy EN and AR. |
| U17 [x] | Countdowns that do not tick; clock text only shrinks. | `BlockedActivity.kt:154-160`, `ui/launcher/SettingsPage.kt:186,496-504`, `LauncherScreen.kt:808-822` | produceState ticker; key the remember. |
| U18 [x] | Quiet notifications: exempt essentials (stale since 2026-11-25), ignore used-up limits and step away. | `core/NotificationQuiet.kt:23-25` | Feed AccessPolicy for essentials; add limit and step-away inputs. Test. |
| U19 [x] | `assets/adult_sites.txt` is never read. (verified) | `app/src/main/assets/adult_sites.txt` | Load into DnsRules or delete. |
| U20 [x] | Lock-screen notifications show app labels with no public version. | `data/Diagnostics.kt:270-283`, `data/UsageToday.kt:132-137` | setPublicVersion like DailyReminderWorker. |
| U21 [x] | Old daily-reminder flag keeps posting until Support is opened. | `data/DailyReminderWorker.kt:24-26` | Migrate the flag in AppPrefsStore.init. |
| U22 [ ] | Cover: whole-screen explicit cover lapses after 4 s because the checks classify the cover itself; loops covered/visible. | `data/screen/PeopleModels.kt:198-221,449-453`, `core/CoverRules.kt:303` | Skip checkAdult while whole-covered; lapse on app change/scroll, not time. |
| U23 [ ] | Cover: covered faces expire at HOLD_MS when anything else moves; overlapping covers double-counted in hidden(). | `core/CoverRules.kt:88-95,304` | Expire on ring change only; union area. Tests. |
| U24 [ ] | Cover: scroll feed keyed by package moves every cover on nested scrolls; dy == -1 counted; frame age ignored. | `data/screen/CoverScrollService.kt:43-53`, `ScreenCoverService.kt:549-588` | Agree with pixels; ignore -1; use image.timestamp. |
| U25 [ ] | Cover: rotation keeps stale frames briefly; resize before setSurface. | `ScreenCoverService.kt:292-328` | Surface first; clear held. |
| U26 [x] | Cover layout params rely on defaults (Gravity.START, fit insets, cutout mode). | `data/screen/CoverWindows.kt:99-112` | TOP\|LEFT, setFitInsetsTypes(0), cutout ALWAYS. |

## P4. Performance and battery

| ID | Item | Evidence | Fix |
|---|---|---|---|
| F1 [x] | Three ORT sessions x 4 threads with spinning on, plus MediaPipe and LiteRT. (verified) | `data/screen/PeopleModels.kt:54`, `FaceNet.kt:33`, `FaceJudgeModel.kt:31` | `session.intra_op.allow_spinning=0`; 1-2 threads or a global pool. |
| F2 [ ] | Redundant full looks with FaceNet (turns ignores YuNet). | `data/screen/PeopleDetector.kt:90`, `core/CoverPacing.kt:20-30` | turns = 1 (+ person tiles). |
| F3 [ ] | 8 Hz acquire poll and frame copies on non-chosen screens; FrontApp 4 binder calls/s. | `ScreenCoverService.kt:200-222,719-722,1098` | OnImageAvailableListener; hold instead of copy. |
| F4 [ ] | CLIP load failure keeps the loop busy. | `PeopleModels.kt:306-335` | Skip non-face areas when CLIP failed. (CLIP was replaced on 2026-12-23; the row stands for the larger judge.) |
| F5 [x] | ORT copies the 94 MB model (comment claims it does not); LMK risk on 3-4 GB phones. | `PeopleModels.kt:46-60` | ORT format + use_ort_model_bytes_directly, or fix the comment. |
| F6 [ ] | ML runs in the launcher process. | manifest (no `android:process`) | Later: `:cover` process with IPC. |
| F7 [ ] | 125 MB models in every install; native libs extracted at install (`useLegacyPackaging`). | `app/build.gradle.kts:106-116` | Later: Play Asset Delivery. |
| F8 [ ] | Main-thread work: AppCatalog receiver, settle loop, Application.onCreate migration, PM calls in composition. | `data/AppCatalog.kt:49-97`, `LauncherScreen.kt:225-230`, `RuwanoApp.kt:37` | goAsync + executor; Dispatchers.IO. Fix the RECEIVER_EXPORTED comment. |
| F9 [x] | Cover-strength slider writes prefs on every drag event. | `ui/launcher/SettingsPage.kt:405-407`, `CoverSettingsStore.kt:35-40` | Write on change finished; equality check. |
| F10 [ ] | DoH cache replays original TTL; ignores DO/CD; keeps first querier's name case. | `core/DohClient.kt:65-67,160-172` | Reduce TTL; key DO/CD; copy question. |
| F11 [x] | Scroll service receives every scroll event while the cover is off. | `data/screen/CoverScrollService.kt` | eventTypes = 0 while off. |
| F12 [ ] | AppIcon scans the catalog per row; preload on removed package. | `ui/AppIcon.kt:44-48`, `AppIconCache.kt:69-95` | Pass label; skip preload. |

## P5. Accessibility

| ID | Item | Evidence | Fix |
|---|---|---|---|
| A1 [x] | Segments 44 dp, no selectableGroup. | `ui/Components.kt:281-311` | 48 dp + selectableGroup. |
| A2 [x] | Missing roles/headings: MenuRow, journal rows, Privacy/Help titles, setup radios, PausedCover touch-eater, journal field label. | `ui/launcher/LauncherPages.kt:65`, `JournalPage.kt:108,166`, `InfoPages.kt:37-79`, `ui/setup/SetupScreens.kt:90-146`, `AppDialogs.kt:55-58` | Role, heading(), selectableGroup, clearAndSetSemantics, label. |

## P6. Docs and tooling

| ID | Item | Fix |
|---|---|---|
| D1 [x] | Versions out of sync (0.6.13/21 vs docs 0.6.12/0.6.14). | Bump to 0.6.14/22, align CHANGELOG and RELEASE_STEPS. |
| D2 [x] | No in-app open-source licenses page (Apache-2.0 models, CC BY 4.0 FairFace, MIT, OFL font). | Licenses page. |
| D3 [ ] | Stale README / go-live checklist ("phone/camera always reachable", "Device Owner not built"). | Update. |
| D4 [x] | No CI check for 16 KB alignment. | `zipalign -c -P 16` on the bundle-built APK. |
| D5 [x] | Protection notice uses a system icon. | App small icon. |
| D6 [-] | BootReceiver exported without permission. | Optional `exported="false"`. |
| D7 [-] | Toolchain and libraries old (Kotlin 2.0.21, Compose BOM 2024.10.01, lifecycle 2.8.7). | After launch. |
| D8 [ ] | Do NOT set `isMonitoringTool`; listing says "filter/restrict", never "monitor". | Listing wording. |

## Checked and not a problem (kept for the record)

- 16 KB pages: every arm64 `.so` in the release APK has LOAD alignment 16384 (checked with a script). armeabi-v7a is exempt.
- Debug keystore in the repo: intended (`build.gradle.kts:47-53`); release refuses it; the repo is private.
- `BIOMETRIC_WEAK | DEVICE_CREDENTIAL` for journal and counter: the same factors that unlock the phone, by design.
- In-call detection by package name: needs an essential system app, so a downloaded "dialer" never passes.
- Codec dropping unknown limit values: the offered list never changed.
- "Looser limit tomorrow" on the guarded clock: errs strict.
- Lost-clock forward jump: documented in KNOWN_ISSUES.
- Work profile not listed: out of scope per PRODUCT.md (escape covered by G4).
- 1 Hz watcher poll: accepted design.
- A signed release can be built locally; only the upload key is missing.
- Done right (keep): PIN hashing and lockout, guarded clock, LockEngine durability, DoH TLS and parsing, packet parsing bounds,
  backup exclusion, journal AES-GCM, immutable PendingIntents, exported components, MediaProjection order on 14+, R8 keep
  rules, telemetry check, EN/AR string parity and plurals.

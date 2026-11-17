# Final pre-release audit (0.6.8, 2026-11-17)

Scope: the whole app (84 Kotlin files, about 14,300 lines), its manifest, build, resources and store documents,
before the first store release. Method: reading the code (core logic, services, screens), Android lint and the
unit tests, a 16 KB page check of every native library in the release APK, and runs of the release build on the
owner's phone (Android 9), an Android 14 emulator and an Android 16 emulator with 16 KB memory pages.

**Fixed:** the Language row did nothing on Android 13+ (no `localeConfig`); library texts in ~80 unused languages;
an out-of-memory error in the cover loop could end the whole process; journal disk and Keystore work on the main
thread; the app picker's insets; plural forms for "and N more"; "80%" read as a format code; the VPN lock after
consent (device owner); dead code; the in-app privacy page (it left out the screen cover and the online check);
the turn-off confirmation and a help answer that named 48 hours for every Self-lock wait. Details in CHANGELOG.md,
0.6.8, "Final pre-release audit".

**Checked, fine:** 16 KB pages (all arm64 libraries aligned 0x4000; models load and run on Android 16 / 16 KB),
manifest (explicit `exported`, BIND_* permissions, no backup, HTTPS only, FGS types and special-use subtypes),
immutable PendingIntents, logs without names, PIN hashing and lockout, journal encryption, FLAG_SECURE on PIN and
journal screens, no secrets in the repository (the old SEC-1 token is no longer in the remote URL), complete
English and Arabic strings, upgrade from 0.6.2, screen sharing across lock and unlock on Android 16, opaque
guard-drawn covers on Android 16, a daily limit kept across an app update.

**Left for the owner (cannot be done in code):** see `go-live-checklist.md` — upload key and Play App Signing,
building the bundle, the hosted privacy policy URL, Data safety, the Accessibility, VPN and special-use
foreground service declarations with their videos, and the store listing. Known limits are in
`store/OWNER_DECISIONS.md`.

---

# Ruwano audit report (2026-11-11)

Scope: the `main` branch at a64ed66, checked against `USABILITY_FINDINGS.md` (P1 to P11) plus my own review.
Branch: `fix/usability-audit-2026-11-11`.

**How this was checked:** the code was read and the app was built in GitHub Actions. No device or emulator was available
in this session, so on-device behavior is unverified. Each item gives manual test steps. I could not reach the live
Android documentation from this session (the fetch tool failed). Platform claims below come from the Android API
reference as I know it (API 36) and are marked *(docs, not re-fetched)*. Re-check them before release.

## Architecture (10 lines)

1. A single module, `:app`, written in Kotlin and Jetpack Compose (Material3). minSdk 26, target/compile 36. R8 is off (`isMinifyEnabled = false`).
2. `MainActivity` is the HOME/LAUNCHER activity and hosts `RootRouter`, which switches between Setup, Launcher, PinPrompt, Protection and ApprovedApps through `ProtectionViewModel`.
3. `core/` holds pure, unit-tested logic: `AccessPolicy` (open/pause/hide/gate), `LockEngine` (PIN, mode, 48 h removal wait), `ProtectionHealth`, `SetupFlow`, the DNS packet code, and `AppListModel` (sorting and search).
4. `data/` holds the Android adapters: `AppCatalog` (the app list as a StateFlow), `AppPrefsStore`, `LockEngineProvider` (SharedPreferences), `DeviceProtection` (device admin), `RuwanoVpnService` (local DNS-over-TLS filter to Cloudflare for Families), and `StrongLayer` (optional app watcher and Settings guard).
5. App watcher: a `ForegroundWatcherService` reads the foreground package through UsageStats and covers blocked apps with an overlay.
6. Settings guard: an `AccessibilityService` (`SettingsGuardService`) sends the phone Home from guarded settings screens and from blocked apps.
7. Guardian mode: the child sees only the essentials (phone, camera, Settings) plus apps on the allowlist. A "gate" closes non-essential apps while the DNS filter is down.
8. Persistence: plain SharedPreferences. `AppPrefsCodec` stores key=value lines, the lock state is stored as its own codec, and the PIN is hashed with PBKDF2 (`PinHasher`).
9. CI (`.github/workflows/build.yml`): unit tests, `assembleDebug`, the APK uploaded as an artifact, then emulator tests (non-blocking). A release job builds the AAB and needs signing secrets.
10. Strings exist in `values/` (English) and `values-ar/` (Arabic).

## Baseline (before changes)

- CI on main (a64ed66): `testDebugUnitTest` and `assembleDebug` pass and the debug APK is produced. The `release` job fails because the upload-signing secrets are not set (expected, not a code defect). The emulator test step had never run: it was missing `script:` (now non-blocking).
- Lint was not run in CI (no lint step), so there is no baseline count.

## Critical

| ID | Item | Where | Root cause | Fix |
|---|---|---|---|---|
| P1 | Crash on "Allow usage access" / "Allow display over other apps" | `ui/protection/ProtectionScreens.kt:298-299,318`, `ui/RootRouter.kt:64` | `context.startActivity(...)` with no `try/catch`. `ACTION_USAGE_ACCESS_SETTINGS` with a `package:` URI, and `ACTION_MANAGE_OVERLAY_PERMISSION`, may have no handler on OEM, low-end or Android Go phones *(docs: "In some cases, a matching Activity may not exist")*. On Android 10+ Go (low-RAM) devices the overlay permission cannot be granted at all *(docs, not re-fetched)*. The uncaught `ActivityNotFoundException` kills the launcher process. | `SystemScreens.open()` tries a list of intents (with package data, then without, then app details) and returns false so the UI shows a message. The app watcher is marked "not available on this phone" on low-RAM devices, and the Settings guard is offered instead. The same helper is used for the device-admin and accessibility buttons. |
| P2 | A paused or unapproved app opens through another app (WhatsApp → Meta → Play Store) | `data/StrongLayer.kt`, `LauncherScreen.kt open()` | The block is enforced only on the launcher's own tap path. Intents from other apps go straight to the target app. Only the opt-in watcher or guard can intercept them, and both were off. Android gives a normal app (not Device Owner) no way to veto another app's `startActivity` *(docs, not re-fetched)*. | (a) Honest status: in Guardian mode, when both the watcher and the guard are off, Protection, Ready and Status show "Apps can still be opened from inside other apps" with a one-tap fix. The status ring no longer goes fully green. (b) The Settings guard already blocks unapproved and paused apps on window change, so turning it on closes this route. (c) Full enforcement without an opt-in service needs Device Owner (`setPackagesSuspended` / `setApplicationHidden`): not added, see the decisions section. |
| P3 | Install from unknown sources not controlled | (none existed) | `DISALLOW_INSTALL_UNKNOWN_SOURCES(_GLOBALLY)` can be set only by Device Owner or Profile Owner *(docs, not re-fetched)*. Device admin cannot. Ruwano also cannot read another app's "install unknown apps" app-op without `GET_APP_OPS_STATS` (a system permission). | The Settings guard now also covers the "Install unknown apps" settings screens and the system package installer's install screens (never the uninstall screen). A new status line, "Apps from outside Play Store", appears in Ready and Protection: "Blocked by Settings guard" or "Not blocked, turn on Settings guard". Apps installed by any route stay hidden in Guardian mode until approved (already true: `AccessPolicy` hides non-allowlisted apps). The Approved apps list marks newly found apps with "New". The real system-level block (`DISALLOW_INSTALL_UNKNOWN_SOURCES`) is now applied whenever Ruwano is device owner in Guardian mode. |
| SEC-1 | GitHub personal access token embedded in a local clone's git remote URL (`C:\Users\moham\ruwano-android`, `origin`) | local machine, not this repo | — | **Rotate that token now** and remove it from the remote URL. It is not in the repo. |

## High

| ID | Item | Where | Root cause | Fix |
|---|---|---|---|---|
| P5 | The DNS filter shows ✓ without anyone switching it on | `LauncherScreen.kt:273`, `core/AppPrefs.kt` (`dnsEnabled = true`) | The Ready item showed the *preference* (on by default), not whether the filter is actually running: a fake checkmark. | `dnsEnabled` now defaults to false for new installs. Existing installs keep their saved value, and the stored format is unchanged. Ready, Settings and Status show the real tunnel state with a clear switch. The Guardian gate (`AccessPolicy` GateClosed) applies only when the guardian turned DNS on (`Gate.healthy`). Otherwise an opt-in feature would silently close every app. Health ignores the VPN when DNS is off. |
| P4 | "The app wasn't installed" while it did install | system installer (Files by Google) | Not reproducible without a device. Most likely: (1) earlier builds were signed with a different random debug key, so updates really failed (fixed earlier by pinning `app/debug.keystore`, which this branch keeps); (2) when the APK *replaces the running default HOME app*, Android kills and restarts the launcher during the session, and the installer's UI reports failure even though the package committed. Device admin does not block updates. Nothing in the manifest (applicationId `com.ruwano.launcher`, versionCode 2, no `testOnly`) explains a false failure. | Outside the code. Documented in the README test notes: uninstall old builds signed with a different key once; ignore the installer toast if the app opens. versionCode is bumped to 3. Release-signed builds could not be tested because there are no signing secrets in this session. |
| SEC-2 | `SettingsGuard` matches class names only, and many Settings screens on Android 8+ run inside `SubSettings` | `core/StrongLayerPolicy.kt` | Known limit. Screens reached by navigating inside Settings (not by direct intent) report `SubSettings` and are not caught. | Documented in this report. Not changed: matching by on-screen text was rejected earlier (D-14). Guardians are warned that the guard is best-effort. |
| SEC-3 | `startActivity` calls without fallback elsewhere (device admin, accessibility) | `ui/RootRouter.kt:64`, `ProtectionScreens.kt:318` | Same as P1. | Routed through `SystemScreens.open()`. |

## Medium

| ID | Item | Fix |
|---|---|---|
| P6 | Ready screen contradicts itself: title, "observed", no Done button, unclear items | The title follows the real state ("All set" / "Almost ready"). Item labels are neutral nouns with a status word ("Uninstall protection: Off"). Approved apps shows a count. Fix is a real button (48dp) centered on the row. A Done/Continue button is at the bottom. Live updates are kept. |
| P7 | Protection screen: equal-weight buttons, no grouping, unclear status, back button at the bottom | Grouped into "Child's apps" (Approved apps, Change PIN), "Extra protection" (each feature as a card with a status chip and one action), and "Turn off or change mode" (coral, last). Back button and title at the top, matching the other pages. Each permission step shows ✓ when granted. Watcher steps are numbered 1 and 2. |
| P8 | Approved apps: unclear check, color-only state, no search/count, mixed sorting, cut-off rows | Material `Checkbox` per row, and "Resume now" on a paused app (label stays white, state is not shown by color alone). Search box, "N of M approved" counter, "Approve all / Clear all". Ordering follows the current locale's script first. Play Store and messaging apps carry a one-line warning ("Can install new apps" / "Can talk to anyone"). Text explains that unchecked apps are hidden. Safe-area padding fixes the cut-off rows. |
| P9 | "Play Store is paused" dialog: blames the child, shows a full date, content visible behind it | Full-screen opaque cover. "Paused by the guardian" in Guardian mode, "You paused this app" in Self-lock. Remaining time shown as "back in 2 h 5 min". One "Go back" button. A "Parent: enter PIN" button opens the PIN screen, and Approved apps can resume the app (second pass). |
| A-1 | `limits_short` ("The PIN protects Ruwano settings.") repeated on 4 screens | Removed from Ready, Status and Help. Kept once on Protection, rewritten to say why it matters and what to do if forgotten. |

## Low

| ID | Item | Fix |
|---|---|---|
| P10 | Copy: jargon, repetition, buried privacy note | Rewritten in plain words (EN + AR). Privacy now has its own card on the recap screen. Cloudflare for Families is named in the DNS switch subtitle. "for now", "essential apps" and "observed" removed. |
| P11 | Layout: title wrapping, contrast, alignment, touch targets | Titles 26sp with tighter line height. Body gray raised from `Color.Gray` (#888, about 5.9:1 on black) to #B0B0B0 (about 9.6:1). Fix buttons and chips are at least 48dp. The back arrow is aligned to the content edge through a shared header (the IconButton's 12dp inner inset offset). The selected setup card gets a filled tint plus a ✓, not only a thin border. |
| A-2 | App list scroller took full width (fixed on main in a7de1c6) | — |
| A-3 | R8 disabled for release | Not changed (enabling R8 needs keep rules and a release test run, and no signing is available here). Recommended before Play release. |

## Red-line items: decided and done (second pass)

The product owner asked for these to be decided and finished. Each was done in the way that needs no new permission, no new service and no new stored field.

1. **Device Owner (P2, P3).** Provisioning itself stays a manual, one-time step (factory reset, then `adb shell dpm set-device-owner com.ruwano.launcher/.data.RuwanoAdminReceiver`). An app cannot do this for itself. What changed: when Ruwano *is* device owner and the mode is Guardian, it now sets `DISALLOW_INSTALL_UNKNOWN_SOURCES`, so Android itself refuses those installs. Protection shows "Blocked by Android (device owner)". Without device owner, the Settings guard remains the block. System-wide app suspension (`setPackagesSuspended`) was **not** added: it changes core behavior for every approved or paused app and could not be tested without a device-owner phone.
2. **"Ask the guardian" (P9).** The paused cover in Guardian mode has a "Parent: enter PIN" button. It opens the PIN screen. After the PIN, Approved apps shows "Resume now" beside any paused app. Nothing new is stored.
3. **New apps (P3).** No background job or notification. In Guardian mode the Home screen shows "New apps are waiting for your approval" while any installed app has not been reviewed. It clears when the guardian leaves Approved apps with Back. New apps stay hidden until approved, as before.

## Second pass: design conformance and code review

**Design (checked against `DESIGN.md`):** my first pass broke three of the document's own rules, and this pass puts them right. Bold and semibold are removed (No-Weight Rule). The filled cards on Protection and the setup recap are now flat blocks (Flat-By-Default Rule). Screen titles are one size, 26sp, everywhere. The Material color scheme is now complete, so dialogs and default buttons no longer fall back to stock purple. Approved apps now sits inside the system-bar insets; the first pass claimed this and had not done it. `DESIGN.md` is updated where a usability finding overrides it: the gray text value, the title size, and the selected tile.

**Code review (9 findings, all fixed):**
- "Turn on uninstall protection" did nothing: my `SystemScreens.open()` added `FLAG_ACTIVITY_NEW_TASK`, which Android's add-device-admin screen refuses.
- An install saved before the `dns=` key existed would have lost its running DNS filter on update. It now migrates from the VPN's own "wanted" flag.
- The paused cover stayed up after pressing Home.
- Ending protection left the DNS choice on, so a later setup closed every approved app.
- The installer match could catch an uninstall screen and missed the Android 14+ `InstallLaunch` activity.
- The lock-partial warning was wrong when the app watcher was on.
- Dialog buttons were jade (reserved for "healthy or selected").
- The accessibility service read the engine twice per event.
- "New" marks cleared on rotation.

Deleted as dead code: `StrongLayer.protectionOn()`, `StrongLayer.usageAccessIntent()`, `overlayIntent()`, `accessibilityIntent()` (replaced by `SystemScreens`), `PausedDialog` (replaced by `PausedCover`), and the string `setup_hint`.

## Privacy claim check

"Ruwano stores and uploads no browsing history, URLs or images": verified by reading the code. `RuwanoVpnService` forwards DNS queries over TLS to the resolver and keeps nothing (no persistence calls, no logging of names). There is no analytics or crash-reporting SDK, and `INTERNET` is used only by the VPN tunnel. `allowBackup="false"`. The claim holds.

## Play policy notes (not re-fetched, verify before submission)

- VpnService: a prominent disclosure exists (`VpnDisclosureDialog`), and the DNS filter is now opt-in, which is better for policy.
- AccessibilityService: a prominent disclosure exists. Parental-control use must be declared in the Play Console.
- `PACKAGE_USAGE_STATS` and `SYSTEM_ALERT_WINDOW`: optional features with disclosure.
- No `QUERY_ALL_PACKAGES`: `<queries>` is used instead. Good.
- Families policy: if the app is aimed at parents (not children), keep it out of the Designed for Families program.

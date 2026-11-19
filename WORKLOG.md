# WORKLOG

## 0.4.1 (branch `feature/satr-features`, versionCode 6, not committed)

User test 3: eight findings, see `CHANGELOG.md` (0.4.1). 225 unit tests pass, debug and test APKs build, lint 0 errors.
New code: `core/CoverSettings.kt`, `data/screen/CoverSettingsStore.kt`, `FilterOffAlert` and `protectionNotice` in `data/Diagnostics.kt`,
`DeviceProtection.lockVpn`, `AppPrefs.dnsOffAtMs`, tests in `UserTest3Test.kt`.
Open: device test of all of it; cover detection quality still needs the owner's concrete cases (which pictures are missed or wrongly covered).

## 0.4.0 (branch `feature/satr-features`, versionCode 5)

Built on top of `fix/user-test-2`. Read `CHANGELOG.md` (0.4.0) and `COMPETITOR_GAPS.md`.

- Features from Satr: site list and opt-in online check, daily time limits, Quick Settings button, "Cover people on screen" (MediaPipe).
- Features from the competitor spec: "Your list" (site groups, in-app browser tabs, own sites and words), calm line and breathing on the "not available" page, best run, closed counts, encrypted journal, daily line, battery help.
- Audit pass done on this version: see "Audit of this version" in the changelog.
- Verified on the build machine: 217 unit tests, `assembleDebug`, `assembleDebugAndroidTest`, `lintDebug` (0 errors, 50 warnings: library updates, KTX style, launcher icon shape).
- Not verified: nothing ran on a phone or emulator. The parts that most need a phone: screen cover (consent, rotation, battery), time limits, in-app browser tabs, journal encryption after a reboot.
- Arabic app text is Standard Arabic; keep new text in that style.
- Open for the owner: R8 is still off for release; release signing needs the upload-key secrets; library versions are behind (Compose BOM, activity, lifecycle).

---

## User test 2 (branch `fix/user-test-2`, 0.3.1, versionCode 4)

Read `USER_TEST_2.md` first: it has each finding (P1 to P14), its cause, its fix and the device checks.

- State: all changes are in the working tree of `fix/user-test-2`, **not committed and not pushed**.
- Verified on the build machine: `:app:testDebugUnitTest` (181 tests, 0 failures), `:app:assembleDebug`, `:app:assembleDebugAndroidTest`.
- Not verified: nothing ran on a phone or emulator. P1's real reason is still unknown (needs `adb` on the phone).
- Local build toolchain (JDK 17, Android SDK 36): `C:\Users\moham\AppData\Local\hermes\cache\scratch\ruwano-toolchain`. Set `JAVA_HOME` and `ANDROID_HOME` to it, then run `./gradlew`.
- New pieces: `BlockedActivity` (the "not available" page), `core/GuardPass` (guardian windows), `GuardState` (is the guard really running), `ui/DnsFilterControl` (shared filter switch-on flow), `PrivacyPage`.
- Removed: the status ring, the Protection status page, the letter strip in the app list.
- Also fixed: the device-test dependencies had no version (the Compose BOM was missing from that classpath), so the device tests never built in CI.

---

# Earlier: usability audit (branch `fix/usability-audit-2026-11-11`)

If this session restarts, read this file first, then `USABILITY_FINDINGS.md` and `AUDIT_REPORT.md`.

## Current phase
Done. PR #22 holds the full change set. Waiting for the owner's device test and merge.

## Done
- First pass: P1 to P11 (see `AUDIT_REPORT.md` for each).
- Second pass, design: checked against `DESIGN.md`. No font weights, flat blocks, one 26sp headline, complete Material color scheme, TalkBack-hidden status marks, Approved apps inside system insets. `DESIGN.md` updated.
- Second pass, decisions: Device Owner blocks unknown-source installs in Guardian mode; "Parent: enter PIN" on the paused cover plus "Resume now" in Approved apps; Home notice for new apps awaiting approval.
- Second pass, code review: 9 findings, all fixed, with regression tests for the install guard and the DNS migration.
- versionCode 3, versionName 0.3.0. CI: unit tests and `assembleDebug` pass.

## Remaining
- Manual test on a device (steps in the PR). Nothing in this branch has run on a phone or emulator.
- Release-signed build: needs the upload-key secrets in GitHub (the `release` job fails without them).
- Arabic copy: reviewed by me only; a native read-through before store release is still advised.

## Decisions and why
- DNS is opt-in (owner decision). The gate follows the opt-in, so DNS-off does not close apps. Saves older than the `dns=` key keep a filter that was already running.
- The install block uses the Settings guard, or Android itself when Ruwano is device owner. Guardian mode only.
- No new permission, service or stored field anywhere in this branch.
- `setPackagesSuspended` (system-wide suspension under device owner) was left out: untestable here and a core behavior change.
- R8 stays off for release: enabling it needs keep rules and a release test run.

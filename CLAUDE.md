# Ruwano (Android launcher)

Kotlin + Jetpack Compose, single module `:app`. minSdk 26, target/compile 36. Product spec: `PRODUCT.md`. UI rules: `DESIGN.md`.

## Build and test

- No local Android SDK on the owner's machine. Do not try to run Gradle locally.
- GitHub Actions is the only build (`.github/workflows/build.yml`). Every push and PR runs `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
- Each push publishes the debug APK as the `debug-latest` pre-release. Download it with `gh release download debug-latest -p '*.apk'`. The `ruwano-debug-apk` artifact is a second copy and fails when the artifact quota is full.
- The emulator step is non-blocking and may fail (the APK is ARM-only).
- The `release` job runs only on pushes to `main`. It fails until the four `RUWANO_UPLOAD_*` secrets are set. That failure is expected and is not a code defect.
- Nothing is verified on a device until the owner tests the APK on a phone. Say so in every PR.

## Code layout

- `core/`: pure logic with unit tests (`AccessPolicy`, `LockEngine`, `ProtectionHealth`, `SetupFlow`, DNS packet code, `AppListModel`). Put new rules here and test them in `app/src/test/`.
- `data/`: Android adapters (`AppCatalog`, prefs stores, `DeviceProtection`, `RuwanoVpnService`, `StrongLayer`, `screen/`).
- `ui/`: Compose screens (`launcher`, `pin`, `protection`, `setup`). `MainActivity` hosts `RootRouter`.
- Strings live in `values/` (English) and `values-ar/` (Arabic). Every user-facing string needs both, with full Arabic plural forms.

## Known issues

Read `KNOWN_ISSUES.md` before changing waits, the clock, the PIN or the privacy policy. It lists open problems that are agreed and not yet fixed (a date change ends pauses, breaks and limit waits; the privacy policy still says 24 hours; version not raised).

## Rules

- Follow the vocabulary in `PRODUCT.md`: Closed, Hidden, Not available, Filtered, Paused. Never "blocked", "banned" or "forbidden" in UI copy.
- Never show protection as "Active" without a real check.
- Phone, Camera and Settings are apps like any other: they can be hidden, paused, limited and left off the approved list (owner, 2026-11-25).
  What stays: emergency calling (the system emergency dialer is not a launcher app), a call in progress, and the Android settings screens
  Ruwano itself opens are never covered (`SystemPass`); the gate does not close them.
- No analytics, no ads SDKs, no browsing history, no images leaving the device.
- Work on a branch and open a PR. Do not push to `main`.

## Agent skills

### Issue tracker

Issues live in GitHub Issues (`gh` CLI). See `docs/agents/issue-tracker.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`. These files do not exist yet in this repo.

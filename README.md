# Ruwano (Android launcher)

Minimalist, calm Android launcher. Kotlin + Jetpack Compose. Android only (iOS does not allow third-party home screens).

Ruwano is a protection launcher — it is the phone's Home screen, not a toggle bolted onto another launcher. Protection is structural: app list, Guardian PIN / delayed Self-lock, delayed removal, a DNS-VPN content filter (Cloudflare for Families), an optional Strong layer (foreground-app watcher + settings guard over permission screens), and an honest "never show Active without a real check" status. Emergency calling and a call in progress are never covered; Phone, Camera and Settings are apps like any other (they can be hidden, paused, limited or left off the approved list).

- Decisions: `store/OWNER_DECISIONS.md`; changes: `CHANGELOG.md`; Play Console answers: `store/play-console-answers.md`.
- Product spec: `PRODUCT.md`; UI behaviour reference: `DESIGN.md`.
- Behaviour reference (study flow shape only, do not copy): the Rust/egui prototype.

## Build

- Locally: open this folder in Android Studio (or run Gradle with JDK 17 + Android SDK API 36), then choose Ruwano as the Home app.
- CI (GitHub Actions): every push runs unit tests and assembles a debug APK (`ruwano-debug-apk`). Pushing to `main` additionally builds a release AAB (`ruwano-release-aab`) when the four `RUWANO_UPLOAD_*` secrets are set.

## Capabilities

**Built:** app list (PackageManager-backed, search, favorites, hide, pause up to 30 days), Guardian/Self-lock setup flow with PIN, Lock engine (24h/48h/7d delay for Self-lock, always 48h for Guardian, delayed removal state machine), DeviceAdmin uninstall hardening, DNS-VPN (SafeSearch/Bing-strict/YouTube-restrict rewrites, Cloudflare for Families via protected socket), Guardian gate (non-essential apps open only while VPN is healthy), Strong layer (foreground-app watcher + settings guard, opt-in with disclosed Arabic/English copy), the screen cover ("Cover people on screen": faces, people and explicit pictures, judged on the phone), quiet notifications, daily limits, a day counter, an encrypted journal, an optional device-owner layer (set with adb), Arabic RTL with full six-form plurals, Latin digits in every language.

**Not built / explicit gaps:** trusted-person key sharing, usage schedules, a device-owner setup inside the app (it is set once with adb). Icons, folders, widgets, wallpapers and work profiles are explicitly outside this text-only design.

**Privacy by design:** no browsing history, no screenshots/images leaving the device, no analytics or ads SDKs. DNS name lookups go to Cloudflare for Families; app/window names read locally only by the Strong layer, never stored or sent.

## Distribution

Base layer is built Play-compliant (`targetSdk 36`, separate release signing via env vars, no `QUERY_ALL_PACKAGES`). Strong layer ships as direct APK first until Play policy is assessed.

**Pre-launch checklist:** see `go-live-checklist.md` (CRITICAL: Play App Signing, privacy policy URL, Data Safety form, Accessibility and VPN declarations).

## Status

0.6.14 (versionCode 22), plus unreleased work on `main` (see `CHANGELOG.md`). Prepared for Google Play, not submitted: the upload key, the four `RUWANO_UPLOAD_*` secrets and the items in `go-live-checklist.md` are still open. Tested on one phone (Android 9); the phone checks still needed are in `KNOWN_ISSUES.md`.

Product map (strategy, research, all platforms): the `ruwano-productmap` repository. Windows version: `ruwano-windows`.

## Installing a test build (APK)

- Builds signed with a different key cannot update each other. If Android says "The app wasn't installed", uninstall Ruwano once (turn off protection first if it is on), then install the new APK.
- When the APK replaces the app that is currently your home screen, some installers show "The app wasn't installed" even though the update worked, because Android restarts the home screen during the install. If Ruwano opens with the new version, the install succeeded.
- The website filter (DNS) is off by default. Turn it on in Settings, or on the Ready screen.
- In child mode, turn on Settings guard (Protection, Extra protection). Without it, closed apps can still be opened from inside other apps, and apps can still be installed from outside Play Store. The app says so on its Ready, Protection and Status screens.

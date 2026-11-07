# Ruwano (Android launcher)

Minimalist, calm Android launcher. Kotlin + Jetpack Compose. Android only (iOS does not allow third-party home screens).

- Planning input: `docs/project-brief.md`; vocabulary: `GLOSSARY.md`; decisions so far: `docs/grill-log.md`.
- Behaviour reference: the Rust/egui prototype (`minimalist-phone-launcher-v1-22-2-modyol/app/src/main.rs`).

## Build
- Locally: open this folder in Android Studio, run on an emulator or device, then choose Ruwano as the Home app.
- CI: every push builds a debug APK (GitHub Actions, artifact `ruwano-debug-apk`).

## Status
v0.1: real app list (PackageManager), search, launch, clock/date, swipe-up / button to open the list. Everything else (favorites, hide, rename, PIN, child mode, pause, countdown exit) is still to port from the prototype.

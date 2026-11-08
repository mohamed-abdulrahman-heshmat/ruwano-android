# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Two primary users, equal priority: **Guardians** protecting a child's phone (set PIN, approve new apps, authorize protected changes) and **adult self-lockers** committing to a delay-gated lock on their own phone. Founder writes in Egyptian Arabic; product language is Arabic (RTL) + English.

## Product Purpose

Ruwano is a protection product against pornography exposure. On Android it is a minimalist, text-only, calm-friction launcher that *is* the user's Home screen, plus add-ons that close gaps a launcher alone cannot: a local DNS-VPN content filter, an own browser with on-device image blur, a Guardian PIN or delayed Self-lock, delayed app removal, a voluntary pause ("step away"), and a private day counter. Success means honest, verified protection status (never a false "Active"), with essentials (phone, emergency, camera, basic system settings) always reachable.

## Positioning

Unlike blocker apps bolted onto an existing launcher, the launcher *is* the product (D-02): protection is structural, not an add-on toggle. Asymmetric locking (D-18) — adding protection is instant, loosening it is gated by PIN or a time delay — plus a hard privacy constraint (no browsing history, no screenshots/images leaving the device, no analytics/ads SDKs, D-21) is the mechanism a generic blocker could not truthfully copy without becoming a different product.

## Operating Context

- Single developer, no local Android SDK. The only build is GitHub Actions (`.github/workflows/build.yml`: `gradle :app:testDebugUnitTest :app:assembleDebug`), artifact `ruwano-debug-apk`.
- minSdk 26 (Base layer); Strong layer features need API 29+. Officially tested from Android 12, confirmed working on Android 9 (Infinix Hot 8) for the Base layer.
- Distribution: Base layer built Play-compliant; Strong layer ships as direct APK first until Play policy is assessed (D-17).
- A Windows version (v0.11.35) already exists as a **behaviour reference only**, not a dependency; Windows pairing/interop is explicitly out of scope (D-01).
- Decision records live in the repo: `docs/project-brief.md`, `GLOSSARY.md`, `docs/grill-log.md`, `docs/adr/0001`–`0005`.

## Capabilities and Constraints

**Built:** app list (PackageManager-backed, search, favorites, hide, pause up to 30 days), Guardian/Self-lock setup flow with PIN, Lock engine (delay 24h/48h/7d for Self-lock, always 48h for Guardian, delayed removal state machine), DeviceAdmin/DeviceOwner uninstall hardening, DNS-VPN (`RuwanoVpnService`, SafeSearch/Bing-strict/YouTube-restrict rewrites, domain packs, routes only to Cloudflare for Families via a protected socket), Guardian gate (non-essential apps open only while VPN is healthy, D-09), Strong layer (foreground-app watcher + settings guard over permission screens only, D-14), a browser with ad-host blocking and a fail-closed image-concealing CSS stopgap, Arabic RTL + full six-form Arabic plurals.
**Not built / explicit gaps:** the actual on-device blur classification model (browser currently fail-closed-conceals everything, no model to decide otherwise), screen scan / Shield (D-07, needs a capture-route spike), trusted-person key sharing, usage schedules, Device Owner "Advanced" layer. Icons, folders, widgets, wallpapers and work profiles are explicitly outside this text-only design.
**Open (not decided):** business model (D-15 only fixes that safety itself is never paywalled); PIN attempt-limit exact policy beyond what's implemented; OEM battery/keep-alive matrix beyond Infinix XOS observations.

## Brand Commitments

Name: **Ruwano**. Hard IP constraint: never copy text, art, icon design, names, or code from the reference minimalist-launcher app or from Olauncher (GPLv3) — study for flow shape only, own identity throughout (D-03). Vocabulary is fixed and non-shaming: **Closed, Hidden, Not available, Filtered, Paused** — never "blocked/banned/forbidden" or equivalents (D-20). Tone: calm, honest, non-shaming; no fear-based framing, no paywall-first flow, no shame mechanics (failure counters, sad faces).

## Evidence on Hand

Windows product screenshots/behaviour (v0.11.35, reference only). No user research, no testimonials, no analytics (none is collected by design, D-21). No performance benchmarks or device-lab results have been produced — future work must not fabricate these; only CI unit-test results and one manual APK send to a single test device (Infinix Hot 8, Android 9) exist so far.

## Product Principles

- Honest limits over false reassurance: never show "Active" without a real check; disclose what cannot be prevented (uninstall, force-stop, permission revocation without Device Owner).
- Friction, not surveillance: no screenshots, no browsing history, no content reports to guardians.
- Asymmetric locking: adding protection is instant; reducing it always costs a PIN or a delay.
- Never lock the user out permanently: a documented, honest way out (delayed removal) always exists.
- Essentials (phone, emergency, camera, basic system settings) are never hidden, paused, or gated.

## Accessibility & Inclusion

Full Arabic RTL support is a product requirement, not a nice-to-have: Arabic alphabet scroller, Arabic text-normalization search (alef variants, diacritics, tatweel stripped), and correct Arabic plural forms (zero/one/two/few/many/other) throughout, alongside English.

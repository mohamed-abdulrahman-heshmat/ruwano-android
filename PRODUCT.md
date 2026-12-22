# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Primary user: **Guardians** protecting a child's phone (set PIN, approve new apps, authorize protected changes). An adult who wants a real lock on their own phone hands the PIN to someone they trust. The delay-gated Self-lock ("On my own") was removed on 2026-12-16 (owner): Android's own Settings could switch it off at once, so it promised more than it held. Two modes remain: Try it first (Test) and Guardian. Founder writes in Egyptian Arabic; product language is Arabic (RTL) + English.

## Product Purpose

Ruwano is a protection product against pornography exposure. On Android it is a minimalist, text-only, calm-friction launcher that *is* the user's Home screen, plus add-ons that close gaps a launcher alone cannot: a local DNS-VPN content filter, a screen cover that hides faces, people and explicit pictures on the phone, a Guardian PIN, delayed app removal, a voluntary pause ("step away"), nightly Bedtime hours, and a private day counter. Success means honest, verified protection status (never a false "Active"), with emergency calling and a call in progress always reachable.

## Positioning

Unlike blocker apps bolted onto an existing launcher, the launcher *is* the product (D-02): protection is structural, not an add-on toggle. Asymmetric locking (D-18) — adding protection is instant, loosening it is gated by PIN or a time delay — plus a hard privacy constraint (no browsing history, no screenshots/images leaving the device, no analytics/ads SDKs, D-21) is the mechanism a generic blocker could not truthfully copy without becoming a different product.

## Operating Context

- Single developer, no local Android SDK. GitHub Actions (`.github/workflows/build.yml`) is the only build: every push and PR runs detekt, ktlint, Android lint and the unit tests and assembles the debug APK, published as the `debug-latest` pre-release (`CLAUDE.md`).
- minSdk 26 (Base layer); Strong layer features need API 29+. Tested on one phone so far: Infinix Hot 8 (X650C), Android 9. Android 12-15 and Samsung are still untested (`KNOWN_ISSUES.md`).
- Distribution: Base layer built Play-compliant; Strong layer ships as direct APK first until Play policy is assessed (D-17).
- A Windows version (repository `ruwano-windows`) exists. This app is the source of truth for colours, type, words and design, and Windows follows it (owner, 2026-12-04); Windows pairing/interop is explicitly out of scope (D-01).
- Decision records: `store/OWNER_DECISIONS.md` and `CHANGELOG.md` in this repo. Product strategy, research and the current state of every platform: the `ruwano-productmap` repository (`.productmap/00_company/product/current-state.md`).

## Capabilities and Constraints

**Built:** app list (PackageManager-backed, search, favorites, hide, pause up to 30 days), Try it first/Guardian setup flow with PIN, Lock engine (always 48h for Guardian, delayed removal state machine), DeviceAdmin/DeviceOwner uninstall hardening, DNS-VPN (`RuwanoVpnService`, in every browser and the chosen apps only, SafeSearch/Bing-strict/YouTube-restrict rewrites, domain packs, routes only to Cloudflare for Families via a protected socket), Guardian gate (non-essential apps open only while VPN is healthy, D-09), Strong layer (foreground-app watcher + settings guard over permission screens only, D-14), the screen cover ("Cover people on screen": MediaProjection and on-device models, nothing leaves the phone; the optional cover helper lets it look under its own covers on Android 14+), Arabic RTL + full six-form Arabic plurals.
**Not built / explicit gaps:** trusted-person key sharing, usage schedules, Device Owner "Advanced" layer. Icons, folders, widgets, wallpapers and work profiles are explicitly outside this text-only design.
**Open (not decided):** business model (D-15 only fixes that safety itself is never paywalled); PIN attempt-limit exact policy beyond what's implemented; OEM battery/keep-alive matrix beyond Infinix XOS observations.

## Brand Commitments

Name: **Ruwano**. Hard IP constraint: never copy text, art, icon design, names, or code from the reference minimalist-launcher app or from Olauncher (GPLv3) — study for flow shape only, own identity throughout (D-03). Vocabulary is fixed and non-shaming: **Closed, Hidden, Not available, Filtered, Paused** — never "blocked/banned/forbidden" or equivalents (D-20). Tone: calm, honest, non-shaming; no fear-based framing, no paywall-first flow, no shame mechanics (failure counters, sad faces).

## Evidence on Hand

Windows product behaviour (`ruwano-windows`). No user research, no testimonials, no analytics (none is collected by design, D-21). No performance benchmarks or device-lab results have been produced — future work must not fabricate these; only unit-test results, the screen-cover measurements on test sets in `CHANGELOG.md` (FairFace faces on synthetic screens, not real feeds), and manual tests on a single phone (Infinix Hot 8, Android 9) exist so far.

## Product Principles

- Honest limits over false reassurance: never show "Active" without a real check; disclose what cannot be prevented (uninstall, force-stop, permission revocation without Device Owner).
- Friction, not surveillance: no screenshots, no browsing history, no content reports to guardians. The guardian's Activity list holds changes to protection only (the filter off, a wrong PIN), never apps or sites.
- Asymmetric locking: adding protection is instant; reducing it always costs a PIN or a delay.
- Never lock the user out permanently: a documented, honest way out (delayed removal) always exists.
- Emergency calling, a call in progress, and the Android settings screens Ruwano itself opens are never covered. Phone, Camera and Settings are apps like any other: they can be hidden, paused, limited or left off the approved list (owner, 2026-11-25).

## Accessibility & Inclusion

Full Arabic RTL support is a product requirement, not a nice-to-have: Arabic alphabet scroller, Arabic text-normalization search (alef variants, diacritics, tatweel stripped), and correct Arabic plural forms (zero/one/two/few/many/other) throughout, alongside English.

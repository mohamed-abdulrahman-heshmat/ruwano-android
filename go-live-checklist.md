# Go-Live Checklist

**Created:** 2026-11-10 02:30 (EET, UTC+02)
**Last updated:** 2026-11-21 (0.6.9: version bump, brand launcher icon, debug APK as the `debug-latest` pre-release)
**Project:** ruwano-android
**Stack:** Native Android (Kotlin + Jetpack Compose)

## Summary

| Severity | Total | PENDING (owner) | PARTIAL | DONE |
|---|---|---|---|---|
| CRITICAL | 11 | 9 | 1 | 1 |
| HIGH | 8 | 5 | 1 | 2 |
| MEDIUM | 5 | 0 | 0 | 5 |
| LOW | 2 | 0 | 0 | 2 |
| FINAL AUDIT | 2 | 0 | 0 | 2 |

Counts include the Play Console items at the end of this file (`-ext`), which repeat C1-C6 and H5 as console steps.

**Left before the first upload (owner actions in Play Console; the texts are ready in `store/`):**
- [ ] C1. Upload key and Play App Signing, then build the bundle (`bundleRelease`) with the upload key (C2)
- [ ] C3. Host the privacy policy (`store/privacy-policy.md`) and add its URL to the listing (the in-app page exists)
- [ ] C4. Data safety form (`store/play-console-answers.md`)
- [ ] C5. Accessibility declaration and video (`store/play-console-answers.md`, `store/review-video-script.md`)
- [ ] C6. VPN declaration and video
- [ ] H5. Special-use foreground service declarations

## CRITICAL

### [PENDING] C1. Play App Signing and upload key not configured
**What:** Release builds need a dedicated upload key stored outside version control; Play App Signing must be set up in Play Console before any release can be published.
**Why critical:** Play Console rejects uploads signed with the debug certificate; no publishable artifact exists yet.
**Where:** Play Console > Setup > App Integrity; GitHub repo secrets
**How:** Generate a new upload keystore (`keytool -genkeypair`), store it securely (not committed), add the four `RUWANO_UPLOAD_*` secrets to GitHub repository settings, enable Play App Signing in Play Console, and upload the public certificate.
**Reference:** https://developer.android.com/studio/publish/app-signing

### [PARTIAL] C2. Release build artifact not produced
**Update 2026-11-17:** the release build (R8, resource shrinking) was built with a test key and run on an Android 9
phone, an Android 14 emulator and an Android 16 emulator with 16 KB pages. The Play bundle still needs the upload
key (C1).
**What:** CI currently builds only `:app:assembleDebug`; the `release` job for `:app:bundleRelease` exists in `.github/workflows/build.yml` but has never run because release signing env vars are not set in GitHub secrets.
**Why critical:** Only a release AAB signed with the upload key is uploadable to Play Console.
**Where:** `.github/workflows/build.yml` (release job), `app/build.gradle.kts` (release signing block)
**How:** Set the four `RUWANO_UPLOAD_*` secrets in GitHub, then trigger the release workflow on `main` and verify the `ruwano-release-aab` artifact is produced.
**Reference:** https://developer.android.com/studio/publish/building-app-bundle

### [DONE] C3 (partial). Privacy policy link added in Settings screen
**What:** `SettingsPage` gained a "Privacy policy" menu row (`LauncherPages.kt`) opening `https://ruwano.app/privacy` (`LauncherScreen.kt`), with Arabic/English strings.
**Why critical:** Play requires a privacy policy both in-store and in-app.
**Where:** `LauncherPages.kt:241`, `LauncherScreen.kt`, `values/strings.xml`, `values-ar/strings.xml`
**How:** Replace `https://ruwano.app/privacy` with the real hosted policy URL, add it to Play Console listing.
**Reference:** https://support.google.com/googleplay/android-developer/answer/9859455

### [PENDING] C4. Data Safety form not completed
**What:** The Data Safety form in Play Console has not been filled out. The app sends DNS queries to Cloudflare and reads app/window names via the Strong layer — both must be declared accurately.
**Why critical:** Play Console requires Data Safety for every app, even if it claims to collect no data.
**Where:** Play Console > App content > Data safety
**How:** Follow `store/play-console-answers.md` section 1 (it replaces the earlier "no data collected" advice): site names looked up go to Cloudflare for Families, and to DNS for Family if the online check is on, so Web browsing history is Collected and, the careful answer, Shared, for app functionality, optional, encrypted in transit. App and window names are read locally only (not stored, not sent).
**Reference:** https://support.google.com/googleplay/android-developer/answer/10787469

### [PENDING] C5. AccessibilityService disclosure and Play declaration not done
**What:** `SettingsGuardService` is an `AccessibilityService` (`AndroidManifest.xml:85-96`) but Play requires a non-assistive app using Accessibility to show its disclosure in normal use (not only behind menus), plus a Play declaration and demo video.
**Why critical:** Play may reject or remove apps that use Accessibility without proper disclosure and declaration.
**Where:** `app/src/main/java/com/ruwano/launcher/ui/protection/ProtectionScreens.kt:309-330` (dialog added), `settings_guard.xml`
**How:** Keep the in-app disclosure dialog (already added), create a short demo video showing the enablement flow, and submit the Accessibility declaration in Play Console explaining the settings-guard use case.
**Reference:** https://support.google.com/googleplay/android-developer/answer/10964491

### [PENDING] C6. VPN declaration for Play Console not assessed
**Update 2026-11-17:** lookups now leave the phone encrypted (DNS over HTTPS to Cloudflare for Families, no plain
fallback), so the plain-DNS concern below is solved. The declaration text is in `store/play-console-answers.md`;
the owner submits it with the video.
**What:** `RuwanoVpnService` is declared as `specialUse` foreground service (`AndroidManifest.xml:63-74`). Play's VPN policy requires encryption of data from device to VPN endpoint; the current upstream is plain DNS to Cloudflare on port 53.
**Why critical:** VPN apps must declare their use case in Play Console; plaintext DNS may conflict with VPN policy expectations.
**Where:** `app/src/main/java/com/ruwano/launcher/data/RuwanoVpnService.kt:150-174`, `AndroidManifest.xml`
**How:** Decide whether the local-filter architecture complies, or switch to encrypted upstream DNS (DoT/DoH). Declare VPN use case in Play Console with demo video and justification.
**Reference:** https://support.google.com/googleplay/android-developer/answer/12564964

## HIGH

### [DONE] H1. targetSdk/commitSdk alignment verified on API 36 only in CI config
**Update 2026-11-17:** the release build ran on an Android 16 (API 36) emulator with 16 KB memory pages: upgrade
from 0.6.2, edge-to-edge, back, the language page, the screen cover with its models, lock and unlock.
**What:** `compileSdk` and `targetSdk` are set to 36 (`app/build.gradle.kts:20,25`) and AGP 8.9.1 / Gradle 8.11.1 are configured (`build.gradle.kts:2`, `gradle/wrapper/gradle-wrapper.properties:3`), but CI has no API-36 device or instrumentation test run.
**Why critical:** API 36 is the current Play submission requirement; behavior changes on API 16/Android 16 are untested.
**Where:** `.github/workflows/build.yml` (no androidTest or API-36 device matrix)
**How:** Add instrumentation tests and/or a Firebase Test Lab / emulator step targeting API 36; test phone/tablet/foldable layouts, rotation, VPN replacement/revocation, denied notifications.
**Reference:** https://developer.android.com/about/versions/16/behavior-changes-16

### [DONE] H2. `.gitignore` excludes keystores; `app/debug.keystore` removed from tracking
**Update 2026-11-17:** `app/debug.keystore` is tracked again on purpose (the standard debug key, so test installs
update each other); release builds refuse it (`verifyReleaseSigning`). No upload key or secret is in the repository.
**What:** `.gitignore` excludes `*.keystore` and `*.jks` (lines 4-5), but `app/debug.keystore` was already committed in history.
**Why critical:** Committed keystores leak signing material and confuse install-over updates on test devices.
**Where:** `.gitignore:4-5`, git history
**How:** `git rm --cached app/debug.keystore` committed and pushed (`f2dae6f`). Keystore regenerated per-machine.
**Reference:** https://developer.android.com/studio/publish/app-signing

### [PENDING] H3. Release signing uses env vars but secrets not yet in GitHub
**What:** `app/build.gradle.kts:7-16` reads `RUWANO_UPLOAD_STORE_FILE` etc. from environment, but no GitHub repository secrets are configured yet.
**Why critical:** Without secrets, the CI `verifyReleaseSigning` task fails and `bundleRelease` cannot run.
**Where:** GitHub repository Settings > Secrets and variables > Actions
**How:** Add four repository secrets: `RUWANO_UPLOAD_STORE_FILE`, `RUWANO_UPLOAD_STORE_PASSWORD`, `RUWANO_UPLOAD_KEY_ALIAS`, `RUWANO_UPLOAD_KEY_PASSWORD`.
**Reference:** https://docs.github.com/en/actions/security-guides/using-secrets-in-github-actions

### [PENDING] H4. Strong layer ships as direct APK pending Play policy assessment
**What:** `PRODUCT.md:25` states Strong layer is intended for direct APK distribution until Play policy is assessed; the Play build includes Accessibility/overlay/VPN declarations unconditionally.
**Why critical:** Mixing Strong-layer permissions into a Play build without policy approval risks rejection.
**Where:** `app/src/main/AndroidManifest.xml:10-14,76-96`, `app/build.gradle.kts` (no Play-specific flavor)
**How:** Either submit the Strong-layer declarations for Play review before including them in the Play build, or create a Play-only build variant that excludes Accessibility/overlay/VPN components.
**Reference:** https://support.google.com/googleplay/android-developer/answer/10964491

### [PENDING] H5. Foreground service `specialUse` type needs console review
**What:** `RuwanoVpnService` and `ForegroundWatcherService` are both `foregroundServiceType="specialUse"` with subtypes declared in manifest. Android reviews `specialUse` in Play Console; eligibility includes VPN apps configured through Android settings.
**Why critical:** Incorrect FGS type can cause app rejection or runtime crashes on Android 14+.
**Where:** `AndroidManifest.xml:66,79`, `Diagnostics.kt:25-38`
**How:** Confirm the appropriate FGS type for the VPN use case; submit required FGS declarations in Play Console; verify notification channels are visible and understandable when notification permission is denied.
**Reference:** https://developer.android.com/develop/background-work/services/fgs/service-types

### [PENDING] H6. Arabic RTL strings marked for native review
**What:** `values-ar/strings.xml` comments still call for native review before release; full six-form Arabic plurals are implemented but not native-reviewed.
**Why critical:** Arabic is the primary product language; unreviewed translations harm trust and usability.
**Where:** `app/src/main/res/values-ar/strings.xml:8,38`
**How:** Have a native Arabic speaker review all `values-ar` strings, especially Strong-layer disclosures and protection-screen copy.
**Reference:** (internal product requirement)

### [PARTIAL] H7. No crash reporting or analytics (by design) — document this
**Update 2026-11-21:** the privacy policy says it (`store/privacy-policy.md`: "no analytics and no crash reporting"). Left: the same statement in the Data Safety form (owner, Play Console).
**What:** `PRODUCT.md:21,47` explicitly prohibits analytics/ads SDKs and crash reporting that sends data off-device. No Crashlytics/Sentry configured.
**Why critical:** This is a hard privacy constraint, not a gap — but it must be documented in Data Safety and the privacy policy so reviewers understand why no crash reporting exists.
**Where:** `PRODUCT.md:21`, privacy policy (draft), Data Safety form
**How:** State in privacy policy and Data Safety that no crash reporting or analytics SDKs are integrated by design.
**Reference:** (internal product constraint)

## MEDIUM

### [DONE (partial)] M1. Compose UI tests added; CI runs them on API 36 emulator
**What:** `app/src/androidTest/java/com/ruwano/launcher/ui/ProtectionScreenTest.kt` added with `androidx.compose.ui:ui-test-junit4` dependencies and `testInstrumentationRunner` configured. `.github/workflows/build.yml` now launches an API 36 emulator and runs `connectedDebugAndroidTest` on every push/PR.
**Why critical:** UI behavior (ProtectionScreen flows, PIN entry, Strong-layer dialogs) is covered by instrumented tests in CI.
**Where:** `app/src/androidTest/`, `app/build.gradle.kts`, `.github/workflows/build.yml`
**How:** Tests run automatically on push/PR. Results visible in GitHub Actions.
**Reference:** https://developer.android.com/develop/ui-tests/compose-testing

### [DONE] M2. DNS upstream is plaintext port-53 DNS
**Update 2026-11-17:** replaced by DNS over HTTPS (RFC 8484) to the filtering resolver, with no plain fallback.
**What:** `RuwanoVpnService.kt:150-174` sends plain UDP to port 53 to Cloudflare resolvers; no DoT/DoH.
**Why critical:** Privacy and Play VPN policy considerations; DNS queries are visible to network intermediaries.
**Where:** `app/src/main/java/com/ruwano/launcher/data/RuwanoVpnService.kt:150-174`
**How:** Evaluate switching to DNS-over-TLS (port 853) or confirm the local-filter architecture meets Play policy; disclose resolver receipt of domain lookups in privacy policy.
**Reference:** https://support.google.com/googleplay/android-developer/answer/12564964

### [DONE] M3. Arabic alphabet scroller added to app list
**What:** `AppListModel.kt:27-29` computes scroller letters; `LauncherScreen.kt` now renders them as a side column with letter-jump via `animateScrollToItem`.
**Why critical:** Arabic alphabet scroller is a stated product requirement (`PRODUCT.md:51-53`).
**Where:** `LauncherScreen.kt`, `AppListModel.kt`
**Reference:** (internal product requirement)

### [DONE] M4. Back navigation returns to entry screen instead of Settings
**What:** `LauncherScreen.kt` now tracks `screenEnteredFrom`; Back returns to the screen entered from instead of always routing to Settings.
**Why critical:** Confusing navigation contradicts the calm-friction product principle.
**Where:** `LauncherScreen.kt`
**Reference:** (internal product requirement)

### [DONE] M5. App-list loading/error states with retry
**What:** `AppCatalog.kt` exposes `loading` and `loadError` StateFlows; `LauncherScreen.kt` shows a loading indicator, error icon with retry button, or the empty state accordingly.
**Why critical:** Users cannot tell whether the list is still loading or failed.
**Where:** `AppCatalog.kt`, `LauncherScreen.kt`
**Reference:** (internal product requirement)

## Added in the final audit (2026-11-17)

### [DONE] F1. 16 KB memory pages (Google Play requirement for apps targeting Android 15+)
Every arm64-v8a library in the release APK has 16 KB-aligned load segments; the models load and run on an
Android 16 emulator with 16 KB pages.

### [DONE] F2. App language page on Android 13+
`localeConfig` lists English and Arabic; Android's per-app language page opens and switches Ruwano.

## LOW

### [DONE] L1. Protection ring touch target is 48dp
**What:** `LauncherPages.kt` changed from `.padding(12.dp).size(28.dp)` to `.size(48.dp)` so the clickable area meets accessibility minimums.
**Why critical:** Below-standard touch target for an accessibility-relevant control.
**Where:** `LauncherPages.kt`
**Reference:** https://developer.android.com/develop/ui/views/accessibility/touch-target

### [DONE] L2. README.md updated to current capabilities
**What:** `README.md` rewritten to describe actual ported capabilities (Strong layer, VPN, Guardian/Self-lock, privacy by design) and links `go-live-checklist.md`.
**Why critical:** Stale docs confuse contributors and reviewers.
**Where:** `README.md`
**Reference:** (internal housekeeping)

---

## Change log

- 2026-11-10 02:30 - Created from codebase analysis and Play Store requirement research
- 2026-11-17 - Final pre-release audit: C2 partial, H1, M2 done, H2 and C6 updated; 16 KB pages and the language
  page added below as done

## Severity definitions

- **CRITICAL** - Play Store will reject the app, or the app will not function at launch
- **HIGH** - Strongly recommended before launch (security, store listing quality, IAP revenue)
- **MEDIUM** - Should do soon after launch if not before (analytics, polish)
- **LOW** - Nice-to-have, post-launch

---

<!-- External console actions below cannot be verified from code; future regenerations should not auto-resolve these -->
### [PENDING] C1-ext. Play App Signing setup and upload certificate upload (Play Console > Setup > App Integrity)
### [PENDING] C3-ext. Privacy policy URL added to Play Console listing and in-app
### [PENDING] C4-ext. Data Safety form completed in Play Console
### [PENDING] C5-ext. Accessibility declaration + demo video submitted in Play Console
### [PENDING] C6-ext. VPN use-case declaration + demo video submitted in Play Console
### [PENDING] H5-ext. Foreground service specialUse declarations reviewed in Play Console

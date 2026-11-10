# Go-Live Checklist

**Created:** 2026-11-10 02:30 (EET, UTC+02)
**Last updated:** 2026-11-10 02:30 (EET, UTC+02)
**Project:** ruwano-android
**Stack:** Native Android (Kotlin + Jetpack Compose)

## Summary

| Severity | Total | PENDING | DONE | SKIPPED | CANCELLED |
|---|---|---|---|---|---|
| CRITICAL | 6 | 6 | 0 | 0 | 0 |
| HIGH | 7 | 7 | 0 | 0 | 0 |
| MEDIUM | 5 | 5 | 0 | 0 | 0 |
| LOW | 2 | 2 | 0 | 0 | 0 |

**Top blockers (CRITICAL, PENDING):**
- [ ] C1. Play App Signing and upload key not configured
- [ ] C2. Release build not verified (bundleRelease never run)
- [ ] C3. Privacy policy not present in code or listing
- [ ] C4. Data Safety form not completed
- [ ] C5. AccessibilityService disclosure and Play declaration not done
- [ ] C6. VPN declaration for Play Console not assessed

## CRITICAL

### [PENDING] C1. Play App Signing and upload key not configured
**What:** Release builds need a dedicated upload key stored outside version control; Play App Signing must be set up in Play Console before any release can be published.
**Why critical:** Play Console rejects uploads signed with the debug certificate; no publishable artifact exists yet.
**Where:** Play Console > Setup > App Integrity; GitHub repo secrets
**How:** Generate a new upload keystore (`keytool -genkeypair`), store it securely (not committed), add the four `RUWANO_UPLOAD_*` secrets to GitHub repository settings, enable Play App Signing in Play Console, and upload the public certificate.
**Reference:** https://developer.android.com/studio/publish/app-signing

### [PENDING] C2. Release build artifact not produced
**What:** CI currently builds only `:app:assembleDebug`; the `release` job for `:app:bundleRelease` exists in `.github/workflows/build.yml` but has never run because release signing env vars are not set in GitHub secrets.
**Why critical:** Only a release AAB signed with the upload key is uploadable to Play Console.
**Where:** `.github/workflows/build.yml` (release job), `app/build.gradle.kts` (release signing block)
**How:** Set the four `RUWANO_UPLOAD_*` secrets in GitHub, then trigger the release workflow on `main` and verify the `ruwano-release-aab` artifact is produced.
**Reference:** https://developer.android.com/studio/publish/building-app-bundle

### [PENDING] C3. Privacy policy not present in code or listing
**What:** No privacy policy page URL or in-app link exists in the repository. Play requires a privacy policy both in the store listing and accessible from within the app.
**Why critical:** Play Store policy requires a privacy policy for all apps; missing one blocks publication.
**Where:** `app/src/main/res/values/strings.xml`, `AndroidManifest.xml`, store listing
**How:** Draft a privacy policy covering DNS queries sent to Cloudflare, app/window-name access by the Strong layer, no analytics/ads, no data leaving the device. Host it (e.g., GitHub Pages), add the URL to Play Console, and add an in-app link from Settings/Protection screens.
**Reference:** https://support.google.com/googleplay/android-developer/answer/9859455

### [PENDING] C4. Data Safety form not completed
**What:** The Data Safety form in Play Console has not been filled out. The app sends DNS queries to Cloudflare and reads app/window names via the Strong layer — both must be declared accurately.
**Why critical:** Play Console requires Data Safety for every app, even if it claims to collect no data.
**Where:** Play Console > App content > Data safety
**How:** Declare: no data collected (by design), DNS queries to Cloudflare for Families (not linked to identity, not shared), app/window names read locally only (not stored, not sent). State "No data collected" where applicable and explain local-only processing.
**Reference:** https://support.google.com/googleplay/android-developer/answer/10787469

### [PENDING] C5. AccessibilityService disclosure and Play declaration not done
**What:** `SettingsGuardService` is an `AccessibilityService` (`AndroidManifest.xml:85-96`) but Play requires a non-assistive app using Accessibility to show its disclosure in normal use (not only behind menus), plus a Play declaration and demo video.
**Why critical:** Play may reject or remove apps that use Accessibility without proper disclosure and declaration.
**Where:** `app/src/main/java/com/ruwano/launcher/ui/protection/ProtectionScreens.kt:309-330` (dialog added), `settings_guard.xml`
**How:** Keep the in-app disclosure dialog (already added), create a short demo video showing the enablement flow, and submit the Accessibility declaration in Play Console explaining the settings-guard use case.
**Reference:** https://support.google.com/googleplay/android-developer/answer/10964491

### [PENDING] C6. VPN declaration for Play Console not assessed
**What:** `RuwanoVpnService` is declared as `specialUse` foreground service (`AndroidManifest.xml:63-74`). Play's VPN policy requires encryption of data from device to VPN endpoint; the current upstream is plain DNS to Cloudflare on port 53.
**Why critical:** VPN apps must declare their use case in Play Console; plaintext DNS may conflict with VPN policy expectations.
**Where:** `app/src/main/java/com/ruwano/launcher/data/RuwanoVpnService.kt:150-174`, `AndroidManifest.xml`
**How:** Decide whether the local-filter architecture complies, or switch to encrypted upstream DNS (DoT/DoH). Declare VPN use case in Play Console with demo video and justification.
**Reference:** https://support.google.com/googleplay/android-developer/answer/12564964

## HIGH

### [PENDING] H1. targetSdk/commitSdk alignment verified on API 36 only in CI config
**What:** `compileSdk` and `targetSdk` are set to 36 (`app/build.gradle.kts:20,25`) and AGP 8.9.1 / Gradle 8.11.1 are configured (`build.gradle.kts:2`, `gradle/wrapper/gradle-wrapper.properties:3`), but CI has no API-36 device or instrumentation test run.
**Why critical:** API 36 is the current Play submission requirement; behavior changes on API 16/Android 16 are untested.
**Where:** `.github/workflows/build.yml` (no androidTest or API-36 device matrix)
**How:** Add instrumentation tests and/or a Firebase Test Lab / emulator step targeting API 36; test phone/tablet/foldable layouts, rotation, VPN replacement/revocation, denied notifications.
**Reference:** https://developer.android.com/about/versions/16/behavior-changes-16

### [PENDING] H2. `.gitignore` excludes keystores but `app/debug.keystore` remains tracked
**What:** `.gitignore` excludes `*.keystore` and `*.jks` (lines 4-5), but `app/debug.keystore` is already committed in history.
**Why critical:** Committed keystores leak signing material and confuse install-over updates on test devices.
**Where:** `.gitignore:4-5`, git history
**How:** Remove `app/debug.keystore` from tracking (`git rm --cached`), keep it ignored, and regenerate per-machine as documented.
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

### [PENDING] H7. No crash reporting or analytics (by design) — document this
**What:** `PRODUCT.md:21,47` explicitly prohibits analytics/ads SDKs and crash reporting that sends data off-device. No Crashlytics/Sentry configured.
**Why critical:** This is a hard privacy constraint, not a gap — but it must be documented in Data Safety and the privacy policy so reviewers understand why no crash reporting exists.
**Where:** `PRODUCT.md:21`, privacy policy (draft), Data Safety form
**How:** State in privacy policy and Data Safety that no crash reporting or analytics SDKs are integrated by design.
**Reference:** (internal product constraint)

## MEDIUM

### [PENDING] M1. No instrumentation tests directory exists
**What:** The repo has nine JVM unit tests but no `androidTest` directory; CI runs only unit tests.
**Why critical:** UI behavior (navigation, PIN flows, Strong-layer dialogs) is not covered by instrumented tests.
**Where:** `app/src/androidTest/` (missing), `.github/workflows/build.yml:16`
**How:** Add Compose UI tests for ProtectionScreen flows, PIN entry, and Strong-layer disclosure; run them in CI on API 36 emulator.
**Reference:** https://developer.android.com/develop/ui-tests/compose-testing

### [PENDING] M2. DNS upstream is plaintext port-53 DNS
**What:** `RuwanoVpnService.kt:150-174` sends plain UDP to port 53 to Cloudflare resolvers; no DoT/DoH.
**Why critical:** Privacy and Play VPN policy considerations; DNS queries are visible to network intermediaries.
**Where:** `app/src/main/java/com/ruwano/launcher/data/RuwanoVpnService.kt:150-174`
**How:** Evaluate switching to DNS-over-TLS (port 853) or confirm the local-filter architecture meets Play policy; disclose resolver receipt of domain lookups in privacy policy.
**Reference:** https://support.google.com/googleplay/android-developer/answer/12564964

### [PENDING] M3. Strong-layer app-list UI missing Arabic alphabet scroller
**What:** `AppListModel.kt:27-29` computes scroller letters and tests exist (`ArabicSearchAndListTest.kt:43-50`), but `LauncherScreen.kt` never renders the side-letter scroller despite the tutorial promising it.
**Why critical:** Arabic alphabet scroller is a stated product requirement (`PRODUCT.md:51-53`).
**Where:** `app/src/main/java/com/ruwano/launcher/ui/launcher/LauncherScreen.kt:635-734`
**How:** Implement the side-letter scroller using `scrollerLetters` and wire letter-jump interaction.
**Reference:** (internal product requirement)

### [PENDING] M4. Back navigation from Protection status ring goes to Settings instead of Home
**What:** From Home, tapping the protection ring opens Status; Back from Status routes to Settings, requiring a second Back to return Home (`LauncherScreen.kt:314-320, 239-244`).
**Why critical:** Confusing navigation contradicts the calm-friction product principle.
**Where:** `app/src/main/java/com/ruwano/launcher/ui/launcher/LauncherScreen.kt:239-244, 314-320`
**How:** Retain entry route in screen state so Back from Status returns to Home when entered from Home.
**Reference:** (internal product requirement)

### [PENDING] M5. App-list loading/errors shown as "No apps found"
**What:** `AppCatalog` loads asynchronously and on failure only logs and retries; empty list is treated as no-apps state with no loading/error distinction (`LauncherScreen.kt:645-647, 686-695`).
**Why critical:** Users cannot tell whether the list is still loading or failed.
**Where:** `app/src/main/java/com/ruwano/launcher/ui/launcher/LauncherScreen.kt:635-734`, `data/AppCatalog.kt:29-30,109-123`
**How:** Add loading and error states with retry action to the app list UI.
**Reference:** (internal product requirement)

## LOW

### [PENDING] L1. Protection ring touch target is 28dp
**What:** `LauncherPages.kt:122-128` applies 12dp padding then 28dp size then clickable; padding is outside the clickable modifier, giving a 28×28dp hit area below the 48dp accessibility target.
**Why critical:** Below-standard touch target for an accessibility-relevant control.
**Where:** `app/src/main/java/com/ruwano/launcher/ui/launcher/LauncherPages.kt:122-128`
**How:** Increase the clickable area to at least 48×48dp or move padding inside the clickable modifier.
**Reference:** https://developer.android.com/develop/ui/views/accessibility/touch-target

### [PENDING] L2. README references untracked files and v0.1 unported features
**What:** `README.md:5-6,13` references files not tracked in this checkout and describes v0.1 features as unported, conflicting with `PRODUCT.md:31`.
**Why critical:** Stale docs confuse contributors and reviewers.
**Where:** `README.md`
**How:** Update README to reflect current ported capabilities and remove references to untracked files.
**Reference:** (internal housekeeping)

---

## Change log

- 2026-11-10 02:30 - Created from codebase analysis and Play Store requirement research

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

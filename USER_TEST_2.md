# User test 2: findings, causes and fixes (0.3.1)

Tested build: `ruwano-0.3.0-main.apk`. Fixes are on branch `fix/user-test-2`.

Verified here: `:app:testDebugUnitTest` and `:app:assembleDebug` pass, and the device tests compile.
Not verified here: nothing ran on a phone or emulator. The checks to make on a device are at the end.

| # | Finding | Cause | Fix |
|---|---------|-------|-----|
| P1 | "The app wasn't installed" after INSTALL | **Not confirmed.** The message is Android's, and the real reason is only visible on the phone (see "P1: what was checked" below). Two causes are real and were found: (1) the three 0.1.0 test APKs of 7 November each carry a different signing certificate (`187a…`, `2e87…`, `b64c…`); Android refuses an update over a build signed with another key and shows this message. Builds since 0.2.0 share the pinned key (`82c2…`). (2) In child mode with Settings guard on, 0.3.0 closes the installer, so an update of Ruwano itself is stopped too. | (1) Outside the code: remove a 0.1.0 test build once. (2) Protection page: "Allow installing for 10 minutes". versionCode is 4, so this build is an upgrade over 0.3.0. |
| P2 | "Step 1: Allow usage access" does nothing or closes the app | Settings guard lists the usage-access screen as one that can turn protection off. It sent the guardian Home from the screen Ruwano had just opened. With another launcher as default, Home was that launcher, which looked like a crash. | The button opens a two-minute window for that one screen (`GuardPass`). Protection stays open during the visit, so the step shows ✓ on return. |
| P3 | Privacy policy page is empty | The row opened `https://ruwano.app/privacy` in a browser. The page has no content, and a child phone may have no approved browser. | The policy is a page inside the app (`PrivacyPage`), in English and Arabic. |
| P4 | "Turn off protection" does not respond | The confirmation was drawn below the button, which is the last item on a long page: it appeared off the screen. | The confirmation is a dialog. When the wait starts, the page scrolls to the countdown at the top. |
| P5 | Odd pink shape beside the clock, date cut | The status ring: a three-quarter coral arc. The clock column took the whole row, so the ring was pushed against the edge and drawn over the date. | The ring is removed. Problems are sentences at the bottom of the home page. |
| P6 | Protection status page is empty and contradicts Settings | The page listed reasons only. "The filtering service cannot be reached" had no fix button, and Settings showed "Running" for the same filter. | The page and its Settings row are removed. Settings shows one state for the filter: Running, Not running yet, or on but unreachable. |
| P7 | Letter strip in the app list | A jump index, drawn in a 32dp column on the page edge, with no hint of its purpose. | Removed. Search and Settings share the top row; the list has the full width and bottom padding. |
| P8 | Step away: broken title, Phone and Camera as stray words | A 26sp sentence that wrapped before "AM"; text buttons on the bottom edge. | Centered layout: heading, time left (large), end time on one line with a no-break space, three short lines, then Phone and Camera as labeled icon buttons. |
| P9 | Default launcher can be changed in Android settings | Android lets the user pick any home app. The guard matched only screen class names, and the home-app page inside Settings uses the shared `SubSettings` class. | Child mode: another home app in front is covered by the guard (or the watcher) with a page that leads back to Ruwano. The direct home-app picker is closed while Ruwano is the home app. Device owner: Android keeps Ruwano as home. |
| P10 | Filter can be stopped from the notification shade | "Device connected to Ruwano" opens Android's VPN dialog with Disconnect and Forget. | The guard closes that dialog (not the consent dialog). A disconnected filter restarts by itself. The notification text is short and opens Ruwano. |
| P11 | Filter can be removed in Network settings | That page is a `SubSettings` page, so the guard cannot tell it apart. | Not preventable by class name. Handled by its result: after Disconnect the filter restarts within seconds; after Forget, child mode closes the approved apps until the filter is allowed again, and the home page says so. |
| P12 | Website filter can be switched off inside Ruwano | The switch in Settings called stop directly. | Child mode: switching off opens the PIN screen; the button is on the Protection page. Self-lock mode is unchanged (no PIN exists there). |
| P13 | "Blocked by Settings guard" although installing was possible | The line read only Android's list of switched-on services. A service can be listed while it is not running (after a crash or forced stop). The installer screens were also matched by a fixed list of names. | The guard reports whether it is connected; "On" and "Blocked" need both. A stuck guard shows "Not working" with the fix. Every install screen of the installer package is covered. |
| P14 | No message when a blocked app is opened from another app | The guard pressed Home. No message was ever shown; with the watcher on, its cover flashed and Home removed it. | The guard opens `BlockedActivity`: the app's name, the reason, and a button to Ruwano. It stays until the person leaves. |

## P1: what was checked

- Signing: `apksigner verify --print-certs` on every test APK found on the build machine. The 0.2.0 build of the first test (16.90 MB) and this build both use `82c2…`, so a 0.3.0 update over that 0.2.0 build is not a key mismatch.
- Manifest of this build (`aapt2 dump badging`): package `com.ruwano.launcher`, versionCode 4, no `testOnly`, targetSdk 36, minSdk 26.
- Not checked, because it needs the phone: the reason Android gives. Either command shows it:
  - `adb install -r ruwano-0.3.1.apk` prints the failure code (for example `INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
  - `adb logcat -s PackageManager PackageInstaller` while installing from the file manager.
- If the app opens with the new version number after the message, the install worked and only the file manager's message is wrong.

To install this build over 0.3.0 while Settings guard is on (0.3.0 has no "Allow installing" button): Protection → Turn off protection → Start the wait (the question is below the button in 0.3.0: scroll down). The guard stands down during the wait. Install, then Protection → Cancel turning off. (No longer true from 0.6.12: the guard stays on during the wait. Use "Allow installing for 10 minutes".)

## Decisions made in this pass

- The guard still reads class names only, never on-screen text (brief D-14). P9 and P11 are therefore handled by their result, not by closing the settings page.
- The guardian's windows live in memory only and use the monotonic clock. A restart closes them.
- In Self-lock mode the website filter still switches off without a wait. A delay there is a product decision.
- No always-on VPN in device-owner mode: with a DNS-only tunnel, lockdown could cut the internet, and it cannot be tested here.

## Check on a device

1. Child mode, Settings guard on. Protection → "Step 1: Allow usage access" → the Android screen opens → allow → Back → the step shows ✓.
2. Protection → "Turn off protection" → a dialog → "Start the wait" → the countdown is visible at the top.
3. Settings → Privacy policy → text is shown.
4. Home: no shape beside the clock; the full date is visible.
5. App list: no letters; the last app scrolls fully into view.
6. Support → Step away 15 minutes: layout as described, Phone and Camera open.
7. Android settings → Home app → choose another launcher → press Home → Ruwano's page appears → "Go to home screen" opens Ruwano.
8. Notification shade → "Device connected to Ruwano" → Ruwano's page appears instead of the Disconnect dialog.
9. Network settings → VPN → Disconnect: the key icon returns within seconds. Forget: approved apps close and the home page offers to turn the filter on.
10. Settings → Website filter switch off → the PIN screen opens.
11. Open an APK from a file manager → "Installing is locked". Protection → "Allow installing for 10 minutes" → the APK installs.
12. WhatsApp → Settings → Also from Meta → Facebook → "… is not available", and it stays.

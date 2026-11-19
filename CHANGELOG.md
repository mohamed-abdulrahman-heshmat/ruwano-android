# Changelog

## 0.4.0 (versionCode 5)

Features brought over from Satr (the owner's own Kotlin rebuild of HaramBlur), written again to fit Ruwano.

### Added
- Website filter: a short list of adult sites shipped with the app. Optional, off by default ("Your list" → "Check new sites online"): each new site name is checked once by the public DNS for Family site check; a site it calls adult is closed from the next visit (answers kept a week on the phone).
- Daily time limits per app (15 min to 3 h). A notice 5 minutes before; when the time is up the app is covered until midnight. In Self-lock a longer limit, or no limit, starts the next day. Self-lock: from the app's long-press menu. Child mode: in Approved apps. Needs Settings guard or the app watcher.
- Quick Settings button: shows whether the website filter is running and opens Ruwano. It switches nothing off.
- Settings → "Cover people on screen": with Android's screen-sharing consent, faces and people in any app are covered with pixel blocks, checked on the phone (MediaPipe face and person models, Apache 2.0). Nothing is recorded or sent.

### Added from the competitor review (`COMPETITOR_GAPS.md`)
- Protection → "Your list": optional site groups (AI chat and image sites, social media, shopping), closing in-app browser tabs, and your own sites and words in site names. Adding is instant; removing waits 24 hours in Self-lock and needs the PIN in child mode.
- The "not available" page shows a calm line that changes each visit, and a one-minute breathing exercise.
- Support: breathing exercise, best run of the day counter ("Start again" keeps it, no record of restarts), counts of sites and apps Ruwano closed (numbers only), an encrypted private journal with an optional mood word, and an opt-in daily calm line.
- Help: what to do when the phone stops Ruwano to save battery (Xiaomi, Oppo, Samsung and others), with a button to Ruwano's app page.
- Ruwano now asks for notification permission (Android 13+) when a time limit or the daily line is switched on.

### Audit of this version
- Self-lock: a time limit could be lifted in the moment it ran out. Loosening now waits for the next day (asymmetric locking).
- The online site check sent site names to a second service by default. It is now opt-in (privacy rule D-21).
- Time used today is worked out from the day's screen events; Android's ready-made totals are not cut at midnight.
- "Sites closed" no longer counts browsers probing encrypted-DNS endpoints, and now counts sites the resolver closed.
- "Cover people on screen" follows a rotated screen, and its covers allocate nothing while drawing.
- The journal page is kept out of screenshots, Recents and screen sharing.
- Nothing is copied to the cloud or to a new phone (Android 12+ data-extraction rules).
- Logs no longer name an app that failed to open or load its icon (D-21).
- The Settings guard checks time limits without reading Android's usage data on the main thread.
- New Arabic text follows the app's Standard Arabic wording.
- Removed 5 unused texts; lint: 0 errors.

### Known limits
- "Cover people on screen" cannot be locked: Android lets anyone stop screen sharing from the notification shade. It makes the APK about twice as big (34 MB instead of 16 MB), ARM phones only, and uses battery.
- With the online check on, the first visit to a new adult site that the filtering resolver misses still opens; it is closed after the answer arrives.
- In Self-lock, waits that use the phone's clock (list removals, looser limits, pauses) can be cut short by changing the phone's date. The protection lock itself does not use the clock.
- This build has ARM code only, so the CI emulator step (x86_64) may not install it; that step was already allowed to fail.

## 0.3.1 (versionCode 4)

Fixes from the second user test. Each finding, its cause and its fix are in `USER_TEST_2.md`.

### Fixed
- "Step 1: Allow usage access" now opens the Android screen. Settings guard used to close that screen for the guardian too. After you allow access and come back, the step shows ✓ (P2).
- "Turn off protection" and "Switch to protecting myself" now ask in a dialog. The question used to appear below the last button, off the screen, so the button looked dead (P4).
- Privacy policy opens inside the app and has real text. It used to open an empty web page (P3).
- The odd pink shape beside the clock is gone, and the date is no longer cut (P5).
- Settings guard is shown as "On" only when it is really running. If Android lists it as on while it is not running, the page says "Not working" and tells you how to fix it (P13).
- Every install screen of the system installer is covered in child mode, whatever it is called on that Android version (P13).
- A closed app or screen now shows a page that says what happened and stays until you leave it. Before, you were sent Home with no message (P14).

### Changed
- "Protection status" is removed from Settings. A problem is now one plain sentence on the home page, and each state is shown where you change it. The website filter no longer shows "Running" when the filtering service cannot be reached (P6).
- App list: the side strip of letters is removed. The search field and the Settings button share the top row, and the last row scrolls fully into view (P7).
- Step away: one centered message with the time left as the large element, the end time on one line, and Phone and Camera as icon buttons (P8).
- Child mode: turning the website filter off needs the PIN. The switch in Settings opens the PIN screen, and "Turn off the website filter" is on the Protection page (P12).

### Added
- Child mode: if another home app replaces Ruwano, Settings guard or the app watcher covers it and sends the child back to Ruwano. On a phone where Ruwano is the device owner, Android keeps Ruwano as the home app (P9).
- Settings guard closes Android's "Disconnect VPN" dialog, and a website filter that was disconnected from Android's screens starts again by itself (P10, P11).
- Protection page, child mode: "Allow installing for 10 minutes", so the guardian can install an app, or an update of Ruwano, while Settings guard is on (P1, P13).
- The notification of the website filter is short enough to read, and tapping it opens Ruwano (P10).

### Known limits
- "The app wasn't installed" (P1) comes from Android, and its reason is not confirmed: it needs a look at the phone (`USER_TEST_2.md` says how). Two real causes were found. The 0.1.0 test builds were each signed with a different key, and Android refuses an update signed with a different key; builds since 0.2.0 share one debug key. And in 0.3.0, Settings guard in child mode also stopped an update of Ruwano itself.
- Without Settings guard or the app watcher, Ruwano cannot stop another home app or a VPN change: Android gives a normal app no way to do that. The Protection page says so.
- Settings guard matches screens by class name only (brief D-14). The VPN and home-app pages that open inside Android's Settings list share one class name with every other settings page, so they are not closed. The result is handled instead: another home app is covered, and the filter restarts or the apps close.

## 0.3.0 (versionCode 3)

### Fixed
- The app no longer closes when you tap "Allow usage access" or "Allow display over other apps" on phones that lack those screens. You see a message instead (P1).
- The Ready, Protection and Status screens no longer show protection as complete when it is not. In child mode, they warn when blocked apps can still open, or apps can still be installed, from inside other apps (P2, P3).
- Settings guard now also stops a child from allowing "install unknown apps" and from installing APK files (child mode only) (P3).
- The website filter (DNS) is now off until you turn it on. The screens show whether it is really running (P5).

- "Turn on uninstall protection" opens the Android screen again.
- Updating from an older version keeps a website filter that was already on.

### Added
- A paused app shows "Parent: enter PIN". After the PIN, Approved apps has "Resume now" for that app.
- In child mode, the home screen tells you when newly installed apps are waiting for your approval.
- On a phone where Ruwano is the device owner, Android itself now blocks installs from outside Play Store in child mode.

### Changed
- Dialogs and buttons use Ruwano's own colors everywhere (no purple defaults).
- Ready: the title follows the real state. Every line says on or off, with a real Fix button and a Continue button (P6).
- Protection: grouped into clear sections. Actions that weaken protection are in coral at the end. Each permission step shows ✓ once granted (P7).
- Approved apps: checkboxes, search, an "N of M approved" count, Approve all and Clear all, and warnings for app stores and chat apps. Arabic names come first on an Arabic phone (P8).
- A paused app now shows a full-screen notice with the time left, without blaming the child (P9).
- Simpler wording in English and Arabic, a privacy card, higher-contrast text, an aligned back arrow, and 48dp touch targets (P10, P11).

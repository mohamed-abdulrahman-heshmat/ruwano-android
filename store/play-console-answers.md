# Play Console answers for Ruwano 0.6.14

Written from the code on `main` (release audit of 2026-12-02, `docs/RELEASE_AUDIT.md`). Earlier text was for
0.6.12; every place that changed since is updated here. Official pages read on 2026-11-13; the two accessibility pages
re-read on 2026-11-14 for the Settings Guard decision:

- Permissions and APIs that Access Sensitive Information (answer/16558241); it holds the list of what the
  Accessibility API "cannot be used to" do
- Use of the AccessibilityService API (answer/10964491); `isAccessibilityTool`, disclosure, declaration,
  autonomous actions (it does not repeat that list)
- Use of VpnService (answer/12564964)
- Foreground services (answer/13392821) and target API level (answer/11926878), read in the 0.6.1 pass

Items marked **NEEDS OWNER** are decisions or facts only the owner has.

## 0. What the policies require, and whether Ruwano honestly fits

### VpnService

| The policy requires | Ruwano 0.6.14 | Fit |
|---|---|---|
| VpnService only for apps where VPN is the core function, or for a listed exception: parental control, app usage tracking, device security, network tools, web browsing, enterprise, carrier | Not a VPN product. Uses a local tunnel for content filtering in a parental-control / self-control app. | **Fits the parental-control and device-security exceptions.** Declare it that way. |
| "Document use of the VpnService in the Google Play listing" | Not written yet. | **NEEDS OWNER:** one sentence in the listing. |
| "Must encrypt the data from the device to the VPN tunnel endpoint" | The tunnel ends on the phone. Since 0.6.2 the lookups that leave the phone go by DNS over HTTPS (TLS), with no plain fallback. | **Fits now** (it did not in 0.6.1). Checked on the emulator: packets on port 443 only, none on port 53. |
| No collection of personal or sensitive data without prominent disclosure and consent | Dialog "Before you turn this on" with Continue / Not now before Android's VPN prompt. It names the data (site names) and the receiver (Cloudflare for Families). | **Fits.** |
| Must not redirect or manipulate other apps' traffic for monetization | Only DNS lookups are answered; safe-search hosts are answered with the providers' own safe-search addresses. No ads, no monetization. | **Fits.** Mention safe search in the declaration so it is not a surprise. |
| Declaration form with a video (90 s or less): opening the app, the disclosure, declining and re-triggering it, the VPN in use | Script A in `review-video-script.md`. | To record. |

### AccessibilityService API

| The policy requires | Ruwano 0.6.14 | Fit |
|---|---|---|
| Only tools for people with disabilities may set `isAccessibilityTool="true"` | `isAccessibilityTool="false"`. | **Fits.** |
| Prominent in-app disclosure and consent: in the app, in normal use, says what data is accessed and how it is used, needs an affirmative action, separate from other disclosures | Dialog "Before you turn on Settings Guard" with its own continue action, shown before Android's accessibility settings. One text per mode, each listing exactly what is covered in that mode. | **Fits**, a reviewer decides whether the Protection page counts as "normal use". |
| Declaration form and a video | Script B. | To record. |
| No autonomous actions: nothing that plans and executes actions on its own | The service performs no taps, gestures or input. Fixed rules: "this screen opened, show Ruwano's page over it", and in apps the person or guardian picked by hand, it goes back (`GLOBAL_ACTION_BACK`, at most three times) when an app whose links the person or guardian closed opens a web page inside itself. Its other action: if Ruwano's page cannot open, it goes to the Home screen once (`performGlobalAction(GLOBAL_ACTION_HOME)`). `canRetrieveWindowContent="false"`. | **Fits.** |
| Cannot be used to "change user settings without their permission" | It changes no setting. | **Fits.** |
| Cannot "Change user settings without their permission or prevent the ability for users to disable or uninstall any app or service unless authorized by a parent or guardian through a parental control app or by authorized administrators through enterprise management software" (exact wording, answer/16558241) | **Guardian mode** (set up by a parent behind a PIN): covers Android's screens for Accessibility, Device admin apps, VPN and the VPN disconnect dialog, Private DNS, Developer options, Usage access, Display over other apps, other users and the guest, Reset options and Erase all data, and the default home app choice. **Self-lock mode: covers no Android settings screen at all**, and does not turn the filter back on after "Disconnect". In both modes it never covers the uninstall screen itself. In Guardian mode, while Ruwano is a device admin, it also covers Android's screen that turns off Ruwano's device admin (`DeviceAdminAdd`), which Android opens from Uninstall in App info: to uninstall, the parent turns protection off in Ruwano first. In Guardian mode it stays on during the removal wait ("Forgot PIN" starts that wait without the PIN); the way out needs none of the covered screens, because Finish releases the device admin itself. | **Fits.** Guardian mode is the parent/guardian exception of a parental control app. Self-lock mode does not use the exception, because it prevents nothing in Android's settings. |
| Cannot "Work around Android built-in platform security controls, privacy controls and notifications" | It does not dismiss or hide system dialogs or notifications. (The separate opt-in Notification access listener removes notifications only of apps the person or guardian made unavailable or whose notifications they turned off by hand, never system or call notifications; see section 5.) Settings screens are covered in Guardian mode only, under the exception above. On Android 12 and later, while the person's screen cover runs, it draws the cover's blocks as its own windows: Android draws such blocks from a normal app at 80% opacity, so faces showed through. The blocks lie only over faces and people the cover found and never take a touch. | **Fits, with a risk:** a reviewer could read the blocks as going around the 80% limit that protects taps. The declaration states it. If Play objects, one constant (`CoverHost.ACCESSIBILITY_COVERS_FROM`) turns it off. |
| Cannot change the interface in a deceptive way | The cover is Ruwano's own page that says the screen is not available and why. | **Fits.** |

What Ruwano does not do, in any mode: hide itself, or run hidden
processes. In Self-lock mode "Forget VPN" and "Disconnect" in Android settings always work. In Guardian mode
those screens are covered (the parent/guardian exception) and the filter is turned off in Ruwano with the PIN;
see section 3.

## 1. Data safety

Use `store/network-requests.md` as the source.

- Does the app collect or share user data? **Yes, in one case**; be exact rather than answering "no data":
  - Web browsing history > *site names looked up* go to Cloudflare for Families (DNS resolver) while the
    website filter is on. In the form: **Collected: Yes**, purpose App functionality, optional (the filter is
    off until the person turns it on), encrypted in transit, not linked to an account (Ruwano has no accounts).
    **Shared: Yes** is the careful answer: Cloudflare processes the names under its own policy, not on
    Ruwano's behalf. (Transfers to a service provider acting for the app are exempt from Shared, which does not
    describe this service.)
  - The online site check (DNS for Family) of 0.6.8 was removed; nothing else leaves the phone.
- Encrypted in transit? **Yes**: DNS over HTTPS.
- Can users request deletion? Nothing is kept by Ruwano off the phone; there is no account. On the phone the
  resolver's answers are kept in memory only, for minutes, and never written to storage.
- Not collected: location, contacts, photos, audio (journal voice notes stay on the phone), messages, identifiers, device information, app list, screen
  content (processed on the phone only, in memory), notifications, scroll distances, diagnostics, crash logs.
- Audio, for the record: journal voice notes (`RECORD_AUDIO`, asked when the person taps "Record your voice")
  are recorded and encrypted on the phone and never leave it, so Play does not count them as collected. Answer
  **Audio > Voice or sound recordings: not collected**; the privacy policy describes them.
- Contacts, for the record: "Someone you trust" uses Android's contact picker (`ACTION_PICK`, no
  `READ_CONTACTS` permission). Ruwano receives only the one name and number the person picks and keeps them on
  the phone. Nothing leaves the phone, so Play does not count it as collected; the privacy policy says it.

## 2. Accessibility API declaration

- Service: `SettingsGuardService`. `isAccessibilityTool="false"` (it is not a tool for people with disabilities).
- What it reads: window-changed events only (`typeWindowStateChanged`), i.e. the package name, the screen
  class name and the window's title (the event's first text item). The title is used only in Guardian mode, only
  for Android Settings windows, to recognise a guarded page that opens under the generic `SubSettings` class: it
  is compared on the phone with Android Settings' own page titles and Ruwano's own service names.
  Only while an app whose links the person closed is in front, the service also asks for `typeViewFocused`, and for
  a few seconds after going back `typeWindowContentChanged`. From these it reads the package name and the class name
  of the part (is it `android.webkit.WebView`), nothing else; a focus event can carry the text of a field, which
  Ruwano does not read.
  `canRetrieveWindowContent="false"`: it cannot read the window's content, fields or what is typed.
- What it does depends on the mode the person chose at setup. It performs no taps, gestures or input in any
  mode. It has two actions: it goes back (`GLOBAL_ACTION_BACK`, at most three times) when an app whose links the person or guardian closed opens a web page inside itself, and it goes to the Home screen once if Ruwano's page cannot open. Deterministic rule: "this screen opened, show Ruwano's 'not available' page over it".
  - **Guardian mode (parental control, set up by a parent behind a PIN):** covers apps that are not available
    (not approved, paused, out of daily time, or closed while the website filter is not running), also when
    opened from inside another app; Android's screens that can
    switch the protection off (Accessibility, Device admin apps, VPN and the VPN disconnect dialog, Private
    DNS, Developer options, Usage access, Display over other apps, other users and the guest, Reset options and
    Erase all data, default home app choice); screens that install apps from outside Play Store; another home
    app. Turns the website filter back on if it was disconnected. The parent opens short windows for usage
    access, Display over other apps and installing with the PIN.
  - **Self-lock mode (an adult on their own phone):** covers only apps the person hid or paused or whose daily
    time is used up, also when opened from inside another app. **It covers no Android settings screen**, so the person can turn the service, the VPN and every
    permission off in Android at any time.
  - Both modes: never covers the uninstall screen itself, and stays on during the removal wait. Guardian mode
    also covers the screen that turns off Ruwano's device admin while Ruwano is an admin (see above).
  - Both modes (0.6.8): when an app the person chose for the screen cover ("Apps to cover") comes to the
    front while the cover is off, it shows a reminder notification. The package name is compared on the
    phone; nothing is stored or sent.
  - Both modes (0.6.8), Android 12 and later: while the person's screen cover runs, the cover's blocks are drawn
    as the service's windows (`TYPE_ACCESSIBILITY_OVERLAY`), not touchable, only over the faces and people the
    screen cover found. Android draws blocks from a normal app window at 80% opacity, so faces showed through.
    The service reads nothing for this; the screen cover finds the faces (MediaProjection, section 4).
- Data: used on the phone at that moment; not stored, not sent.
- In-app disclosure: a dialog "Before you turn on Settings Guard" with an explicit continue action is shown
  before Android's accessibility settings open. Its text is chosen by mode and lists exactly what is covered
  in that mode (the lists above).

**Text for the declaration form** (paste; about 1,800 characters; check the form's limit):

> Ruwano is a parental control and self-control launcher. Its accessibility service, Settings Guard, is
> optional and off by default. It uses window-changed events (package name, screen class name and, for
> Android Settings windows in parental control mode, the window title, to recognise a settings page) and, only while an app whose links the user closed is in
> front, the class name of the focused or changed part, to recognise a web page;
> canRetrieveWindowContent is false, so it does not read screen content or input. It changes no setting and
> performs no taps or input. It has two actions: it goes back when an app whose links the user closed opens a web page inside itself, and it goes to the Home screen once if Ruwano's page cannot open. When a screen that Ruwano must not show comes to the front, it opens
> Ruwano's own page saying why. In parental control mode, set up by a parent behind a PIN, this includes
> Android's screens that could switch the protection off (Accessibility, Device admin, VPN, Private DNS,
> Developer options, Usage access, Display over other apps, other users, Reset options, home app choice) and
> app install screens; this is the parent/guardian
> authorization the policy allows. In self-control mode it only covers apps the user hid, paused or limited,
> and never covers any Android settings screen. It never covers the uninstall screen itself; in parental
> control mode it covers the screen that turns off Ruwano's device admin while protection is on, so a child
> cannot remove protection without the parent, who turns it off in Ruwano. In both modes it
> also shows a reminder notification when an app the user chose for the screen cover opens while the cover
> is off. While the user's screen cover runs (Android 12 and later), it draws the cover's blocks over the faces
> the cover found, because Android shows such blocks from a normal app at 80% opacity; they never take touches.
> Nothing is stored or sent. A prominent disclosure with an explicit continue action is shown before Android's settings open.
- Honest limits to state if asked: the guard recognises screens by class name, and by window title for the
  generic `SubSettings` screen, so a settings page whose title a phone maker renamed is not recognised on some
  phones; other users or guest mode are not covered unless Ruwano is the device owner; safe mode starts the
  phone without Ruwano. The Guardian disclosure in the app says all three (0.6.14).

### Second accessibility service: cover helper (`CoverScrollService`, 0.6.13; pictures since the next version)

- Optional, off by default, only for the screen cover. `isAccessibilityTool="false"`.
- Events: `typeViewScrolled` only. It uses the scroll distance in pixels (`scrollDeltaY`) of the apps chosen for
  the cover, while the cover runs, so the covers move with the picture between frames. Some apps (Flutter) give no
  distance; for them it uses where the list is, its length and number of items (`scrollY`, `maxScrollY`, `itemCount`)
  and whether the kind of view is named. It reads no text or input, performs no action, stores and sends nothing.
- Android 12 and later: it draws the cover's blocks (`TYPE_ACCESSIBILITY_OVERLAY`, not touchable) when Settings Guard
  is off, for the same reason as Settings Guard does (above), and with the same risk.
- Android 14 and later: `canTakeScreenshot="true"` (only in `res/xml-v34`). While the user's screen cover runs, it takes
  a picture of the app window in front (`takeScreenshotOfWindow`), because a shared screen shows Ruwano's own covers
  and the face under a cover cannot be checked. It then also asks for the list of windows
  (`flagRetrieveInteractiveWindows`) and uses only their type, place, size and order. The picture is examined in
  memory by the on-device models and dropped. No picture is taken before the user accepts the in-app disclosure;
  users who turned the service on before this version see the new notice in the cover's settings, and no picture is
  taken until they accept it. Secure windows are refused by Android.
- `canRetrieveWindowContent="true"` is set in its config. **To check on a phone before submitting:** whether
  `scrollDeltaY` still arrives with it set to false. If it does, set it to false (audit B3). If it does not, say
  in the declaration that the flag is needed only to receive the scroll numbers and that the service never reads
  a window's text or content tree. On Android 14 and later the list of windows needs it too, so it stays true there.
- In-app disclosure (0.6.14): a dialog "Before you turn on the cover helper" with "Continue", shown before Android's Accessibility settings open.
- Declaration text (add to the form after the Settings Guard text):

> A second optional service, the cover helper, serves the user's screen cover, only while the cover runs and in
> the apps the user chose for it. It uses how far a list scrolled (a number of pixels), or where the list is, how
> long it is and how many items it has, so the covers move with the picture, and it draws the covers. On Android 14 and later, after the user agrees in the app, it takes pictures of
> the app window in front, without the covers, to find faces, people and explicit images under them. Each picture is
> examined in memory on the device and dropped at once; none is stored or sent. It does not read text or input and
> performs no action. A prominent disclosure with an explicit continue action is shown
> before Android's settings open.
- Risk: none known after the Guardian-only change; see section 0.

## 3. VpnService declaration

- Is VPN the core functionality? **No.**
- Permitted functionality: **parental control** (and device security: content filtering).
- What it does: a local tunnel that receives DNS lookups only (one fake DNS address is routed; all other
  traffic never enters the tunnel). Each lookup is checked against the lists on the phone and forwarded,
  encrypted (DNS over HTTPS), to Cloudflare for Families.
- It answers one reserved name itself (`filter-check.ruwano.invalid`), so Ruwano can check that the phone's
  lookups really reach the filter before it says the filter is running. Nothing about it leaves the phone.
- In-app disclosure: dialog "Before you turn this on" with Continue / Not now, shown before Android's VPN prompt.
- Store listing must mention the VPN use (policy requirement). **NEEDS OWNER:** add one sentence to the listing.
- Who can end it depends on the mode (audit B5; never write "can always be disconnected" without the mode):
  - **Self-lock mode:** "Disconnect" and "Forget VPN" in Android settings work and Ruwano does not try to
    prevent them. After that the tunnel is closed, Ruwano's notice says "The website filter is OFF", and one tap
    on the notice starts turning it on again (Ruwano's disclosure, then Android's prompt). Turning the filter
    off inside Ruwano waits 90 minutes and then asks the person to confirm.
  - **Guardian mode:** Settings Guard covers Android's VPN screens and the disconnect dialog, and Ruwano starts
    the filter again if it is disconnected. The parent turns it off in Ruwano with the PIN.
  - **Device owner** (optional, set up by an adult with adb): Android keeps the filter connected (always-on VPN,
    `DISALLOW_CONFIG_VPN`). "Finish turning off" in Ruwano releases it.
  No text in the app or the listing may say that protection cannot be turned off: the PIN holder can always
  turn it off.

## 4. Foreground services

| Service | Type | Use to declare | If the system defers or stops it |
|---------|------|----------------|----------------------------------|
| `RuwanoVpnService` | `specialUse` | "On-device DNS filter that checks site names against the disclosed resolver". Started by the person turning on the website filter; must run while the filter is on. | Sites stop being filtered until it restarts; the app shows a "filter is OFF" notice. It is started again at the next start of the app's process and by a 15-minute check. |
| `ForegroundWatcherService` | `specialUse` | "Reads which app is in front to cover apps the guardian or the user closed". Started when the person turns on the app watcher. | A closed app could be opened without the cover. Started again the same way. |
| `ScreenCoverService` | `mediaProjection` | Screen capture started by the person from "Cover people on screen", after Ruwano's disclosure and Android's own consent prompt each time. Frames are analysed on the phone to draw covers; nothing is recorded or sent. | Covers stop; the switch shows Off and a notice says the cover is off. It cannot restart without the person. |

Each needs a short video (see `review-video-script.md`). `specialUse` is reviewed case by case; Google may
ask to use another type or refuse. Android's `systemExempted` type also covers VPN apps (Settings > VPN) and
device admin apps; Ruwano keeps `specialUse` for now because switching needs a phone test (Android refuses the
type when the app does not qualify). If review asks, move `RuwanoVpnService` to `systemExempted` with
`FOREGROUND_SERVICE_SYSTEM_EXEMPTED`. No other type fits the app watcher.

## 5. Other permissions

- `PACKAGE_USAGE_STATS` (usage access): used to know which app is in front and how long each app was in front
  today (closed apps, daily limits), and, for the screen cover's chosen apps (0.6.8), whether one of
  the chosen apps is in front, so the cover works only there. In-app disclosure: dialog "Before you allow usage access" with an
  explicit continue action, shown every time before Android's usage-access screen (new in 0.6.2).
- Screen capture (MediaProjection): in-app disclosure "Before you turn on the screen cover" with an explicit
  continue action, shown every time before Android's prompt (new in 0.6.2). It says that Ruwano sees
  everything shown on the screen. On Android 14 and later Ruwano asks Android for the whole screen (0.6.8):
  the cover chooses apps itself, so Android's "single app" choice is not offered.
- Notification access (`BIND_NOTIFICATION_LISTENER_SERVICE`, `QuietNotificationService`, new in 0.6.14): opt-in
  "Quiet notifications" in General settings. In-app disclosure "Before you allow notification access" with an
  explicit continue action, shown before Android's Notification access screen. "Other apps' notifications" (Settings, or
  Protection with a Guardian) uses the same access and has its own disclosure text with the same title and continue
  action: it cancels the notifications of the apps the person ticked, except calls, missed calls, alarms, full-screen and
  ongoing ones, and reads only the sending package and the kind (category and flags). Quiet notifications reads only the sending
  package and whether the notification is a call, and cancels notifications of apps that are hidden or
  closed in Ruwano or paused for longer than a day; those of apps out of time today, or whose pause ends within a day, are
  snoozed until then. It never reads notification text, and stores and sends nothing. Calls, system parts Ruwano
  does not list and Ruwano's own notices are never removed. The person turns it off with the
  switch or in Android settings. Data safety: nothing collected (processed on the device only).
- `SYSTEM_ALERT_WINDOW`: draws the covers over other apps. No form; describe in the listing.
- `REQUEST_DELETE_PACKAGES`: opens Android's own uninstall dialog for an app the person chose in the launcher
  menu. No form at the time of reading; standard for launchers.
- Device admin (`RuwanoAdminReceiver`): optional, so Android disables Uninstall for Ruwano while the lock is
  on. **Honest risk:** apps that make themselves hard to remove are looked at closely. It is opt-in, disclosed
  and can be turned off with the PIN or after the wait. **NEEDS OWNER:** describe it in the listing.
- `RECEIVE_BOOT_COMPLETED`: restarts the filter and the app watcher after a restart.
- `QUERY_ALL_PACKAGES`: **not used**; the manifest lists `<queries>` instead: launchable apps, the dialer,
  the camera, Settings, home apps, clock apps (`SET_ALARM`, so bedtime lets a morning alarm ring), WhatsApp and
  WhatsApp Business by package name (the trusted-person card), and (0.6.8) apps that open web links, so browsers
  are suggested first when the person chooses the apps the screen cover works in. One entry is broad: any app with
  a `MAIN` activity and no category, so the watcher still sees an app that hid its launcher icon (Guardian mode).
  It is not the restricted permission, but it makes most installed apps visible; if review asks, explain it as
  the parental-control use. The list of apps never leaves the phone.
- `POST_NOTIFICATIONS` (asked on Android 13 and later when the person turns on the website filter or the screen
  cover's reminder): one ongoing protection notice, the "filter is OFF" notice, the "screen cover is OFF" notice,
  the reminder that an app chosen for the cover opened while the cover is off, "App watcher stopped", "Uninstall
  protection is off", "Your wait is over" (a removal wait ended), a warning before an app's daily time ends, and
  "You are still trying it first" after 3 and 7 days in Test mode. The last two follow the reminders switch.
- 0.6.13 added `BIND_ACCESSIBILITY_SERVICE` for the scroll service (section 2) and 0.6.14 the notification
  listener above; no other permission was added since 0.6.2.
- Device owner (optional, set once with adb by an adult; never asked for in the app's normal flow): blocks
  uninstall, Force stop, Clear data and safe mode and keeps Ruwano as the home app, in both modes, because the
  adult chose it with a computer. In Guardian mode it also refuses installs from outside Play, new users, a
  guest, work and private profiles, factory reset (owner, 2026-12-16), and date, time and private DNS changes.
  "Finish turning off" releases all of
  it. If review reads the Self-lock part as "blocking removal by the user", limit it to Guardian mode (audit B4).

## 6. Other App content items

- Privacy policy URL: **NEEDS OWNER.** The app shows the policy on its own Privacy page; Play also needs it
  at a public address (text: `store/privacy-policy.md`).
- Target audience and content: **NEEDS OWNER.** If children are in the target audience, the Families policy
  applies (stricter data rules). The app is installed and set up by an adult guardian or by an adult for
  themselves; declaring adults (18+) as the audience matches that.
- Ads: none. In-app purchases: none found in the code.
- Content rating questionnaire: the app shows no content of its own. It contains an image model that
  recognises explicit pictures in order to cover them; it contains no such pictures.
- Sensitive use case the reviewers may ask about: on-device judgement of women / men, and of whether a face
  is a child, from faces (stated in the in-app disclosure). It is a
  filter choice made by the user, runs on the phone, stores nothing. **NEEDS OWNER:** decide how to describe
  it in the listing.

## 7. Blockers

- The 0.6.1 blocker (no disclosure before screen capture) is **closed** in 0.6.2.
- The 0.6.1 risk (plain DNS against the VPN encryption rule) is **closed** in 0.6.2.
- **Closed:** Settings Guard in Self-lock mode against the accessibility rule on preventing users from
  disabling a service. The owner decided: Android settings screens are covered in Guardian mode only
  (`OWNER_DECISIONS.md`).
- **Open (NEEDS OWNER):** the VPN sentence in the store listing; the privacy policy address.
- **Open (phone test):** `canRetrieveWindowContent` of the cover helper below Android 14 (section 2).
- **Risk, kept and disclosed:** the accessibility overlay for the cover's blocks on Android 12+ (section 0).
  If review objects, turn it off with `CoverHost.ACCESSIBILITY_COVERS_FROM` (audit B7).

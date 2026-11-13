# Play Console answers for Ruwano 0.6.1

Written from the code on `release/store-ready`. Policy pages read on 2026-11-13:
AccessibilityService API (answer/10964491), VpnService (answer/12564964), foreground services (answer/13392821),
target API level (answer/11926878). Items marked **NEEDS OWNER** are decisions or facts only the owner has.

## 1. Data safety

Use `store/network-requests.md` as the source.

- Does the app collect or share user data? **Yes, shared/processed off device in two cases**; be exact rather
  than answering "no data":
  - Web browsing > *site names looked up* go to Cloudflare for Families (DNS resolver) while the website filter
    is on. Purpose: app functionality (filtering). Not linked to an account; Ruwano has no accounts.
    Processed ephemerally by Ruwano (not stored). Whether Google counts a DNS resolver as "sharing" is not
    stated on the policy pages. **NEEDS OWNER:** choose "shared with a service provider for app functionality"
    (the careful answer).
  - The same data type goes to DNS for Family when the optional online check is on (plus the phone model in
    the default User-Agent header, device info).
- Encrypted in transit? **No for the DNS lookups** (plain DNS), yes for the online check. Answer "No" unless
  the lookups are moved to DNS over TLS/HTTPS first. **NEEDS OWNER.**
- Can users request deletion? Nothing is kept by Ruwano off the phone; there is no account. The answers of
  the online check on the phone are cleared when the filter is turned off.
- Not collected: location, contacts, photos, messages, identifiers, app list, screen content (processed on
  the phone only, in memory), diagnostics, crash logs.

## 2. Accessibility API declaration

- Service: `SettingsGuardService`. `isAccessibilityTool="false"` (it is not a tool for people with disabilities).
- What it reads: window-changed events only (`typeWindowStateChanged`), i.e. the package name and the screen
  class name. `canRetrieveWindowContent="false"`: it cannot read text, fields or what is typed.
- What it does: when a closed app or a system screen that can switch the protection off comes to the front,
  it opens Ruwano's own "not available" page over it. It performs no taps, gestures or input. Deterministic
  rule: "this screen opened, show the cover".
- Data: used on the phone at that moment; not stored, not sent.
- In-app disclosure: a dialog "Before you turn on Settings Guard" with an explicit continue action is shown
  before Android's accessibility settings open.
- **Honest risk:** the policy wants the disclosure "in the normal usage of the app", not behind a menu. The
  dialog is on the Protection page at the moment the person turns the guard on, which is the usual pattern,
  but a reviewer decides. Also, blocking system settings screens is a parental-control / self-control use; it
  is not on Google's list of examples and may be questioned. **NEEDS OWNER:** be ready to explain it as
  parental control, and to ship without the guard if refused.

## 3. VpnService declaration

- Is VPN the core functionality? **No.**
- Permitted functionality: **parental control** (and device security: content filtering).
- What it does: a local tunnel that receives DNS lookups only (one fake DNS address is routed; all other
  traffic never enters the tunnel). Each lookup is checked against the lists on the phone and forwarded to
  Cloudflare for Families.
- In-app disclosure: dialog "Before you turn this on" with Continue / Not now, shown before Android's VPN prompt.
- Store listing must mention the VPN use (policy requirement). **NEEDS OWNER:** add one sentence to the listing.
- **Honest risk:** the policy says apps "must encrypt the data from the device to the VPN tunnel endpoint".
  Ruwano's tunnel ends on the phone, and the forwarded lookups are plain DNS. **NEEDS OWNER** (see
  `network-requests.md`, point 3).

## 4. Foreground services

| Service | Type | Use to declare | If the system defers or stops it |
|---------|------|----------------|----------------------------------|
| `RuwanoVpnService` | `specialUse` | "On-device DNS filter that checks site names against the disclosed resolver". Started by the person turning on the website filter; must run while the filter is on. | Sites stop being filtered until it restarts; the app shows a "filter is off" notice. |
| `ForegroundWatcherService` | `specialUse` | "Reads which app is in front to cover apps the guardian or the user closed". Started when the person turns on the strong layer. | A closed app could be opened without the cover. |
| `ScreenCoverService` | `mediaProjection` | Screen capture started by the person from "Cover people on screen", after Android's own consent prompt each time. Frames are analysed on the phone to draw covers; nothing is recorded or sent. | Covers stop; the switch shows Off. |

Each needs a short video (see `review-video-script.md`). `specialUse` is reviewed case by case; Google may
ask to use another type or refuse. No other type fits a DNS filter or an app watcher.

## 5. Other permissions

- `PACKAGE_USAGE_STATS` (usage access): used only to know which app is in front. The card text says
  "Ruwano only reads which app is open, and stores nothing". **NEEDS OWNER / to check on a phone:** confirm a
  consent step with an explicit action is shown before Android's usage-access screen; if it is only the card
  text, treat it as a possible gap in "prominent disclosure".
- `SYSTEM_ALERT_WINDOW`: draws the covers over other apps. No form; describe in the listing.
- `REQUEST_DELETE_PACKAGES`: opens Android's own uninstall dialog for an app the person chose in the launcher
  menu. No form at the time of reading; standard for launchers.
- Device admin (`RuwanoAdminReceiver`): optional, so Android disables Uninstall for Ruwano while the lock is
  on. **Honest risk:** apps that make themselves hard to remove are looked at closely. It is opt-in, disclosed
  and can be turned off with the PIN or after the wait. **NEEDS OWNER:** describe it in the listing.
- `RECEIVE_BOOT_COMPLETED`: restarts the filter after a restart.
- `QUERY_ALL_PACKAGES`: **not used**; the manifest lists narrow `<queries>` instead.
- `POST_NOTIFICATIONS`: one ongoing protection notice and the "filter is off" alert.

## 6. Other App content items

- Privacy policy URL: **NEEDS OWNER** (`https://ruwano.app/privacy` is in the app; it must be live).
- Target audience and content: **NEEDS OWNER.** If children are in the target audience, the Families policy
  applies (stricter data rules). The app is installed and set up by an adult guardian or by an adult for
  themselves; declaring adults (18+) as the audience matches that.
- Ads: none. In-app purchases: none found in the code.
- Content rating questionnaire: the app shows no content of its own. It contains an image model that
  recognises explicit pictures in order to cover them; it contains no such pictures.
- Sensitive use case the reviewers may ask about: on-device judgement of women / men from faces. It is a
  filter choice made by the user, runs on the phone, stores nothing. **NEEDS OWNER:** decide how to describe
  it in the listing.

## 7. Blocker found

- **BLOCKER (NEEDS OWNER): no separate disclosure and consent screen before screen capture.** "Cover people
  on screen" shows its explanation as the text of its card ("Checked on the phone; nothing is recorded or
  sent. Android asks before each start.") and then goes straight to Android's capture prompt. Accessibility
  and VPN each have their own dialog with an explicit action; screen capture does not. Google's User Data
  policy expects a prominent disclosure with affirmative consent for sensitive access. No screen was designed
  in this pass.

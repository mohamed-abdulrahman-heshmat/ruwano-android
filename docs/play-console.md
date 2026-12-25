# Play Console checklist

What the owner fills in on Play Console before release. These notes summarize Google Play policy as read in November 2026. They are not legal advice. Read the current policy text before you submit.

## Privacy policy (PL-01)

- Host the policy at a public URL (for example a GitHub Pages page). Put that URL in **App content > Privacy policy**.
- The in-app text is under Settings > Privacy policy. Keep the web copy word for word the same as the in-app text.
- The English text is the reference. The Arabic text must say the same thing.
- **Missing:** a contact email for privacy questions. Add it to the web page, and to `privacy_intro` or a new last section in both languages.

## VpnService declaration (PL-02)

- The website filter uses `VpnService` on the phone only. Traffic never goes to a Ruwano server.
- Category to declare: parental control and device security (content filtering).
- Prominent disclosure: the filter's own notice shows before Android's VPN consent. Keep it that way.
- Say in the store listing: "The website filter uses Android's VPN on the phone to send site lookups to Cloudflare for Families. No browsing history is kept."

## Data safety (PL-04)

| Data | Collected | Shared | Why |
|---|---|---|---|
| Web browsing > site names looked up (DNS) | Yes (processed off the phone, optional, not kept by Ruwano) | Yes: sent to Cloudflare for Families while the filter is on | App functionality (filtering) |
| Anything else | No | No | — |

- Transport is encrypted (DNS over HTTPS).
- There is no account. There is no analytics or ads SDK.
- Same answer as `store/play-console-answers.md` section 1 (Collected: Yes, Shared: Yes). The online check (DNS for Family) was removed; nothing else leaves the phone.

## Sensitive permissions (PL-05)

| Permission | Why | Disclosure before the request |
|---|---|---|
| `PACKAGE_USAGE_STATS` (Usage access) | App guard: which app is on screen | Usage disclosure dialog |
| `SYSTEM_ALERT_WINDOW` | Covers an app that is not available; draws the screen cover | Step on the Protection page and on the cover page |
| Device admin | Ruwano can't be uninstalled during a wait | Setup step |
| Accessibility (Settings guard) | Closes hidden or paused apps opened from inside other apps. In Guardian mode it also covers settings screens that can turn protection off (Accessibility, Device admin apps, VPN, Private DNS, Developer options, Usage access, Display over other apps, Users, default home app) | Settings guard disclosure dialog |
| Accessibility (cover helper, optional) | Moves the screen cover's blocks with a scrolling list, draws them fully (Android 12+), and looks at the open app under them (Android 14+, pictures in memory only) | Cover helper disclosure dialog |
| Notification access (Quiet notifications and Other apps' notifications, both optional) | Removes notifications of apps that are not available, sets aside those of apps that open again within a day, and removes those of the apps whose notifications the person turned off; reads only the sending app and the kind of the notification, such as a call | A disclosure dialog for each of the two |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Screen cover: finds people on screen, on the phone only | Cover disclosure, then Android's own prompt every time |
| `REQUEST_DELETE_PACKAGES` | Lets Ruwano open Android's uninstall dialog for an app | None needed (Android asks) |
| `USE_BIOMETRIC` | Optional journal lock | Switch on the Support page; Android shows its own prompt |
| `RECORD_AUDIO` | Optional journal voice notes, recorded and encrypted on the phone | Asked on the first tap of "Record your voice"; the journal says notes are encrypted and stay on the phone |

- The Accessibility declaration form needs a short video of the disclosure and of the feature.

## Target audience (PL-06)

- The app is a tool for adults and for parents. It is not made for children.
- Target age groups: 18 and over. A parent can still set it up on a child's phone in Guardian mode. Say so in the listing, and do not choose child age groups.

## Foreground services (PL-07, already in the code)

- `specialUse` for the protection service and App guard. Each one has a `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` explanation.
- `mediaProjection` for the screen cover.
- The Play Console form asks for a short video of each one.

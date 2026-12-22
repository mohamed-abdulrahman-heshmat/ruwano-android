# Competitor spec vs Ruwano

Source: `app_spec_for_dev.md` (a content blocker and recovery app). Each item is checked against Ruwano 0.4.0
and the product rules in `PRODUCT.md` (asymmetric locking, no shame mechanics, privacy D-21, fixed vocabulary
D-20, text-only design).

Legend: **Have** = already in Ruwano. **Added** = added in this branch. **Not taken** = left out, with the reason.

## Blocking

| Spec item | Ruwano | Notes |
|---|---|---|
| Master switch Off / On / Strict | Have (different shape) | Guardian and Self-lock modes, delayed turn-off (24 h to 7 d), PIN. Ruwano never has a one-tap "Off". |
| Local VPN across all browsers | Have | DNS-only VPN, Cloudflare for Families, closes encrypted-DNS endpoints. |
| Large adult domain list | Have + Added (0.4.0) | Resolver list, shipped list, and an opt-in online check with DNS for Family. |
| Safe Search, YouTube Restricted | Have | Google, Bing, YouTube rewrites. Restricted Mode also hides YouTube comments. |
| AI apps and sites | **Added** | Optional site pack "AI for sexual chat and pictures" (companion chat, explicit picture makers; general assistants left out in 0.6.6). Apps: Guardian allowlist already covers apps. |
| Social media (all) | **Added** | Optional site pack "Social media". |
| Shopping apps and sites | Removed in 0.6.6 | Not related to adult content (owner decision). |
| Gambling | Removed in 0.6.6 | Not related to adult content (owner decision). Dating and hook-up sites stay closed. |
| Block in-app browsers | **Added** | In the apps the person picks, Settings guard goes back when a browser tab (Custom Tab) or a screen named as a web page opens, matched by class name (D-14). A web view drawn inside a screen with an ordinary name is known by the class name of the part that takes the focus. The website filter works in these apps too. |
| Block unsupported browsers | Have (Guardian) | Guardian allowlist: a browser opens only if the guardian approved it. Self-lock: hide the browser. |
| Search results filtering | Have | SafeSearch rewrites. |
| Reels / Shorts only, Instagram Search, Snapchat Stories, image search | Not taken | They live inside one app screen; Ruwano would have to read on-screen content, which D-14 rules out. The whole app can be closed or time-limited instead. |
| Custom blocklist: sites, keywords, apps | **Added** | Sites and words in site names (DNS). Apps: hide / pause / allowlist already exist. Adding is instant; removing waits 24 h in Self-lock, needs the PIN in Guardian mode (asymmetric locking). |
| Keywords typed on screen | Not taken | Needs reading on-screen text (D-14, D-21). Words are matched in site names instead. |
| App lock with PIN / biometric | Have (PIN) | Biometric left out: on a child's phone the child may own the enrolled finger. |
| Block screen with countdown | Have + **Added** | "Not available" page now shows a calm rotating line and a one-minute breathing exercise. No forced countdown: the way back home is never locked. |
| Accountability partner | Have (Guardian) | The guardian holds the PIN. Messages to a partner need a server and would report behaviour, which Ruwano does not do. |
| Private mode (hide app identity) | Not taken | Ruwano is the home screen itself; a disguised name does not fit and confuses the guardian. |
| Uninstall protection, cooldown | Have | Device admin / device owner, 48 h delayed removal. |
| Guided tour | Have | Tutorial dialog. |

## Recovery

| Spec item | Ruwano | Notes |
|---|---|---|
| Current streak | Have | Private day counter. |
| Best streak | **Added** | Kept when the counter restarts. |
| "I relapsed" with a log | Changed | "Start again" keeps the best count and shows a kind message. No log of slips: PRODUCT.md rules out failure counters. |
| Statistics | **Added** | Local counts of sites and apps Ruwano closed, since a date. Counts only, never names. |
| Journal (encrypted) | **Added** | Date, optional mood word, text. Encrypted with an Android Keystore key, stored only on the phone. |
| Daily motivational notification | **Added** | Opt-in, once a day. |
| SOS: breathing, distraction | **Added** | Breathing exercise on the "not available" page and in Support. |
| Self-assessment test, library, curated content | Not taken | Needs content the owner supplies. The pages can be added once the text exists. |
| Mood and trigger tracking | Partly | Mood word in the journal. No weekly report (no analytics). |
| Time-saved statistics | Not taken | Would need tracking usage time of all apps. |

## Community and accounts

| Spec item | Ruwano | Notes |
|---|---|---|
| Accounts, sync, remote config | Not taken | No server; D-21 keeps data on the phone. |
| Forum, leaderboard | Not taken | Needs a server and moderation; a public ranking is a pressure mechanic. |
| Coins / rewards | Not taken | Safety is never paywalled (D-15); coins to unlock protection would go against that. |

## Other

| Spec item | Ruwano | Notes |
|---|---|---|
| OEM battery / autostart guidance | **Added** | Help answer for Xiaomi, Oppo, Realme, Vivo, Samsung, Huawei, Infinix, and a button to Android's battery setting. |
| Arabic RTL, dark theme | Have | |
| Data encrypted at rest | **Added** for the journal | Other stored data holds no personal text. |

# Ruwano for Android: Project Brief

Seed document for a coding-agent planning session (`/wayfinder` first, then `/grill-with-docs`, `/to-spec`, `/to-tickets`).
Compiled 2026-11-07 from a founder-led discovery session. Language of the product: Arabic (RTL) + English.

---

## 0. Instructions for the agent reading this

1. **Plan, don't build.** This brief is input to planning. Do not write production code in a planning session.
2. **Respect the status tags** (section 1). `[DECIDED]` is settled; do not reopen it unless two decided items contradict each other. `[DELEGATED]`, `[PROPOSED]` and `[OPEN]` must be **grilled with the founder, one at a time**. Never answer your own grilling questions.
3. **Do not invent facts.** Anything tagged `[UNVERIFIED]` was reported by a tool or a forum and has not been checked on a real device. Do not promote it to a requirement without a prototype or research ticket.
4. **Seed `GLOSSARY.md` from section 4.** Use these words exactly. Challenge any drift.
5. **ADR candidates** (hard to reverse, surprising, real trade-off): D-02, D-07, D-11, D-12, D-14. Write ADRs only after the founder confirms each.
6. **Scope the first map narrowly** (section 12). Do not map "all of v1" in one go.
7. **Founder language:** the founder writes in Egyptian Arabic. Questions may be asked in Arabic. Keep technical terms in English.

---

## 1. Status legend

| Tag | Meaning |
|---|---|
| `[DECIDED]` | Stated by the founder (in the session or in the original PRD). |
| `[DELEGATED]` | Founder asked the assistant to choose; not re-confirmed. Confirm before relying on it. |
| `[PROPOSED]` | Assistant recommendation awaiting founder confirmation. |
| `[OPEN]` | No decision yet. |
| `[UNVERIFIED]` | Claimed by a source (tool output, forum, vendor page); not verified on a device. |

---

## 2. One-paragraph summary

Ruwano is a protection product against pornography, for **guardians protecting children** and **adults locking themselves**, with privacy as a hard constraint (no browsing history, no screenshots or images leaving the device, no analytics SDKs). A Windows version already exists (prototype, v0.11.35). The Android product is a **minimalist launcher** (text-only app list, calm friction) that is the user's home screen, plus add-ons that close the gaps a launcher cannot: a local DNS-VPN content filter, an own browser with on-device image blur, a guardian PIN or delayed self-lock, delayed removal, a calm pause ("step away") and a private day counter. Windows pairing is **out of scope**.

---

## 3. Decision log

| ID | Decision | Status | Source / rationale |
|---|---|---|---|
| D-01 | Windows pairing and all Windows interop are out of scope for Android v1. | `[DECIDED]` | Founder: "forget Windows entirely". |
| D-02 | The **launcher is the core**; every other component is an add-on that closes a gap the launcher cannot. | `[DECIDED]` | Founder. |
| D-03 | Follow the *flow structure* of a reference minimalist-launcher app (pitch, setup, default-home, interactive tutorial, settings). Own identity: no copied text, art, icons, names or code. | `[DECIDED]` | Founder + IP caution. |
| D-04 | The blur model built for Windows is assumed available; conversion to mobile (size, speed, battery, license) must be verified. | `[DECIDED]` (assumption) | Founder. |
| D-05 | Two equal-priority modes: **Guardian mode** (child) and **Self-lock mode** (adult). | `[DECIDED]` | Original PRD. |
| D-06 | **Child mode = allowlist-only launcher.** New installs stay hidden until the guardian approves with PIN. **Adult mode = full app list** with friction on apps the user chooses; *loosening* that friction is what is delayed. | `[DELEGATED]` | Founder: "decide properly and do it". |
| D-07 | **Screen scanning** across all apps with the Ruwano model is an **optional strong layer, built after the base**, with conditions: on-device only, no storage, no upload, visible indicator, Play policy review, spike comparing two capture approaches (section 9.3). | `[DELEGATED]` | Reverses the PRD "out of scope" line; needs founder confirmation. |
| D-08 | Three layers: **Base** (no sensitive permissions beyond VPN consent and default Home), **Strong** (opt-in, disclosed), **Advanced** (later; Device Owner). | `[PROPOSED]` | Gap analysis. |
| D-09 | **Gate:** in child mode, non-essential apps open only while the DNS-VPN is healthy. No manual daily action by the child. | `[PROPOSED]` | Competitor lesson (a manual "start recording" gate creates daily friction). |
| D-10 | In child mode, **no other browser is ever allowlisted**; only the Ruwano browser. | `[PROPOSED]` | Competitor lesson. |
| D-11 | **Delayed removal: 48 hours, needs no one's permission, cancellable, with a visible countdown banner in the launcher.** "Forgot PIN" uses the same path. | `[PROPOSED]` | Modeled on the Windows product (48-hour removal). Windows numbers were not auto-adopted by the PRD. |
| D-12 | **DNS:** adopt the Windows precedent: a **disclosed external filtering resolver** (Cloudflare for Families on Windows). Reword the privacy rule from "no browsing data leaves the device" to "Ruwano stores and uploads no history, URLs or images; name lookups go to the disclosed resolver". | `[PROPOSED]` | Resolves the PRD "DNS data-flow blocker". Alternative (fully local classification) not chosen. |
| D-13 | **No stored detection counter** and no content-derived report for guardians. | `[PROPOSED]` | Reverses an earlier idea (a local detection count shown after PIN); conflicts with PRD "View browsing reports: No". |
| D-14 | The strong layer guards **permission screens only** (Accessibility, Device Admin, VPN, Usage Access, Private DNS). It never obstructs the Uninstall screen, and it stands down while a removal countdown runs. | `[PROPOSED]` | Reconciles the PRD acceptance criterion "no obstruction of system removal screens". |
| D-15 | **Safety is never behind a paywall.** Business model otherwise `[OPEN]`. | `[PROPOSED]` | Competitor reviews. |
| D-16 | Recommend **Family Link** as the outer lock for child mode (install approval, uninstall protection). Ruwano covers content. | `[PROPOSED]` `[UNVERIFIED]` | Forum claims; verify before promising. |
| D-17 | Distribution channel (Play vs direct APK vs both). | `[OPEN]` | Determines which permissions are usable. |
| D-18 | **Asymmetric locking:** adding protection is immediate; reducing protection needs PIN or delay. | `[PROPOSED]` | Tech Lockdown "profile locking" pattern. |
| D-19 | **Essentials always reachable:** phone/dialer, emergency, basic system settings, camera. | `[DECIDED]` | PRD non-goal (no interference with emergency calls and essential system access). |
| D-20 | Arabic + English, full RTL, copy avoids "blocked/banned/forbidden" and equivalents. Preferred vocabulary: Closed, Hidden, Not available, Filtered, Paused. | `[DECIDED]` | PRD + Windows UI already follows it. |
| D-21 | Privacy: no browsing history, screenshots or images collected or uploaded; no analytics/ads SDK; four local content-free diagnostic events only. | `[DECIDED]` | PRD. |
| D-22 | Honest limits: no promise of uninstall immunity, force-stop immunity, or that every bypass is prevented. | `[DECIDED]` | PRD. |
| D-23 | Rejected patterns: screenshot dashboards, emailing screenshots to guardians, message monitoring, disguised/hidden controls, mandatory paid exit. | `[DECIDED]` (principle) | PRD non-goals + competitor review. |
| D-24 | Default per-site/app packs carried from Windows: image hosts hidden (Reddit, X, Discord web, Pinterest, Tumblr, imgur); app/domain packs closed (Telegram, Discord, Reddit, X, Tumblr, Snapchat); gambling and dating sites closed. | `[PROPOSED]` | Windows defaults. |

---

## 4. Glossary (seed for GLOSSARY.md)

- **Launcher / Home**: Ruwano as the Android default Home screen.
- **App list**: text-only, alphabetical list of apps with search and an alphabet scroller (including Arabic letters).
- **Allowlist**: in child mode, the only apps shown and launchable. Always includes **Essentials**.
- **Essentials**: phone/dialer, emergency access, camera, basic system settings. Never hidden or paused.
- **Guardian mode / Self-lock mode**: the two protection modes.
- **Guardian PIN**: secret held by the guardian that authorizes protected changes in Guardian mode.
- **Delay (wait)**: waiting period in Self-lock mode before a protected change or key becomes available.
- **Asymmetric locking**: adding protection is instant; reducing it is gated.
- **Delayed removal**: 48-hour, cancellable, in-app exit path with a visible countdown.
- **Gate**: rule that non-essential apps open only while protection is healthy (child mode).
- **Protection status**: Active / Checking / Needs attention. Shown as a ring beside the clock. Never shows Active without a real check.
- **Needs attention**: a failed or unverifiable protection component, with a one-tap fix.
- **DNS-VPN**: Ruwano's on-device `VpnService` that handles DNS only, to filter domains. Not an anonymity VPN.
- **Resolver**: the disclosed external DNS filtering service (e.g. Cloudflare for Families).
- **Domain pack**: a named set of domains (an app, an image host, a category) that can be Closed.
- **Closed / Hidden / Filtered / Paused**: user-facing states (Closed = domain or app unavailable; Hidden = images not shown; Filtered = domain handled by the resolver; Paused = app temporarily unavailable).
- **Blur**: on-device classification that conceals explicit images; fail-closed.
- **Filter page**: calm page shown when a site is filtered, with an optional personal note (max 280 chars).
- **Step away (pause)**: voluntary calm pause with a visible timer (15 / 30 / 60 minutes). Not a phone lockout.
- **Day counter**: private, local, user-controlled counter. Not proof of anything.
- **Base / Strong / Advanced layer**: see D-08.
- **Settings guard**: strong-layer feature that stops changes on permission screens (D-14).
- **Screen scan / Shield**: strong-layer on-device scan of the screen; shield hides the screen on detection (D-07).
- **Response ladder**: shield, leave app, pause that app, cut internet for N minutes (child mode only, configurable).

---

## 5. Personas and principles

| Persona | Job | Boundary |
|---|---|---|
| Guardian | Configure a child's phone and authorize changes. | No browsing surveillance, no image reports. |
| Protected child | Use an ordinary phone with protection that is understandable. | Calm wording; essential access always works. |
| Adult self-locker | Commit to protection that cannot be casually undone in a weak moment. | Informed consent, visible delay, explained recovery. |

Non-negotiable principles: honest limits; no false "Active"; no silent relaxation of protection; no hidden controls; friction, not surveillance; never lock the user out (a documented way out always exists); calm, non-shaming language.

---

## 6. Architecture overview

```
 Launcher (home, app list, menu, settings, setup, tutorial)
   |-- Policy engine (mode, allowlist, essentials, gate, pauses)
   |-- Lock engine (PIN verify, attempt limits, delay timers, removal state machine)
   |-- Protection health (derives Active / Checking / Needs attention)
 DNS-VPN service (VpnService, DNS only)
   |-- Rule engine (resolver, SafeSearch/YouTube rewrites, domain packs, DoH/DoT handling)
 Ruwano browser (default-browser role, no incognito, no history, adblock, blur)
   |-- Blur engine (on-device model, fail-closed)
 [Strong layer, opt-in] Foreground-app watcher (Usage Access + overlay),
   Settings guard (Accessibility), Screen scan (see 9.3), Device Admin (optional)
 [Advanced, later] Device Owner / Family Link guidance
```

Design principle: **logic in plain testable modules; Android integrations as thin adapters** (see section 14 for seams).

---

## 7. Launcher specification (core)

### 7.1 Home screen
- Black background; large clock and date; text-only favorites; corner shortcuts: phone (left), camera (right). Phone and emergency are always reachable.
- A **ring** next to the clock shows **protection status** (not battery as in the reference app; battery may be secondary). Tap on the ring opens the status detail with a one-tap fix.
- Tap the clock: alarms and timers. Swipe down: notifications. Swipe up: search. Double-tap to lock: optional, needs Accessibility or Device Admin, so it belongs to the strong layer.
- A **countdown banner** appears when delayed removal is running (remaining time, cancel with PIN in Guardian mode; immediate in Self-lock mode). Cancel being PIN-gated in Guardian mode is grill-log Q13, awaiting founder confirmation, and amends D-11's "needs no one's permission".
- Pinned entries: Ruwano browser, Support (pause + counter).

### 7.2 App list
- Text only, alphabetical, search at the top with an intent-oriented prompt (own wording), alphabet scroller showing only present letters **including Arabic letters**; correct RTL for Arabic app names.
- Search: prefix/contains, **Arabic normalization** (e.g. alef variants, diacritics; exact rules `[OPEN]`), optional auto-open when one match, optional keyboard auto-open. Must stay fast with 200+ apps.
- "Recently installed" section: in **child mode, new apps are Hidden until approved**. In adult mode it is informational.

### 7.3 App menu (long-press)
- Add to favorites. **Pause** (calm wording, up to 30 days; in protected modes changing or ending a pause requires PIN or delay). Hide (hidden apps stay reachable from settings). Uninstall (visible, never obstructed). App info.
- Deferred: rename, folders, in-app time reminder.

### 7.4 Settings (own structure)
Home screen (shortcuts, time/date format, hidden apps, keyboard), Display (font, font size, theme), Gestures, Protection (mode, status, layers, packs), Guardian or Self-lock, Removal, Support (pause, counter), Language, Help/About. **Not in v1:** payments, login, social links, "recommend to a friend". The reference app's "Exit" becomes the **delayed removal** path.

### 7.5 Setup flow
1. Language (Arabic / English).
2. Honest privacy explanation (including that name lookups go to the disclosed resolver; D-12).
3. Choose Guardian or Self-lock mode.
4. Guardian: set PIN. Self-lock: choose delay and read the consequences; optional "give the key to a trusted person" via the system share sheet (no backend). Delay options are recorded in grill-log Q8 (24 h, 48 h, 7 d; default 48 h); the first-run slice ships a flat 48 h and defers the picker (Q12).
5. Set as default Home: explain Always vs Just once; detect "Just once" and show Needs attention.
6. VPN consent (DNS-VPN) and activation check.
7. Set Ruwano browser as default browser.
8. Optional strong layer with prominent disclosure (D-08, D-14).
9. "Ready" screen showing **observed** state. Never shows Active unless verified.
10. Interactive tutorial on the real launcher (coach marks on the real UI: clock ring, notifications, search, favorites, pause, hide). The reference app's learn-by-doing tutorial is its best element.
Each permission gets a short explanation screen *before* the system dialog, and a "you can remove this later" note.

### 7.6 Child mode specifics
Allowlist-only list; guardian PIN to add apps; default risk categories start **outside** the allowlist (social, messaging with strangers, games with chat, AI chatbots, other browsers). Gate per D-09. Calm explanations for the child ("this app is not available right now").

### 7.7 Adult (self-lock) specifics
Full list; user chooses apps to put behind friction; loosening friction needs the delay; optional trusted-person key holder; schedules `[OPEN]` (see 11).

### 7.8 Removal and recovery
- Delayed removal (D-11): visible countdown, cancellable, no password. "Forgot PIN" = start delayed removal; when it ends, protection is removed and the user can start over.
- A documented in-app "Need help" page with the exact undo steps. The user is told to note how to undo before relying on the lock.
- PIN attempt limits `[OPEN]`.
- Honest copy: Android uninstall, force-stop and permission revocation may remain possible.

---

## 8. Protection: Base layer

### 8.1 DNS-VPN
- `VpnService` handling DNS only. Resolver per D-12. Observed on Windows: filtering is on for every network connection; name lookup adds well under a tenth of a second the first time a site opens (vendor-style claim, measure on Android).
- SafeSearch for Google and Bing; YouTube Restricted Mode (Windows uses **Strict**: also hides comments). Search-engine control: image/video tabs closed in Google and Bing; other search engines closed (DuckDuckGo, Yandex, Brave Search, Startpage, Ecosia, Yahoo...), Google stays open.
- Domain packs (D-24): six apps and six image hosts as listed, plus gambling and dating sites.
- **Bypass handling inside the tunnel** `[UNVERIFIED]`: drop DoT (port 853), block known DoH endpoints, answer Firefox's DoH canary domain, redirect rogue DNS. Publish tested gaps; no promise against obfuscated VPNs.
- **VPN conflicts:** only one VPN is active; detect revocation (`onRevoke`), show Needs attention with a clear reason, never claim dual protection.
- **Failure policy** `[OPEN]`: DNS failure, captive portals, network loss. Competitors show the danger of a VPN that silently cuts all internet with a vague error. Options: fail-open with visible status, or fail-closed for child mode.
- Possible alternative or backup: Android Private DNS pointing to the same resolver. `[UNVERIFIED]`; evaluate.

### 8.2 Ruwano browser
- Default-browser role; **no incognito, no history, no ads** (built-in ad blocking is a trigger-reduction feature; ad list source and license `[OPEN]`).
- Fail-closed blur: images stay concealed until classified; model failure keeps them concealed; no cloud fallback.
- Blur settings carried from Windows (the Windows UI is the reference, see section 10): categories (explicit/revealing; women; men), applies to pictures and/or videos, strictness Relaxed / **Balanced (recommended)** / Strict. Honest copy: "can miss a few and blur a few that are fine"; "children are never blurred for being women or men"; "gender and age are estimates". Windows shows Relaxed selected in the screenshots although Balanced is labeled recommended: confirm the intended default.
- Image hosts hidden for six sites (images hidden, posts and comments stay readable).
- Other apps do **not** get blur; disclose this everywhere blur is mentioned.

### 8.3 PIN and delay
PIN verifier in protected local storage. Delay timers survive restart and resist clock changes (use a monotonic clock plus a wall-clock cross-check; exact approach `[OPEN]`). Delay completion never auto-disables protection; it only makes the change possible, with explicit confirmation.

### 8.4 Support
- **Step away:** lock the Ruwano screen for 15 / 30 / 60 minutes; ends by itself. Not a phone lockout; calls and system controls stay available (Windows locks the screen; Android semantics differ, state honestly).
- **Day counter:** starts and resets only by explicit user action; local only; never started/reset/validated by traffic.
- Calm "when an urge comes" tips (Windows copy is reusable: urges pass like a wave; change your place; contact someone you trust; pausing is a choice made by the calm part of you).

---

## 9. Protection: Strong layer (opt-in) and Advanced layer

### 9.1 Foreground-app watcher (blocks launches from outside the launcher)
Reverse engineering of the reference app (see section 13) **reports** that its blocking works through a foreground service that polls the foreground app, using **Usage Access** and (likely) an overlay for the block screen, not Accessibility `[UNVERIFIED]`. This is lighter on policy than Accessibility. Must be tested on real devices for: notification launches, Recents, deep links, home shortcuts, after reboot and after force-stop; and for **block-screen latency** (a slow overlay lets users slip into the app; the community works around this by speeding up animations).

### 9.2 Settings guard (Accessibility)
Stops changes on permission screens only (D-14). Match screens by **package and activity class names, not by on-screen text**: keyword matching fails with Arabic system language and across OEMs (e.g. a different Samsung package). Stand down during removal countdown. Never touch Uninstall or emergency/system essentials. Needs Play policy review. Sideloaded installs on Android 13+ require the user to allow "restricted settings" manually; include that step if distributing outside Play.

### 9.3 Screen scan (D-07)
Two candidate capture routes, to compare in a spike:
- **Accessibility screenshot** (Android 11+): no per-session consent; heavy permission; used by an existing competitor (vendor says on-device, ~1% battery per day; unverified).
- **Media projection session**: visible indicator, per-session consent; Android 14+ tightened the rules `[UNVERIFIED]`; ends on reboot or when the user stops it.
Common constraints: DRM/secure content cannot be captured (streaming apps must be allowlisted and disclosed); start cadence ~2 seconds as a **benchmark baseline**, not a requirement; plain black launcher UI to avoid false positives from wallpapers. Response ladder: shield, leave the app, pause that app N minutes, **cut internet for N minutes via our own VPN** (child mode only, configurable, essentials exempt). Nothing is stored or uploaded; no detection counter (D-13).

### 9.4 Advanced layer (later)
Device Owner mode is the strongest option (cannot be force-stopped or removed from settings; can restrict VPN creation, installs, safe mode, factory reset). Constraints `[UNVERIFIED]`: one Device Owner per device, usually needs provisioning (ADB or QR after reset), and **Ruwano itself would have to be the DPC**, so it conflicts with Family Link or Handoff on the same device. Test DPC (Apache-2.0) is the open reference. Treat as a separate deployment and recovery flow, outside v1.

---

## 10. Windows product (reference, not a dependency)

Version 0.11.35, 20+ screens reviewed. Sidebar: Overview, Support, Protection, Browsers, Usage hours, Guardian, Activity (**not yet seen**), Removal; bottom: Advanced, Help, language toggle (Arabic), Appearance, a live "Filtering on" indicator. A locked-state card ("Locked by the guardian") sits at the top.

| Screen | What it does | Android transfer |
|---|---|---|
| Overview | Big status ("Protected") with chips; "Needs attention" card with one-tap fix; setup checklist; summary of choices; removal card. | **Transfers** (status model, one-tap fix, checklist). |
| Support | Day counter; Step away 15/30/60; urge tips. | **Transfers** (copy reusable). |
| Protection | Full vs Custom; tabs: Search & YouTube, Ways around the filter, Images & videos, Sites, Apps, Add-ons, Always on (no switch). | **Transfers** as structure; "six apps only" restriction need not carry over. |
| Browsers | Per-browser filter-page install status; personal note (<=280, label options); preview in browser language. | **Redesign**: only the Ruwano browser shows the filter page on Android. |
| Usage hours | Weekly schedule, weekend days (Friday marked), locks sign-in outside hours. | **Defer**; becomes launcher-level schedule later. |
| Guardian | Second admin account whose password is **kept off the computer**; checked by Windows then forgotten. "Why no app password?" explains the OS enforces it. | **Redesign**: Android has no equivalent; Guardian PIN lives in the app and is weaker. State this honestly. |
| Removal | 48-hour removal, no permission, cancellable; recovery tool path for a broken install. | **Transfers** (D-11). |
| Advanced | Protection service status; who can stop it; Turn everything off (password checked by the OS). | **Redesign**. |
| Help | Plain-language FAQ: why filtered, how to change a setting, is browsing recorded, is it slower, Telegram, how to uninstall, forgot password, app won't open. | **Transfers** as a pattern. |

Windows privacy statement worth copying in spirit: the app keeps no history and sends nothing anywhere; name lookups go to the resolver instead of the ISP. Windows performance note: blur and Chrome's adult-site filter are the costly parts; tell users to turn those off first if browsing feels slow. Telegram note: content inside Telegram cannot be filtered from outside; links are filtered; the web version can be closed.
Internal names visible in Windows UI ("UBGuardian", "UnifiedBlocker", `recovery.exe`) must become Ruwano names on Android.

---

## 11. Reference app flow (a minimalist launcher), paraphrased

Observed from 35 screenshots (order partly inferred): welcome with terms; three value slides (icons pull you in, text-only names, escaping feeds); a feature list (app blocking, icon-free UI, organizing, notification filter, in-app time reminder, monochrome, launch delay, hide apps); social proof; a "detox journey" timeline; a "cost of your time" calculation; a **paywall before first use** (monthly / yearly / lifetime, free trial); a 3-step setup with a permission explanation before the system dialog; set as default Home; the real launcher with a **9-step interactive tutorial**; settings. Settings groups: time reminder, blocking schedules, notification filter, monochrome, short-video blocking, home screen, display, gestures, more.
Take: the flow shape, the learn-by-doing tutorial, the pre-permission explanations. Leave: the fear-based cost framing, the paywall-first order, the easy "Exit" path, copy, art, name.

Missing screens (not yet observed): tutorial step 4; the questions before the cost calculation; the block UI and block screen; the time-reminder overlay; launch delay; notification filter; monochrome; the "Exit" path.

---

## 12. Suggested first wayfinder map

**Destination (bounded):** a spec-ready definition of the **Base layer** of Ruwano Android: launcher, DNS-VPN, Ruwano browser with blur, Guardian PIN / Self-lock delay, delayed removal, pause and counter, Arabic/English, with feasibility proven by spikes. Strong layer, screen scan and Device Owner are *later maps*.

**Decisions so far:** D-01 to D-05, D-19 to D-23 are decided. D-06 and D-07 delegated. Others proposed.

**Out of scope for map 1:** Windows pairing; strong layer implementation; screen scan; Device Owner; usage-hour schedules; guardian dashboard or backend; remote alerts; monitoring of any kind; payments.

**Not yet specified (fog):** business model; distribution channel; schedules; notification filter / monochrome / short-video blocking; strong-layer UX; battery envelopes.

### Candidate decision tickets
| Type | Ticket |
|---|---|
| grilling | Confirm D-06 to D-18 and D-24, one at a time. |
| grilling | Delay options for Self-lock; PIN attempt limits; lost-PIN recovery copy. |
| grilling | DNS failure policy (fail-open vs fail-closed) per mode. |
| grilling | Default blur strictness; can authorized users reveal a blurred image? |
| grilling | Child pause semantics and counter suitability for children. |
| grilling | Arabic search normalization rules. |
| prototype | Launcher home + app list in RTL on a real device. |
| prototype | Setup flow with pre-permission screens. |
| prototype | Removal countdown banner and "Needs attention" fix flow. |
| prototype | Filter page and pause screen wording in Arabic. |
| research | Google Play policy per sensitive API (VpnService, Usage Access, overlay, Accessibility, Device Admin, QUERY_ALL_PACKAGES). |
| research | Foreground-app watcher latency and OEM kill behavior (Usage Access + overlay). |
| research | VpnService DNS-only filtering with the resolver: DoH/DoT blocking, SafeSearch/YouTube rewrites, battery. |
| research | Media projection vs Accessibility screenshot (Android 12-15), consent and indicator behavior. |
| research | Blur model conversion path to mobile (format, size, latency, memory, battery, license). |
| research | Timer integrity: monotonic clock, reboot, clock change. |
| research | Family Link and Device Owner coexistence; verify forum claims. |
| research | OEM keep-alive matrix; which OEMs/devices to support first. |
| task | Provision two physical test devices from different OEMs, Arabic + English. |
| task | Obtain missing Windows screens: Activity, self-lock flow, first run, Arabic UI; and the model files/specs. |
| task | Short legal check on reverse-engineering notes and IP (section 13). |

---

## 13. Competitor and ecosystem learnings (condensed)

**Problem to answer map**
- OEM battery optimization kills background protection. Answer: per-OEM keep-alive step; honest Needs attention.
- Settings screens are the escape routes (device admin, accessibility, usage access, VPN, private DNS, developer options, package installer). Answer: strong-layer guard (D-14); match by package/activity, not text (Arabic UI breaks keywords).
- In-app browsers and WebViews: DNS covers domains inside them; blur does not. Answer: default-browser role; disclose.
- Encrypted-DNS bypass: handle inside our own tunnel (8.1).
- Fast fingers beat slow block screens: measure latency.
- Recovery lockouts are real and miserable (users lose access when the email/password is gone). Answer: delayed removal path from day one.
- A VPN that fails closed with a vague error destroys trust. Answer: explicit failure policy and message.
- Over-blocking (asking for a password on unrelated screens). Answer: precise allowlists, not broad keyword guards.
- Safety behind a paywall causes review backlash. Answer: D-15.
- Shame mechanics (failure counters, sad faces) are resented. Answer: optional private counter, calm tone.
- A "friend holds the key" pattern is common and helps. Answer: optional trusted-person key (no backend).
- Custom browsers carry a reliability and trust burden (crashes, ads inside a "safe" browser). Answer: no ads, no incognito, bound the scope.
- Settings or removal protection needs an outer layer for children. Answer: Family Link guidance (D-16, unverified).
- Competitors that monitor (screenshots to a dashboard, emails with screenshots, message monitoring) conflict with our principles and carry privacy and legal risk when screenshots may contain explicit images of minors. Answer: D-23.
- Parent demand for alerts exists (a vendor calls email alerts its most requested feature; their own pages contradict each other). Revisit later with a **content-free, child-aware** signal; it needs a channel, so not in v1.
- Asymmetric locking, scheduled windows for gray-area apps (e.g. a lunchtime window), blocking media hosts instead of whole platforms, and default-deny with exceptions are practical and cheap on DNS.
- Philosophy to adopt: a blocking system's purpose is to remove triggers and add friction, not to be impossible to bypass; never design the user into a lockout; document how to undo.

---

## 14. Candidate test seams (for `/to-spec`)

Highest seams that need no Android runtime:
1. **Access policy**: (mode, allowlist, essentials, pauses, gate state, app id) to (open / show pause screen / hidden).
2. **Lock engine**: PIN verify with attempt limits; delay and removal state machine with an injected monotonic clock; restart and clock-change behavior.
3. **DNS rule engine**: (domain, packs, mode, rules) to (allow / closed / rewrite to SafeSearch or restricted YouTube / drop for DoT).
4. **Protection health**: (VPN state, default-Home state, permissions, resolver reachability) to (Active / Checking / Needs attention + reason).
5. **App list model**: sorting, scroller letters, Arabic search normalization.
6. **Foreground decision** (strong layer): (foreground package, pause table, mode) to (intercept or not).
Android specifics (VpnService, default-Home role, Usage Access, overlay, Accessibility) stay as thin adapters, verified by device tests and the spikes in section 12.

---

## 15. Reverse-engineering findings `[UNVERIFIED]` and IP guardrails

An analysis tool read a **modified third-party APK** of the reference launcher (the file name contains "modyolo", a site that distributes modified builds) and reported, among other things:
- the battery ring sweeps 3.6 degrees per percent from the top, full circle at 100, with a moving spark while charging;
- four time formats, seven date formats, four text sizes;
- double-tap lock tries the accessibility lock action (Android 9+), then falls back to device-admin locking;
- blocking works through a foreground service that polls the foreground app and needs usage access; first poll delay about 5 seconds; **no boot receiver is declared**, so behavior after reboot needs a device test;
- pause suggestions use a 10-minute usage threshold;
- 29 mechanics values were recorded, 24 sourced from the code and 5 estimated; still unknown: ring color thresholds, favorites limit, swipe distances, the Recently-installed rule, the 30-day picker.
The open-source launcher **Olauncher** is **GPLv3**: reusing its code would force Ruwano under GPLv3; study only, do not copy.

Guardrails:
- A modified APK may differ from the Play original and may be unsafe: test only on a spare device with no banking apps.
- The tool did not run in clean-room mode. Keep Ruwano specs as **our own design decisions**, strip the original's class/method names and offsets from anything used to build, and do not distribute the analysis artifacts. Prefer verifying behavior on the Play version on a test device. A short legal check is recommended before commercial release (assistant is not a lawyer).
- A desktop simulator prototype (Rust/egui, 500x1000 window) was generated to visualize the UX. It is not an Android app, its Arabic shaping is custom, and it was built with workarounds. It is a discussion aid only.

---

## 16. PRD (v1) audit summary

| PRD item | Status now |
|---|---|
| Windows pairing | Removed. |
| Standalone mode | The only mode. |
| Local DNS-VPN | Kept; extended (8.1). |
| Blur only in Ruwano browser | Kept. |
| Guardian PIN / self-lock | Kept; Guardian is weaker than on Windows (no OS-enforced second admin). |
| Delayed removal | Likely resolved by D-11 (confirm). |
| Lost PIN recovery | Partly resolved (delayed removal); attempt limits open. |
| DNS privacy blocker | Ready to resolve with D-12 (confirm). |
| Panic + counter | Kept; Windows copy available. |
| "No Accessibility" default | **Conflict** with the strong layer; resolved only by D-14 + policy review. |
| "System-wide visual filtering out of scope" | **Conflict** with D-07. |
| "Scheduling out of scope" | Minor conflict; schedules exist in Windows and every reference. Deferred. |
| Launcher | **New**: needs new PRD sections (home, allowlist, gate, essentials). |
| Business model | Missing in PRD. |
| One-developer feasibility | Still unproven, and scope is **larger** than the original PRD. Split: v1 Base, v1.5 Strong. |
| Four local diagnostic events | Kept; check the Windows Activity screen for conflicts with "no logs". |

---

## 17. Honest limits (to be stated in product copy)

- Ruwano on Android cannot prevent uninstall, force-stop or permission revocation without Device Owner.
- The Guardian PIN protects Ruwano's own settings, not Android's.
- Blur exists only inside the Ruwano browser; it can miss images and blur harmless ones.
- DNS filtering sees domains, not pages; mixed-content platforms need other measures.
- Screen scan (if enabled) cannot see DRM-protected content.
- Obfuscated VPNs and some app-specific routing cannot be fully blocked.
- Content inside messaging apps cannot be filtered by DNS.

---

## 18. Open questions, prioritized

1. Confirm the proposed decisions D-06 to D-18 and D-24.
2. Distribution: Play, direct APK, or both (D-17).
3. Business model (D-15 keeps safety free; what is paid?).
4. Self-lock delay options and whether Guardian removal is delayed (D-11 proposes yes).
5. PIN attempt limits and the exact lost-PIN flow.
6. DNS failure policy per mode.
7. Supported Android versions and OEM/device matrix.
8. Blur: default strictness, reveal policy, image formats, latency/battery thresholds, evaluation set (dataset, rubric, precision/recall).
9. Whether the model's gender/age estimation is part of the mobile build (privacy and quality implications).
10. Timer integrity approach (reboot, clock change, power loss).
11. Arabic search normalization rules.
12. Play policy assessment per sensitive API.
13. Missing Windows screens and details (Activity, self-lock, first run, Arabic).
14. Timeline and capacity: one developer; effort estimates after spikes.

---

## 19. Suggested workflow with the AI Hero skills

1. In the repo: `npx skills@latest add mattpocock/skills`, then run `/setup-matt-pocock-skills` (tracker and labels; local markdown works if no tracker).
2. Put this file in the repo (for example `docs/project-brief.md`) and tell the agent to read it.
3. Because this is a greenfield build spanning many sessions with an unclear route: start with **`/wayfinder`**, destination as in section 12, working one ticket per session. Watch for the known failure where the agent starts writing production code; keep implementation in separate sessions.
4. Use `/prototype` for the UX tickets and `/research` for the AFK research tickets; `/grill-with-docs` for decisions that fit one session; keep `GLOSSARY.md` (section 4) and any ADRs in sync.
5. When the map clears: `/to-spec #<map_issue>`, then `/to-tickets`, `/implement`, `/code-review`, `/retro`.

(Notes on the skills come from the public AI Hero skill pages as of 2026-11-07; the skill source was not inspected.)

---

## 20. Source inventory

Original PRD (Android v1, draft); a reference minimalist-launcher app (35 screenshots); four "treasures": a forum guide to Android blocking setups, a vendor's iOS screen-monitoring pages, a vendor's Apple/Android blocking guides, and the Windows Ruwano app (24 screenshots); a reverse-engineering run log; AI Hero skill pages. Links that could not be opened: one forum thread on Device Owner tooling, three Play pages, and some commercial blocker apps not reviewed.

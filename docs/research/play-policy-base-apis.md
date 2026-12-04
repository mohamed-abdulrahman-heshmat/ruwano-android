# Google Play policy for the Base-layer sensitive APIs

Issue: #2. Accessed 2026-11-07. Scope: Base layer only (VpnService, Home role, installed-app listing / QUERY_ALL_PACKAGES, default-browser role). Strong-layer APIs are out of scope.

Method note: pages were read through an automated fetch that summarizes with a small model. Quotes below are as returned; before filing any Play Console declaration, re-read the cited page in a browser. Anything not seen on a primary page is marked UNVERIFIED.

## Answer

| API | Play requirement | Can Ruwano pass? |
|---|---|---|
| VpnService | VPN must be core function; "Parental control" is a named permitted category. Declaration form + video, prominent disclosure and consent, document in listing, encrypt device-to-tunnel-endpoint, Organization developer account. | Likely yes, with real work. Two risks: DNS-only filter vs the encryption sentence (how Play reads it is UNVERIFIED), and the Organization-account requirement. |
| Home role | No Play declaration or policy found for being a launcher. Role needs user consent (system dialog). General Deceptive Device Settings Changes rule applies. | Yes. No Play gate found. |
| Installed-app list / QUERY_ALL_PACKAGES | Permission is for apps whose core function needs all apps; the permitted list on the Play page does not name launchers or parental control. Android docs say it is usually avoidable with `<queries>`. | Do not request it in Base. Use a `<queries>` intent for MAIN/LAUNCHER. If that proves insufficient, the declaration is a real approval risk. |
| Default-browser role | No Play declaration or policy found. Role needs user consent. | Yes. No Play gate found. |

## Findings

### 1. VpnService

Sources: Play Console Help, VpnService page https://support.google.com/googleplay/android-developer/answer/12564964 (accessed 2026-11-07); Developer Program Policy, VPN Service section https://support.google.com/googleplay/android-developer/answer/13438822 (accessed 2026-11-07; page states "effective October 29, 2026").

- Only apps with VPN as core functionality may create a device-level tunnel. Permitted categories include "Parental control and enterprise management apps", app usage tracking, device security, network tools, web browsing apps, carrier apps. The words "DNS" and "content filter" do not appear on the help page.
- Declaration: form in Play Console asks whether VPN is core, which category, what data is collected or shared, and whether other apps' traffic is redirected for monetization. Each declaration needs a video of 90 seconds or less showing app open, the disclosure and consent flow, and the decline flow (including how to re-trigger the disclosure). Resubmit if use changes. The deadline for existing apps was 2023-08-31; that new apps declare at submission is inferred, UNVERIFIED.
- Prohibited: collecting personal or sensitive data without prominent disclosure and consent; redirecting or manipulating other apps' traffic for monetization.
- Required: document VpnService use in the Play listing; "must encrypt the data from the device to the VPN tunnel endpoint". UNVERIFIED: whether a local DNS-only VPN that forwards queries to an external resolver must use DoH/DoT upstream to satisfy this. Safe reading: yes, use DoT/DoH to the resolver (fits ADR 0004 direction). Confirm in review or with Play support.
- Prominent disclosure (User Data policy, https://support.google.com/googleplay/android-developer/answer/10144311, accessed 2026-11-07): in-app, during normal use, not only in a policy or listing; shown immediately before the consent request; describes the data accessed or collected and how it is used or shared; affirmative action required; pressing back or home is not consent. For Ruwano the data is the DNS names of visited domains and where they are sent (the disclosed resolver, D-12). The disclosure must say this plainly. "No browsing data leaves the device" is false under D-12 and must not appear in the listing or Data safety form.
- Organization account: Developer Program Policy, Play Console Requirements 1.3: developers must register as an Organization for "Apps approved to use the VpnService class." A personal account is not enough. Founder action. The date this took effect is UNVERIFIED.
- Android side (https://developer.android.com/reference/android/net/VpnService, accessed 2026-11-07): "User action is required the first time an application creates a VPN connection" via `prepare()`; a system-managed notification is shown while the VPN runs; a system dialog gives a disconnect button; the service needs `BIND_VPN_SERVICE`. The user can always disconnect, so the Gate (D-09) must treat that as "Needs attention".
- Builder behavior (https://developer.android.com/reference/android/net/VpnService.Builder, accessed 2026-11-07): if no address, route or DNS server of an IP family is added, all outgoing traffic of that family is blocked by default; adding any allows that family. `addDnsServer` plus routes limited to the DNS address is the DNS-only shape (inferred, needs prototype). `addDisallowedApplication` exists for per-app exclusion.
- Monitoring-app rule (Developer Program Policy, Stalkerware section, accessed 2026-11-07): apps "exclusively designed and marketed for monitoring another individual" must set the `IsMonitoringTool` manifest flag, show a persistent notification and unique icon, and disclose monitoring in the listing. Ruwano is a filter, does not report content to guardians (D-13, D-21), and also serves adults locking themselves, so it probably is not a monitoring tool. UNVERIFIED: whether Play classifies Guardian mode as monitoring; marketing wording matters.

### 2. Home role

- Android: `RoleManager.ROLE_HOME` (API 29) and `Intent.CATEGORY_HOME`. An app needs user consent to hold a role, requested via `createRequestRoleIntent`; always check `isRoleAvailable` first. Sources: https://developer.android.com/reference/android/app/role/RoleManager and https://developer.android.com/reference/android/content/Intent (accessed 2026-11-07).
- Play: no launcher-specific declaration found. The Permissions Declaration Form help page (https://support.google.com/googleplay/android-developer/answer/9214102, accessed 2026-11-07) does not mention the Home role. UNVERIFIED: that the full high-risk permission list (a separate page, not read) also omits it.
- Relevant general rule: Deceptive Device Settings Changes, "We don't allow apps that make changes to the user's device settings or features outside of the app" (Developer Program Policy). Set Home only through the system role dialog, with an in-app explanation first; never change shortcuts or icons outside the app silently.
- Note: `ROLE_CONTENT_SAFETY` ("view and restrict content for the user") appears in RoleManager, marked added in "version 37.2". It is not Home and its Play treatment is UNVERIFIED. Candidate for a later ticket.

### 3. Installed-app listing / QUERY_ALL_PACKAGES

- Play policy page https://support.google.com/googleplay/android-developer/answer/10158779 (accessed 2026-11-07): the installed-app inventory is personal and sensitive data (User Data policy also names "inventory of other apps on the device"). The permission is for apps whose core function needs broad visibility; permitted examples: "device search, antivirus apps, file managers, and browsers". The page does not contain "launcher", "home", "parental" or "child". A justification that a narrower method would not work is required. Declare on the Permissions Declaration Form; ineligible apps must remove the permission.
- Android docs, https://developer.android.com/training/package-visibility/declaring (accessed 2026-11-07): lists appropriate examples (accessibility, browsers, device management, security, antivirus) and says most use cases work with automatically visible apps plus `<queries>`. `<intent>` queries match by intent filter signature, exactly one `<action>`. Own app, the installer and some system packages are visible automatically (https://developer.android.com/training/package-visibility/automatic).
- Consequence: a launcher can use `<queries><intent>` for `ACTION_MAIN` + `CATEGORY_LAUNCHER` to list launchable apps (inferred from the documented intent-signature mechanism; UNVERIFIED on real devices; prototype before relying). That avoids the permission and the declaration. Child mode "new installs hidden until approved" needs package-added broadcasts or re-query; not a Play issue.
- Risk: apps without a launcher activity stay invisible. For a content filter that is acceptable. If a later feature truly needs all apps, expect rejection risk because launchers are not on Play's named list.

### 4. Default-browser role

- Android: `RoleManager.ROLE_BROWSER` (API 29), `CATEGORY_APP_BROWSER`; user consent via role request. Same sources as Home.
- Play: no declaration or dedicated policy found for being the default browser (same Permissions Declaration page check). General rules apply: User Data policy (history, URLs, images), Data safety accuracy; "Web browsing apps" is itself a named VpnService category.
- Manifest requirements for qualifying as a browser (http/https intent filters) are in the AndroidX Role library, not read. UNVERIFIED.

## Cross-cutting

- Families policy applies "If one of the target audiences for your app is children". Ruwano's buyer is the guardian or the adult, but a child uses it. Choose the target audience in Play Console deliberately; if children are a target audience, Families requirements apply (appropriate content, no AAID, self-certified SDKs only). Whether Guardian mode counts: UNVERIFIED; read the Families policy page before choosing.
- Permissions policy: request only what current promoted features need; never sell or share the data. The Data safety section must be accurate and consistent with the privacy policy, including the external resolver.

## Verdict on docs/project-brief.md

The Base layer can be published on Play if: (1) the developer account is an Organization; (2) the VpnService declaration is filed with video, category parental control (or device security), and the disclosure names the resolver; (3) the DNS leg to the resolver is encrypted; (4) QUERY_ALL_PACKAGES is not used and `<queries>` is; (5) Home and browser roles are requested only via system dialogs. D-17 (channel): no Base blocker on Play other than the Organization requirement. D-12 wording stays as proposed.

## Open items for follow-up

1. Does Play treat a DNS-only local VPN with DoH/DoT upstream as meeting the encryption sentence? (UNVERIFIED)
2. Does the Organization requirement apply to new apps today, and what verification does it need? (UNVERIFIED)
3. Does Guardian mode trigger the Stalkerware/IsMonitoringTool rules or the Families policy?
4. Prototype `<queries>` MAIN/LAUNCHER on Android 11+ to confirm app list completeness.

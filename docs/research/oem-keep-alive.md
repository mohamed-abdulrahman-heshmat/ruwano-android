# OEM keep-alive matrix and first supported devices

Research for issue #6. Question: which OEMs and versions kill background services, what per-OEM step keeps the DNS filter (the `VpnService` in brief section 8.1) alive, and which devices and Android versions to support first. Feeds the minimum-version decision and the Needs attention copy.

Date accessed for every source below: 2026-11-07.

Status legend: VERIFIED = stated by the owning primary source. REPORTED = stated by dontkillmyapp.com (community project, primary for OEM behaviour but unofficial, mostly user-reported, pages often undated). UNVERIFIED = secondary source or nothing found; must be tested on a real device.

## 1. Short answer

- Stock Android (Pixel, AOSP) is the lowest-risk target. A `VpnService` running as a foreground service with a persistent notification is the documented pattern.
- Highest-risk OEMs per the dontkillmyapp ranking: Huawei, Xiaomi, OnePlus, Samsung (all rated 5 of 5), then Meizu, Asus, Oppo (4). Vivo, realme, Motorola, Tecno rate 3.
- Per-OEM fixes are user-side settings only. Every dontkillmyapp OEM page checked says "no known developer-side solution" (Samsung, Oppo, OnePlus, Vivo, realme, Motorola, Tecno, Huawei; Xiaomi only links an autostart checker library). So Needs attention copy must walk the user through settings.
- Per-OEM settings revert after firmware updates (Samsung, OnePlus, HyperOS reports). The health check must be periodic, not one-time.
- Recommended first supported devices: Pixel (reference), Samsung Galaxy on One UI 6 / Android 14 or newer, Xiaomi/Redmi/POCO on HyperOS. Second wave: OnePlus, Oppo, realme, Vivo. Defer Huawei.
- Minimum Android version: see section 6.

## 2. What Android itself guarantees (VERIFIED)

Source: https://developer.android.com/develop/connectivity/vpn

- Always-on VPN exists on Android 7.0 (API 24)+. The system starts the service at boot and keeps it running; Android 8.0+ shows a non-dismissible notification when always-on VPN disconnects or cannot connect.
- Android 8.0 (API 26)+: background-start limits apply, so the VPN service must call `startForeground()`. The guide requires a non-dismissible notification while the service is active.
- Stopping: the system stops the connection when the user disconnects or forgets the VPN in Settings, or turns off always-on. The system calls `onRevoke()`.
- Only one active VPN service per user; starting another stops the existing one.
- Android 8.1+ apps may opt out of always-on via `SERVICE_META_DATA_SUPPORTS_ALWAYS_ON`. Ruwano should not opt out.
- "Block connections without VPN" (lockdown) is a user switch in VPN settings; it blocks traffic if the VPN is down. Relevant to the open failure policy in brief 8.1.

Source: https://developer.android.com/develop/background-work/services/fg-service-types

- Android 14 (API 34) requires a declared foreground service type for each foreground service. The `systemExempted` type's criteria list includes "VPN apps (configured using Settings > Network & Internet > VPN)". Other types need their own prerequisites; `specialUse` needs a Play Console declaration. The page does not state that a `VpnService` needs no type at all. UNVERIFIED: the exact manifest type to declare for `VpnService` on Android 14+; settle in implementation with a test device.

Source: https://developer.android.com/about/versions/15/behavior-changes-15

- Android 15: `BOOT_COMPLETED` receivers cannot launch `dataSync`, `camera`, `mediaPlayback`, `phoneCall`, `mediaProjection` or `microphone` foreground services. `systemExempted` and `specialUse` are not in that list. `dataSync` has a 6 hours per 24 hours timeout, so do not use `dataSync` for the filter.

Source: https://developer.android.com/training/monitoring-device-state/doze-standby

- Doze and App Standby apply on Android 6.0+. An app with a foreground service is not put in App Standby for that reason, but the page says not to start a foreground service just to avoid idle detection.
- Battery-optimization exemption list: users manage it in Settings > Battery > Battery Optimization. Apps may send `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (opens the list). Direct `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` is limited to acceptable use cases; the page's table lists "Safety app. Apps that keep their users and their families safe." as Acceptable. The same page states Google Play policy prohibits direct exemption requests unless the core function is adversely affected. Whether Ruwano qualifies is a Play review question: UNVERIFIED.
- `PowerManager.isIgnoringBatteryOptimizations()` can read the exemption state. This is one input for a real Protection status check (never show Active without a real check, per GLOSSARY.md).

## 3. Matrix

"Step" is the user action on that OEM. Menu paths are as published by dontkillmyapp.com for the version named; layouts change and vary by device. Evidence: R = REPORTED by the dontkillmyapp page, U = UNVERIFIED secondary source.

| OEM (skin) | Rating | Behaviour that threatens the VPN service | Per-OEM step | Version notes | Ev. |
|---|---|---|---|---|---|
| Google Pixel / AOSP | 0 | Doze, Adaptive Battery (Android 9), optional "Background restrictions" (Android 9) that a user can enable by accident. | Settings > Apps > [app] > Advanced > Battery: set not battery optimized; make sure Background restrictions is off. Enable Always-on VPN. | Lowest risk. Android 6.0 foreground-service Doze bug fixed in 7.0. | R |
| Samsung (One UI) | 5 | Apps not allowed to run in background by default unless excluded from battery optimization (Android 11+); "put unused apps to sleep" after about 3 days idle; adaptive battery; auto-optimization; Samsung may re-add apps to restricted lists after firmware updates. | Settings > Apps > [app] > Battery > Battery optimization > All apps > [app] > turn off optimization. Battery > Background usage limits: disable "Put unused apps to sleep", remove app from sleeping lists. Lock app in Recents (long-press its icon). Disable Adaptive battery. | Android 13 One UI lacks some older toggles (page gives screenshots only). Page 07/2024 update: Samsung said that since One UI 6.0 foreground services for apps targeting Android 14 should work if built to Android's policy; page asks for feedback, so UNVERIFIED by the owner. | R |
| Xiaomi / Redmi / POCO (MIUI, HyperOS) | 5 | Non-standard limits with no public API or docs; background work often fails on default settings; autostart permission; MIUI Optimizations; per-app battery saver. | MIUI 14: Settings > Apps > [app] > App permissions > Background autostart. Security > Battery > App Battery Saver > [app] > No restriction. Lock in Recents (drag the card down, or long-press and padlock). Older MIUI: Security > Permissions > Auto-start. | Page covers MIUI 10 to 14 and does not mention HyperOS. HyperOS recipe (autostart, battery saver "No restrictions", lock in recents, "Start in background" permission) comes from secondary guides, e.g. https://adguard.com/kb/adguard-for-android/solving-problems/background-work/ (a DNS-filter vendor: MIUI 13+/HyperOS: allow background autostart, turn off "Pause app activity if unused", battery saver No restrictions) and blogs. UNVERIFIED for HyperOS 2 and 3. Open-source autostart checker exists (XomaDev/MIUI-autostart; throws on non-MIUI devices). Page notes Android One Xiaomi devices work much better. | R, U |
| OnePlus (OxygenOS) | 5 | Among the strictest limits per the page; Deep optimization (Adaptive Battery), Sleep standby optimization, App Auto-Launch, optimization reverts on its own, swiping an app from Recents can kill it. | Settings > Battery > Battery optimization > All apps > [app] > Don't optimize. Lock in Recents (long-press card, lock button). Battery optimization > three dots > Advanced optimization: disable Deep optimization / Adaptive Battery; consider disabling Sleep standby optimization. | Page refers to OnePlus 5/6 era devices and names no OxygenOS versions. Current OnePlus devices: UNVERIFIED. | R |
| Oppo (ColorOS) | 4 | Page only has Oppo F1S data. Background services including accessibility killed on screen off; Power Saver pauses background services if app closed. | Allow auto start-up (startup manager / App info), allow background run in App info > Battery usage, disable battery optimization, pin in Recents, keep a persistent foreground notification. | Page says other models "may well be similar", so UNVERIFIED for current ColorOS. ColorOS 6 has a separate Allow Auto Start-up setting. | R, U |
| realme (realme UI) | 3 | Power saving modes, Super power saving, App quick freeze (no notifications, no background), sleep stand-by optimization, per-app auto-launch and background activity. | Settings > Battery > (Power saving settings >) App battery management > [app]: allow auto-launch, background activity, no optimization. Remove app from App quick freeze. | AdGuard KB (secondary) adds: turn off "Pause app activity if unused" and enable Always-on VPN. | R, U |
| Vivo (Funtouch / OriginOS) | 3 | Autostart permission needed for background-launched apps; per-app background power limits. | Settings > More settings > Applications > Autostart: on. App > Battery: unrestricted / not optimized. Lock in Recents. | Page does not mention OriginOS. Funtouch 2.6 and older use i Manager. | R |
| Motorola | 3 | Reports of kills; Battery care app "Improve battery while inactive"; Adaptive battery; background restrictions. | Settings > Apps > [app] > App battery usage: Unrestricted. Disable Adaptive battery. Remove Background restriction in app info. | No versions named by the page. | R |
| Tecno / Infinix (HiOS) | 3 | Aggressive battery setting halts timers, services and foreground services until the user reopens the app. | Settings > Battery Lab > Battery Saving Settings: turn off Power Saving Management For Apps. Phone Master > Auto-start management: allow. Lock in Recents. | No versions named. | R |
| Huawei (EMUI, HarmonyOS) | 5 | No public API or docs; on EMUI 9+ PowerGenie can kill every app not on a fixed whitelist that users cannot edit; Startup Manager blocks autostart; Smart tune-up. | App launch set to manage manually (all toggles on); Startup manager allow; battery optimization set to Don't allow; Battery manager > Protected apps. Last resort needs ADB to remove `com.huawei.powergenie`. | HarmonyOS is not covered. Google Play Services availability is not covered by dontkillmyapp: UNVERIFIED; Play distribution not researched. | R, U |
| Sony, Meizu, ZTE, Asus, others | 2-4 | Not individually fetched. AdGuard KB lists short steps for Sony (disable STAMINA mode), Meizu (Protected apps), ZTE (AI Control). | n/a | UNVERIFIED. Out of scope for first release. | U |

## 4. Cross-OEM patterns

Repeated across almost every row:

1. Per-app battery optimization set to unrestricted ("Don't optimize").
2. Autostart or auto-launch allowed (Xiaomi, Oppo, Vivo, realme, Tecno, Huawei).
3. App locked in Recents (Samsung, Xiaomi, OnePlus, Oppo, Vivo, Tecno).
4. Device-wide "sleeping apps" / adaptive battery / deep optimization features disabled.
5. Settings revert after updates; recheck.
6. Always-on VPN switched on (Android feature, VERIFIED above): the system then owns the service lifecycle. Whether OEM killers still kill an always-on VPN service is UNVERIFIED and must be device-tested; dontkillmyapp does not state it.

## 5. Implications for design (not production code)

- Needs attention copy needs a generic first step (battery optimization off, Always-on VPN on) and an OEM-specific second step chosen by `Build.MANUFACTURER`. The brief's Arabic UI rule (do not match on screen text) also argues against deep-linking OEM settings screens: that is fragile and UNVERIFIED. Written steps plus the generic battery settings intent as fallback is the safest design.
- Detect, do not assume: use `onRevoke()`, `isIgnoringBatteryOptimizations()` and a liveness check of the tunnel. Autostart state has no public API (only the Xiaomi checker library), so show those steps as guidance, not as a verified state.
- Do not claim a fix where dontkillmyapp lists no developer solution. Needs attention should say what is unverifiable.
- Play policy: the exemption intent needs the acceptable-use argument (safety app row). Decide with the sideload-versus-Play distribution question; UNVERIFIED.

## 6. Recommendation

First supported devices (test matrix):

1. Google Pixel on current Android: reference device, no OEM layer.
2. Samsung Galaxy, One UI 6.0 / Android 14 or newer: rated 5, and Samsung's own statement is the only OEM claim of improved foreground-service behaviour, so test early. Market share not verified here: UNVERIFIED.
3. Xiaomi/Redmi/POCO on HyperOS: rated 5; HyperOS sources are secondary, so a real device test is needed before copy is written.

Second wave: OnePlus, Oppo, realme, Vivo (steps documented; Oppo data is one old model). Not first release: Huawei (PowerGenie, unverified Google services situation), Tecno, Motorola, Sony, others (best effort with the generic steps).

Minimum Android version:

- Technical floor from primary sources: API 26 (Android 8.0), where foreground-service rules apply to the VPN service. The repo already sets `minSdk = 26` in `app/build.gradle.kts`. Always-on VPN is API 24+.
- Proposed supported-and-tested floor: Android 12 (API 31). Reasoning from evidence: Samsung's documented divergences begin at Android 11 and Android 14 adds foreground service type rules, so older versions add test surface. This is a judgment, not a finding: no Android version-distribution data was fetched, so adoption impact is UNVERIFIED. The decision stays with the minimum-version ticket owner. If adoption data shows Android 8 to 11 is a meaningful share of the target market, keep `minSdk = 26` and label those devices best effort.
- Targeting Android 14+ requires a declared foreground service type (VERIFIED); confirm the right type for the DNS `VpnService` on a device before release.

## 7. Open items for device testing

1. Does an always-on `VpnService` survive Samsung One UI 6/7 sleeping lists, Xiaomi HyperOS with autostart off, and OnePlus Deep optimization at default settings? No source states it.
2. Exact foreground service type for `VpnService` on Android 14 and 15.
3. HyperOS 2 and 3 menu paths and names (secondary sources only).
4. Current ColorOS / OxygenOS / OriginOS paths (dontkillmyapp pages are old or single-device).
5. Play Console acceptance of the battery-optimization exemption request for a protection app.
6. Android version distribution for the target market.

## 8. Sources

All accessed 2026-11-07.

- https://developer.android.com/develop/connectivity/vpn (VERIFIED, official)
- https://developer.android.com/develop/background-work/services/fg-service-types (VERIFIED, official)
- https://developer.android.com/about/versions/14/behavior-changes-14 (VERIFIED, official)
- https://developer.android.com/about/versions/15/behavior-changes-15 (VERIFIED, official)
- https://developer.android.com/training/monitoring-device-state/doze-standby (VERIFIED, official)
- https://dontkillmyapp.com/ (ranking) and its /samsung, /xiaomi, /oneplus, /oppo, /vivo, /realme, /motorola, /tecno, /huawei, /google pages (REPORTED; community project, pages mostly undated; Samsung page has a 07/2024 update note)
- https://adguard.com/kb/adguard-for-android/solving-problems/background-work/ (UNVERIFIED secondary: a vendor of a VPN-based filter; practical but not an OEM source)
- Web search summary for the HyperOS recipe (secondary blogs; only the AdGuard page was read in full): UNVERIFIED
- OEM official docs (Samsung, Xiaomi and others): no official per-app keep-alive documentation was located. UNVERIFIED that none exists.

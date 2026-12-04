# Family Link and Device Owner coexistence

Resolves issue #7 (parent map #1). Feeds decision D-16 and brief section 9.4.
All sources accessed 2026-11-07. Sources are Google/Android first-party pages only. Pages were read through a fetch tool that summarises page text, not as raw pages; statements below are as that tool returned them.

## Short answer

1. **Install approval: VERIFIED, with limits.** Family Link can require guardian approval for Google Play downloads and can block specific apps. Approval is documented for Play only, not for sideloaded installs. Previously approved or Family Library apps skip approval.
2. **Uninstall protection: NOT VERIFIED.** No Family Link help page read says a supervised child cannot uninstall apps. One page says the opposite for Android apps on Chromebook. D-16 must not promise "uninstall protection".
3. **Supervision removal:** a child under the applicable age cannot stop supervision alone; under 18 needs parent approval. This protects Family Link itself, not Ruwano.
4. **Device Owner vs Family Link conflict: UNVERIFIED.** No first-party page read states that they conflict or coexist. Android docs show a Device Owner can be set only on an unprovisioned (factory-reset) device, so Device Owner is a separate deployment either way. Recommendation: keep D-16 as `[UNVERIFIED]`, reword to "Family Link may complement Ruwano for Play install approval", drop the uninstall promise until tested on a real device.

## Findings

### F1. Family Link can require approval for Play downloads
- "Require approval for": All content, Paid content only, In-app purchases only, Never. Approval by message or parent password on the child device.
- Apps previously installed or approved, or in the Play Family Library, need no extra approval.
- Parents can block individual apps; takes about 5 minutes or when the device is online.
- Some apps cannot be blocked because they are required for supervision; system apps cannot have app limits.
- Purchase approval applying only to Play billing purchases comes from a search-result summary of 7039872, not a full page read: partly UNVERIFIED.
- Sources: https://support.google.com/families/answer/7103028 ; https://support.google.com/families/answer/7039872 (accessed 2026-11-07).
- Sideloaded apps: the page does not mention apps installed outside Google Play. UNVERIFIED whether Family Link gates them.

### F2. Uninstall protection is not documented
- https://support.google.com/families/answer/7103028: no statement on uninstall by the child, of apps or of Family Link.
- https://support.google.com/chromebook/answer/9900680 (via search summary): on Chromebook a parent does not need to give permission to remove an Android app. Chromebook only; Android phone behaviour not stated.
- No page read says Family Link blocks uninstall of Ruwano or any app. UNVERIFIED.

### F3. Supervision removal
- A child cannot stop supervision until the applicable age (13 or local equivalent); under 18 needs parent approval; both are notified. Stopping from the child device needs Android 7.0+.
- Search summary of this page said other accounts must be removed from the device when adding supervision; not confirmed on the fetched text, UNVERIFIED.
- Source: https://support.google.com/families/answer/9055704 (accessed 2026-11-07).

### F4. Supervised device support
- Android 5.0+ and Chromebooks (Chrome OS 71+). The page does not mention work profiles, managed or enterprise devices, rooted devices, or other device policy controllers.
- Source: https://support.google.com/families/answer/9116646 (accessed 2026-11-07).

### F5. What Device Owner can do (Android docs)
- Device Owner is "the most powerful type of Device Policy Controller and can affect policy across the device", and exists only on the system or main user. Source: https://developer.android.com/reference/android/app/admin/DevicePolicyManager (accessed 2026-11-07).
- UserManager restrictions, source https://developer.android.com/reference/android/os/UserManager (accessed 2026-11-07):
  - `DISALLOW_INSTALL_APPS`: also prevents device owners and profile owners installing apps.
  - `DISALLOW_CONFIG_VPN`: effective when set by device owners (profile owners from API 23). Android 12+ clears a user-configured active VPN. Always-on VPN created by the device or profile owner still starts (API 24+).
  - `DISALLOW_FACTORY_RESET`: set only by device owners and profile owners on an admin user; blocks reset from Settings.
  - `DISALLOW_APPS_CONTROL`: blocks uninstall, disable, clear data/cache, force stop from Settings or launchers. Doc note: the user can still do these via adb, and third-party apps can uninstall through `PackageInstaller`; `DISALLOW_UNINSTALL_APPS` or `setUninstallBlocked` is needed to block uninstall completely.
  - `DISALLOW_UNINSTALL_APPS`, `DISALLOW_SAFE_BOOT`, `setUninstallBlocked`: text not reached in the fetch; names confirmed only through the `DISALLOW_APPS_CONTROL` note. Safe-boot restriction UNVERIFIED here.
- Android Enterprise feature list: admins can block uninstall of managed apps and can prevent factory reset on fully managed devices; factory reset cannot be blocked on work-profile devices. Source: https://developers.google.com/android/work/requirements (accessed 2026-11-07).

### F6. Provisioning constraints
- "The device owner can be set only from an unprovisioned device"; if `USER_SETUP_COMPLETE` was ever set, a factory reset is required. Methods named: QR code, NFC, cloud services. Source: https://source.android.com/docs/devices/admin/provision (accessed 2026-11-07).
- Fully managed provisioning methods: `afw#` setup-wizard identifier (Android 6.0+), QR (7.0+), NFC, zero-touch (8.0+). Source: https://developers.google.com/android/work/requirements (accessed 2026-11-07).
- Test DPC (Apache 2.0) documents `adb shell dpm set-device-owner com.afwsamples.testdpc/.DeviceAdminReceiver`; the page lists no preconditions. Source: https://github.com/googlesamples/android-testdpc (accessed 2026-11-07).
- A DPC must subclass `DeviceAdminReceiver`. Source: https://developer.android.com/work/dpc/build-dpc (accessed 2026-11-07).
- That page also carries a notice that Android Enterprise is "no longer accepting new registrations for custom device policy controllers (DPCs) to the Google Play EMM API". Effect on distributing Ruwano as a DPC through Play: UNVERIFIED. Sideload via adb or QR is not addressed by the notice.

## Brief claims: verified or not

| Brief claim | Status |
|---|---|
| Family Link gives install approval | VERIFIED for Google Play downloads (F1); sideload coverage UNVERIFIED |
| Family Link gives uninstall protection | NOT CONFIRMED (F2) |
| Device Owner restricts VPN creation, installs, factory reset | VERIFIED (F5) |
| Device Owner restricts safe mode | UNVERIFIED (text not reached) |
| Device Owner cannot be force-stopped or removed from Settings | PARTLY verified via `DISALLOW_APPS_CONTROL`, with adb and PackageInstaller caveats (F5) |
| One Device Owner per device | UNVERIFIED: terminology page does not state it; Android docs read do not state it explicitly |
| Needs provisioning after reset | VERIFIED: only from an unprovisioned device (F6) |
| Provisioning via ADB or QR | VERIFIED (F6) |
| Ruwano itself would have to be the DPC | Consistent with docs (the DPC is the device owner); no page calls it a conflict |
| Device Owner conflicts with Family Link on the same device | UNVERIFIED: no first-party page read addresses it |
| Test DPC is Apache-2.0 | VERIFIED (F6) |

## Forum claims not confirmed
- Family Link prevents uninstall of apps or of the guardian-chosen blocker.
- Family Link install approval covers sideloaded or non-Play installs.
- Device Owner and Family Link cannot coexist, or Family Link removes itself on a managed device.
- Handoff conflicts with Device Owner (no Handoff source consulted).
- Device Owner survives force-stop and Settings removal without caveats.
- Direct factory reset is blocked on supervised devices: only a community video summary seen (https://support.google.com/accounts/community-video/347291350), no help-center statement.

## Open items needing a real device
- Provision Test DPC as Device Owner on a factory-reset device, then try adding a supervised child account; record the result. Try the reverse order too.
- On a supervised Android phone, try to uninstall an allowlisted and a non-allowlisted app.
- Sideload an APK on a supervised device and check whether approval is requested.

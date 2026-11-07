# permission-map.md

Source: the package's declared manifest (same facts `adb shell dumpsys package` prints). Nothing was run and no code was read.
Tags: **OBSERVED** = declared in the manifest. **INFERRED** = the feature link is our reasoning. **UNKNOWN** = needs a device test.

Package: `com.qqlabs.minimalistlauncher`, version 1.22.2 (230), min SDK 23, target SDK 36. Backup: `allowBackup=false` (OBSERVED).

## Permissions

| Permission | Declared | Feature it most likely serves | Link tag | Play-policy sensitive? | Friendlier alternative for Ruwano |
|---|---|---|---|---|---|
| SYSTEM_ALERT_WINDOW | OBSERVED | Block screen / reminder drawn over other apps (the overlay-permission screen is known from screenshots) | INFERRED | Yes (overlay, restricted by many OEMs) | Pause screen shown by Ruwano's own activity; use overlay only as optional extra |
| PACKAGE_USAGE_STATS | OBSERVED | Detect which app is in front (block, time reminder) | INFERRED | Yes (special access, needs justification) | Same permission is needed for any foreground detection; for child mode prefer "allowlist only" so no detection is needed |
| BIND_ACCESSIBILITY_SERVICE (service declared) | OBSERVED | Block short videos, block interception, maybe double-tap lock | INFERRED | **Yes, strictest** (Play accessibility policy) | Use accessibility only for lock/short-video features, off by default, with a clear disclosure; child mode avoids it |
| BIND_DEVICE_ADMIN (receiver declared) | OBSERVED | Screen lock, maybe uninstall protection | INFERRED (which one is UNKNOWN) | Medium | Prefer the accessibility lock action alone, or Device Owner/Family Link in child mode |
| BIND_NOTIFICATION_LISTENER_SERVICE (service declared) | OBSERVED | Notification filter | OBSERVED name, behaviour INFERRED | Yes (reads all notifications) | Keep notification reading on-device, no upload, per-app allowlist |
| WRITE_SECURE_SETTINGS | OBSERVED | Monochrome mode (display colour setting) | INFERRED | Cannot be granted by users normally (needs adb grant) | Offer monochrome through Ruwano's own dark/grey theme; system grayscale only via guided adb step |
| WRITE_SETTINGS | OBSERVED | Possibly brightness or display tweaks | INFERRED / UNKNOWN | Medium | Drop unless a feature needs it |
| QUERY_ALL_PACKAGES | OBSERVED | Build the app list | INFERRED | Yes (needs launcher justification; a home-role app qualifies) | Keep; declare as launcher core function |
| REQUEST_DELETE_PACKAGES | OBSERVED | Uninstall item in long-press menu | INFERRED | Low | Keep |
| EXPAND_STATUS_BAR | OBSERVED | Swipe down opens notifications | INFERRED | Low | Keep |
| SET_ALARM (com.android.alarm) | OBSERVED | Tap clock opens alarms | INFERRED | Low | Keep |
| SET_WALLPAPER | OBSERVED | Wallpaper handling (black home) | INFERRED | Low | Drop if Ruwano has no wallpaper feature |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE | OBSERVED | Long-running blocking/reminder service | INFERRED | Medium (special-use needs a written justification) | Use the accessibility/usage events already needed, or a short-lived service |
| POST_NOTIFICATIONS | OBSERVED | Service notice, reminders | INFERRED | Low | Keep |
| REQUEST_IGNORE_BATTERY_OPTIMIZATIONS | OBSERVED | Keep service alive (a dedicated screen exists in the manifest) | INFERRED | Yes (restricted use cases) | Ask only if a protection feature is on; show "protection status" instead of silently failing |
| WAKE_LOCK, VIBRATE | OBSERVED | Reminders, haptics | INFERRED | Low | Keep VIBRATE; avoid WAKE_LOCK |
| QUERY_ADVANCED_PROTECTION_MODE | OBSERVED | Adapt features when the OS "advanced protection" is on | INFERRED | Low | Optional |
| INTERNET, ACCESS_NETWORK_STATE | OBSERVED | Billing, remote config, analytics | INFERRED | Low | Ruwano needs none for the launcher core (offline-first) |
| com.android.vending.BILLING, install-referrer, AD_ID, ADSERVICES_* | OBSERVED | Payments / attribution | INFERRED | Ad ID is policy-sensitive | Out of scope: no ads, no attribution |

## Components worth mapping

| Component (short name) | Kind | Exported? | Role | Tag |
|---|---|---|---|---|
| MainActivity | activity | yes | Home/launcher entry (HOME + LAUNCHER categories), also opens `minimalistphone://open` and web links | OBSERVED |
| MainActivityNoHome / FakeLauncherActivity | activity (disabled) | yes | Disabled-by-default aliases; typical trick to reset which launcher is "default" | OBSERVED existence, purpose INFERRED |
| CreateShortcutActivity | activity | yes | Accepts "confirm pinned shortcut" requests | OBSERVED |
| BlockAppActivity / ShowAppBlockedActivity | activity | no | Block setup and the screen shown when blocked | INFERRED from names |
| HiddenAppsActivity | activity | no | Where hidden apps are listed | INFERRED from name |
| BlockingSchedulesActivity (+ intro) | activity | no | Blocking schedules settings | INFERRED |
| InAppTimeReminder*/PrecisionMode* activities | activity | no | Time reminder settings, "precision mode" | INFERRED |
| MonochromeMode* | activity + service | no | Monochrome mode | INFERRED |
| NotificationManagerActivity + NotificationManagerService | activity + listener service | no | Notification filter | INFERRED |
| BlockingAndReminderService | service | no | Background watcher for blocking and reminders | INFERRED |
| MinimalistPhoneAccessibilityService | service | no (needs system bind) | Accessibility-based features | OBSERVED existence |
| MDeviceAdminReceiver | receiver | no | Device admin | OBSERVED |
| RemindSettingMinimalistPhoneBroadcastReceiver | receiver | no | Runs after the app is updated (MY_PACKAGE_REPLACED) to remind setup | OBSERVED trigger |
| HardPaywall/BuyFullVersion/Login/MyPayments activities | activity | no | Paywall, accounts — **out of scope, not studied** | OBSERVED existence |
| Firebase, Play billing, Play core | libraries | no | Analytics, payments | OBSERVED |

Notable: **no boot receiver is declared** (OBSERVED). Surviving a reboot therefore depends on the system re-binding accessibility/notification services, or on the launcher being started as Home. Whether anything blocks right after reboot is UNKNOWN.

## For comparison: Olauncher (open source, read from its published manifest)
Permissions: SET_WALLPAPER, EXPAND_STATUS_BAR, QUERY_ALL_PACKAGES, REQUEST_DELETE_PACKAGES, INTERNET (wallpapers only), SET_ALARM, PACKAGE_USAGE_STATS, ACCESS_HIDDEN_PROFILES. One accessibility service (screen lock) and one device-admin receiver. No overlay, no notification listener.

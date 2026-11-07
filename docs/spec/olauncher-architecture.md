# olauncher-architecture.md

Source: public repository tanujnotes/Olauncher, files read from the `master` branch on 2026-11-07 (manifest, Prefs, accessibility service, file tree, license). Not every file was read; unread areas are marked UNKNOWN.

## License (exact)
GNU General Public License, **version 3, 29 June 2007**, full text in `LICENSE`. First lines of the file:

```
                    GNU GENERAL PUBLIC LICENSE
                       Version 3, 29 June 2007

 Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>
 Everyone is permitted to copy and distribute verbatim copies
 of this license document, but changing it is not allowed.
```
(The GitHub page also states "GNU GPLv3".)

### Copyleft obligations if Ruwano ever reuses Olauncher code
| Topic | Consequence |
|---|---|
| Copying or adapting any source | The whole Ruwano app becomes a derivative work and must be released under GPLv3 |
| Distributing the app (Play Store, APK) | Must offer the complete corresponding source, with the licence text and notices |
| Modifications | Must be marked, and keep the original copyright notices |
| Patents / extra terms | Cannot add restrictions (no extra paywall terms on the code itself) |
| Play Store | GPL apps are possible but the store terms must not restrict the licence rights; get legal advice |
| Ideas, behaviour, architecture | Not covered. Ruwano stays clean-room if it only uses this document, not the code |

**Decision for Ruwano:** do not copy code. This document is an architecture summary in our own words.

## Architecture (OBSERVED from file tree and the files read)
| Layer | Files | Role |
|---|---|---|
| Single activity | `MainActivity` | Home entry. Manifest: HOME+LAUNCHER, singleTask, excluded from recents, empty task affinity, keyboard hidden by default |
| View model | `MainViewModel` | Shared state (app list, hidden apps, events). Repo topics say MVVM; the file body was not read (INFERRED) |
| Screens (fragments) | `HomeFragment`, `AppDrawerFragment` + `AppDrawerAdapter`, `SettingsFragment`, `BaseFragment` | Home, app list, settings |
| Data | `Prefs` (SharedPreferences), `AppModel`, `Constants`, `DrawerCharacterModel`, `ShortcutIdentity` | Storage and models |
| Helpers | `AppFilterHelper`, `AppSearchMatcher`, `AppUsageStats` + `usageStats/*`, `Dialogs`, `Utils`, `WallpaperWorker`, `WindowBlur`, `FakeHomeActivity`, `PinItemActivity` | Filtering, search, screen time, wallpapers, default-launcher reset trick, pinned shortcuts |
| Listeners | `OnSwipeTouchListener`, `ViewSwipeTouchListener`, `DeviceAdmin` | Gestures, device admin |
| Accessibility | `MyAccessibilityService` | Lock screen only |

## Behaviour facts (OBSERVED in source)
| Topic | Fact |
|---|---|
| Storage | One SharedPreferences file; backup allowed (`allowBackup=true`) |
| Home slots | Up to 8 stored slots; default shown count is 4 |
| Corner shortcuts | Swipe left defaults to "Camera", swipe right to "Phone" (names only, package resolved later) |
| Hidden apps | A set of package names in prefs |
| Rename | Stored per package name in prefs |
| Keyboard in list | `autoShowKeyboard` defaults to true |
| Theme | Defaults to night mode; text size scale default 1.0; optional bold |
| Date/time | A visibility setting, default ON |
| Lock | Accessibility service performs the system lock action (Android 9+) when it sees a specific content description on a frame layout; sets "lock mode on" when connected |
| Swipe thresholds | UNKNOWN (not in Prefs; would be in the swipe listener files, not read) |
| Search matching rules | UNKNOWN (file `AppSearchMatcher` exists, not read) |
| Private Space | Permission ACCESS_HIDDEN_PROFILES declared for Android 15+ |
| RTL | `supportsRtl=true`, locale config present |
| Other permissions | See permission-map.md (comparison section) |

## Ideas worth adopting (as ideas)
Single home activity; Home role fallback activity for re-selecting the default launcher; hidden-apps as a stored set; per-package rename map; minimal permission list (no overlay, no notification listener).

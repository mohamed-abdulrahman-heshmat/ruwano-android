# Known issues before the test week

Read this before changing anything about waits, the clock, the PIN or the store listing.
Open items only. Remove an item when its fix is merged.

## 1. Test with a release build (needs the owner)

Test week should use a release build, not debug (R8, resources, signing behave differently). The `release` job needs the
four `RUWANO_UPLOAD_*` secrets (see `CLAUDE.md`). Until they exist, a release build for a test phone uses
`-Pruwano.testOnlyKeystore=...` (see `app/build.gradle.kts`); its version name ends in `-TEST-ONLY` and it is never uploaded.

## 2. GitHub Actions cannot start jobs

Every run fails in seconds with "recent account payments have failed or your spending limit needs to be increased".
This is the account's billing, not the code. Run ktlint, detekt, lint and the unit tests locally until it is fixed.

## Decisions that are known and open (not bugs)

- Guardian -> On my own needs the Guardian PIN. A person who holds their own PIN as "Guardian" can still loosen at once
  behind it. This is a limit of the product, not a code fault.
- In Self-lock and Trial modes Android's own screens (Accessibility, Settings) stay open (`store/OWNER_DECISIONS.md`).
- If the phone's boot count is unavailable, a date change looks like a restart and `CalendarTime` cannot measure it.
- `CalendarTime` measures a date change when Android announces it (`TimeSetReceiver`), whatever its size. After a lost
  clock (the date went back across a restart, a flat battery) the next jump is taken as the date being set right, so
  one jump ahead made right then is not taken out. Android sends no broadcast to a force-stopped app, so a date
  changed after "Force stop" on Ruwano and followed by a restart is not measured either. In Guardian mode setup now
  requires uninstall protection (device admin), and Android greys out Force stop and Clear storage while it is on
  (checked on an Android 9 phone). Not for the user-facing help: written as steps, it is a way around the limits.
- The Settings guard does not cover "Display over other apps". Taking that access away stops the app watcher; the
  Settings guard still covers closed apps, and Ruwano now posts a notice and shows the fault on Protection. Covering
  the screen itself needs a change to the guardian disclosure text and the Play declaration, so it waits for the owner.
- Without a device owner (set up with adb), a guest or another user from the quick settings, and safe mode, have no
  Ruwano. The Users page in Settings is covered in Guardian mode; the quick settings switcher cannot be.
- In Self-lock and Trial, a permission step Ruwano opens lets the Settings app through its own hide, pause and limit
  rules until the person is back in Ruwano (at most 2 minutes). Covering it would close the step itself.
- Guardian: Android's own Notification access page is not covered by the Settings guard, so quiet notifications can
  still be switched off there. Inside Ruwano, turning them off needs the PIN (Protection).
- A browser set to a custom DNS-over-HTTPS address that is not on the list and not named "doh."/"dot." goes around
  the filter, and nothing on the phone can see it.

## Needs a phone test (from the council review of 2026-12-03)

- The Settings guard tells generic `SubSettings` pages apart by their title (Android Settings' own strings, and
  Ruwano's service names). Seen on Android 9 (Infinix): Settings search -> Accessibility, and Ruwano's own on/off page.
  Check in Guardian mode on Android 12-15 and on Samsung: search "Accessibility", "VPN", "Device admin", "Users".
- The screen cover with a chosen app in picture-in-picture or split screen, after a rotation during a scroll, and over
  the lock screen: these may leave a face open; not changed yet.
- The DNS filter with a browser set to DNS over HTTPS by address (1.1.1.1, 8.8.8.8): it should fall back to the
  phone's lookups. Also Wi-Fi to mobile data in the middle of browsing.

## Needs a phone test (council round 2, 2026-12-04)

- Guardian Ready page: Back, the back arrow and Home keep it until uninstall protection is on; after a switch into
  Guardian without it, the page shows again.
- Screen cover: a cover over a still page stays past 30 seconds while the page around it does not change; scrolling a
  comment sheet over a feed does not move the feed's covers; a dark-mode switch while a face is found still covers it.
- Guardian: an app that hid its launcher icon, opened by a dialer code, is covered (package visibility by MAIN).
- Quiet notifications in Guardian: after Ruwano's process restarts, chat messages stay; with the filter down they
  come back once it runs again.
- Android 13+: Ruwano in Arabic on an English phone (and the reverse) keeps its language for the Home date after a
  restart.

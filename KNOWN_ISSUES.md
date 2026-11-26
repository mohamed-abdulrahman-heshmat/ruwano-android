# Known issues before the test week

Read this before changing anything about waits, the clock, the PIN or the store listing.
Open items only. Remove an item when its fix is merged.

## 1. A date change ends pauses, breaks and limit waits at once (important)

Setting the phone's date forward ends these immediately, with no PIN and no wait, even in Guardian mode:

- a paused app (`AppPrefs.pause`, `pausedUntil`)
- a break ("step away", `startStepAway`, `stepAwayUntil`)
- the wait before a longer daily limit applies (`pendingLimit`, `settleLimits`)

Cause: these read `System.currentTimeMillis()` (`LauncherScreen.kt`, `ui/launcher/AppPages.kt`, `data/LooseningWaits.kt`,
`ui/protection/ProtectionScreens.kt`). The main loosening waits (filter off, watcher off, cover, unhide, adult-content
and AI sites, the full stop) are fine: they use `WaitClock` (guarded clock).

This breaks the rule "loosening is locked". Do not add a new wait on the wall clock.

Plan:
- Move these three kinds to `WaitClock.now(context)`. Keep "midnight" for the daily usage count on the real date; only
  the end time of a wait must be guarded.
- Tests: date forward and back must not shorten a pause, a break or a limit wait.
- In Guardian mode, also have the Settings guard close Android's Date & time screen (it is not covered today).
- Check on a phone: change the date forward and confirm nothing ends early.

## 2. The privacy policy still says "24 hours"

`store/privacy-policy.md` (around line 63) says the filter-off and watcher-off waits take 24 hours. Loosening now waits
90 minutes and then needs a confirmation; turning protection off completely waits 24 hours to 7 days as the person chose.
Fix this before the Play submission. Do not touch the Play disclosure texts (Accessibility, VPN, usage access, screen
capture) while doing it.

## 3. Version was not raised

`versionCode = 20` and `versionName = "0.6.12"` in `app/build.gradle.kts` did not change with the review patches.
Raise both before a build goes to testers. Play needs a higher `versionCode` for every upload.

## 4. Test with a release build

Test week should use a release build, not debug (R8, resources, signing behave differently). The `release` job needs the
four `RUWANO_UPLOAD_*` secrets (see `CLAUDE.md`).

## Decisions that are known and open (not bugs)

- Guardian -> On my own needs the Guardian PIN. A person who holds their own PIN as "Guardian" can still loosen at once
  behind it. This is a limit of the product, not a code fault.
- In Self-lock and Trial modes Android's own screens (Accessibility, Settings) stay open (`store/OWNER_DECISIONS.md`).

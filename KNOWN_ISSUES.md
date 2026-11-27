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

## Closed in 0.6.13

- Pauses, breaks and limit waits run on the guarded clock (`WaitClock`): moving the date ends none of them.
- Daily limits and the days-clean counter use `CalendarTime`: the phone's date without jumps made in settings.
  A jump of more than a year is read as a wrong date being set right, and is not kept.
- Android's Date & time screen stays open in Guardian mode (the clocks cover it; a guardian must be able to fix the time zone).
- The privacy policy states the real waits.

## Decisions that are known and open (not bugs)

- Guardian -> On my own needs the Guardian PIN. A person who holds their own PIN as "Guardian" can still loosen at once
  behind it. This is a limit of the product, not a code fault.
- In Self-lock and Trial modes Android's own screens (Accessibility, Settings) stay open (`store/OWNER_DECISIONS.md`).
- If the phone's boot count is unavailable, a date change looks like a restart and `CalendarTime` cannot measure it.

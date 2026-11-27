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
- `CalendarTime` covers date jumps up to 30 days. A larger jump is read as a wrong date being set right, so it resets daily limits.

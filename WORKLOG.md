# WORKLOG: usability audit (branch `fix/usability-audit-2026-11-11`)

If this session restarts, read this file first, then `USABILITY_FINDINGS.md` and `AUDIT_REPORT.md`.

## Current phase
Done. PR #22 holds the full change set. Waiting for the owner's device test and merge.

## Done
- First pass: P1 to P11 (see `AUDIT_REPORT.md` for each).
- Second pass, design: checked against `DESIGN.md`. No font weights, flat blocks, one 26sp headline, complete Material color scheme, TalkBack-hidden status marks, Approved apps inside system insets. `DESIGN.md` updated.
- Second pass, decisions: Device Owner blocks unknown-source installs in Guardian mode; "Parent: enter PIN" on the paused cover plus "Resume now" in Approved apps; Home notice for new apps awaiting approval.
- Second pass, code review: 9 findings, all fixed, with regression tests for the install guard and the DNS migration.
- versionCode 3, versionName 0.3.0. CI: unit tests and `assembleDebug` pass.

## Remaining
- Manual test on a device (steps in the PR). Nothing in this branch has run on a phone or emulator.
- Release-signed build: needs the upload-key secrets in GitHub (the `release` job fails without them).
- Arabic copy: reviewed by me only; a native read-through before store release is still advised.

## Decisions and why
- DNS is opt-in (owner decision). The gate follows the opt-in, so DNS-off does not close apps. Saves older than the `dns=` key keep a filter that was already running.
- The install block uses the Settings guard, or Android itself when Ruwano is device owner. Guardian mode only.
- No new permission, service or stored field anywhere in this branch.
- `setPackagesSuspended` (system-wide suspension under device owner) was left out: untestable here and a core behavior change.
- R8 stays off for release: enabling it needs keep rules and a release test run.

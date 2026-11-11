# WORKLOG: usability audit (branch `fix/usability-audit-2026-11-11`)

If this session restarts, read this file first, then `USABILITY_FINDINGS.md` and `AUDIT_REPORT.md`.

## Current phase
Phase 4 (verify): waiting on CI. Phase 5 (release prep) is partly done.

## Done
- Project skills added in `.claude/skills` (`android/skills`: android-intent-security, r8-analyzer, edge-to-edge).
- `USABILITY_FINDINGS.md` saved word for word.
- Phases 1–2: `AUDIT_REPORT.md` (architecture, baseline, findings by severity, red lines).
- P1: `data/SystemScreens.kt`. Settings screens open with fallbacks, a message is shown when none exists, and the watcher is marked unsupported on low-RAM phones.
- P2/P3: Settings guard now blocks the unknown-sources screens and the installer (Guardian only). `Reason.LockPartial` added. Honest warnings appear on Ready, Protection and Status.
- P5: DNS is opt-in (`AppPrefs.dnsEnabled` defaults to false, saved values are kept). `Gate.healthy()` decides the gate. The real tunnel state is shown, and refused VPN consent turns the switch back off.
- P6: Ready page redesign. P7: Protection page regrouped. P8: Approved apps (checkboxes, search, count, all/none, warnings, locale script order).
- P9: `PausedCover`, a full screen showing time left. P10/P11: EN + AR copy, contrast tokens, `PageHeader`, 48dp targets.
- versionCode raised from 2 to 3, versionName from 0.2.0 to 0.3.0.

## In progress
- Waiting for CI on the branch (compile, unit tests, APK).

## Remaining
- Manual test pass on a device (steps in the PR).
- Open the PR.

## Decisions and why
- DNS opt-in. The product owner approved it. The gate is tied to opt-in, so DNS-off does not close every app.
- The install block works through the Settings guard. Without Device Owner it is the only real block available. It applies in Guardian mode only, so Self-lock users can still sideload.
- The guard can still miss screens reached inside Settings (`SubSettings`). This is documented, and text matching stays rejected (D-14).
- No new permissions, services or storage fields were added.

## Red lines skipped (see AUDIT_REPORT.md)
1. Device Owner provisioning (real system-level app suspend and install block).
2. "Ask the guardian" request flow (needs a new stored field).
3. Notifying the guardian when a new app is installed (new background behavior).

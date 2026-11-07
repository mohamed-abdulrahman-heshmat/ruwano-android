# Consolidated review: first-run setup, PIN and mode switching

Target: `docs/designs/first-run-setup-pin-and-modes.md` (383 lines, status Proposed). Run: uninterrupted full flow, five stages, all reviewers completed (none "not run"). Stage reports are in this folder.

| Stage | Report | Blocker | Major | Nit |
|---|---|---|---|---|
| 5 Initial zoom-out | `zoom_out_report.md` | 0 | 9 | 8 |
| 6 Comprehension | `comprehension_report.md` | 0 | 17 | 8 |
| 7 Critic | `critic_report.md` | 0 | 12 | 18 |
| 8 Intermediate zoom-out | `intermediate_zoom_out_report.md` | 0 | 3 new | 3 new |
| 9 Implementation readiness | `implementation_readiness_report.md` | 4 | 12 | 8 |

**Verdict: not ready to implement.** Every stage that judged readiness said so. The design is sound on direction (mode inside `LockState`, atomic `completeSetup`, ViewModels, PIN-gated flows, rejected alternatives A to I). The gaps are specification gaps and a few claims that are wrong against the code. The design has not been edited yet.

## Action items by priority

### Blocker

**B1. Add buildable phases and compile order.** Split the 22 items into ordered phases that each build green; name the test-fixture updates (`MemoryStore`, `FakeClock`, `engine()`, `RemovalState` default for `source`). Merges: S9-1, S5 M7.

**B2. Fix the manifest claim.** `<queries>` needs `<intent>` entries for `ACTION_DIAL` and the Settings intent (API 30+); add `AndroidManifest.xml` to the file list; correct "no manifest change" and "no new permission" wording. Merges: S9-2.

**B3. Define the essential-apps set and its mechanism.** Add the camera (D-19, glossary) or record a deferral; replace "emergency path" with a concrete intent or drop it; decide how an app is marked essential (extend `AppInfo`, a second `Set`, or `AppRule`s); give `nowMs`; decide about a dialer with no launcher entry; disclose the one-tap Settings bypass. Merges: S9-3, S5 M6, S7 M4, S6 #9.

**B4. Specify first-run, corruption and save-failure semantics.** Persist an explicit `mode=unset` (or a schema version); state once: first run = no state or `unset`, null mode with PIN hash = Guardian, anything unparsable = protective. `LockStore.save` returns a result; write to disk first, then memory; add a `StoreFailed` case to every result type; drop the unreachable "corrupt with PIN hash present" branch; make the router a pure, tested `core/` function. Merges: S9-4, S5 M2, S7 M6/M7, S6 #2/#13, S8 NEW-2.

### Major

**M1. Engine lock scope and the main thread.** Derive PBKDF2 outside the lock or publish an immutable snapshot for readers; move the `onStop` checkpoint off the main thread, explicitly. Merges: S5 M3, S7 M9, S9-8.

**M2. One state owner.** Replace four ViewModels with one `ProtectionViewModel` and one `StateFlow`; define the refresh rule after every mutation and how Home clears transient PIN state; fix banner ownership. Merges: S5 M5, S6 #11, S8 NEW-3, S9-7.

**M3. Define the end state of removal.** State that `confirmRemoval` resets to first run and accept the consequence in the design (anyone can pick "Me"), or defer the Self-lock removal start and banner until a removable layer exists, which also drops `RemovalSource`. Merges: S8 NEW-1, S6 #3, S5 N1.

**M4. Cancel gate versus decided text.** Record PIN-gated Guardian cancel as a proposed amendment to D-11, D-18 and ADR 0003 (one sentence) needing the founder's confirmation; state the cost (a guardian who forgot the PIN cannot cancel); state how the guardian cancels while the lockout is being abused, or accept and disclose; stop claiming the secret-PIN case is "handled". Merges: S5 M9, S7 M1/M3/M12, S6 #4.

**M5. Fix misstatements about decided items.** Q8 is DECIDED (24 h / 48 h / 7 d, default 48 h; picker deferred); define or replace "D1 to D8" (log them as new Q-rows in the grill log). Merges: S5 M1, S7 M5, S9-14.

**M6. Complete the signatures.** All result types and their cases, `Locked(secs)` payload type, `mode == null` behaviour of every mutator, `RemovalSource` assignment rule (or drop it), `switchMode` check order and parameter mapping per direction, `setPin` in Self-lock, `cancelRemoval` when Eligible, `forgotPin` in Self-lock, `SetupFlow` reducer signature and effect type, PIN prompt contract (hosting, result delivery, Forgot PIN target, `Ok` handling), Settings entry location and the screen for Self-lock to Guardian create-PIN-twice, banner state types, `Window` access for `FLAG_SECURE`. Merges: S9-5/6/9/10/11, S5 M4, S6 #5/#6/#14, S7 M7.

**M7. Scope and the default-Home gap.** Cut to the four tickets proposed (engine plus tests; setup plus routing; PIN prompt, switch, Settings entry; banner, Forgot PIN, Finish removal), shipping ticket 4 with or before 3; add a minimal default-Home note or Needs-attention line; scope the claim that Back and Home cannot skip setup. Merges: S5 M7/M8, S7 M8.

**M8. Add one Risks and Mitigations table** (PBKDF2 stall, secret-PIN loophole, lockout abuse, essentials, default-Home gap, load failure, `commit()` failure) with owner. Merges: S7 M2.

**M9. Repair the test and tooling sections.** List all missing test cases and fixtures; correct the lint claim (add `:app:lintDebug` or say lint is not run); correct "Expose `normalize`" (already public) and state where `MAX_PIN_LENGTH` lives; reconcile "Boolean wrappers stay" with the removals. Merges: S9-12/13/15/16, S8 NEW-4.

**M10. Fix internal inconsistencies and unevidenced claims.** CUJ 6 (`remember`) versus ViewModel; "`LockState` gains two fields" (really `mode` plus `RemovalState.source`); "setup flag" wording; "already tested", "follows the brief" (wording is proposed), "survives reboots as far as Android allows" versus 0-credit; `allowBackup=false` unverified; define seam 2, `LockEngineProvider`, `gateHealthy`, `Eligible`, "PIN wait" and the other glossary terms; explain the reboot mechanism and the lockout schedule. Merges: S7 M10/M11/M12, S6 #1/#7/#12/#16/#17/#18/#19.

### Nit

Heading names ("Proposed Architecture"), "Rejected by author" wording and missing alternatives (S7 N3), NFR rollback content, Open Questions owners, CUJ tense, TalkBack for the pad, Loading failure path, vague wording ("speed bump", "every time", "minimal banner"), duplicated caveats, Forgot PIN on a cancel prompt (N6), Self-lock to Guardian refused while a removal is pending versus D-18 (N4), digit-pad output script (N5), skipped brief 7.5 steps (N7), `gateHealthy = true` as a labelled stopgap (N8, NEW-6), altitude drops (NEW-5), dependency pinning details, UI test gap.

## Traceability matrix

| Consolidated item | Source findings |
|---|---|
| B1 | S9-1; S5 M7 |
| B2 | S9-2 |
| B3 | S9-3; S5 M6; S7 M4; S6 #9, #10 |
| B4 | S9-4; S5 M2; S7 M6, M7; S6 #2, #13; S8 NEW-2 |
| M1 | S5 M3; S7 M9; S9-8; S6 #8 |
| M2 | S5 M5; S6 #11; S8 NEW-3; S9-7 |
| M3 | S8 NEW-1; S6 #3; S5 N1 |
| M4 | S5 M9; S7 M1, M3, M12; S6 #4 |
| M5 | S5 M1; S7 M5; S9-14; S6 #17, #18 |
| M6 | S9-5, 6, 9, 10, 11; S5 M4; S6 #5, #6, #14; S7 M7 |
| M7 | S5 M7, M8; S7 M8; S6 #24 |
| M8 | S7 M2 |
| M9 | S9-12, 13, 15, 16; S8 NEW-4 |
| M10 | S7 M10, M11, M12; S6 #1, #7, #12, #15, #16, #19 |

## Decisions the author must make before edits

1. Founder confirmation of PIN-gated Guardian cancel (M4) or revert to immediate cancel.
2. Removal end state (M3): accept reset to first run, or defer Self-lock removal and its banner.
3. Essentials list (B3): which packages, and camera included or deferred.
4. Where the Settings entry lives (M6): a gesture on Home, a menu, or a new screen.
5. Whether to cut scope into four tickets now (M7).

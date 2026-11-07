# Stage 5: Initial Zoom Out Review

Target: `docs/designs/first-run-setup-pin-and-modes.md` (lines 1-383). Reviewers: egm-zoom-out (completed), egm-inventive-catalyst (completed). Result: 0 Blocker, 9 Major, 8 Nit. Both reviewers judged the design not ready to implement as written. Line numbers are as the reviewers reported them; the synthesizer did not re-read the target.

## Major

**M1. Q8 shown as open although DECIDED** (lines 47, 57, 369). grill-log item 16 records Q8 as DECIDED (24 h / 48 h / 7 d, default 48 h). Line 57 lists it as an open question. Fix: reword to "decided, picker deferred to a later slice" and delete the open question.

**M2. Store-failure row cannot work with the stated `LockStore`** (lines 178, 284, 354, 126-134, 31-32). `LockStore.save` returns Unit; `commit()` returns false and does not throw; today's `LockEngine.commit()` sets `current` before `save`. `SetupResult`, `SwitchResult` and `confirmRemoval(): Boolean` have no `StoreFailed` case. A failed write for "to SelfLock" would clear the PIN in memory only and the app would be Guardian again after a restart. The test plan assumes a store that throws. Fix: `save` returns Boolean or throws a typed error; write to disk first, then memory; add `StoreFailed` to each result type; or drop the claim.

**M3. PBKDF2 and disk commit run under the single engine lock** (lines 140-142, 242, 279, 334, 56). Every engine method is `synchronized(lock)`, including `lockStatus()` and `removalStatus()` (polled each second) and `checkpoint()`. `MainActivity.onStop` runs `checkpoint()` on the main thread, so a PIN check or `completeSetup` hash in flight blocks it: jank or ANR when Home is pressed. Fix: snapshot hash and pre-count, persist the attempt, derive outside the lock, re-lock with a version check; or state a background dispatch / try-lock for the checkpoint. Cost: more complex state machine and concurrency tests; a kill mid-derivation counts a correct PIN as a failed try.

**M4. Result types over-fragmented** (lines 123-139, 271-274, 376). Five sealed types plus `PinResult` each repeat Wrong and Locked(secs). Fix: reuse `PinResult` plus a small domain result per method; `lockSecondsLeft()` instead of `LockStatus`; call `PinHasher.isValid` / `normalize` instead of `isValidPin` / `samePin` pass-throughs.

**M5. Four ViewModels with unclear banner-state ownership** (lines 154, 160, 309, 321-324). The diagram and item 14 give the banner to `RemovalViewModel`; item 10 gives it to `RootViewModel`. A parent ViewModel cannot own sibling ViewModels. Fix: one `ProtectionViewModel`, or an explicit Home event flow each ViewModel collects.

**M6. Essentials omit the camera (D-19, glossary)** (lines 165, 304, 339). The list is dialer, Settings, and an undefined "emergency path". Fix: add the camera or record a deferral; define "emergency path". The full Settings app exposes Clear Data on Ruwano one tap away; state that opening Settings in Guardian mode is the one-tap bypass until the D-14 Settings guard exists.

**M7. Scope too large; the Settings entry point is undefined** (lines 26, 257-370, 336-339, item 16). 22 items bundle engine redesign, persistence change, setup, routing, PIN prompt, mode switching, banner, Forgot PIN, Finish removal, essentials, filtering, a dependency and docs. Item 16 invents a launcher "Settings entry" for switch mode and start removal that appears in no CUJ or Non-Goal; CUJ 5 depends on it. Fix: four tickets: (1) engine plus tests, no UI; (2) setup plus routing; (3) PIN prompt, switch, Settings entry; (4) banner, Forgot PIN, Finish removal. Ship 4 with or before 3, or Guardian mode has no way out in between.

**M8. Slice may finish with Ruwano not being the Home app** (lines 21, 49, 67, 157). The default-Home step (brief 7.5 step 5) is a Non-Goal, so a finished Guardian setup may protect nothing, against the "no false protection / Needs attention" principle. Fix: a minimal default-Home check with a Needs-attention line, or state that setup is incomplete until the follow-on slice and show a plain "not yet Home" notice.

**M9. Design changes accepted ADR 0003 and D-11 but says no ADR is needed** (lines 24, 33, 54-55, 213, 221-225, 248, 369). ADR 0003 / D-11 say removal needs no one's permission; brief 7.8 says "no password"; the design gates Guardian cancel with a PIN (brief 7.1 says "cancel with PIN", so the brief contradicts itself). Line 213 claims the secret-PIN case is handled by PIN-gated cancel, Forgot PIN and a deferred journal, yet the journal is deferred and a child who knows the PIN still cancels every countdown. Reword so the design claims no mitigation outside this slice. D-13 forbids a content-detection counter; a "wrong PINs since last success" event is not that, so the stated blocker is overstated. Line 369 cites D1 to D8, which the grill log does not define (it has Q1-Q11). Fix: one sentence in ADR 0003; define D1-D8 or log them as new Q-rows.

## Nit

*   **N1.** `RemovalSource` has no consumer (cancel gating depends on mode). Drop it or name the behaviour it drives.
*   **N2.** CUJ 6 says the first PIN entry is in plain `remember`; line 158 and item 12 say it is in the ViewModel. Pick the ViewModel; state which step Home resets to.
*   **N3.** Routing `mode == null => Setup` contradicts "PIN hash with null mode is Guardian". The corrupt-state flag has no field in `LockState`; `completeSetup` on hash-without-mode is undefined; the reverse corruption (mode=guardian, hash lost) leaves every PIN action Wrong with only the 48 h path out. Fix: a pure, tested `effectiveMode` / `Route` function in `core/`; document the reverse case.
*   **N4.** Self-lock to Guardian is refused while a removal is pending, which conflicts with D-18/Q5. Allow it (cancel and switch in one commit) or require a cancel first; say which.
*   **N5.** The digit pad's output is unspecified. If it emits one script only, the mixed `١٢٣٤` / `1234` case cannot occur in one session.
*   **N6.** Forgot PIN on a cancel prompt is a dead end (`startRemoval` returns `AlreadyRunning`). Hide it or route it to the banner.
*   **N7.** Brief 7.5 steps 1-2 and 4 are skipped without saying so (Non-Goals list only 5-10).
*   **N8.** "No migration, app unreleased" sits beside a requirement to decode the old format. Self-lock has no friction in this slice, so its 48 h removal protects nothing yet; the recap must not overclaim (D-22). `gateHealthy = true` is a fail-open stub against Q7; label it temporary.

## Not flagged

The ViewModel choice, mode inside `LockState`, atomic `completeSetup`, the pure `SetupFlow` reducer, PIN-gated Guardian cancel as a design choice (Alternative G), and rejected alternatives A to I. Reusable existing code: `AppRepository`, `LockEngineProvider`, `CheckpointWorker`, `AccessPolicy` / `AppRule.essential`.

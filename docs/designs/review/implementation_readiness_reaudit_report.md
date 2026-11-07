# Stage 9 re-audit: Implementation Readiness (revised design)

Target: `docs/designs/first-run-setup-pin-and-modes.md`, lines 353-495. Reviewers: egm-implementation-readiness, egm-codebase-details, egm-style, all completed. Reviewers were told not to read earlier review reports. Verdict: NOT ready. Counts: 4 Blocker, 13 Major, 12 Nit. This was the one re-audit EGM allows for the stage.

## Blockers

*   **B1. Phase 1 does not compile.** Phase 1 includes item 22 (`SetupFlowTest.kt`) but `SetupFlow` is item 9 in Phase 2.
*   **B2. `SetupFlow` transitions are unspecified.** No transition table, no field types, no factory signature, no `isValid` / `normalize` parameter types; unclear whether `Choose` or `Next` advances to Recap; `Back` semantics for the switch flow; `SetupError` has no StoreFailed case; ViewModel handling of `InvalidPin`, `AlreadySetUp`, `StoreFailed`, `RemovalPending`, `NeedsSetup` is not stated.
*   **B3. UI and route types are never defined.** `ProtectionUi`, the route sealed type, `ProtectedAction`, `PromptState` and the banner state have no definition; `Route.from(state)` has no return type and clashes by name with the UI route stack; Phase 2 routes need Phase 3 and 4 screens (stub or define-only is not stated); Phase 3 "items 11 and 16 extended" omits 12 and 13.
*   **B4. ViewModel API incomplete.** Missing: how each prompt opens, how `SwitchToGuardian` is entered, the Forgot PIN confirm step, the "asks once more" step before Finish removal, where the typed prompt PIN lives, who polls `lockSecondsLeft()` (prompt effect versus ViewModel), behaviour on wait expiry, the result-to-message mapping, and whether "Turn off protection" hides while a removal is pending.

## Major

*   **M1.** Load failure and `Loading` have no mechanism: `LockStore.load()` cannot signal failed versus blank; the engine loads in its constructor and `LockEngineProvider.get` is synchronous; `checkpointAsync` must call `get()` inside the executor.
*   **M2.** Store-failure and attempt-counting semantics open: a failed save of a wrong try leaves memory unchanged (unlimited guesses while the disk fails); `switchMode` / `setPin` save twice; which commits are durable; what `tick` does on failure; `MemoryStore.failAt` base and scope.
*   **M3.** Lock-free reads have no algorithm (boot-id mismatch, clock backwards, who republishes, whether `state` stays synchronized).
*   **M4.** Engine rules open: check order in `setPin`, `startRemoval`, `cancelRemoval`; `confirmRemoval` "keeps clock fields" versus "resets everything"; whether `lockRemainingMs` clears; result order for `completeSetup`; parameter defaults.
*   **M5.** Wrong claim: `isValid` and `normalize` are instance methods of `PinHasher`, not static; the ViewModel and `SetupFlow` need an instance or a function reference.
*   **M6.** Essentials resolution underspecified: the home-app check has no signature or flags and HOME is not in `<queries>`; `resolveActivity` can return the resolver; intents must carry no data; the action strings are inconsistent; an app with no launcher entry cannot be started by `getLaunchIntentForPackage`.
*   **M7.** `LauncherApp` contract unclear: nullable `mode`, `bannerSlot` type, which decisions show, how `nowMs` refreshes, notice dismissal, how the long press coexists with the vertical drag, opaque surface under Setup.
*   **M8.** Back handling ambiguous: the `enabled` condition of the router `BackHandler`; `vm` in `MainActivity` is never declared (`by viewModels()`).
*   **M9.** Strings not enumerable: wildcards, missing keys and copy, no numeral-labelling rule, no `FLAG_SECURE` helper listed.
*   **M10.** Existing tests not mapped: `cannotStartTwice`, `becomesEligibleAfter48Hours`, the reboot and checkpoint tests, `stateSurvivesProcessDeathThroughTheStore`, the cancel tests, every `engine(pin = null)` use, and the removed asymmetric-locking tests.
*   **M11.** Coverage claims overstate the test list; no test covers the ViewModel route stack, Home reset or Loading.
*   **M12.** Item 23 docs: grill-log table shapes differ, brief note locations and glossary overlaps (Allowlist, Delayed removal) are unspecified.
*   **M13.** Misstated ADR 0003: it does not say removal "needs no one's permission"; that wording is from brief D-11 and 7.8.

## Nit

N1 dependency-age sentences without dates; N2 Phase 2 "UI is new code" is wrong (it modifies existing files); N3 `checkpointAsync` is unused for one phase; N4 ambiguous "section 4" and "brief 7.x" references; N5 "Ticket" column holds phase names; N6 "items 11 and 16 extended" and "as specified" have no target; N7 run-on test text and contradictory "resets everything and keeps clock fields"; N8 "Guardian cancel" ambiguity and "define" versus on-screen names; N9 "only if a later review asks" names no decider; N10 a semicolon-chained checklist; N11 provenance footer conflicts with the revised status; N12 item 4 does not say to delete the moved types, `Route.from` placement, long press as the only route to Protection with no accessibility alternative, and Non-Goals mislabel brief 7.5 steps 3 and 4.

## Verified OK (codebase)

Existing code matches wherever the plan cites it: `Mode` placement, `LockStore.save` returning Unit, `apply()`, `LockEngineProvider.get`, `PinHasher` methods, `MIN_PIN_LENGTH`, `onStop` on the main thread, `homeSignal`, test and fixture names, Compose BOM, Kotlin and minSdk versions, the CI command, the `<queries>` entry, existing string keys, Q12 to Q19 as free numbers.

## Disposition

The EGM re-audit cap is reached. Cheap and safety-relevant findings (B1, M1 to M5, M10, M11, M13, N2, N3, N12 item 4) were fixed in the design. The UI-level findings (B2 to B4, M6 to M9, M12) are accepted as a trade-off and moved to the Phase 2 to 4 tickets, where they are designed test-first. See "Deferred to the implementation tickets" in the design.

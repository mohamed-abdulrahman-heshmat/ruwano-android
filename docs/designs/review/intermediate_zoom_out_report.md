# Stage 8: Intermediate Zoom Out

Target: `docs/designs/first-run-setup-pin-and-modes.md` (lines 1-383). Reviewer: egm-zoom-out (completed). New findings: 0 Blocker, 3 Major, 3 Nit. Verdict: not ready to implement as written. The design has not been edited since Stage 5, so every Stage 5 finding was re-checked against the code.

## Stage 5 status

All 9 Major and 8 Nit still stand.

*   M1 (Q8): decided in the grill log (review item 16 and Q8); line 57 still lists it as open. Stage 7 M5 agrees.
*   M2 (store failure): `LockStore.save` returns Unit (`LockStateCodec.kt:6`); `LockEngine.commit()` sets `current` before `save` (`LockEngine.kt:78-81`); result types have no failure case. Stage 6 #13 and Stage 7 M7 agree.
*   M3 (lock across PBKDF2 and disk): `checkpoint()` runs on the main thread in `MainActivity.onStop` (`MainActivity.kt:30`). Stage 7 M9 agrees.
*   M4, M5, M7, M8, M9 stand. M5 (ViewModel ownership) is also Stage 6 #11. For M9, Stage 7 M1 and M12 add that Alternative E (line 213) says the secret-PIN case is "handled" while line 55 says it is not.
*   M6 (camera): present in the glossary and D-19, omitted at line 165. Stage 7 M4 agrees.
*   N1 to N8 stand.

## Stage 6 and 7 items that matter for zoom-out

*   Stage 7 M6 and Stage 6 #2 (corrupt-state contradiction): upgraded to Major, see NEW-2.
*   Stage 7 M3: lockout can be weaponised during a Forgot-PIN countdown because PIN-gated cancel creates that risk. Q9 is decided, so the fix is disclosure or a documented path, not a schedule change.
*   Stage 7 M2: no consolidated risks section. Agreed.
*   Stage 6 #3: `confirmRemoval` returns to first run, see NEW-1.
*   Stage 6 #24 and #6 (Settings entry; Forgot PIN while a removal is pending): covered by Stage 5 M7 and N6.
*   Stage 7 M10 and M11 are wording defects, not altitude issues.

## New findings

**NEW-1. Major. `confirmRemoval` and the Self-lock removal path end in a state that protects nothing** (26, 33, 85, 134, 142, 262). `confirmRemoval()` resets to `LockState()`, which is first run, so the person is asked to pick a mode again. In Self-lock, removal returns to a picker where "Me" can be chosen again with no PIN and no wait, so the 48 h countdown buys nothing: the full list is already shown and no VPN or filter exists in this slice. After Guardian Forgot PIN the phone sits open at the picker for anyone, including the child, who can pick "Me". The design never says this is accepted. Root issue: "removal" has no defined end state, and the design builds a Self-lock countdown, `RemovalSource.SelfLock` and a banner for a mode that has nothing yet to remove. Fix: state the end state outright (reset to first run) and accept it in Non-Goals, or defer the Self-lock removal start and its banner until a removable layer exists. Deferring also removes the dead `RemovalSource` (Stage 5 N1).

**NEW-2. Major. First-run detection is the wrong root signal** (30-31, 38, 115, 121, 179, 284). `mode == null` means first run and also "unreadable". A Self-lock user has no PIN hash, so a corrupt or missing mode shows the picker and erases protection with no wait. `LockStateCodec.decode` returns `LockState()` for a blank string or missing key (`LockStateCodec.kt:28-33`), so the "corrupt but hash present" branch cannot be reached when the whole file is damaged. `checkpoint()` in `onStop` writes timer fields while mode is null, so "file present, mode absent" is not first run. Fix: persist an explicit first-run token (`mode=unset`) or a schema version; first run is then "no state at all or `unset`" and anything unparsable is protective. Make the router a pure, tested `core/` function (Stage 5 N3).

**NEW-3. Major. Hidden coupling: no invalidation path for the routing snapshot** (150-157, 309, 329). `RootViewModel` loads one snapshot and derives `Route` from it. Nothing says what refreshes it after `completeSetup`, `switchMode`, `confirmRemoval`, a Forgot-PIN start, or a mutation by `CheckpointWorker` on the process singleton. A stale snapshot shows the old mode after Finish removal or the wrong filter list after a switch. `engine.state` returns a plain snapshot with no observable (`LockEngine.kt:53`). Fix: one rule, such as "every engine-mutating ViewModel call re-reads the snapshot and publishes a `StateFlow<LockState>` from a single owner". This ties into Stage 5 M5: one `ProtectionViewModel` with one state flow is simpler than four coupled ViewModels.

**NEW-4. Nit. Sequencing and blast radius of the engine rewrite.** Only `LockEngineTest.kt`, `AndroidLockSupport.kt` and the core files call the changed APIs, so removing `requiresPinToSwitch` and `authorizeModeSwitch` is contained. Plan item 4 and line 140 still say wrappers "stay where an existing test needs them": pick one, delete them and update the tests. Ticket 1 must include the `LockStore.save(state, durable)` change together with `AndroidLockSupport`, since both sides must compile together.

**NEW-5. Nit. Altitude drops in a design document.** Lines 159, 324 and 334 and items 12-14 name composition-local, `LaunchedEffect`, `DisposableEffect` and `FLAG_SECURE` mechanics. Lines 288-294 list reducer event names (`Digit/Delete`, `Submit`). The signature-level engine block at 123-138 is acceptable as interface. Keep the architecture level here and move the rest to the implementation tickets. Line 349 adds `lifecycle-runtime-compose` with no named consumer: name it (`collectAsStateWithLifecycle`) or drop it.

**NEW-6. Nit. `gateHealthy = true` and the empty allowlist** (165, 339). Reusing `AccessPolicy.decide` is correct. In this slice it reduces to "show only `essential`" (`AccessPolicy.kt:19`), so the call hides that Guardian mode cannot yet approve any app. State that plainly and mark `true` as temporary against D-09 (Stage 7 N7).

## Reuse check

No duplicate utilities found. The design reuses `AccessPolicy.decide`, `PinHasher.normalize` and `isValid`, `LockEngineProvider` and `CheckpointWorker`. The `isValidPin` and `samePin` pass-throughs duplicate `PinHasher` (Stage 5 M4).

## Recommendation

Resolve NEW-1 to NEW-3 together with Stage 5 M2, M3, M5, M7 and M9 before a ticket is cut.

# Stage 6: Comprehension Test

Target: `docs/designs/first-run-setup-pin-and-modes.md`. Reviewer: egm-comprehension (completed), reading the document alone. FeatureRange lines 1-256, DetailedRange lines 257-383. No section was unparaphrasable, so no Blocker.

## FeatureRange (lines 1-256)

**What this proposes**
Ruwano is an Android launcher with two modes. Guardian mode is a parent protecting a child: only essential apps show, and a PIN guards every change. Self-lock mode is an adult protecting themselves: all apps show, and loosening protection takes a 48-hour wait. The design adds first-run setup (pick mode, and for Guardian type a PIN twice), a reusable PIN prompt with a live lockout countdown, and a "Forgot PIN" exit. It stores the mode inside `LockState` so mode and PIN are saved in one write. Setup is a route drawn above the launcher so Back and Home cannot skip it. The launcher then filters apps by mode. The engine API is reworked: `completeSetup`, `switchMode`, `confirmRemoval`, `lockStatus` and typed results. Jetpack ViewModels hold screen state.

**How the existing system works, per this document**
A tested `LockEngine` already has salted PIN hash, lockout after 5 wrong tries, a 48-hour cancellable removal countdown, state in SharedPreferences, and a reboot-tolerant clock. No screen uses it. `Mode` is an enum in `core/AccessPolicy.kt` and is not persisted. Callers pass the mode into `startRemoval` and `requiresPinToSwitch`. Both trust the caller. `requiresPinToSwitch` returns false when no PIN exists. `setPin` and `authorizeModeSwitch` return Boolean. The hasher is private. `cancelRemoval()` needs no PIN. Nothing reads `RemovalStatus.Eligible`. `MainActivity` is `singleTask` and resets to Home on a Home intent, and `LauncherScreen` has no setup route.

## DetailedRange (lines 257-383)

**What this proposes**
A 22-item file-by-file plan. Core: new `Mode.kt`, `LockResults.kt`, `SetupFlow.kt`. Modified: `LockEngine`, `LockStateCodec`, `PinHasher`. The SharedPreferences store gets a `durable` flag that picks `commit()` over `apply()`. The UI gets `RootViewModel` / `RootRouter`, setup, PIN prompt and removal ViewModels with screens, plus `MainActivity` and `LauncherScreen` changes. `AppRepository` marks essential apps. Strings are added in English and Arabic, two lifecycle dependencies are added, and tests are updated or added. A verification plan follows: CI-only build, unit tests, and a manual two-device checklist.

**How the existing system works, per this document**
Seam 2 is the lock engine in `LockEngine.kt`. `AccessPolicy.kt` holds `Mode` and `decide`. `LockStateCodec.kt` holds the serialiser and the `LockStore` interface. `AndroidLockSupport.kt` is the SharedPreferences store. `AppRepository.loadApps` loads apps. `MainActivity` has a `homeSignal` counter incremented on a Home intent. `checkpoint()` runs from a worker and from `onStop`. Existing tests use `startRemoval(mode, ...)` and `authorizeModeSwitch`. There is no lint, no local Java/SDK, and CI is GitHub Actions.

## Findings

**Major**

1. (14, 19, 107) `LockEngine` is called "tested" but never explained at the top. "Seam 2", "singleton engine" and `LockEngineProvider` are undefined project jargon.
2. (31, 38, 115, 121, 179, 284) Corrupt versus first-run handling does not connect. A corrupt string cannot yield a readable PIN hash, yet line 179 says corruption is reported "when a PIN hash is present". Router behaviour for corrupt state without a hash is unstated, and so is whether corruption is shown to the user.
3. (22, 34, 85, 134) After `confirmRemoval()` the app returns to first run. If the person then picks Self-lock, the phone is unprotected. The document never says this is accepted, nor states that anyone can reset in 48 hours.
4. (24, 33, 55, 132, 225) Cancelling a Forgot-PIN removal needs the PIN, so a child who knows a secret PIN can cancel. The hole is disclosed and deferred to the journal; CUJ 4 does not mention it.
5. (128-131, 159, 160, 274, 328) `RemovalResult` cases are never listed; `PinResult` and `RemovalStatus` are mentioned but not defined; `removalStatus()` is not in the API list, so the reader cannot tell what `Eligible` is.
6. (33, 159) "Forgot PIN always visible" in the PIN prompt, but nothing says what happens if it is tapped while a removal is already pending or from a Self-lock context. `ProtectedAction` has no Forgot action.
7. (115-116, 279) The `LockState` snippet says "gains two fields" but shows `mode` and `removal` (which already exists). The field is `source` in one place and `removalSource` in the codec.
8. (142, 280, 334) Every PIN attempt uses `durable = true`, but the engine is synchronized. Line 334 ("keeps the non-durable checkpoint() off the main thread's critical path") is vague: moved off the main thread or not?
9. (11, 165, 304, 369) "The emergency-call path of the dialer" is not a package, yet the plan implements `essentialPackages` as if known. "Approved apps" are described as shown in Guardian mode, but the allowlist is empty, so none appear.
10. (165) `gateHealthy`, "VPN gate" and `AppRule.essential` are undefined, so the claim "essentials ignore the gate" cannot be checked.
11. (150-154, 309) `RootViewModel` is drawn as the parent of the other ViewModels and `onHome()` clears "child ViewModels", but ViewModels are normally obtained per screen from the ViewModelStore. How Root reaches them is unexplained.
12. (97, 158, 236, 309, 377) CUJ 6 says the first PIN entry is in plain `remember`; line 158 says in the ViewModel (survives rotation). Contradicts Alternative I and the rotate test.
13. (31, 126, 178, 319) "Killing the app at any step leaves fresh or fully set-up", but `store.save` can fail and `SetupResult` has no error case; line 319 says "show a retry message" with no type to carry it.
14. (128-132) `switchMode` parameters `pin?` and `newPin?` are not mapped per direction. For Self-lock to Guardian is `pin` unused? What `startRemoval` returns in Self-lock is not stated.
15. (140, 279) "Old Boolean wrappers stay where an existing test needs them" is vague and conflicts with removing `requiresPinToSwitch` / `authorizeModeSwitch`.
16. (13, 142, 181) Reboot handling: the mechanism (monotonic clock versus wall clock) is never explained. "48 hours" versus "48 powered-on hours" can be misread as wall time.
17. (11, 46, 47) `RemovalSource` values `Pin`, `Forgot`, `SelfLock` are never explained (when is it `Pin`?).

**Nit**

18. (3-5, 47, 55, 369) References to Q8, D-13, brief 7.5/7.1/8.3, ADR 0003, [DELEGATED], "D1 to D8" and "grill log" point to documents that are not linked or defined.
19. (49, 369) "Brief 7.5 steps 5 to 10" is opaque; glossary terms "PIN wait", "Turn off protection", "Approved apps" are used without definitions.
20. (64) CUJ 3: the lockout schedule beyond 30 s and 60 s is not given; how `lockStatus()` stays in sync after a restart is unexplained.
21. (107, 349) "Chosen by the author's delegation" is vague; "at least two weeks old" is an unlinked dependency-age policy.
22. (170-171) "Only four Arabic strings exist today", "mirrored screen" and `FLAG_SECURE` are not explained.
23. (373) "Lint runs through `assembleDebug` warnings only" gives no failure criterion.
24. (36, 340) The `LauncherScreen` Settings entry for switching mode is in no file list and no CUJ; how "create PIN twice" happens outside `SetupFlow` for CUJ 5 is undefined.
25. (254, 313) System Back on the `Loading` route is not stated.

Most serious per the reviewer: findings 9, 12 and 13, and the missing switch-mode UI (24).

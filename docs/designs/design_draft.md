# First-run setup: mode picker, Guardian PIN and mode switching

*   **Author:** mohamed-abdulrahman-heshmat
*   **Status:** Draft
*   **Date:** 2026-11-07

--------------------------------------------------------------------------------

## Overview

Ruwano is an Android launcher that protects a person from content they do not want to see. It has two modes. In Guardian mode a parent or guardian protects a child: the launcher shows only essential and approved apps, and a PIN guards every change. In Self-lock mode an adult protects themselves: the launcher shows all apps, and loosening protection takes a wait.

The lock logic already exists and is tested (`LockEngine`): salted PIN hash, lockout after 5 wrong tries, a 48-hour cancellable removal countdown, state saved to SharedPreferences, and a clock that survives reboots as far as Android allows. No screen uses it. This design adds the first-run setup, the PIN prompts, and the wiring that makes the launcher follow the chosen mode.

## The Problem

A new install cannot be protected because there is no way to choose a mode or create a PIN. The engine also cannot support those screens as written:

*   `Mode` is an enum in `core/AccessPolicy.kt` and is saved nowhere, so the app forgets its mode when the process dies. `LockEngine.startRemoval(mode, ...)` and `requiresPinToSwitch(from, to)` trust whatever the caller passes.
*   Setup could end with Guardian mode and no PIN. `requiresPinToSwitch` returns false when no PIN is set, so anyone could then leave Guardian mode freely.
*   Back and Home leave setup and land on the full app list, because `MainActivity` is `singleTask`, resets to Home on a Home intent, and `LauncherScreen` has no setup route.
*   "Forgot PIN" starts the 48-hour countdown, but nothing reads `RemovalStatus.Eligible`. When the countdown ends, the guardian is still in Guardian mode with a PIN they cannot enter.
*   `setPin` and `authorizeModeSwitch` return `Boolean`, so the UI cannot tell a wrong PIN from a lockout from an invalid format. The hasher is private to the engine, so "type it twice" fails when one entry is `١٢٣٤` and the other is `1234`. `engine.state` does not advance time, so a live "try again in 0:30" has no source.
*   `cancelRemoval()` takes no PIN. A child who set a secret PIN in Guardian mode can cancel the guardian's Forgot-PIN countdown every time.

The proposal: store the mode inside `LockState`, commit mode and PIN together in one call, derive the screen from saved state so setup cannot be skipped, add a reusable PIN prompt with a live wait state, and add `confirmRemoval()` so every path has an exit.

## Goals

*   The mode survives app death. `LockState` carries `mode: Mode?`; `null` means first run. An unreadable saved mode decodes to `null`.
*   Setup commits once. A new engine call `completeSetup(mode, pin?)` writes mode and PIN hash in one save (a non-null mode is the setup flag), only after the second PIN entry matches. Killing the app at any step leaves either a fresh install state or a fully set-up state, never Guardian without a PIN.
*   Back and Home cannot skip setup. While `mode == null`, the setup route is drawn above the launcher and above the Home reset.
*   One PIN prompt serves every protected action (start removal, leave Guardian mode, cancel a Guardian removal). It shows a live wait after the 5th wrong try and always shows "Forgot PIN", even during a wait. There is no grace period after a correct PIN.
*   Forgot PIN has an exit. `confirmRemoval()` works only when the countdown has finished, clears PIN hash, mode, setup flag, failures, lockout and removal in one commit, and returns the app to first run.
*   The launcher follows the mode: Guardian shows essentials only (through `AccessPolicy.decide`), Self-lock shows the full list.
*   Typed results for PIN operations, plus `isValidPin()`, `samePin()` and `lockStatus()` on the engine. Maximum PIN length is 12; minimum stays 4 ASCII digits after Arabic-Indic digits are normalised.
*   Leaving Guardian mode clears the PIN hash; entering Guardian mode always creates a PIN by typing it twice. Switching while a removal is pending is refused.
*   Partial or corrupt saved state fails protective: a PIN hash with a missing mode is treated as Guardian, never as first run. Unconfigured state blocks on the mode picker.
*   English and Arabic strings for every new screen; digits are entered on an LTR pad inside an RTL screen.
*   The PIN screens state plainly what the PIN cannot stop.

## Non-Goals

*   A Change PIN screen. The engine supports it; the screen is a later slice.
*   A standalone honest-limits screen. A short text appears in setup and in the Forgot PIN screen; the full screen goes in Help later.
*   A separate lockout screen. Lockout is a state of the PIN prompt.
*   A Self-lock delay picker and delay enforcement. Self-lock removal stays a flat 48 hours. Grill question Q8 (24 h, 48 h, 7 d) stays open.
*   A trusted-person key, a recovery code, an event journal, PIN seasoning (a first-day limit on loosening after a new PIN), wipe detection and a weak-PIN deny-list.
*   Allowlist editing, default-home setup, the tutorial (brief 7.5 steps 5 to 10), DNS VPN, browser, pause and day counter.
*   Defending against Clear Data, uninstall or force-stop. The design only discloses them.

## Open Questions

*   **Clear Data**: it wipes PIN, mode and removal state at once, with no wait. Whether the Home role or VPN consent survive it (a possible wipe signal) is unverified on Android 12 to 15 and on the first test devices.
*   **Secret-PIN loophole**: requiring a PIN to cancel a Guardian removal stops others, not a child who knows the PIN they created. An event journal that the guardian must acknowledge is the likely answer. It needs checking against brief D-13 (no stored detection counter).
*   **PBKDF2 latency**: 120,000 rounds under the engine lock may stall a low-end phone; not measured.
*   **Self-lock delay (Q8)** versus the fixed 48 hours of ADR 0003.
*   **Arabic wording**: every new string needs native review (Egyptian or Modern Standard).
*   **Language persistence**: setup step 1 (language) has no store yet; unknown whether it belongs in this slice.

## Critical User Journeys (CUJs)

### CUJ 1: A guardian sets up Guardian mode

*   **Given**: A fresh install, `mode == null`, the guardian holds the phone before handing it over.
*   **When**: They open Ruwano, choose "My child", read the recap, type a PIN twice (for example `1234`), and confirm.
*   **Then**: `completeSetup(Guardian, pin)` saves mode and PIN hash in one write. The launcher shows essential apps only. Pressing Back or Home during setup never reached the launcher. If the app was killed before the second entry matched, the next start shows the picker again.

### CUJ 2: An adult sets up Self-lock mode

*   **Given**: A fresh install.
*   **When**: They choose "Me" and confirm the recap.
*   **Then**: `completeSetup(SelfLock, null)` saves the mode with no PIN. The launcher shows the full app list. No PIN prompt ever appears for this mode.

### CUJ 3: Wrong PINs and a wait

*   **Given**: Guardian mode, a correct PIN of `1234`.
*   **When**: Someone enters `0000` five times at a PIN prompt.
*   **Then**: The 5th try shows "Try again in 0:30" counting down each second, read from `lockStatus()`. A correct PIN is refused during the wait. "Forgot PIN" stays visible. After a restart the wait continues. The next 5 wrong tries lock for 60 seconds.

### CUJ 4: Guardian forgets the PIN

*   **Given**: Guardian mode, PIN lost.
*   **When**: They tap "Forgot PIN" and confirm a screen that says: the PIN cannot be recovered, protection ends after 48 hours with the phone on, a banner shows the countdown.
*   **Then**: `startRemoval(forgotPin = true)` starts the countdown with no PIN and records its source. Cancelling it needs the PIN. After 48 powered-on hours the banner offers "Finish removal"; confirming calls `confirmRemoval()` and shows the first-run picker.

### CUJ 5: Switching modes

*   **Given**: A phone in Self-lock mode.
*   **When**: The user switches to Guardian mode.
*   **Then**: They create a PIN by typing it twice, and the switch commits in one write. Switching back to Self-lock asks for that PIN; on success the PIN hash is cleared. With a removal pending, either switch is refused with a message.

### CUJ 6: Setup interrupted

*   **Given**: A person has chosen Guardian mode and typed the first PIN entry.
*   **When**: The process is killed (swipe from recents, low memory).
*   **Then**: Nothing was saved. The next start shows the picker. The first PIN entry was held in plain `remember`, so no Bundle or saved state held it.

### CUJ 7: Arabic digits

*   **Given**: An Arabic phone.
*   **When**: A guardian types `١٢٣٤` for the first entry and `1234` for the second.
*   **Then**: Both normalise to the same digits and match. The same PIN verifies later in either script.

## Technical Plan (Architecture)

**Chosen state holder: Jetpack `ViewModel`** (`lifecycle-viewmodel-compose`). Chosen by the author's delegation. The engine stays a process singleton (`LockEngineProvider`); ViewModels are thin and own only screen state.

### 1. Engine changes (`core/`)

`LockState` gains two fields, in the same SharedPreferences key as the PIN hash so one write covers everything:

```text
LockState(
  mode: Mode?            // null = first run. There is no separate "setup done" flag: mode != null is the flag.
  removal: RemovalState? // RemovalState gains source: RemovalSource { Pin, Forgot, SelfLock }
  ... existing fields
)
```

`Mode` moves to `core/Mode.kt`. The codec writes `mode=guardian|selflock` and `removalSource=...`. Anything unreadable decodes to `null`. When the engine loads state with a PIN hash and `mode == null`, it treats the mode as Guardian (fail-protective) and does not show first run.

The engine API becomes mode-free, because it now owns the mode:

```text
completeSetup(mode, pin?)      -> SetupResult { Ok, InvalidPin, AlreadySetUp }
                                  one commit: mode + pinHash. Only valid when mode == null.
switchMode(to, pin?, newPin?)  -> SwitchResult { Ok, Same, NeedsPin, Wrong, Locked(secs), InvalidNewPin, RemovalPending }
                                  to Guardian: needs newPin (valid). to SelfLock: needs current PIN, then clears pinHash.
                                  One commit. Resets fails. Refused while a removal is pending.
startRemoval(pin?, forgotPin)  -> RemovalResult   // reads mode from state; Guardian needs PIN unless forgotPin
cancelRemoval(pin?)            -> CancelResult { Ok, NeedsPin, Wrong, Locked(secs), NothingToCancel }
                                  SelfLock: immediate. Guardian: needs PIN (also for source Forgot).
confirmRemoval()               -> Boolean   // true only when status is Eligible; resets to LockState() in one commit
lockStatus()                   -> LockStatus { Free, Wait(secsLeft) }   // ticks, spends no attempt
setPin(old?, new)              -> SetPinResult { Ok, InvalidFormat, NeedsOldPin, Wrong, Locked(secs) }
isValidPin(s), samePin(a, b)   // use the hasher's normalisation (Arabic-Indic digits to ASCII)
```

`verifyPin` with no stored hash returns `Wrong` without counting a failure. `PinHasher.isValid` adds a maximum of 12. The old `Boolean` wrappers stay only where an existing test needs them; tests that pass a `Mode` to `startRemoval` are updated.

Persistence: `LockStore.save(state, durable)`. Setup, switch, removal start, cancel, confirm, and any PIN attempt use `durable = true`, which `SharedPrefsLockStore` writes with `commit()`. These calls run on `Dispatchers.Default`, never the main thread. `checkpoint()` (worker, `onStop`) keeps `apply()`.

### 2. Screen state and routing (`ui/`, `core/`)

```text
 LockEngineProvider (singleton engine) <---- CheckpointWorker (15 min), onStop checkpoint
        ^
        | calls on Dispatchers.Default
 RootViewModel ------------------------> Route { Loading | Setup | Launcher }
        |                                  derived from the engine snapshot (mode == null => Setup)
        +-- SetupViewModel   <-- SetupFlow (pure reducer in core/)
        +-- PinPromptViewModel (PinPromptState { Idle, Verifying, Wrong, Locked(secs), Ok })
        +-- RemovalViewModel   (banner state; Finish removal; Forgot PIN confirm)
```

*   `RootViewModel` loads the snapshot off the main thread. The route is `Loading` (black screen, no launcher flash) until it arrives. `RootRouter` draws `Setup` above `LauncherApp` and above the `homeSignal` reset. Home therefore cannot leave setup.
*   `SetupFlow` is a pure reducer in `core/` with steps `Picker -> Recap -> CreatePin -> ConfirmPin -> commit`. Back steps back one step and never exits setup. Nothing is saved until `completeSetup`. The first PIN entry lives in the ViewModel, not in a `Bundle` or `rememberSaveable`. It is cleared on Home, on commit and in `onCleared`.
*   `PinPromptViewModel` is keyed by `ProtectedAction { StartRemoval, SwitchToSelfLock, CancelRemoval }`. It calls the matching engine method with the Verifying state, so the confirm button is disabled during the PBKDF2 call. After the 5th wrong try it shows `Locked(secs)` and re-reads `lockStatus()` once per second (same `LaunchedEffect` pattern as the home clock); it never trusts its own timer. "Forgot PIN" is always visible. A correct PIN returns the result to the caller screen; no "unlocked" flag survives, so there is no grace period.
*   `RemovalViewModel` polls `removalStatus()` once per second while a removal exists. It drives the minimal banner (remaining time, Cancel) and "Finish removal" when Eligible.
*   The Forgot PIN screen states: the PIN cannot be recovered, protection ends after 48 hours with the phone on (a reboot credits nothing), a banner shows the countdown, cancelling needs the PIN, and Clear Data in Android settings ends protection at once.

### 3. Launcher follows the mode

`LauncherApp` receives `mode`. Guardian filters the app list through `AccessPolicy.decide` with an empty allowlist, so only essential apps appear. Self-lock shows the full list, as today. `AccessPolicy` does not know which apps are essential: the caller sets `AppRule.essential`. `AppRepository` therefore resolves a small essential set at load time (the default dialer through `ACTION_DIAL`, the system Settings app, and the emergency-call path of the dialer). The exact list is an open question to confirm on the test devices. No VPN gate exists yet, so `gateHealthy` is passed as `true`; with an empty allowlist only essentials are open, and they ignore the gate.

### 4. Entry, language and display

*   An in-app digit pad (no system keyboard, no autofill, no clipboard) is wrapped in `CompositionLocalProvider(LocalLayoutDirection provides Ltr)` inside the mirrored screen. PIN dots are always masked. `FLAG_SECURE` is set on the window while a PIN screen is shown.
*   UI length checks call `isValidPin` / `samePin`, never raw string length, so `١٢٣٤` and `1234` match.
*   Every new string has an English entry in `values/strings.xml` and an Arabic entry in `values-ar/strings.xml` (only four exist today). Wording follows the brief: "Who is Ruwano protecting?", "My child" / "Me", "Try again in 0:30", "Turn off protection (48-hour wait)".

### 5. Failure behaviour

| Event | Result |
|---|---|
| Process killed during setup | Nothing saved; next start shows the picker. |
| `store.save` fails on `completeSetup` | Engine keeps the old in-memory state and returns an error; setup shows a retry message. |
| Corrupt prefs string | Decodes to `null` mode; reported as corruption, not first run, when a PIN hash is present (treated as Guardian). |
| Clear Data | State is gone; first-run picker shows. Disclosed, not defended. |
| Reboot | Engine credits 0 for the powered-off gap; at most the time since the last checkpoint is lost. |

## Alternatives Considered

### Alternative A: Separate `ModeStore` or settings file for the mode

*   **Pros**: Keeps `LockState` focused on PIN and timers; mode could be read without loading lock data.
*   **Cons**: Two writes are not atomic. A crash between them leaves a PIN with no mode or a mode with no PIN, which is the worst state (Guardian without a PIN).
*   **Reason for Rejection**: Rejected by author: atomic setup needs mode, PIN hash and removal state in one save. Mode lives in `LockState`, under the same key.

### Alternative B: Unconfigured phone defaults to Self-lock, fail-open, with a setup banner

*   **Pros**: The launcher is usable at once; no blocking screen.
*   **Cons**: A child can reach the full app list on a phone nobody has set up, and can ignore a banner.
*   **Reason for Rejection**: Rejected by author: the mode picker blocks the launcher until setup completes. Partial saved state fails protective (treated as Guardian).

### Alternative C: A standalone lockout screen

*   **Pros**: Clear separate place for the wait message.
*   **Cons**: Duplicates the PIN prompt and adds a route; the wait has to be passed between two screens.
*   **Reason for Rejection**: Rejected by author: lockout is a state (`Locked(secs)`) of the one PIN prompt.

### Alternative D: A grace period after a correct PIN

*   **Pros**: Fewer PIN entries when a guardian changes several things.
*   **Cons**: Needs a timer and an "unlocked" flag that can survive pressing Home; a child holding the phone in that window can change protection.
*   **Reason for Rejection**: Rejected by author: no grace period; every protected action asks again.

### Alternative E: Time-gate the first mode change

*   **Pros**: Limits a child who switches to Guardian and sets a secret PIN.
*   **Cons**: Conflicts with the decided rule that adding protection is immediate (Self-lock to Guardian is free); delays a real guardian who set the wrong mode.
*   **Reason for Rejection**: Rejected by author: keep the free switch. The secret-PIN case is handled by PIN-gated cancel, Forgot PIN, and a deferred event journal.

### Alternative F: Keystore-pepper HMAC on the PIN hash

*   **Pros**: A copied preferences file cannot be brute-forced offline without the device key.
*   **Cons**: Little gain on an unrooted device; Keystore keys may not survive Clear Data (unverified); OEM Keystore bugs could lock out a real guardian.
*   **Reason for Rejection**: Rejected by author for this slice: deferred until measured on the test devices.

### Alternative G: Cancel any removal without a PIN (current engine behaviour)

*   **Pros**: Matches "adding protection is immediate"; no PIN prompt for the person who simply changed their mind.
*   **Cons**: In Guardian mode, anyone holding the phone can cancel a Forgot-PIN countdown, so recovery never completes.
*   **Reason for Rejection**: Rejected by author for Guardian mode (brief 7.1 already says cancel needs the PIN). Self-lock keeps immediate cancel.

### Alternative H: App-scoped `ProtectionController` as the state holder

*   **Pros**: No new dependency; the same object can serve the launcher, worker and a later VPN service.
*   **Cons**: Outlives the activity, so a transient secret kept there stays in memory until cleared by hand; screen logic needs an injected fake to test.
*   **Reason for Rejection**: Rejected by author: ViewModels are thin and their lifetime matches the screens; services can call the engine directly.

### Alternative I: Plain Compose state with no ViewModel or controller

*   **Pros**: No new dependency or layer.
*   **Cons**: Rotation or another configuration change drops setup progress; engine calls spread across screens.
*   **Reason for Rejection**: Rejected by author: setup progress and the wait state need a holder that survives configuration changes.

## Non-Functional Requirements

*   **Security & Privacy**: The PIN is stored only as a salted PBKDF2 hash. The first PIN entry is never written to a `Bundle`, `rememberSaveable`, log or analytics. PIN screens use `FLAG_SECURE` and masked dots. No new permission, no network. The PIN is a speed bump on the same device it restrains, not a lock: Clear Data, uninstall and force-stop remain possible, and the PIN screens say so. Preferences are plain `MODE_PRIVATE` (brief 8.3 says "protected local storage"; this is a stated limit, with `allowBackup=false`).
*   **Performance**: PBKDF2 at 120,000 rounds runs off the main thread with the confirm button disabled. `setPin` with an old PIN does two derivations. Latency on a low-end phone is not measured; measure on the test devices and lower the round count only with evidence.
*   **Rollout & Rollback**: The app is unreleased, so no migration exists. Still, `LockStateCodec` must decode today's saved format (no `mode`, no `removalSource`): a state with a PIN hash and no mode becomes Guardian; a state with neither is first run.

## Future Improvements

*   **Change PIN screen** built from the PIN prompt plus the create-twice step.
*   **Event journal** (content-free events: PIN created, mode switched, removal started or cancelled, wrong PINs since last success) that the guardian acknowledges with the PIN. It answers the secret-PIN case. Needs a check against D-13.
*   **PIN seasoning**: a PIN created without the old one cannot loosen protection for 24 hours.
*   **Wipe evidence**: detect state loss with the Home role or a shared-storage marker, after the two-device test.
*   **Weak-PIN deny-list** and a nudge toward 6 digits.
*   **Self-lock delay picker** (Q8) and the trusted-person key.
*   **Standalone honest-limits screen** in Help.

--------------------------------------------------------------------------------

## Detailed Implementation Plan

### Target Files to Create/Modify

#### 1. `app/src/main/java/com/ruwano/launcher/core/Mode.kt` (Create)

*   **Type / Scope**: Kotlin enum.
*   **Proposed Changes**: Move `enum class Mode { Guardian, SelfLock }` here from `AccessPolicy.kt`. Same package, so no import changes.

#### 2. `app/src/main/java/com/ruwano/launcher/core/AccessPolicy.kt` (Modify)

*   **Type / Scope**: Kotlin policy object.
*   **Proposed Changes**: Remove the `Mode` declaration. No behaviour change.

#### 3. `app/src/main/java/com/ruwano/launcher/core/LockResults.kt` (Create)

*   **Type / Scope**: Sealed result types.
*   **Proposed Changes**: Hold `SetupResult`, `SwitchResult`, `CancelResult`, `SetPinResult`, `LockStatus`, `RemovalSource`, and move `PinResult`, `RemovalResult`, `RemovalStatus` here from `LockEngine.kt` so the engine file stays readable.

#### 4. `app/src/main/java/com/ruwano/launcher/core/LockEngine.kt` (Modify)

*   **Type / Scope**: Lock engine (seam 2).
*   **Proposed Changes**: Add `mode: Mode?` to `LockState` and `source: RemovalSource` to `RemovalState`. Add `completeSetup`, `switchMode`, `confirmRemoval`, `lockStatus`, `isValidPin`, `samePin`. Change `startRemoval(pin, forgotPin)` to read the mode from state, `cancelRemoval(pin)` to require the PIN in Guardian mode, and `setPin` to return `SetPinResult`. `verifyPin` with no hash returns `Wrong` and counts nothing. Call `store.save(state, durable = true)` from every state-changing method; `checkpoint()` uses `durable = false`. Remove `requiresPinToSwitch`/`authorizeModeSwitch` once `switchMode` replaces them (tests updated). On load, a PIN hash with `mode == null` yields effective mode Guardian. All new methods run under `synchronized(lock)` after `tick()`.

#### 5. `app/src/main/java/com/ruwano/launcher/core/LockStateCodec.kt` (Modify)

*   **Type / Scope**: Serialiser and `LockStore` interface.
*   **Proposed Changes**: `interface LockStore { fun load(): LockState; fun save(state: LockState, durable: Boolean) }`. Encode and decode `mode` and `removalSource`; unknown values become `null` or `Pin`. Old saved strings still decode. A non-blank string that cannot be parsed returns a state flagged corrupt so the router does not show first run when a PIN hash is present.

#### 6. `app/src/main/java/com/ruwano/launcher/core/PinHasher.kt` (Modify)

*   **Type / Scope**: PIN hashing and validation.
*   **Proposed Changes**: `isValid` also rejects length above 12 (`MAX_PIN_LENGTH`). Expose `normalize` for `samePin`.

#### 7. `app/src/main/java/com/ruwano/launcher/core/SetupFlow.kt` (Create)

*   **Type / Scope**: Pure reducer, no Android imports.
*   **Proposed Changes**: `SetupStep { Picker, Recap, CreatePin, ConfirmPin }`, `SetupEvent { Choose(mode), Next, Back, Digit/Delete, Submit }`, `SetupState(step, mode, first, second, error)`. Mismatch sets an error and does not touch the engine. The final transition emits a `Commit(mode, pin?)` effect. Self-lock skips both PIN steps.

#### 8. `app/src/main/java/com/ruwano/launcher/data/AndroidLockSupport.kt` (Modify)

*   **Type / Scope**: SharedPreferences store.
*   **Proposed Changes**: `save(state, durable)` uses `commit()` when `durable`, else `apply()`.

#### 9. `app/src/main/java/com/ruwano/launcher/AppRepository.kt` (Modify)

*   **Type / Scope**: Package-manager access.
*   **Proposed Changes**: Add `essentialPackages(context)` (dialer, Settings, emergency path). `loadApps` marks them so `AccessPolicy.decide` can open them in Guardian mode.

#### 10. `app/src/main/java/com/ruwano/launcher/ui/RootViewModel.kt` (Create)

*   **Type / Scope**: `ViewModel`.
*   **Proposed Changes**: Loads the engine snapshot on `Dispatchers.Default`; exposes `Route { Loading, Setup, Launcher(mode) }` and the removal banner state; `onHome()` clears the transient PIN state of the child ViewModels and closes any open prompt.

#### 11. `app/src/main/java/com/ruwano/launcher/ui/RootRouter.kt` (Create)

*   **Type / Scope**: Composable.
*   **Proposed Changes**: Draws `Setup` above `LauncherApp` and above the `homeSignal` reset. `BackHandler` steps back in setup and does nothing at its first step.

#### 12. `app/src/main/java/com/ruwano/launcher/ui/setup/SetupViewModel.kt` and `SetupScreens.kt` (Create)

*   **Type / Scope**: `ViewModel` plus picker, recap, create-PIN and confirm-PIN composables.
*   **Proposed Changes**: Hold `SetupState`; run the `Commit` effect through `completeSetup` on `Dispatchers.Default`; on `AlreadySetUp` or a store error show a retry message. The picker has no default selection, leads with "My child" / "Me", and tells the guardian to set up before handing the phone over.

#### 13. `app/src/main/java/com/ruwano/launcher/ui/pin/PinPromptViewModel.kt`, `PinPrompt.kt`, `DigitPad.kt` (Create)

*   **Type / Scope**: `ViewModel`, composables, in-app digit pad.
*   **Proposed Changes**: `ProtectedAction` drives which engine method runs; `PinPromptState` as in the plan; per-second `lockStatus()` re-read while Locked; "Forgot PIN" link always visible; digit pad inside `LocalLayoutDirection = Ltr`; masked dots; `FLAG_SECURE` through a `DisposableEffect`.

#### 14. `app/src/main/java/com/ruwano/launcher/ui/removal/RemovalViewModel.kt` and `RemovalScreens.kt` (Create)

*   **Type / Scope**: `ViewModel`, banner, Forgot PIN screen, Finish removal confirm.
*   **Proposed Changes**: Poll `removalStatus()` once per second while a removal exists. Forgot PIN requires an explicit confirm with the 48-hours-with-phone-on and Clear Data text. Finish removal calls `confirmRemoval()` and routes to first run.

#### 15. `app/src/main/java/com/ruwano/launcher/MainActivity.kt` (Modify)

*   **Type / Scope**: Activity.
*   **Proposed Changes**: `setContent { RootRouter(...) }`; `onNewIntent` with the Home category calls `rootViewModel.onHome()` besides `homeSignal++`; `onStop` keeps the non-durable `checkpoint()` off the main thread's critical path.

#### 16. `app/src/main/java/com/ruwano/launcher/LauncherScreen.kt` (Modify)

*   **Type / Scope**: Launcher composable.
*   **Proposed Changes**: Accept `mode` and a banner slot; filter the app list through `AccessPolicy.decide` (Guardian: essentials only; Self-lock: all); Settings entry points to switch mode and start removal through the PIN prompt.

#### 17. `app/src/main/res/values/strings.xml` and `values-ar/strings.xml` (Modify)

*   **Type / Scope**: Resources.
*   **Proposed Changes**: Add every string for picker, recap, PIN, errors, wait ("Try again in 0:30"), Forgot PIN, banner, Finish removal, honest-limits lines. Arabic needs native review before release.

#### 18. `app/build.gradle.kts` (Modify)

*   **Type / Scope**: Build configuration.
*   **Proposed Changes**: Add `androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7` and `lifecycle-runtime-compose:2.8.7` (exact versions, at least two weeks old). No other dependency. The manifest needs no change (no new permission).

#### 19. `app/src/test/java/com/ruwano/launcher/core/LockEngineTest.kt` (Modify)

*   **Type / Scope**: Unit tests.
*   **Proposed Changes**: Replace the old `startRemoval(mode, ...)` and `authorizeModeSwitch` tests with mode-aware ones. Add: `completeSetup` atomic (a store that throws on the Nth write leaves either first run or a full setup); no Guardian without PIN; `switchMode` all branches (needs PIN, wrong PIN, locked, same mode, removal pending, clears hash, resets fails); Guardian cancel needs PIN, Self-lock cancel immediate; `confirmRemoval` only when Eligible and resets everything; `lockStatus` spends no attempt; `verifyPin` with no hash counts nothing; fail-protective load (hash without mode is Guardian).

#### 20. `app/src/test/java/com/ruwano/launcher/core/PinAndCodecTest.kt` (Modify)

*   **Type / Scope**: Unit tests.
*   **Proposed Changes**: Max length 12; `samePin("١٢٣٤","1234")`; codec round trip with `mode` and `removalSource`; an old-format string decodes; garbage mode decodes to null; corrupt string flagged.

#### 21. `app/src/test/java/com/ruwano/launcher/core/SetupFlowTest.kt` (Create)

*   **Type / Scope**: Unit tests for the reducer.
*   **Proposed Changes**: Picker to commit for both modes; Self-lock skips PIN steps; mismatch sets error and emits no commit; Back never leaves setup; Arabic and Latin entries match; interrupted flow emits no commit.

#### 22. `docs/grill-log.md`, `GLOSSARY.md`, `docs/project-brief.md` (Modify)

*   **Type / Scope**: Documentation.
*   **Proposed Changes**: Record D1 to D8 in the grill log as `[DELEGATED]`. Add glossary terms: Guardian (person) versus Guardian mode, PIN wait, Turn off protection, Approved apps. In the brief, note that cancel is PIN-gated in Guardian mode (7.1) and that Q8 stays open. No ADR needed unless the journal is built.

### Verification Plan

*   **Compilation/Build**: GitHub Actions `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon` (no local Java or Android SDK).
*   **Unit Tests**: All `core` tests, including the new ones above, pass in CI.
*   **Static Analysis & Linting**: None configured. Android lint runs through `assembleDebug` warnings only.
*   **Test Coverage Requirement**: Every public `LockEngine` method and every `SetupFlow` transition has a test; every `SwitchResult`, `CancelResult` and `SetPinResult` case is asserted.
*   **E2E/Integration**: A manual checklist on two physical devices, recorded in the ticket: Home and Back during setup never reach the launcher; kill the app at each setup step; rotate on every screen; Arabic digits and RTL pad; PBKDF2 timing; wait survives restart; reboot loses only the time since the last checkpoint; Forgot PIN runs to Finish removal; Clear Data returns to the picker.

--------------------------------------------------------------------------------

<!-- Provenance: Indicates initial structural drafting via EGM. -->

*Drafted with EGM*

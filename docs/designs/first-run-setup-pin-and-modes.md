# First-run setup: mode picker, Guardian PIN and mode switching

*   **Author:** mohamed-abdulrahman-heshmat
*   **Status:** Proposed (revised after the EGM review in `docs/designs/review/`)
*   **Date:** 2026-11-07

--------------------------------------------------------------------------------

## Overview

Ruwano is an Android launcher that helps a person avoid pornography. It has two modes. In **Guardian mode** a parent or guardian protects a child: the launcher shows only essential apps, and a PIN guards every change. In **Self-lock mode** an adult protects themselves: the launcher shows all apps, and loosening protection takes a wait.

The lock logic already exists as a pure-Kotlin class, `LockEngine` (named "seam 2" in the brief: logic that can be tested without Android). It has unit tests. It stores a salted PIN hash, locks PIN entry after 5 wrong tries, runs a 48-hour cancellable removal countdown, and saves its state to SharedPreferences. `LockEngineProvider` gives the whole process one engine. `CheckpointWorker` saves its timers every 15 minutes. No screen uses it.

This design adds the first-run setup, a PIN prompt, a small Protection screen, and the wiring that makes the launcher follow the chosen mode. It first changes the engine so it owns the mode.

Terms used below. **Eligible**: a removal countdown has finished and the person may now confirm removal. **PIN wait**: the "try again in 0:30" state after 5 wrong tries. **Turn off protection**: the on-screen name for delayed removal. **Essentials**: the apps that are never hidden, namely phone, camera and basic system settings (brief D-19). **Approved apps**: the on-screen name for the allowlist.

## The Problem

A new install cannot be protected because there is no way to choose a mode or create a PIN. The engine also cannot support those screens as written:

*   `Mode` is an enum in `core/AccessPolicy.kt` and is saved nowhere, so the app forgets its mode when the process dies. `startRemoval(mode, ...)` and `requiresPinToSwitch(from, to)` trust whatever the caller passes.
*   Setup could end in Guardian mode with no PIN. `requiresPinToSwitch` returns false when no PIN is set, so anyone could then leave Guardian mode freely.
*   `MainActivity` is `singleTask` and returns to Home on a Home intent, and `LauncherScreen` has only Home and List screens. A setup screen added next to them would be skipped by Back or Home.
*   "Forgot PIN" starts the 48-hour countdown, but nothing reads `RemovalStatus.Eligible`. When the countdown ends, the guardian is still in Guardian mode with a PIN they cannot enter.
*   `setPin` and `authorizeModeSwitch` return `Boolean`, so the UI cannot tell a wrong PIN from a wait from an invalid format. `engine.state` does not advance time, so a live "try again in 0:30" has no source.
*   `LockStore.save` returns nothing and `LockEngine.commit()` updates memory before saving. A failed write is invisible, and memory and disk can disagree.
*   `cancelRemoval()` takes no PIN. A child who set a secret PIN can cancel the guardian's Forgot-PIN countdown.

The proposal: store the mode inside `LockState`; commit mode and PIN in one save; derive the screen from saved state so setup cannot be skipped; add one PIN prompt with a live wait; add `confirmRemoval()` so every path has an exit; and report a failed save as a result instead of hiding it.

## Goals

*   **The mode survives app death.** `LockState` gains `mode: Mode?`. `null` means first run. The file always carries an explicit `mode=` line (see the load table in the Architecture section).
*   **Setup commits once.** `completeSetup(mode, pin?)` writes mode and PIN hash in one save, only after the second PIN entry matches. A non-null mode is the "setup is done" flag; there is no second flag. Killing the app at any step leaves a fresh install state or a fully set-up state, never Guardian without a PIN.
*   **Back and Home cannot skip setup inside Ruwano.** While `mode == null`, the setup route is drawn above the launcher. This holds only while Ruwano is the default Home app; see "Honest limits".
*   **One PIN prompt** serves start-removal, switch-to-Self-lock and cancel-removal. After the 5th wrong try it shows a live wait. It offers "Forgot PIN" except when cancelling a removal. There is no grace period after a correct PIN.
*   **Forgot PIN has an exit.** `confirmRemoval()` works only when the countdown is Eligible, resets the saved state to first run in one save, and the app shows the picker again.
*   **The launcher follows the mode.** Guardian shows only essentials (`AccessPolicy.decide`), Self-lock shows all apps.
*   **Failed saves are reported.** Every mutating engine call returns a result with a `StoreFailed` case, and memory changes only after the disk write succeeds.
*   **Typed results and PIN limits.** Maximum PIN length is 12; minimum stays 4 ASCII digits after Arabic-Indic digits are normalised.
*   **Mode rules.** Leaving Guardian mode clears the PIN hash. Entering Guardian mode always creates a PIN by typing it twice. Switching while a removal is pending is refused.
*   **A protective default.** Saved state that cannot be read is treated as Guardian, never as first run.
*   **English and Arabic** strings for every new screen. Digits are entered on an in-app pad that stays left-to-right inside a right-to-left screen.
*   **A default-Home notice.** If Ruwano is not the home app when setup ends, the launcher shows one plain line saying so. This is a notice, not the full default-Home flow.
*   **Honest limits** are written on the PIN screens and on the Forgot PIN screen.

## Non-Goals

*   A Change PIN screen. The engine supports it; the screen is a later slice.
*   A standalone honest-limits screen. A short text appears in setup, the Protection screen and Forgot PIN; the full screen goes in Help later.
*   A separate lockout screen. The wait is a state of the PIN prompt.
*   Starting a removal in **Self-lock mode**, and the Self-lock removal banner. Self-lock has no friction yet and no layer to remove (no DNS filter, no browser), so a 48-hour wait would protect nothing. The engine keeps the behaviour and its tests; the UI exposes it later.
*   The Self-lock delay picker (grill Q8: 24 h, 48 h, 7 d; recorded, default 48 h). Removal stays a flat 48 hours until the picker ships.
*   A trusted-person key, a recovery code, an event journal, PIN seasoning (a first-day limit on loosening after a new PIN), wipe detection, a weak-PIN deny-list.
*   Brief 7.5 steps 1 and 2 (language, privacy explanation), the delay choice inside step 4, and steps 5 to 9 (default-Home flow, VPN consent, browser, strong layer, Ready screen). Setup here is steps 3 and 4 only: the mode, and the Guardian PIN.
*   Allowlist editing, DNS VPN, browser, pause and day counter.
*   Defending against Clear Data, uninstall, force-stop or another launcher. The design only discloses them.

## Decisions taken in this design

These become grill-log rows Q12 to Q19, all `[DELEGATED]` by the founder to the agent, so the founder can reverse any of them.

| # | Decision |
|---|---|
| Q12 | Self-lock removal stays a flat 48 h and its UI is deferred; the picker (Q8) is a later slice. |
| Q13 | Cancelling a removal in Guardian mode needs the PIN. Brief 7.1 says "cancel with PIN"; brief 7.8 and D-11 say removal "needs no one's permission" and is cancellable; ADR 0003 says only that Guardian-mode start needs the PIN and that Forgot PIN uses the same countdown. This is a **proposed amendment** that needs the founder's confirmation. Cost: a guardian who forgot the PIN cannot cancel, which is the intent. |
| Q14 | Saved state that cannot be read is treated as Guardian. |
| Q15 | Leaving Guardian clears the PIN hash. Switching with a removal pending is refused. The failure counter resets on a successful switch. |
| Q16 | Maximum PIN length 12; no weak-PIN deny-list in this slice. |
| Q17 | Change PIN and the full honest-limits screen are deferred. |
| Q18 | "Forgot PIN" is available during a PIN wait (not on the cancel prompt). |
| Q19 | No grace period after a correct PIN. |

## Open Questions

*   **Essential apps on real devices** (owner: author; resolved on the two test devices): which packages the dialer, camera and Settings intents resolve to on Pixel, Samsung One UI 6 and Xiaomi HyperOS.
*   **Secret-PIN loophole** (owner: author): requiring a PIN to cancel stops other people, not a child who knows the PIN they created. An event journal the guardian must acknowledge is the likely answer and is not in this slice. D-13 forbids a stored detection counter; a "wrong PINs since last success" event is not a content counter, so the journal needs a short ADR, not a veto.
*   **PBKDF2 latency** (owner: author; test devices): 120,000 rounds on a low-end phone is unmeasured.
*   **Clear Data** (owner: author; test devices): whether the Home role or VPN consent survive it, as a possible wipe signal, is unverified on Android 12 to 15.
*   **Arabic wording** (owner: author): every new string needs native review (Egyptian or Modern Standard). The English wording below is proposed copy; it is not in the brief.
*   **Language and privacy steps** (owner: author): brief 7.5 steps 1, 2 and 4 are outside this slice; confirm they land in the next one.

## Critical User Journeys (CUJs)

### CUJ 1: A guardian sets up Guardian mode

*   **Given**: A fresh install, `mode == null`, the guardian holds the phone before handing it over.
*   **When**: They open Ruwano, choose "My child", read the recap, type a PIN twice (for example `1234`), and confirm.
*   **Then**: `completeSetup(Guardian, pin)` saves mode and PIN hash in one write. The launcher shows essential apps only. Back and Home during setup do not reach the launcher. If the app was killed before the second entry matched, the next start shows the picker.

### CUJ 2: An adult sets up Self-lock mode

*   **Given**: A fresh install.
*   **When**: They choose "Me" and confirm the recap.
*   **Then**: `completeSetup(SelfLock, null)` saves the mode with no PIN. The launcher shows the full app list. No PIN prompt appears for this mode.

### CUJ 3: Wrong PINs and a wait

*   **Given**: Guardian mode, a correct PIN of `1234`.
*   **When**: Someone enters `0000` five times at a PIN prompt.
*   **Then**: The 5th try shows "Try again in 0:30", counting down each second from `lockSecondsLeft()`. A correct PIN is refused during the wait. "Forgot PIN" stays visible (except on the cancel prompt). After a restart the wait continues. The next 5 wrong tries wait 60 seconds, then 120, doubling up to about 8.5 hours.

### CUJ 4: Guardian forgets the PIN

*   **Given**: Guardian mode, PIN lost.
*   **When**: They tap "Forgot PIN" and confirm a screen that says: the PIN cannot be recovered; protection ends after 48 hours with the phone on; a banner shows the countdown; cancelling needs the PIN; anyone holding the phone can start this countdown.
*   **Then**: `startRemoval(null, forgotPin = true)` starts the countdown. After 48 powered-on hours the banner offers "Finish removal"; confirming calls `confirmRemoval()`. The saved state resets to first run and the picker appears. Whoever holds the phone then chooses a mode again; this is the designed end of protection and the Forgot PIN screen says so.

### CUJ 5: Switching modes

*   **Given**: A phone in a set-up mode.
*   **When**: The user long-presses the clock on Home to open the Protection screen. In Self-lock they tap "Protect a child instead" and create a PIN twice (same pad and steps as setup). In Guardian they tap "Protect myself instead" and enter the PIN.
*   **Then**: The switch commits in one write. To Guardian saves the mode and the new PIN hash. To Self-lock checks the PIN, then saves the mode and clears the hash. With a removal pending the switch is refused with a message.

### CUJ 6: Setup interrupted

*   **Given**: A person has chosen Guardian mode and typed the first PIN entry.
*   **When**: The process is killed, or they press Home.
*   **Then**: Nothing about the mode or PIN was saved (the file still says `mode=unset`). The next start shows the picker; after Home the setup also resets to the picker. The first entry lived only in the ViewModel's memory and is dropped on Home, on commit and in `onCleared`.

### CUJ 7: Digit labels

*   **Given**: An Arabic phone.
*   **When**: The guardian types a PIN on the in-app pad, whose keys show Arabic-Indic digits.
*   **Then**: Each key sends an ASCII digit, so the saved hash matches `1234` however the keys were labelled. The hasher still normalises Arabic-Indic and Extended Arabic-Indic digits, so a PIN typed any other way (a future hardware-keyboard path) verifies against the same hash.

### CUJ 8: Unreadable saved state

*   **Given**: The preferences file exists but its `mode=` value cannot be read.
*   **When**: The app starts.
*   **Then**: The state loads as Guardian. If a PIN hash exists, PIN actions work normally. If none exists, PIN actions always fail and the only way out is Forgot PIN, then 48 hours, then Finish removal.

--------------------------------------------------------------------------------

## Proposed Architecture

### 1. Saved state and the engine (`core/`)

**Saved state.** `LockState` gains `mode: Mode?`. `RemovalState` is unchanged: cancelling depends on the mode, not on who started the removal, so no removal-source field is stored.

```text
file text (key=value lines)           loads as
-----------------------------------   ------------------------------------------
blank, or missing entirely            first run: mode = null
mode=unset                            first run: mode = null
mode=guardian | mode=selflock         that mode
no mode line, PIN hash present        Guardian   (state written by an older build)
no mode line, no PIN hash             first run
mode=<anything else>                  Guardian   (protective; CUJ 8)
```

`encode` always writes `mode=unset`, `mode=guardian` or `mode=selflock`, so a checkpoint during setup is not mistaken for corruption. There is no "corrupt" flag: unreadable means Guardian. A pure function `Startup.from(state)` in `core/` maps state to first run or set-up, and has its own tests.

**Store failure.** `LockStore.save(state, durable): Boolean` returns false when the write failed. The engine builds the next state, saves it, and only then publishes it; on `false` it keeps the old state and returns `StoreFailed`. `checkpoint()` calls `save(state, durable = false)` and ignores the result.

**Engine calls.** Callers no longer pass the current mode; the engine reads it from its own state. "Unset" below means `mode == null`.

```text
completeSetup(mode, pin?)       -> SetupResult { Ok, InvalidPin, AlreadySetUp, StoreFailed }
                                   Guardian needs a valid pin; SelfLock needs pin == null; only when unset.
switchMode(to, pin?, newPin?)   -> SwitchResult { Ok, Same, NeedsSetup, RemovalPending, InvalidNewPin,
                                                  PinRejected(PinResult), StoreFailed }
                                   Check order: unset, same, removal pending, then by direction.
                                   To Guardian: validate newPin, save mode + hash. pin is unused.
                                   To SelfLock: verify pin (counts attempts), save mode, clear hash. newPin is unused.
                                   Resets the failure counter on success.
startRemoval(pin?, forgotPin)   -> RemovalResult { Started, AlreadyRunning, NeedsSetup, PinRejected(PinResult), StoreFailed }
                                   Guardian needs pin unless forgotPin. forgotPin has no effect in SelfLock.
cancelRemoval(pin?)             -> CancelResult { Ok, NothingToCancel, PinRejected(PinResult), StoreFailed }
                                   Guardian needs pin. SelfLock cancels immediately. When the removal is Eligible it returns
                                   NothingToCancel: an Eligible removal ends only through confirmRemoval().
confirmRemoval()                -> ConfirmResult { Ok, NotEligible, StoreFailed }
                                   Resets to the first-run state, keeping clock fields, in one save.
setPin(old?, new)               -> SetPinResult { Ok, InvalidFormat, NotGuardian, PinRejected(PinResult), StoreFailed }
verifyPin(pin)                  -> PinResult { Ok, Wrong, Locked(secondsLeft: Long) }   (existing)
                                   With no stored hash it returns Wrong and counts nothing.
lockSecondsLeft(): Long         // 0 when no wait; read without the engine lock
removalStatus(): RemovalStatus  // NotStarted, Counting(remainingMs), Eligible; read without the engine lock
mode: Mode?   pinSet: Boolean   // read without the engine lock
```

`requiresPinToSwitch` and `authorizeModeSwitch` are deleted; `switchMode` replaces them, and the `Boolean` wrappers are not kept (tests change instead). `isValidPin` and `samePin` are not added to the engine: callers use the public `isValid` and `normalize` methods of a `PinHasher` instance (the ViewModel creates its own; the class holds only its iteration count). `MAX_PIN_LENGTH = 12` sits beside `isValid` in `PinHasher` and applies to the normalised text. `PinResult`, `RemovalResult` and `RemovalStatus` move to `core/LockResults.kt` with the new result types. There is no `LockStatus` type.

**Lock scope.** Mutating calls keep one `synchronized` block and may hold it during PBKDF2; they all run on `Dispatchers.Default`. Reads that the UI polls (`mode`, `pinSet`, `lockSecondsLeft`, `removalStatus`) use a `@Volatile` published copy of the state plus the clock, so they never wait on a PIN check. `MainActivity.onStop` no longer calls `checkpoint()` on the main thread: it hands the call to a single background executor owned by `LockEngineProvider`.

**Rules the calls share.** Check order in every call: unset state first, then argument validity, then state conflicts (already running, pending removal, same mode, nothing to cancel), and the PIN check last, so a call that cannot succeed never spends an attempt. `startRemoval`: NeedsSetup, AlreadyRunning, then the PIN. `cancelRemoval`: no removal, an Eligible removal, or unset state returns NothingToCancel before any PIN check. `setPin`: unset or Self-lock returns NotGuardian; then InvalidFormat; then the old PIN must verify (a Guardian with no stored hash cannot set one: `PinRejected(Wrong)`, consistent with CUJ 8). `completeSetup`: AlreadySetUp, then InvalidPin (including Self-lock with a non-null pin). `confirmRemoval` resets every field except the clock fields (`lastElapsedMs`, `bootId`). `completeSetup` and `switchMode` also clear `fails` and `lockRemainingMs`. Defaults: `pin = null`, `newPin = null`, `forgotPin = false`. **Attempts:** a wrong or locked PIN try is published to memory even if its save fails (the safe direction: guesses never become free while the disk fails); every other change publishes only after a successful save. `switchMode` and `setPin` verify the PIN (one save for the attempt) and then commit the change (one save); "one write" means the change itself is a single save. **Lock-free reads:** `lockSecondsLeft` and `removalStatus` compute from the published state: if the boot id matches and the clock has not gone backwards, remaining = max(0, stored remaining minus (now minus `lastElapsedMs`)); otherwise the stored value is used unchanged (zero credit). Reads never publish; `checkpoint()` and every mutation republish. `state` returns the published copy.

**Reboot.** Time comes from `SystemClock.elapsedRealtime()`, which stops while the phone is off. After a reboot the engine credits 0 for the gap, so "48 hours" means 48 hours with the phone on, and at most the time since the last checkpoint is lost.

### 2. Screens and state (`ui/`)

One `ProtectionViewModel` (an `AndroidViewModel`) owns all screen state and publishes one `StateFlow<ProtectionUi>`. After every engine call it re-reads the engine and republishes, so the route cannot go stale. The engine comes from `LockEngineProvider.get(application)`; engine calls run on `Dispatchers.Default`.

```text
 LockEngineProvider (one engine per process) <--- CheckpointWorker (15 min), onStop (background executor)
        ^   (mutators on Dispatchers.Default; reads lock-free)
        |
 ProtectionViewModel --> StateFlow<ProtectionUi { route, mode, removal banner, prompt state }>
        |                       ^
        +-- SetupFlow reducer (core/, pure)           RootRouter draws the route
        +-- route stack: Loading | Setup | Launcher | Protection | Prompt(action) | ForgotPin | SwitchToGuardian
```

*   **Routing.** The route comes from saved state. `mode == null` shows Setup above the launcher and above the Home reset. While `store.load()` runs the route is `Loading`: a black screen, the launcher is not composed, and Back does nothing. If the load throws, the route is Setup only when the file is blank; any other failure routes as Guardian (the protective default). Back pops the route stack; at Setup's first step and on Launcher it does nothing. A Home intent resets the stack to Launcher (set up) or to Setup's picker (unset), and clears the PIN entry.
*   **`SetupFlow`.** A pure reducer: `reduce(state, event): Pair<SetupState, SetupEffect?>` with `SetupState(step, mode, first, second, error)`, steps `Picker -> Recap -> CreatePin -> ConfirmPin`, events `Choose(mode)`, `Next`, `Back`, `Press(digit: Char)`, `Delete`, `Clear`, and effect `Commit(mode, pin?)`. It takes `isValid` and `normalize` from `PinHasher` as arguments, so it has no Android imports. `Press` stops at 12 digits. `Next` with a PIN shorter than 4 sets error `TooShort`; mismatched entries set `Mismatch` and do not call the engine. `Clear` is sent on Home, on commit and in `onCleared`. Self-lock skips both PIN steps. The same reducer drives the switch to Guardian, started at `CreatePin`, with the effect calling `switchMode` instead of `completeSetup`.
*   **PIN prompt.** A full-screen route `Prompt(action)` with `ProtectedAction { StartRemoval, SwitchToSelfLock, CancelRemoval }` and `PromptState { Idle, Verifying, Wrong, Locked(secs), StoreFailed }`. The ViewModel calls the matching engine method with the typed PIN; on success it pops the route and the Protection screen or banner refreshes. While `Locked`, a `LaunchedEffect` re-reads `lockSecondsLeft()` once per second. "Forgot PIN" opens the `ForgotPin` route and is hidden when the action is `CancelRemoval` (a removal already runs). The confirm button is disabled during `Verifying`.
*   **Protection screen.** Opened by a long press on the Home clock. It shows the mode, the honest-limits text, and these actions: in Self-lock "Protect a child instead" (opens `SwitchToGuardian`); in Guardian "Protect myself instead" (prompt `SwitchToSelfLock`) and "Turn off protection" (prompt `StartRemoval`). In this slice Self-lock offers no removal action. Every change in Guardian mode is PIN-gated, so a child who opens the screen can read it but not change it.
*   **Banner and Forgot PIN.** While a removal exists the ViewModel polls `removalStatus()` once per second. The banner on Home shows the remaining time ("Protection turns off in 47:12:05. The phone must stay on.") and a Cancel button (prompt `CancelRemoval`). When Eligible it shows "Finish removal", which asks once more and then calls `confirmRemoval()`. The `ForgotPin` screen states: the PIN cannot be recovered; protection ends after 48 hours with the phone on; anyone holding the phone can start this; cancelling needs the PIN; Clear Data in Android settings ends protection at once. It is the only caller of `startRemoval(forgotPin = true)`.
*   **Default-Home notice.** After setup, if the HOME intent does not resolve to Ruwano, the launcher shows one line, "Ruwano is not your home screen yet", with a button that opens the system home-app settings.

### 3. The launcher follows the mode

`AppRepository.loadApps` marks essentials. `AppInfo` gains `essential: Boolean = false`. Essentials are found with three intents: `ACTION_DIAL` (the default dialer), `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA` (the camera) and `Settings.ACTION_SETTINGS` (the system Settings app). The emergency-call path is part of the dialer, so it has no separate entry. An essential app with no launcher entry is not listed in this slice, because `getLaunchIntentForPackage` could not start it; whether that leaves Guardian mode with no dialer on some devices is checked on the test devices (Open Questions). `LauncherApp(homeSignal, mode, ...)` maps each `AppInfo` to an `AppRule(essential = ...)` and filters with `AccessPolicy.decide(mode, rule, gateHealthy = true, nowMs)`, where `nowMs` is `SystemClock.elapsedRealtime()`.

In this slice Guardian mode shows essentials only, because allowlist editing is a non-goal and no app can be approved. `gateHealthy = true` is a **temporary stub** (brief D-09): there is no DNS filter yet, and essentials ignore the gate anyway. The system Settings app is an essential, so opening it in Guardian mode gives one-tap Clear Data, force-stop and uninstall for Ruwano until the Settings guard (D-14) exists. This is a disclosed limit.

The manifest's `<queries>` gains one `<intent>` entry for each of `ACTION_DIAL`, `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA` and `Settings.ACTION_SETTINGS`, because package visibility on API 30 and above hides those apps otherwise. No permission is added.

### 4. Entry and display

*   An in-app digit pad (no system keyboard, autofill or clipboard) sits inside `CompositionLocalProvider(LocalLayoutDirection provides Ltr)` within the mirrored screen. Keys are labelled in the user's numerals and always send ASCII digits. Dots are masked. Each key has a TalkBack content description of its digit; the typed PIN is not announced.
*   `FLAG_SECURE` is set on the activity window while a PIN screen shows (the window comes from unwrapping `LocalContext` to the `Activity`).
*   Every new string has an English entry in `values/strings.xml` and an Arabic entry in `values-ar/strings.xml`.
*   Proposed English copy (not in the brief; Arabic needs native review): "Who is Ruwano protecting?", "My child", "Me", "Try again in 0:30", "Turn off protection (48-hour wait)".

### 5. Honest limits

The PIN lives in the app's own storage on the same phone as the person it restrains. Clear Data, uninstall, force-stop, another launcher, Recents and the essential Settings app can all end or bypass protection, and the PIN screens say so. The preferences file is plain `MODE_PRIVATE` storage, and the manifest sets `allowBackup="false"`; brief 8.3's "protected local storage" is not met yet and is a stated limit. Self-lock mode in this slice has no friction (friction choice is a later slice), so its recap must not claim protection it does not give (brief D-22).

### 6. Failure behaviour

| Event | Result |
|---|---|
| Process killed during setup | Nothing about mode or PIN saved; next start shows the picker. |
| `store.save` returns false | Engine keeps the old state and returns `StoreFailed`; the screen shows a retry message. |
| Unreadable `mode=` value | Loads as Guardian (CUJ 8). |
| Guardian with no PIN hash (state loss) | PIN actions fail; Forgot PIN, 48 hours, Finish removal is the way out. |
| Load fails or hangs | `Loading` stays black; a thrown load error routes as Guardian. |
| Clear Data | State is gone; the picker shows. Disclosed, not defended. |
| Reboot | Engine credits 0 for the powered-off gap. |

## Risks and Mitigations

| Risk | Mitigation in this slice | Owner |
|---|---|---|
| Child sets a secret PIN (Self-lock to Guardian is free) and cancels the Forgot-PIN countdown | PIN-gated cancel; disclosed. Residual risk: a child who knows the PIN still cancels. Journal deferred. | author |
| Wrong-PIN wait used as a weapon: anyone holding the phone can keep the guardian's cancel waiting | The wait is capped near 8.5 h, below the 48 h countdown, and Finish removal needs no PIN. Disclosed; schedule unchanged (Q9). | author |
| PBKDF2 stalls a low-end phone | Mutators on `Dispatchers.Default`; UI reads are lock-free; measure on test devices. | author |
| Failed or partial save | `save` returns a Boolean; the engine publishes only after success; tested. | author |
| Essentials differ by device | Resolve by intent, not by package name; verify on two devices. | author |
| Ruwano is not the default Home | One-line notice; the full flow is a later slice. | author |
| Unreadable state erases protection | Unreadable means Guardian. | author |

## Alternatives Considered

### Alternative A: A separate `ModeStore` or settings file for the mode

*   **Pros**: Keeps `LockState` focused on PIN and timers.
*   **Cons**: Two writes are not atomic; a crash between them leaves a PIN with no mode, or the reverse.
*   **Reason for Rejection**: Atomic setup needs mode and PIN hash in one save, so the mode lives in `LockState` under the same key.

### Alternative B: An unconfigured phone defaults to Self-lock, fail-open, with a setup banner

*   **Pros**: The launcher is usable at once.
*   **Cons**: A child can reach the full app list on a phone nobody has set up, and can ignore a banner.
*   **Reason for Rejection**: The picker blocks the launcher until setup completes. This follows the protective default of Q7 and Q14.

### Alternative C: A standalone lockout screen

*   **Pros**: A separate place for the wait message.
*   **Cons**: Duplicates the PIN prompt and adds a route; the wait has to be passed between two screens.
*   **Reason for Rejection**: The wait is one state (`Locked(secs)`) of the one prompt.

### Alternative D: A grace period after a correct PIN

*   **Pros**: Fewer PIN entries when a guardian changes several things.
*   **Cons**: Needs a timer and an "unlocked" flag that can survive pressing Home; a child holding the phone in that window can change protection.
*   **Reason for Rejection**: Q19. Every protected action asks again.

### Alternative E: A time gate on the first mode change

*   **Pros**: Limits a child who switches to Guardian and sets a secret PIN.
*   **Cons**: Conflicts with Q5 and D-18 (adding protection is immediate); delays a real guardian who picked the wrong mode.
*   **Reason for Rejection**: The free switch stays. PIN-gated cancel and Forgot PIN reduce the secret-PIN case but do not solve it; the rest is in Open Questions.

### Alternative F: A Keystore-pepper HMAC on the PIN hash

*   **Pros**: A copied preferences file cannot be brute-forced offline without the device key.
*   **Cons**: Little gain on an unrooted device (an assumption, not measured); Keystore keys may not survive Clear Data (unverified); OEM Keystore bugs could lock out a real guardian.
*   **Reason for Deferral**: Deferred until measured on the test devices.

### Alternative G: Cancel any removal without a PIN (current engine behaviour)

*   **Pros**: Matches "adding protection is immediate" and matches brief 7.8 and D-11 (ADR 0003 does not speak to cancel). No PIN prompt for the person who changed their mind.
*   **Cons**: In Guardian mode anyone holding the phone can cancel a Forgot-PIN countdown, so a guardian's recovery can be undone.
*   **Reason for Rejection**: Q13. Guardian cancel needs the PIN (brief 7.1); Self-lock keeps immediate cancel. This amends D-11 and extends ADR 0003, and needs the founder's confirmation.

### Alternative H: An app-scoped `ProtectionController` as the state holder

*   **Pros**: No new dependency; the same object could serve a later VPN service.
*   **Cons**: Outlives the activity, so a transient secret stays in memory until cleared by hand; screen logic needs an injected fake to test.
*   **Reason for Rejection**: A ViewModel's lifetime matches the screens. Services call the engine directly.

### Alternative I: Plain Compose state with no ViewModel or controller

*   **Pros**: No new dependency or layer.
*   **Cons**: Rotation drops setup progress; engine calls spread across screens.
*   **Reason for Rejection**: Setup progress and the wait need a holder that survives configuration changes.

### Alternative J: Several ViewModels (root, setup, prompt, removal)

*   **Pros**: Each class stays small.
*   **Cons**: Banner and snapshot ownership blur; a root ViewModel cannot reach its siblings; every one needs a refresh rule after each engine call.
*   **Reason for Rejection**: One `ProtectionViewModel` with one `StateFlow` has one owner and one refresh rule.

### Alternative K: Record who started a removal (a removal-source field) and gate cancel by source

*   **Pros**: Could allow immediate cancel for a removal the guardian started with the PIN.
*   **Cons**: Guardian cancel needs the PIN for every source, so the field has no consumer and adds a persisted key.
*   **Reason for Rejection**: Cancel depends on the mode alone; the field is dropped.

### Alternative L: Finish removal resets to Self-lock instead of first run

*   **Pros**: The phone is never left without a mode.
*   **Cons**: Silently picks a mode for the person and hides that protection ended.
*   **Reason for Rejection**: First run is the honest end state and the Forgot PIN screen says so.

### Alternative M: Results as `Boolean` or exceptions instead of typed results

*   **Pros**: Less code.
*   **Cons**: The UI cannot tell a wrong PIN from a wait from a failed save.
*   **Reason for Rejection**: The UI needs the distinction; the result types reuse `PinResult` so wrong and wait cases are not repeated.

## Non-Functional Requirements

*   **Security & Privacy**: The PIN is stored only as a salted PBKDF2 hash. The first PIN entry is never written to a `Bundle`, `rememberSaveable`, log or analytics; it is a `String` in memory, so "cleared" means the reference is dropped. PIN screens use `FLAG_SECURE` and masked dots. No network. See "Honest limits" for what the PIN cannot stop.
*   **Performance**: PBKDF2 at 120,000 rounds runs off the main thread with the confirm button disabled; `setPin` with an old PIN does two derivations. Latency on a low-end phone is unmeasured; lower the round count only with evidence.
*   **Rollout & Rollback**: The app is unreleased, so no field migration exists. `LockStateCodec` still decodes an older saved string (load table above) so a developer's test phone keeps working. Rollback is reverting the commit.

## Future Improvements

*   **Change PIN screen** from the PIN prompt plus the create-twice step.
*   **Event journal** (content-free events: PIN created, mode switched, removal started or cancelled, wrong PINs since last success) that the guardian acknowledges with the PIN. Needs a short ADR against D-13.
*   **PIN seasoning**: a PIN created without the old one cannot loosen protection for 24 hours.
*   **Wipe evidence**: detect state loss with the Home role or a shared-storage marker, after the two-device test.
*   **Weak-PIN deny-list** and a nudge toward 6 digits.
*   **Self-lock removal UI and the delay picker** (Q8), and the trusted-person key.
*   **Standalone honest-limits screen** in Help.
*   **Self-lock to Guardian with a removal pending** is refused today. Revisit when Self-lock removal ships, because D-18 says adding protection is immediate.

--------------------------------------------------------------------------------

## Detailed Implementation Plan

### Phases (each phase builds and passes CI before the next starts)

| Phase | Ticket | Contents | Builds green because |
|---|---|---|---|
| 1 | Engine and store | Items 1 to 8, 20, 21, 23 | Engine, codec, store and tests change together; no UI code calls the old methods. |
| 2 | Setup, routing, launcher by mode | Items 9 to 14, 16 to 19, 22 | Mostly new UI code compiled against Phase 1; the modified files (`MainActivity`, `LauncherApp`, `AppRepository`, the manifest) change together with their callers. `SetupFlowTest` ships with `SetupFlow`. |
| 3 | PIN prompt, Protection screen, switch | Item 15 (prompt, Protection screen), items 11 and 16 extended | Adds routes and screens only. |
| 4 | Forgot PIN, banner, Finish removal | Item 15 (removal screens) | Adds the exit. |

**Release rule:** Phase 3 and Phase 4 merge together before any build leaves the test devices. Without Phase 4, Guardian mode has no way out.

**Deferred to the implementation tickets:** the exact UI types (`ProtectionUi`, the route stack type, `ProtectedAction`, `PromptState`, banner state), the `SetupFlow` transition table, the `ProtectionViewModel` method set and its result-to-message mapping, the `LauncherApp` contract, and the full string catalog with its English copy. These change while the screens are built, so they are designed test-first in the Phase 2 to 4 tickets and recorded there. The engine, codec, store and tests (Phase 1) are specified fully enough to build now. The re-audit of this section (`docs/designs/review/implementation_readiness_reaudit_report.md`) still reported four blockers, mostly about these UI items; this is an accepted trade-off, not a claim that the UI is fully specified.

### Target Files to Create/Modify

#### 1. `app/src/main/java/com/ruwano/launcher/core/Mode.kt` (Create)

*   **Type / Scope**: Kotlin enum.
*   **Proposed Changes**: `enum class Mode { Guardian, SelfLock }`, moved from `AccessPolicy.kt`. Same package, so no import changes (including `ProtectionHealth.kt`).

#### 2. `app/src/main/java/com/ruwano/launcher/core/AccessPolicy.kt` (Modify)

*   **Type / Scope**: Kotlin policy object.
*   **Proposed Changes**: Remove the `Mode` declaration. No behaviour change.

#### 3. `app/src/main/java/com/ruwano/launcher/core/LockResults.kt` (Create)

*   **Type / Scope**: Result types.
*   **Proposed Changes**: Move `PinResult`, `RemovalResult` (add `NeedsSetup`, `StoreFailed`) and `RemovalStatus` here. Add sealed interfaces `SetupResult`, `SwitchResult`, `CancelResult`, `ConfirmResult` and `SetPinResult` with the cases listed in the Architecture section. `PinRejected(val result: PinResult)` wraps the existing `PinResult`; `Locked(secondsLeft: Long)` keeps its `Long` payload.

#### 4. `app/src/main/java/com/ruwano/launcher/core/LockEngine.kt` (Modify)

*   **Type / Scope**: Lock engine.
*   **Proposed Changes**: Add `mode: Mode?` to `LockState` (default `null`). Add `completeSetup`, `switchMode`, `confirmRemoval` and `lockSecondsLeft`; change `startRemoval(pin, forgotPin)`, `cancelRemoval(pin)` and `setPin` as specified. `commit(next, durable)` saves first and publishes only if `save` returned true. Publish a `@Volatile` state copy after each mutation; `mode`, `pinSet`, `lockSecondsLeft()` and `removalStatus()` read it plus the clock without the lock. `verifyPin` with no hash returns `Wrong` and counts nothing. Delete `requiresPinToSwitch` and `authorizeModeSwitch`, and remove the moved result types from this file. `checkpoint()` keeps ticking under the lock and saves non-durably.

#### 5. `app/src/main/java/com/ruwano/launcher/core/LockStateCodec.kt` (Modify)

*   **Type / Scope**: Serialiser, `LockStore` interface and route function.
*   **Proposed Changes**: `interface LockStore { fun load(): LockState; fun save(state: LockState, durable: Boolean): Boolean }`. `encode` always writes `mode=unset|guardian|selflock`. `decode` follows the load table: blank or `mode=unset` is first run, an unreadable value is Guardian, a missing key with a PIN hash is Guardian, a missing key without one is first run. Add `Startup.from(state)` mapping state to first run or set-up.

#### 6. `app/src/main/java/com/ruwano/launcher/core/PinHasher.kt` (Modify)

*   **Type / Scope**: PIN hashing and validation.
*   **Proposed Changes**: Add `MAX_PIN_LENGTH = 12` next to `isValid`, applied to the normalised text. `normalize` is already public and unchanged.

#### 7. `app/src/main/java/com/ruwano/launcher/core/AppInfo.kt` (Modify)

*   **Type / Scope**: Data class.
*   **Proposed Changes**: `data class AppInfo(val label: String, val packageName: String, val essential: Boolean = false)`.

#### 8. `app/src/main/java/com/ruwano/launcher/data/AndroidLockSupport.kt` (Modify)

*   **Type / Scope**: SharedPreferences store and engine provider.
*   **Proposed Changes**: `save(state, durable)` returns the result of `commit()` when durable, and `true` after `apply()` otherwise. `SharedPrefsLockStore.load` wraps decoding in a try/catch: if the preferences key exists and reading it throws, it returns `LockState(mode = Guardian)`; if the key is absent it returns first run. `LockEngineProvider` gains `checkpointAsync(context)`, which calls `get()` and `checkpoint()` inside a single-thread executor; it is added here but first used by item 14 in Phase 2.

#### 9. `app/src/main/java/com/ruwano/launcher/core/SetupFlow.kt` (Create)

*   **Type / Scope**: Pure reducer, no Android imports.
*   **Proposed Changes**: `SetupState`, `SetupEvent`, `SetupEffect`, `SetupError { TooShort, Mismatch }` and `reduce(state, event, isValid, normalize)` as described in the Architecture section. Starts at `Picker`, or at `CreatePin` for a switch to Guardian.

#### 10. `app/src/main/java/com/ruwano/launcher/AppRepository.kt` (Modify)

*   **Type / Scope**: Package-manager access.
*   **Proposed Changes**: Resolve `ACTION_DIAL`, `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA` and `Settings.ACTION_SETTINGS`; set `essential = true` on matching `AppInfo`s; every handler of the three intents is marked, an essential app with no launcher entry is not listed. Add a function returning whether Ruwano is the home app.

#### 11. `app/src/main/java/com/ruwano/launcher/ui/ProtectionViewModel.kt` (Create)

*   **Type / Scope**: `AndroidViewModel`.
*   **Proposed Changes**: Owns the route stack, `SetupState`, `PromptState` and the banner state, and publishes `StateFlow<ProtectionUi>`. Methods: `onHome()`, `onBack()`, `setupEvent(e)`, `submitPin(pin)`, `startForgotPin()`, `finishRemoval()`, `openProtection()`. Every engine call runs on `Dispatchers.Default` and republishes after it returns. It polls `removalStatus()` and `lockSecondsLeft()` only while the banner or a wait is visible. Phase 2 implements the setup and routing parts; Phases 3 and 4 add the prompt, Protection and removal parts.

#### 12. `app/src/main/java/com/ruwano/launcher/ui/RootRouter.kt` (Create)

*   **Type / Scope**: Composable.
*   **Proposed Changes**: `RootRouter(homeSignal: Int, vm: ProtectionViewModel = viewModel())` draws the current route. Setup and Prompt are drawn above `LauncherApp`; `Loading` is a black box that does not compose `LauncherApp`. One `BackHandler` calls `vm.onBack()` and is registered after `LauncherApp`'s so that it takes precedence while a non-launcher route shows.

#### 13. `app/src/main/java/com/ruwano/launcher/ui/setup/SetupScreens.kt` and `ui/pin/DigitPad.kt` (Create)

*   **Type / Scope**: Composables.
*   **Proposed Changes**: Picker (no default selection; leads with "My child" / "Me"; tells the guardian to set up before handing the phone over), recap, create-PIN and confirm-PIN screens, and the left-to-right digit pad of section 4.

#### 14. `app/src/main/java/com/ruwano/launcher/MainActivity.kt` (Modify)

*   **Type / Scope**: Activity.
*   **Proposed Changes**: `setContent { RootRouter(homeSignal) }`. `onNewIntent` with the Home category does `homeSignal++` and `vm.onHome()`. `onStop` calls `LockEngineProvider.checkpointAsync(this)` instead of a main-thread `checkpoint()`.

#### 15. `app/src/main/java/com/ruwano/launcher/ui/pin/PinPrompt.kt`, `ui/protection/ProtectionScreen.kt`, `ui/removal/RemovalScreens.kt` (Create)

*   **Type / Scope**: Composables.
*   **Proposed Changes**: `PinPrompt` and `ProtectionScreen` (Phase 3): the full-screen PIN prompt per `ProtectedAction` with the wait state and `FLAG_SECURE`, and the Protection screen with its actions. `RemovalScreens` (Phase 4): the Forgot PIN screen, the Home banner and the Finish removal confirm.

#### 16. `app/src/main/java/com/ruwano/launcher/LauncherScreen.kt` (Modify)

*   **Type / Scope**: Launcher composable.
*   **Proposed Changes**: New signature `LauncherApp(homeSignal, mode, bannerSlot, onOpenProtection)`; essentials arrive on the `AppInfo`s. A long press on the clock calls `onOpenProtection`. Filter the list with `AccessPolicy.decide`; show the default-Home notice.

#### 17. `app/src/main/AndroidManifest.xml` (Modify)

*   **Type / Scope**: Manifest.
*   **Proposed Changes**: Add three `<intent>` entries under `<queries>` for `ACTION_DIAL`, `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA` and `android.settings.SETTINGS`. No permission change.

#### 18. `app/src/main/res/values/strings.xml` and `values-ar/strings.xml` (Modify)

*   **Type / Scope**: Resources.
*   **Proposed Changes**: Add string resources named `setup_title`, `setup_child`, `setup_me`, `setup_recap_*`, `pin_create`, `pin_confirm`, `pin_mismatch`, `pin_too_short`, `pin_wrong`, `pin_wait`, `pin_forgot`, `forgot_*`, `banner_remaining`, `banner_cancel`, `banner_finish`, `protection_*`, `limits_*`, `home_notice`. English per section 4; Arabic drafted and sent for native review before release.

#### 19. `app/build.gradle.kts` (Modify)

*   **Type / Scope**: Build configuration.
*   **Proposed Changes**: Add `androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7` (for `viewModel()`) and `androidx.lifecycle:lifecycle-runtime-compose:2.8.7` (for `collectAsStateWithLifecycle`). Exact versions; both releases are older than two weeks. Coroutines arrive through the existing dependencies.

#### 20. `app/src/test/java/com/ruwano/launcher/core/LockEngineTest.kt` (Modify)

*   **Type / Scope**: Unit tests.
*   **Proposed Changes**: Fixtures: `MemoryStore.save(state, durable)` returns true and gains `failAt: Int?` (fail the Nth write); `engine(pin)` calls `completeSetup(Guardian, pin)`, and Self-lock tests call `completeSetup(SelfLock, null)`; `concurrentStartsYieldExactlyOneStart` uses Guardian with `forgotPin = true`. New tests: `completeSetup` (Ok, InvalidPin, AlreadySetUp, StoreFailed leaves first run); `switchMode` (every `SwitchResult` case, order of checks, hash cleared, counters reset); `startRemoval` (NeedsSetup, PinRejected, StoreFailed); `cancelRemoval` (Guardian needs PIN, Self-lock immediate, NothingToCancel, Eligible returns NothingToCancel); `confirmRemoval` (NotEligible, Ok resets everything and keeps clock fields, StoreFailed); `setPin` (every `SetPinResult` case, Self-lock gives NotGuardian); `lockSecondsLeft` spends no attempt; `verifyPin` with no hash counts nothing; a failed durable save leaves the old state in memory, except that a failed save of a wrong PIN try still counts. Mapping of existing tests: `engine(pin)` is a Guardian engine built with `completeSetup(Guardian, pin)`; a new helper `selfLockEngine()` builds a Self-lock engine. Tests that start a removal on a Guardian engine (`cannotStartTwice`, `becomesEligibleAfter48Hours`, `rebootCreditsNothingForPowerOffGap`, the two checkpoint and reboot tests, `stateSurvivesProcessDeathThroughTheStore`, `cancelIsImmediateAndResets`) use `forgotPin = true`, and their cancel assertions use the PIN. `engine(pin = null)` users use `selfLockEngine()`; `firstPinNeedsNoOldOneButMustBeFourDigits` becomes a `NotGuardian` check plus a `PinRejected(Wrong)` check for a Guardian with no hash (built from a store holding `mode=guardian`). Replaced tests: `addingProtectionIsFreeReducingNeedsPin`, `askingWhetherAPinIsNeededSpendsNoAttempt`, `noPinMeansNoPinIsRequiredToSwitch` and `changingPinNeedsCurrentPin` become `switchMode` and `setPin` tests.

#### 21. `app/src/test/java/com/ruwano/launcher/core/PinAndCodecTest.kt` (Modify)

*   **Type / Scope**: Unit tests.
*   **Proposed Changes**: `LockState` and `RemovalState` construction keeps working (no new required argument); `codecRoundTripsEveryField` adds `mode`. Add: max length 12 on normalised text (`PinHasher().isValid`); `normalize("١٢٣٤") == normalize("1234")`; every row of the load table; `Startup.from` for each state; garbage `mode=` loads as Guardian; an old-format string decodes.

#### 22. `app/src/test/java/com/ruwano/launcher/core/SetupFlowTest.kt` (Create)

*   **Type / Scope**: Unit tests for the reducer.
*   **Proposed Changes**: Picker to `Commit` for both modes; Self-lock skips PIN steps; `TooShort` and `Mismatch` set errors and emit no `Commit`; `Press` stops at 12; `Back` never leaves setup and `Clear` empties both entries; a flow started at `CreatePin` commits as a switch; interrupted flows emit no `Commit`.

#### 23. `docs/grill-log.md`, `GLOSSARY.md`, `docs/project-brief.md`, `docs/adr/0003-delayed-removal-48-hours.md` (Modify)

*   **Type / Scope**: Documentation, in Phase 1.
*   **Proposed Changes**: Add rows Q12 to Q19 to the grill log, each `[DELEGATED]`, with the text of the Decisions table. Glossary: define Guardian (the person) versus Guardian mode, PIN wait, Turn off protection, Approved apps. Brief: note under 7.1 that Guardian cancel is PIN-gated (Q13) and under 7.5 that Q8 is recorded with the picker deferred. ADR 0003: add one sentence ("In Guardian mode cancelling needs the PIN; in Self-lock it is immediate.") **only after the founder confirms Q13**; until then Q13 stays a proposal and the ADR is unchanged.

### Verification Plan

*   **Compilation/Build**: GitHub Actions, `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon` (no local Java or Android SDK). Run at the end of every phase.
*   **Unit Tests**: All `core` tests, including the new ones above. Each public engine method and each result case has a test; each `SetupFlow` event has a test; each row of the load table has a test.
*   **Static Analysis & Linting**: Lint is not run, because `assembleDebug` does not run it. Add a `:app:lintDebug` step to CI only if a later review asks for it.
*   **Test Coverage Requirement**: Phase 1 asserts every result case of the new engine calls (the list in item 20). Phase 2 asserts every `SetupFlow` transition once the transition table exists. The ViewModel route stack, Home reset and Loading are covered by the manual checklist only.
*   **E2E/Integration**: A manual checklist on two physical devices, recorded in the ticket: Home and Back during setup never reach the launcher; kill the app at each setup step; rotate on every screen; digit labels in Arabic; PBKDF2 timing on the weaker phone; the wait continues after a restart; a reboot loses only the time since the last checkpoint; Forgot PIN runs to Finish removal and the picker; an unreadable `mode=` loads as Guardian; the dialer, camera and Settings resolve and show in Guardian mode; the default-Home notice appears when Ruwano is not Home; Clear Data returns to the picker.

--------------------------------------------------------------------------------

<!-- Provenance: Indicates initial structural drafting via EGM. -->

*Drafted with EGM*

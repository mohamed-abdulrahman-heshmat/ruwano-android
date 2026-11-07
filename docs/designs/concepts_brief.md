# First-run setup: mode picker, Guardian PIN and mode switching

* **Author:** mohamed-abdulrahman-heshmat
* **Date:** 2026-11-07

## Overview

Ruwano has a tested lock engine (`LockEngine`: hashed PIN, lockout after 5 wrong tries, 48-hour cancellable removal, saved to SharedPreferences) but no screen that uses it. This feature adds the first-run setup and the PIN prompts that put the engine in front of a person.

On first launch the person chooses who Ruwano protects: a child (Guardian mode) or themselves (Self-lock mode). In Guardian mode they create a PIN by typing it twice. After setup the launcher follows the mode: Guardian shows only essential and approved apps, Self-lock shows the full list. Protected actions (starting removal, leaving Guardian mode) ask for the PIN. After 5 wrong tries the prompt shows a wait time. "Forgot PIN" starts the existing 48-hour removal without a PIN. When the 48 hours end, the person confirms and Ruwano returns to first run.

Review found that the engine does not know the mode today. `Mode` is a plain enum in `core/AccessPolicy.kt`, saved nowhere, and the engine trusts whatever the caller passes. The first job is therefore to give the engine a saved mode and one atomic setup call. The screens come second.

## Analysis

**Mode has no owner.** `LockState` has no mode field, so there is nothing to restore after the app dies. Fix: add `mode: Mode?` to `LockState` and the codec, where `null` means first run. Keep it in the same SharedPreferences key as the PIN hash, because two keys or two files cannot be written together. An unreadable mode value decodes to `null`, never to a default.

**Setup must commit once.** The worst state is Guardian mode with no PIN: `requiresPinToSwitch` returns false when no PIN is set, so anyone can leave Guardian mode freely. Setup therefore ends in one engine call, `completeSetup(mode, pin?)`, that writes mode, PIN hash and the setup flag in one save, only after the second PIN entry matches. Nothing is saved while the person is still choosing. The first PIN entry stays in plain `remember` (never `rememberSaveable`), so it never reaches a Bundle.

**Back and Home must not skip setup.** Today `MainActivity` is `singleTask`, resets to Home on a Home intent, and `LauncherScreen` has no setup route. The route has to be derived from saved state (`mode == null` shows Setup) and drawn above the existing `Screen` and above the `homeSignal` reset. Back steps back inside setup and never exits it.

**Forgot PIN has no exit today.** Nothing reads `RemovalStatus.Eligible`. After the 48 hours the person is still in Guardian mode with a PIN they cannot enter. Fix: `confirmRemoval()` works only when Eligible and clears PIN hash, mode, setup flag, failures, lockout and removal in one commit, then the app shows first run again.

**The UI cannot talk to the engine yet.** `setPin` and `authorizeModeSwitch` return `Boolean`, so the UI cannot tell wrong PIN from lockout from invalid format. The hasher is private inside the engine, so a "type it twice" check on raw text fails when one entry is `١٢٣٤` and the other is `1234`. `engine.state` does not tick, so a live "try again in 0:30" has no source. Fix: typed results, `isValidPin()` and `samePin()` on the engine, and `lockStatus()` that ticks without spending an attempt. PBKDF2 (120,000 rounds) runs under the engine lock, so calls go through a controller on a background dispatcher with the button disabled while one is running.

**Clear Data is the largest hole and cannot be fixed in-app.** It wipes PIN, mode and removal state at once, with no wait and no lockout, and it shows the first-run picker again. Mitigations in this slice: say so in the setup text and the Forgot PIN screen, and decode partial or corrupt saved state fail-protective (a PIN hash with a missing mode is treated as Guardian, never as first run). Detecting a wipe (Home role held but state empty, a marker file in shared storage) is deferred and unverified.

**A child can set a secret PIN.** In Self-lock mode a child can switch to Guardian for free and create a PIN the parent does not know. The accepted recovery is Forgot PIN, but `cancelRemoval()` takes no PIN, so the child can cancel the countdown each time. Fix in this slice: a removal started with Forgot PIN records its source, and cancelling it needs the PIN. This does not stop a child who knows the PIN they created; it stops others from cancelling by accident. A content-free event journal that the parent must acknowledge (idea: tamper-evident banner) is the better answer and is deferred; it needs a check against D-13 (no stored detection counter).

**The PIN is a speed bump, not a lock.** It sits on the same device as the person it restrains. After 5 free tries, the next 15 guesses cost about 7.5 minutes, so common PINs fall fast. A weak-PIN deny-list helps more than tuning the lockout, but it is deferred. The screens say plainly that the PIN protects Ruwano's settings, not Android's.

**Wording.** "Mode", "Lock", "Removal", "Delay" and "Allowlist" each mean several things. On screen the picker asks "Who is Ruwano protecting?" with cards "My child" and "Me". Lockout reads "Try again in 0:30", not "Locked". Removal reads "Turn off protection (48-hour wait)". "48 hours" means 48 hours with the phone on, because a reboot credits nothing; the Forgot PIN screen and the banner say so. Arabic strings need native review (Egyptian or Modern Standard). The product vocabulary in `GLOSSARY.md` should gain: Guardian (person) versus Guardian mode, PIN wait, Turn off protection, Approved apps. That edit is for the next design step, not this brief.

**Layering.** `LauncherScreen.kt` must not absorb eight screens. Pure logic goes in `core/` (`Mode.kt`, a setup reducer, `ProtectedAction`), a `ProtectionController` with a `StateFlow` in `data/`, and screens in `ui/`. A `ViewModel` needs the `lifecycle-viewmodel-compose` dependency. No navigation library is needed for about six screens.

**Ideal final result.** Whoever sets the phone up ends with a mode that survives app death, a PIN that cannot be skipped, one way out that always works (Forgot PIN, then confirm), and text that states what the PIN cannot stop.

## Goals vs. Non-Goals

* **In-Scope Goals:**
  1. Persisted `mode` in `LockState`, atomic `completeSetup`, `confirmRemoval`, fail-protective decode.
  2. Typed results, `isValidPin`/`samePin`, a maximum PIN length of 12, `lockStatus()`, `switchMode`.
  3. Setup route above the launcher; Back and Home cannot skip it; picker with recap; create PIN twice.
  4. One reusable PIN prompt with a live wait state and an always-visible Forgot PIN link, guarding start-removal and Guardian to Self-lock. No grace period after success.
  5. Launcher follows the mode through `AccessPolicy.decide` (Guardian essentials-only; allowlist editing is deferred).
  6. Minimal countdown banner, cancel, and a Finish removal action.
  7. Self-lock to Guardian goes through create-PIN-twice.
  8. English and Arabic strings, with an LTR digit pad inside an RTL screen.
* **Out-of-Scope Non-Goals:** Change PIN screen (engine supports it; add later), standalone honest-limits screen (short inline text now, full screen in Help later), separate lockout screen (merged into the PIN prompt), Self-lock delay picker and enforcement (removal stays a flat 48 hours), trusted-person key, recovery code, event journal, PIN seasoning, wipe detection, weak-PIN deny-list, Keystore pepper, allowlist editing, setup steps 5 to 10 of the brief (default-home, tutorial), DNS VPN, browser, pause, counter.

## Alternatives Weighed

* **Separate `ModeStore` or settings file for mode:** rejected by author. Two writes are not atomic, so a crash can leave a PIN with no mode or the reverse. Mode lives in `LockState`.
* **Unconfigured phone defaults to Self-lock, fail-open, with a setup banner:** rejected by author. A child could reach the full app list on a phone nobody has set up. The picker blocks instead.
* **A standalone lockout screen:** rejected by author. It duplicates the PIN prompt and adds a route; lockout is a state of the prompt.
* **Session grace period after a correct PIN:** rejected by author. It adds a timer and a "still unlocked" flag that can survive pressing Home.
* **Time-gated first mode change:** rejected by author. It conflicts with the decided free switch from Self-lock to Guardian.
* **Keystore-pepper HMAC on the PIN hash:** rejected for now. Little value on an unrooted device, Keystore keys may not survive Clear Data (unverified), and OEM keystore bugs could lock out a real guardian.
* **Cancelling any removal without a PIN (current engine behaviour):** rejected for Guardian mode, because it lets whoever knows the PIN or none cancel Forgot PIN. Brief 7.1 already says cancel needs the PIN. Self-lock keeps immediate cancel (D-18 style: loosening protection is the gated direction, cancelling removal tightens it).

## Key Decisions & Staging for Next Steps

Decided by the author in this brainstorm (delegated, to be recorded in `docs/grill-log.md` after the draft):

* **D1** Self-lock removal stays a flat 48 hours. `selfLockDelayMs` is not stored or enforced in this slice. This conflicts with grill Q8 (24 h / 48 h / 7 d); Q8 stays open for a later slice.
* **D2** Cancelling a Guardian-mode removal needs the PIN, and a Forgot-PIN removal records its source. Self-lock cancel stays immediate. Brief 7.1 and the engine agree after this change.
* **D3** Unconfigured or corrupt state blocks on the picker. Partial state (PIN hash without mode) is treated as Guardian.
* **D4** Leaving Guardian mode clears the PIN hash. Switching with a removal pending is refused. Failures reset on switch.
* **D5** Maximum PIN length 12. No deny-list in this slice.
* **D6** Change PIN screen and standalone honest-limits screen are deferred; short honest-limits text appears in setup and in the Forgot PIN screen.
* **D7** Forgot PIN is available while locked out.
* **D8** No grace period after a correct PIN.

Ticket order: (1) core: mode in `LockState`, codec, `completeSetup`, `confirmRemoval`, atomic-write tests; (2) core: typed results, `lockStatus`, `switchMode`, PIN helpers; (3) setup reducer, `ViewModel`, route above `Screen`; (4) launcher follows mode, picker, recap, create-twice, Arabic/English, LTR digit pad; (5) PIN prompt with wait state and Forgot PIN; (6) countdown banner, cancel, Finish removal, Self-lock to Guardian.

Not verified, so not requirements: whether Home role or VPN consent survive Clear Data, whether a MediaStore marker survives it, how Keystore keys behave on OEMs, PBKDF2 120,000 rounds latency on a low-end phone. Measure on the two test devices (wayfinder ticket on provisioning devices).

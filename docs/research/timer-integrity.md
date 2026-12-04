# Timer integrity: reboot, clock change, power loss

Resolves issue #5 (child of map #1). Feeds brief section 8.3 (PIN and delay) and section 14 seam 2 (Lock engine). Terms follow `GLOSSARY.md`: **Delay**, **Delayed removal**, **Guardian PIN**. No production code here.

All sources accessed 2026-11-07. Claims carry a source tag [S1]-[S10] (list at the end). Anything not confirmed on a primary page is marked UNVERIFIED.

## Short answer

- Drive every running countdown from `SystemClock.elapsedRealtime()` only. It includes deep sleep and is guaranteed monotonic [S1]. The wall clock (`System.currentTimeMillis()`) "can be set by the user or the phone network ... may jump backwards or forwards unpredictably" [S1], so it must never shorten a countdown within one boot.
- `elapsedRealtime()` is time "since the system was booted" [S1]. It restarts after a reboot, so it cannot measure a power-off gap. No API confirmed here gives a user-tamper-proof elapsed time across power-off. `SystemClock.currentNetworkTimeClock()` (API 33) cannot be adjusted by the user, but the doc says it "should not be used for security purposes" and it throws when no sync happened [S1]. UNVERIFIED: any other tamper-resistant clock available to ordinary apps.
- Persist each timer as an anchor record after every change, written atomically [S6], in device-encrypted storage so it is readable before first unlock [S3].
- Across a reboot the engine must decide how much of the gap to credit. Recommended: credit the wall-clock gap only when a cross-check passes; otherwise credit zero (fail toward a longer wait). This is a product decision; the engine takes it as a policy parameter and the tests cover both settings.
- Delay completion only moves state to `Eligible`. Only an explicit confirmation removes protection (brief 8.3).
- Do not rely on `AlarmManager` for correctness. Alarms are "cleared if it is turned off and rebooted" [S2][S4]. The engine computes state on demand from persisted anchors; alarms and broadcasts only prompt a re-evaluation or a UI refresh.

## What the platform gives, and its limits

| Fact | Source |
|---|---|
| Three clocks exist. Wall clock is for real-world dates only; interval measurement "should use a different clock". | S1 |
| `uptimeMillis()` stops in deep sleep; only suitable when the interval does not span sleep. | S1 |
| `elapsedRealtime()` / `elapsedRealtimeNanos()` "include deep sleep", are monotonic, and are the "recommend[ed] basis for general purpose interval timing". | S1 |
| `Handler` and `Thread.sleep` use uptime, not real time; not a basis for a Delay that must span sleep. | S1, S4 |
| `currentNetworkTimeClock()` (API 33): not user-adjustable, but sync "may occur using an insecure network protocol", "should not be used for security purposes", may throw, accuracy not guaranteed, consecutive calls may be out of order. | S1 |
| `currentGnssTimeClock()` (API 29) throws without a location fix since boot; not a general source. | S1 |
| Alarms "are retained while the device is asleep ... but will be cleared if it is turned off and rebooted"; "By default, all alarms are canceled when a device shuts down". Re-arm from `BOOT_COMPLETED` (needs `RECEIVE_BOOT_COMPLETED`; works only if the user launched the app at least once). | S2, S4 |
| `ELAPSED_REALTIME` alarm types exist and are recommended over RTC for intervals; RTC alarms misbehave when the user changes the time. | S4 |
| Alarms are deferred in Doze. Exact alarms need `SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM`; the user can revoke the former, which cancels future exact alarms. Inexact alarms may fire up to one hour late (API 31+). | S4 |
| `ACTION_TIME_CHANGED` ("The time was set"), `ACTION_TIMEZONE_CHANGED`, `ACTION_BOOT_COMPLETED`, `ACTION_LOCKED_BOOT_COMPLETED` exist. `TIME_SET`, `TIMEZONE_CHANGED`, `BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED` are exempt from the implicit-broadcast manifest restriction. | S5, S7 |
| A manifest receiver "is no longer alive after returning" from `onReceive`; 10 second limit that `goAsync` does not lift. Receivers should do only a short atomic write. | S8 |
| Direct Boot: credential-encrypted storage is unavailable until the user unlocks; device-encrypted storage (via `createDeviceProtectedStorageContext()`) is available before. Components need `android:directBootAware`; `LOCKED_BOOT_COMPLETED` fires while still locked. "Don't migrate private user information" (passwords, tokens) to device-encrypted storage. | S3 |
| `AtomicFile`: writes a new file, syncs, then renames; "guarantees file integrity". No locking; callers must serialize writers. | S6 |
| `Settings.Global.BOOT_COUNT` exists ("Boot count since the device starts running API level 24"). UNVERIFIED: exact semantics, behavior across every reboot type, OEM readability. Optional extra signal only. | S9 |
| `Settings.Global.AUTO_TIME` describes whether UTC is set automatically (NITZ, GNSS, NTP); apps can read Global settings but not write them. UNVERIFIED: that it is a trustworthy signal; the user can switch it off. | S9 |
| `DevicePolicyManager` has auto-time policy getters (`getAutoTimePolicy`, `getAutoTimeEnabled`). UNVERIFIED: whether a non-owner app may call them. | S10 |

## Limits no design removes

1. **The power-off gap is not measurable.** After reboot the monotonic counter is new. The only evidence of the gap is the wall clock, which the user controls while the phone is off [S1]. Network time is the only user-unadjustable source, and it is explicitly not for security [S1].
2. **Within one boot, changing the clock cannot shorten a countdown** if the engine never uses wall time for progress. This is a real guarantee.
3. **Force-stop, data clear and uninstall** stop or wipe the engine. Out of scope (brief section 17). UNVERIFIED: how Ruwano could detect a data clear.
4. **Reboot loops can stall a Delay** under the conservative policy. Safe for protection, annoying for a user who powers off overnight. Product copy must say so.

## Recommended approach

### Persisted record (one per active timer)

```
TimerRecord {
  id, kind: Delay | DelayedRemoval | StepAway,
  durationMs,          // total required
  creditedMs,          // trusted elapsed so far
  anchorElapsedMs,     // elapsedRealtime() at last persist
  anchorWallMs,        // currentTimeMillis() at last persist
  anchorBootId,        // see boot identity
  state: Running | Eligible | Cancelled | Confirmed,
  untrustedGapCount    // diagnostics only
}
```

**Boot identity.** No single API is confirmed. Detect a new boot when `elapsedRealtime() < anchorElapsedMs`, because within one boot the value cannot go backwards [S1]. Add a changed `BOOT_COUNT` as a second signal when readable [S9, UNVERIFIED semantics]. Known blind spot: a stale anchor from a very long previous uptime could be smaller than the new boot's `elapsedRealtime()` only after the new boot has run at least that long; the engine therefore also persists on every `LOCKED_BOOT_COMPLETED` so the anchor is reset early in each boot.

### Evaluate-on-demand

`now = clock.elapsedRealtime()`, `wall = clock.wall()`.

1. Same boot (`now >= anchorElapsedMs`, boot id equal): `creditedMs += now - anchorElapsedMs`. Wall clock is not used for credit. Record the skew between `wall - anchorWallMs` and `now - anchorElapsedMs` as a diagnostic (detects a clock change; no effect on credit).
2. New boot: `wallGap = wall - anchorWallMs`.
   - `wallGap < 0`: credit 0, increment `untrustedGapCount`.
   - `wallGap >= 0` and a cross-check passes: credit `wallGap`.
   - `wallGap >= 0` and no cross-check passes or none is available: credit per policy (conservative default 0).
   - Cross-check, strongest first: network clock within a tolerance of wall (API 33+; throws otherwise) [S1]; `AUTO_TIME` on [S9, UNVERIFIED]; none.
3. Clamp `creditedMs` to `durationMs`. Re-anchor to current `now`, `wall`, boot id. Persist atomically [S6] before exposing the result.
4. If `creditedMs >= durationMs`, set `Eligible`. Nothing is removed.

Step 1 gives the strong guarantee. Step 2 is the unavoidable weak point, isolated behind one policy parameter so strictness can change without changing the seam.

### Persistence and boot plumbing (adapters, not engine)

- `TimerRecord` list in device-encrypted storage using `AtomicFile`, one serialized writer [S3][S6]. The PIN verifier stays in protected credential-encrypted storage [S3]. Consequence: before first unlock timers can be evaluated but a PIN cannot be verified. Acceptable, since nothing becomes removable before unlock.
- Manifest receivers for `LOCKED_BOOT_COMPLETED`, `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED` [S5][S7], `directBootAware` [S3]. Each only calls `engine.evaluate()` and persists, then returns [S8].
- Optional: an inexact `ELAPSED_REALTIME` alarm near expected completion to refresh the notification or UI; re-arm on boot [S2][S4]. Never required for correctness; do not depend on exact-alarm permission [S4].
- Never use `Handler.postDelayed` or `Thread.sleep` as the source of truth [S1][S4].

### Power loss

`AtomicFile` leaves either the old or the new record, never a torn one [S6]. Losing the newest write loses only the credit since the previous persist, which lengthens the wait (safe direction). Credit never exceeds true elapsed time because anchors advance only after a successful persist. Persist on: timer start, cancel, every evaluate that changes credit, boot and time-change broadcasts, and app pause; plus periodically while visible (suggest 60 s, tune later). UNVERIFIED: durability of the "sync'd to disk" claim on every filesystem and OEM kernel; check on devices.

## Engine seam (Lock engine, brief section 14 seam 2)

Injected, pure, no Android types:

```
ClockSource { elapsedRealtimeMs(): Long; wallMs(): Long; bootId(): String?; networkWallMs(): Long? /* null = unavailable */ }
TimerStore  { load(): List<TimerRecord>; saveAtomic(List<TimerRecord>): Result }  // fake can fail or crash mid-write
Policy      { rebootGapCredit: Conservative | Lenient; requireNetworkCheck: Boolean; tolerance: Duration }
```

Operations: `start`, `cancel`, `evaluate`, `confirm`. The fake clock advances elapsed, sets wall independently, and simulates reboot (elapsed to a small value, new boot id).

## Test cases (injected clock, fake store)

Within one boot
1. Start Delay 10 min; elapsed +10 min; evaluate gives `Eligible`.
2. Elapsed +9 min 59 s: still `Running`, 1 s remaining.
3. Wall jumps +1 day, elapsed +1 min: credit 1 min only.
4. Wall jumps -1 day, elapsed +10 min: `Eligible`.
5. Wall changed several times with net zero: credit equals elapsed only.
6. Time zone change only: no effect.
7. Deep sleep (elapsed advances, uptime does not): credit follows elapsed.
8. Evaluate twice at the same instant: idempotent, no double credit.
9. `elapsed < anchor` with the same boot id (not possible per [S1]): treated as a new boot, never negative credit.

Reboot
10. Reboot, wall gap +5 min, network agrees: credit 5 min.
11. Reboot, wall gap +5 min, network unavailable, conservative: credit 0.
12. Reboot, wall gap +5 min, network unavailable, lenient: credit 5 min.
13. Reboot, wall set +1 day while off, network disagrees: credit 0, `untrustedGapCount` increments.
14. Reboot, wall earlier than anchor: credit 0, never negative.
15. Reboot, gap larger than remaining: clamped, `Eligible`, never beyond duration.
16. Two reboots in a row: each gap judged on its own; credit never decreases.
17. New boot where new `elapsed` is greater than the old anchor (blind spot): still detected via boot id.
18. Before first unlock (store readable, PIN verifier not): evaluate works, `confirm` refused.

Power loss and storage
19. Crash after compute, before save: reload gives the old record; next evaluate never over-credits.
20. Crash mid-write (partial new file): load returns last good record.
21. Corrupt or missing store: engine reports `StateUnknown`, restarts timers from zero by default, never reports `Eligible`.
22. Concurrent evaluate from receiver and UI: serialized, one credit.

Semantics (brief 8.3, 7.8)
23. Full credit never removes protection; only `confirm()` from `Eligible` does.
24. `cancel()` during `Running` clears the record; later evaluate does nothing.
25. Delayed removal: visible remaining equals `duration - credited` at every step and after reboot.
26. Starting a Delay while one runs: defined behavior (reject or keep earlier), per spec.
27. Loosening requires `Eligible`; tightening is immediate (asymmetric locking).
28. Step away (15/30/60 min) ends by itself; clock change does not shorten it.

Device tests (adapter level, not engine)
29. Real reboot with a running Delay: state restored; boot receiver finishes within 10 s [S8].
30. Manual clock change in Settings during a Delay: credit unaffected.
31. Direct Boot emulation with `adb shell sm set-emulate-fbe true` (Android 13 or lower, dev only [S3]): engine readable before unlock.
32. Forced power-off during a write: store intact.

## Open decisions for the owner

1. Reboot gap policy. Suggest conservative for Guardian mode; for Self-lock (the adult is the tamperer) lenient only with the network cross-check.
2. Whether a network cross-check is required (API 33+ only; no equivalent verified for older versions).
3. Corrupt-store behavior (suggest restart from zero).
4. Whether to read `BOOT_COUNT` and `AUTO_TIME` at all, given UNVERIFIED semantics. A device spike would settle it.

## Sources (primary, accessed 2026-11-07)

- S1 SystemClock reference: https://developer.android.com/reference/android/os/SystemClock
- S2 AlarmManager reference: https://developer.android.com/reference/android/app/AlarmManager
- S3 Direct Boot guide: https://developer.android.com/training/articles/direct-boot
- S4 Schedule alarms guide: https://developer.android.com/develop/background-work/services/alarms
- S5 Intent reference (action summaries): https://developer.android.com/reference/android/content/Intent
- S6 AtomicFile reference: https://developer.android.com/reference/android/util/AtomicFile
- S7 Implicit broadcast exceptions: https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions
- S8 BroadcastReceiver reference: https://developer.android.com/reference/android/content/BroadcastReceiver
- S9 Settings.Global reference: https://developer.android.com/reference/android/provider/Settings.Global
- S10 DevicePolicyManager reference (first 100k characters only read): https://developer.android.com/reference/android/app/admin/DevicePolicyManager

Not read: AOSP source for time-change broadcast protection and boot-count handling; UNVERIFIED items depend on it.

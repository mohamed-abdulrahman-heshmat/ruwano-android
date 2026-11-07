# Stage 7: Critic Review

Target: `docs/designs/first-run-setup-pin-and-modes.md`, lines 1-256 (FeatureRange). Reviewers: egm-design, egm-structural, egm-style, all completed. Totals after dedup: 0 Blocker, 12 Major, 18 Nit. The style reviewer did not verify `AndroidManifest.xml` (singleTask, allowBackup) or `strings.xml`.

## Major

**M1. PIN-gated cancel contradicts decided text** (24, 33, 133, 221-225). Brief 7.8 "cancellable, no password", D-11 "needs no one's permission", D-18 and the `LockEngine.cancelRemoval` comment say cancel is immediate; grill-log item 6 gates only starting removal. The spec cites brief 7.1 only. This is new behaviour overriding D-11/D-18 for Guardian mode: record it as a proposed amendment needing founder confirmation (link or ADR), and state the cost: a guardian who forgot the PIN cannot cancel. Line 224-225 "recovery never completes" is absolute; acknowledge the D-11/7.8 tension.

**M2. No consolidated Risks and Mitigations section** (52-59, 173-181, 239-243). The standard requires risks, failure modes and mitigations; they are scattered over Open Questions, NFR and the failure table. Unmitigated: PBKDF2 stall, secret-PIN loophole, unverified essentials set, lockout abuse (M3), default-Home gap (M8), load failure (N9), `commit()` failure. Add one table with mitigation and owner.

**M3. Wrong-PIN lockout can be weaponised** (33, 79, 133). The engine escalates every 5th failure (30 s shifted, cap step 10, about 8.5 h). Anyone holding the phone can spam the prompt; during a Forgot-PIN countdown a child can lock the guardian out of PIN-gated cancel, switch and start-removal for the full 48 h. Q9 is decided, so do not change the schedule: state how the guardian cancels under attack, or accept and disclose.

**M4. Essentials omit the camera; conflicts with DECIDED D-19 and the glossary** (165). Add the camera or justify. Line 165 calls the list "an open question" but it is absent from Open Questions. Define what `ACTION_DIAL` resolves to when it returns a chooser or nothing. Disclose that the essential Settings app gives one-tap Clear Data, force-stop and uninstall (a consequence of D-19, not a reopening).

**M5. Q8 misstated as open** (47, 57, 252). Grill log: Q8 DECIDED (24 h / 48 h / 7 d, default 48 h; review item 16). Reword to "decided; picker deferred, flat 48 h" and drop it from Open Questions or reframe as a sequencing note.

**M6. Corrupt-state and first-run handling contradicts itself** (30, 38, 121, 179). Line 30: unreadable mode decodes to null (first run). Lines 38/121: null mode plus PIN hash is Guardian. Line 179 "reported as corruption" names no reporter. A Self-lock user has no PIN hash, so a corrupt or missing mode shows the picker and erases protection with no wait. Whole-file corruption decodes to `LockState()`. `checkpoint()` in `onStop` saves `bootId` and timers while mode is null, so "mode absent" cannot be told from first run. Fix: an explicit `mode=unset` token or a schema version; anything else without a valid mode is treated protective. State once: first run = null mode and no PIN hash; null mode with hash = Guardian. Drop "reported as corruption" or name the mechanism.

**M7. Result types and failure handling disagree** (126-136, 178). Line 178 says `completeSetup` "returns an error" on a failed save, but `SetupResult { Ok, InvalidPin, AlreadySetUp }` has no such value; same for `SwitchResult`, `CancelResult`, `SetPinResult`. Today's `commit()` assigns `current` before `save` and `LockStore.save` returns Unit, so "keeps old in-memory state" needs a rewrite not mentioned. `RemovalResult` and `confirmRemoval` are unspecified or Boolean against the goal "typed results": enumerate them. Unspecified: failed persist of an attempt counter (fail closed?); behaviour of `startRemoval`, `cancelRemoval`, `switchMode` and `setPin` when mode is null. Invariants unstated: Guardian implies PIN hash, SelfLock implies none; `setPin(null, new)` in SelfLock would create a PIN with no mode change; `completeSetup(SelfLock, pin)` and `(Guardian, null)` are undefined.

**M8. Back and Home cannot skip setup only if Ruwano is the default Home** (32, 67, 157). Default-Home (brief 7.5 step 5) is a non-goal; another launcher, Recents or the essential Settings app bypasses. Say so in the honest-limits text. Line 21 claims Back/Home "leave setup and land on the app list" though no setup screen exists, and `singleTask` is not verifiable from the supplied files. Line 157 "Home therefore cannot leave setup" is absolute; scope it to saved state. Unstated: does Home reset the step to Picker, and what does Back do at Picker.

**M9. Engine lock held across PBKDF2 and disk writes; ANR risk** (56, 142, 159-160, 242). `state`, `pinSet`, `lockStatus()` and `checkpoint()` take the lock `verifyPin` holds during PBKDF2 (`setPin` does two derivations). `MainActivity.onStop` calls `checkpoint()` on the main thread. Line 142 forbids the main thread only for "these calls". Move the `onStop` checkpoint off main and publish an immutable snapshot for readers. "Measure later" is not a mitigation for a lock-scope decision.

**M10. CUJ 6 versus plan: who holds the first PIN entry** (97, 158, 237). CUJ 6 says plain `remember`; line 158 says the ViewModel, not `rememberSaveable`; Alternative I rejects plain state because rotation drops progress. Pick the ViewModel and fix CUJ 6. An immutable `String` cannot be zeroed, so "cleared" only drops the reference. "Nothing was saved" (97) is false, since `checkpoint()` saves timer fields.

**M11. "`LockState` gains two fields" is wrong** (111-119). The block shows `mode` plus `removal`, and `removal` already exists. The actual change: new `mode` on `LockState`, new `source` on `RemovalState`.

**M12. Unevidenced claims stated as fact.** Line 13 "already exists and is tested": no tests cited. Line 13 "survives reboots as far as Android allows" versus line 181 and `LockEngine` crediting 0 for the powered-off gap. Line 171 claims wording "follows the brief" ("Who is Ruwano protecting?", "My child" / "Me", "Try again in 0:30", "Turn off protection (48-hour wait)") but none appear in the brief: call it proposed. Line 213 (Alternative E) says the secret-PIN case is "handled" while line 55 admits a child who knows the PIN is not stopped and the journal is deferred and unchecked against D-13. Line 241 asserts `allowBackup=false`; the manifest was not supplied.

## Nit

*   **N1.** Line 34: "setup flag" is listed separately from mode, but lines 31/115 define `mode != null` as the flag. Remove the term.
*   **N2.** Line 105: heading "Technical Plan (Architecture)" versus the standard's "Proposed Architecture".
*   **N3.** "Rejected by author" opens each alternative (189, 195, 201, 207, 213, 219, 225, 231, 237) and "Chosen by the author's delegation" (107). Attribution adds nothing, the delegation is not in the grill log, and the standard forbids unlinked attribution. Lead with the technical trade-off; cite grill-log items (Q5, D-18 for E). Alternative F is "deferred" not rejected. Rationales of C, D, H and I only restate the chosen design. Missing alternatives: PIN-gated versus source-gated cancel (`RemovalSource` becomes dead state since Guardian cancel needs the PIN for all sources); what `confirmRemoval` resets to (first run versus Self-lock); typed results versus Boolean or exceptions; single-string codec versus multiple preference keys.
*   **N4.** Lines 241-243: "Rollout & Rollback" has no rollback content. Add it or rename.
*   **N5.** Lines 52-59: Open Questions lack owner and resolution path. Line 59 (language persistence "unknown whether it belongs in this slice") is a scope decision for the author. Setup step 2 (privacy explanation, brief 7.5) is in neither goals nor non-goals.
*   **N6.** Line 61: "Critical User Journeys (CUJs)" is a nonstandard label, defined once then used as an acronym.
*   **N7.** Lines 49, 165: Guardian mode in this slice cannot approve apps (allowlist editing is a non-goal, `gateHealthy` is hard-coded true). State the resulting capability; note `true` is a stopgap for D-09.
*   **N8.** Line 169: the custom PIN pad needs a TalkBack / accessibility statement (for example, no per-key announcements).
*   **N9.** Line 157: the Loading route has no failure path; if `store.load()` throws or hangs, the screen stays black. Define a protective fallback.
*   **N10.** Line 11: "content they do not want to see" is vague; glossary and brief say pornography, and a child in Guardian mode is not choosing.
*   **N11.** Line 24: "every time" is hyperbole; use "can cancel it".
*   **N12.** Line 123: "mode-free" is imprecise; use "callers no longer pass the current mode".
*   **N13.** Line 140: "stay only where an existing test needs them" is vague; name the tests or drop it.
*   **N14.** Line 160: "minimal banner" is undefined; say what it shows.
*   **N15.** Subjective wording: line 190 "the worst state", line 199 "Clear separate place", line 217 "Little gain on an unrooted device" (unmeasured, mark as an assumption).
*   **N16.** Line 241 "speed bump... not a lock" is a metaphor; say "removable by Clear Data, uninstall and force-stop".
*   **N17.** Duplication: the PBKDF2 latency caveat (56, 242) and the D-13 journal check (55, 248). Keep each once.
*   **N18.** Tense mixes in CUJ "Then" lines (67, 79); use present tense.

## Clean (design reviewer)

Problem statement, goals and non-goals, CUJs 1-3, 5 and 7, the atomic-commit rationale in Alternative A, the 48 h countdown, PIN normalisation and lock escalation match the code. Heading hierarchy, tables and fenced blocks are well formed (structural). No other DECIDED items are reopened beyond the Q8 mislabel and M1/M4.

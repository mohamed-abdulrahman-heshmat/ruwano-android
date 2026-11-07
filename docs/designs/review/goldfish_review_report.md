# Review resolution log

Design: `docs/designs/first-run-setup-pin-and-modes.md`. Source: `consolidated_review_report.md`. Resolved by the agent on the founder's instruction "fix it with your best judgment". Status values: FIXED (design changed), DEFERRED (moved to Non-Goals or Future Improvements), CONTESTED (finding not applied, reason given), NEEDS FOUNDER (decision recorded as a proposal).

| Item | Status | Resolution |
|---|---|---|
| B1 phases and compile order | FIXED | "Phases" table with four phases and the release rule; fixture updates named in items 20 to 22. |
| B2 manifest claim | FIXED | Item 17 adds three `<queries>` intents; "no manifest change" removed. |
| B3 essentials | FIXED | Dialer, camera and Settings by intent; `AppInfo.essential`; apps without a launcher entry added; "emergency path" dropped (part of the dialer); camera added per D-19; Settings bypass disclosed. Exact packages stay an Open Question for the two test devices. |
| B4 first-run, corruption, save failure | FIXED | Explicit `mode=unset` token and a load table; unreadable means Guardian; no corrupt flag; `save` returns Boolean; memory publishes after the write; `StoreFailed` on every result; `Route.from` is pure and tested. |
| M1 lock scope and main thread | FIXED | UI reads are lock-free from a published copy; `onStop` checkpoint runs on a background executor; PBKDF2 stays under the mutator lock on `Dispatchers.Default`. Alternative of deriving outside the lock CONTESTED: more state-machine risk than benefit while all mutators already run off the main thread. |
| M2 one state owner | FIXED | One `ProtectionViewModel` with one `StateFlow`; refresh rule: republish after every engine call; Alternative J records why. |
| M3 removal end state | FIXED | Self-lock removal UI and banner deferred (Non-Goals, Q12); Guardian Finish removal resets to first run and the Forgot PIN screen says so (CUJ 4, Alternative L). `RemovalSource` dropped (Alternative K). |
| M4 cancel gate vs D-11 and ADR 0003 | NEEDS FOUNDER | Recorded as Q13 "proposed amendment"; the ADR 0003 sentence is added only after confirmation (item 23). Lockout abuse: accepted and disclosed, with the cap-below-48 h argument. Claim that the secret-PIN case is "handled" removed. |
| M5 decided items misstated | FIXED | Q8 now "recorded, default 48 h, picker deferred"; "D1 to D8" replaced by Q12 to Q19 with a Decisions table. Note: the grill log marks Q8 `[DELEGATED]`, not DECIDED. |
| M6 signatures | FIXED | All result types and cases, check orders, null-mode behaviour, `SetupFlow` signature, PIN prompt contract, Settings entry (long press on the clock), switch-to-Guardian screen reuses `SetupFlow`, banner behaviour. Result-type fragmentation (Stage 5 M4): partly FIXED by reusing `PinResult` and dropping `LockStatus`, `isValidPin`, `samePin`; the other types stay because each call has distinct outcomes. |
| M7 scope and default-Home | FIXED / DEFERRED | Four phases; release rule ties Phase 3 to Phase 4; one-line default-Home notice added; full default-Home flow stays a Non-Goal. |
| M8 risks table | FIXED | "Risks and Mitigations" table added. |
| M9 tests, lint, hasher | FIXED | Test list and fixtures complete; lint stated as not run; `normalize` is already public; `MAX_PIN_LENGTH` placed in `PinHasher`; Boolean wrappers not kept. |
| M10 inconsistencies and claims | FIXED | CUJ 6 uses the ViewModel; "two fields" wording removed; "setup flag" removed; copy marked proposed; reboot mechanism explained; terms defined in the Overview; `allowBackup` stated as set in the manifest (read earlier in this session). |
| Nits | FIXED / DEFERRED | Heading renamed; attribution wording removed from alternatives; four alternatives added (J to M); Rollout and Rollback content added; Open Questions have owners; `gateHealthy = true` labelled temporary; TalkBack note; Loading failure path; Self-lock to Guardian with a removal pending stays refused and is listed in Future Improvements (NOT applied, because Self-lock removal UI is deferred). |

## Still open

*   Founder confirmation of Q13 (PIN-gated Guardian cancel).
*   Essential packages on real devices, PBKDF2 latency, Clear Data behaviour, Arabic wording.
*   No re-audit has been run on the revised design. EGM allows one re-audit per stage; run `/egm:egm-review` again (Stage 9 at least) before cutting tickets.

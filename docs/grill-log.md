# Grill log

Decisions taken while grilling `docs/project-brief.md`. Status follows the brief's legend. Statuses follow the legend; the review on 2026-11-07 (below) confirmed every delegated item.

## Round 1 (2026-11-07)

The founder answered "do it properly, take your time" instead of answering one by one, so the recommended answers are recorded as `[DELEGATED]` and must be confirmed.

| # | Question | Answer | Status |
|---|---|---|---|
| Q1 | Order of work | Grill first (confirm D-06..D-18, D-24), then `/wayfinder` for spikes and research. | `[DELEGATED]` |
| Q2 | Reverse-engineering notes in the repo | Remove `docs/spec/` from the repo (class names and offsets from a modified third-party APK, brief section 15). Specs are rewritten later as our own design. History purge awaits explicit founder OK. | `[DELEGATED]`, purge pending |
| Q3 | D-11 in Guardian mode | Starting delayed removal needs the Guardian PIN. "Forgot PIN" keeps the 48-hour path with a visible banner; documented as an honest limit. | `[DELEGATED]` |
| Q4 | D-17 distribution | Base layer built Play-compliant; Strong layer ships as direct APK first, until Play policy is assessed. | `[DELEGATED]` |
| Q5 | Switching modes | Self-lock to Guardian is immediate (adds protection); Guardian to Self-lock needs the Guardian PIN. | `[DELEGATED]` |

## Round 2 and the founder's instruction (2026-11-07)

The founder said to stop asking and decide from the brief. Everything below follows the brief and the agent's recommendation, so all of it stays `[DELEGATED]`. The founder can reverse any line.

| # | Question | Answer |
|---|---|---|
| Q6 | Minimum Android | API 26 for Base; Strong layer needs API 29+ (screenshot route 30+). |
| Q7 | DNS failure | Guardian mode fail-closed with a calm message and Needs attention; Self-lock mode fail-open with Needs attention visible. |
| Q8 | Self-lock delay | 24 h, 48 h or 7 days; default 48 h; reducing it goes through the current delay. |
| Q9 | PIN attempts | 5 wrong tries lock 30 s, doubling per further 5; survives restart; no auto-wipe. |
| Q10 | Arabic search | Unify alef forms, ya/alef maqsura, ta marbuta/ha; strip diacritics and tatweel; contains-match; Arabic and English names both match. |
| Q11 | D-08 to D-16, D-18, D-24 | Accepted as written in the brief, as `[DELEGATED]`. Items marked `[UNVERIFIED]` (Family Link behaviour, Android 14 capture rules, DoH bypass handling) stay research tickets, not requirements. |

ADRs 0001 to 0005 written with status `proposed` (D-02, D-07, D-11, D-12, D-14).

Still open and outside map 1: business model (D-15 only says safety is never paid), blur defaults and reveal policy (needs the model), timer integrity approach, OEM matrix, Windows screens still missing.

## Review of all delegated decisions (2026-11-07, map ticket "Review the delegated decisions in one pass")

The agent presented 16 items, each with a recommended answer. The founder replied "check it properly and do it", taken as accepting all 16 as recommended. All are now `[DECIDED]`; the five ADRs are `accepted`. Any line can still be reopened by the founder.

| # | Decision | Final wording |
|---|---|---|
| 1 | D-06 | Guardian mode is allowlist-only; Self-lock mode shows the full list and delays *loosening* friction. |
| 2 | D-07 | Screen scan: optional Strong layer, after Base, on-device only, with a capture-route spike first. |
| 3 | D-08 | Three layers: Base, Strong, Advanced. |
| 4 | D-09 | Gate in Guardian mode: non-essential apps open only while filtering is healthy. |
| 5 | D-10 | No other browser is ever allowlisted in Guardian mode. |
| 6 | D-11 | 48 h cancellable removal; Guardian mode needs the PIN to start; Forgot PIN uses the same countdown without it. |
| 7 | D-12 | Disclosed external resolver; Ruwano does SafeSearch and YouTube Strict rewrites itself (research #3). |
| 8 | D-13 | No stored detection counter. |
| 9 | D-14 | Settings guard covers permission screens only. |
| 10 | D-15 | Safety is never paid; business model stays open. |
| 11 | D-16 | Recommend Family Link as an outer lock; never promise uninstall protection (research #7). |
| 12 | D-17 | Base is Play-compliant (Organization account, disclosure, VPN declaration); Strong ships as direct APK first. |
| 13 | D-18 | Asymmetric locking. |
| 14 | D-24 | Default packs as in the Windows product. |
| 15 | Min Android | Builds from API 26; officially supported and tested from Android 12 (research #6). |
| 16 | Round 2 | Q7 to Q10 above stand as written. |

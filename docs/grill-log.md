# Grill log

Decisions taken while grilling `docs/project-brief.md`. Status follows the brief's legend. Nothing here is `[DECIDED]` until the founder confirms it; ADRs are written only after that.

## Round 1 (2026-11-07)

The founder answered "do it properly, take your time" instead of answering one by one, so the recommended answers are recorded as `[DELEGATED]` and must be confirmed.

| # | Question | Answer | Status |
|---|---|---|---|
| Q1 | Order of work | Grill first (confirm D-06..D-18, D-24), then `/wayfinder` for spikes and research. | `[DELEGATED]` |
| Q2 | Reverse-engineering notes in the repo | Remove `docs/spec/` from the repo (class names and offsets from a modified third-party APK, brief section 15). Specs are rewritten later as our own design. History purge awaits explicit founder OK. | `[DELEGATED]`, purge pending |
| Q3 | D-11 in Guardian mode | Starting delayed removal needs the Guardian PIN. "Forgot PIN" keeps the 48-hour path with a visible banner; documented as an honest limit. | `[DELEGATED]` |
| Q4 | D-17 distribution | Base layer built Play-compliant; Strong layer ships as direct APK first, until Play policy is assessed. | `[DELEGATED]` |
| Q5 | Switching modes | Self-lock to Guardian is immediate (adds protection); Guardian to Self-lock needs the Guardian PIN. | `[DELEGATED]` |

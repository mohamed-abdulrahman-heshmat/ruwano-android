# open-questions.md

| # | Question | Why it matters | How to settle | Severity |
|---|---|---|---|---|
| 1 | Which launch paths does Block intercept, and by which mechanism (overlay / usage stats / accessibility)? | Core of the calm pause | Device matrix in launch-path-coverage-matrix.md; `dumpsys accessibility`, `dumpsys usagestats` | high |
| 2 | Battery-ring thresholds, favorites limit, swipe thresholds, clock/date formats | Home spec numbers | Screenshots and screen recordings on a device | high |
| 3 | Recently-installed duration/count; list order; search rules; Arabic normalization; auto-launch on single match | List spec | Install test apps, type queries in Arabic/Latin | high |
| 4 | RESOLVED from code: double-tap lock uses the accessibility lock (API 28+) and falls back to device admin | — | — | done |
| 5 | What happens after reboot (no boot receiver is declared) and after force-stop? | Resilience claims | Reboot test, force-stop test | high |
| 6 | Default-home flow details: "Just once", other launcher chosen, not-default screen | Onboarding | Walk through on device | medium |
| 7 | Does the original do any network calls related to the launcher itself? (INTERNET, billing, Firebase are declared) | Privacy design for Ruwano | Packet capture on a test device | medium |
| 8 | 24 h battery, RAM, start times | Cost targets | `dumpsys batterystats`, `meminfo`, `am start -W` | medium |
| 9 | OEM differences (Samsung/Xiaomi battery killers, overlay restrictions) | Reliability | Two-OEM test | medium |
| 10 | TalkBack labels, font scaling, RTL mirroring in the original | Accessibility baseline | TalkBack run, font scale 200%, Arabic locale | medium |
| 11 | Arabic shaping/RTL rendering in the egui desktop prototype | Prototype fidelity | Use a shaping library or build the real Ruwano with Android views/Compose | medium |
| 12 | Olauncher: swipe thresholds, search matcher, app filter rules (files exist, not read) | Architecture completeness | Read `OnSwipeTouchListener`, `AppSearchMatcher`, `AppFilterHelper` | low |
| 13 | Child mode: how to hide new installs reliably without Device Owner? | Key Ruwano change | Prototype on device; compare Family Link / managed profile options | high |

## Method note
The request forbids decompiling the original, so only its declared manifest was read. This session also had no device: all runtime items stay UNKNOWN rather than guessed.

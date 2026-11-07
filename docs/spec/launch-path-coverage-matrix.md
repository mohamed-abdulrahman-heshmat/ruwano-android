# launch-path-coverage-matrix.md

Code reading (BlockingAndReminderService) shows a usage-stats poller (first poll 5 s after start) plus an accessibility service; no device was available, so nothing below is observed at runtime. Every "Intercepted?" cell is **UNKNOWN** until the experiment is run. The "Candidate mechanism" column only lists what the declared permissions make *possible* (INFERRED). The last column says what Ruwano does by design.

How to run each experiment: block an app for 1 day, launch it by the path below, screen-record, and note (a) was it stopped, (b) time from tap to block screen, (c) what the user sees.

| # | Launch path | Intercepted in original? | Candidate mechanism (INFERRED) | Latency | What user sees | Ruwano design |
|---|---|---|---|---|---|---|
| 1 | App list inside the launcher | UNKNOWN (likely yes: launcher controls the tap) | Launcher checks its own block list before starting | UNKNOWN | UNKNOWN | Calm pause screen; PIN or delay to continue |
| 2 | Favorites on home | UNKNOWN (likely yes, same code path) | Same as above | UNKNOWN | UNKNOWN | Same |
| 3 | Search auto-launch / search result | UNKNOWN | Same | UNKNOWN | UNKNOWN | Same; auto-launch must never skip the pause |
| 4 | Phone/camera corner shortcuts | UNKNOWN | Same | UNKNOWN | UNKNOWN | Phone always allowed (essential); camera follows rules |
| 5 | Notification tap | UNKNOWN | Needs foreground detection (usage stats / accessibility) + overlay or own activity | UNKNOWN | UNKNOWN | Pause screen on top, via foreground detection |
| 6 | Recents (resume blocked app) | UNKNOWN | Same as 5 | UNKNOWN | UNKNOWN | Same |
| 7 | Deep link / intent from another app | UNKNOWN | Same as 5 | UNKNOWN | UNKNOWN | Same |
| 8 | Home-screen pinned shortcut (from another launcher) | UNKNOWN | Same as 5 | UNKNOWN | UNKNOWN | Same |
| 9 | Another launcher / Settings > Apps > Open | UNKNOWN | Same as 5 | UNKNOWN | UNKNOWN | Same |
| 10 | After reboot (before opening Ruwano) | UNKNOWN; manifest has **no boot receiver** | Depends on system re-binding the services | UNKNOWN | UNKNOWN | Show protection status "not active" until services are up |
| 11 | After force-stop of the launcher | UNKNOWN | Accessibility/notification services are stopped by force-stop until re-enabled by the user | UNKNOWN | UNKNOWN | Visible "protection off" state; child mode relies on Device Owner/Family Link, not on a killable app |
| 12 | Recent app opened by assistant/voice | UNKNOWN | Same as 5 | UNKNOWN | UNKNOWN | Same |

Mechanism candidates the manifest allows (OBSERVED permissions): overlay (SYSTEM_ALERT_WINDOW), usage stats polling (PACKAGE_USAGE_STATS), accessibility events. Which one the original really uses for blocking is **UNKNOWN**.

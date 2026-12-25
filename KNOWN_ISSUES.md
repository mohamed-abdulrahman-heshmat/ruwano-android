# Known issues before the test week

Read this before changing anything about waits, the clock, the PIN or the store listing.
Open items only. Remove an item when its fix is merged.

## 1. Test with a release build (needs the owner)

Test week should use a release build, not debug (R8, resources, signing behave differently). The `release` job needs the
four `RUWANO_UPLOAD_*` secrets (see `CLAUDE.md`). Until they exist, a release build for a test phone uses
`-Pruwano.testOnlyKeystore=...` (see `app/build.gradle.kts`); its version name ends in `-TEST-ONLY` and it is never uploaded.

## Decisions that are known and open (not bugs)

- Self-lock ("On my own") was removed (owner, 2026-12-16). A phone saved in it opens in Try it first after the update,
  and any wait it had running is dropped. To protect it again, choose Add a Guardian on the Protection page.
- A person who holds their own PIN as "Guardian" can still loosen at once behind it. This is a limit of the product,
  not a code fault.
- In Trial mode Android's own screens (Accessibility, Settings) stay open (`store/OWNER_DECISIONS.md`).
- If the phone's boot count is unavailable, a date change looks like a restart and `CalendarTime` cannot measure it.
- `CalendarTime` measures a date change when Android announces it (`TimeSetReceiver`), whatever its size. After a lost
  clock (the date went back across a restart, a flat battery) the next jump is taken as the date being set right, so
  one jump ahead made right then is not taken out. Android sends no broadcast to a force-stopped app, so a date
  changed after "Force stop" on Ruwano and followed by a restart is not measured either. In Guardian mode setup now
  requires uninstall protection (device admin), and Android greys out Force stop and Clear storage while it is on
  (checked on an Android 9 phone). Not for the user-facing help: written as steps, it is a way around the limits.
- Without a device owner (set up with adb), a guest or another user from the quick settings, and safe mode, have no
  Ruwano. The Users page in Settings is covered in Guardian mode; the quick settings switcher cannot be.
- In Trial, a permission step Ruwano opens lets the Settings app through its own hide, pause and limit
  rules until the person is back in Ruwano (at most 10 minutes). Covering it would close the step itself.
- Protection stays open, with no new PIN, for a guardian who comes back from such a step within those 10 minutes.
- Guardian: Android's own Notification access page is not covered by the Settings guard (council, 2 of 3), so the access can be
  taken away there, and hidden and closed apps then notify again.
- Other apps' notifications: Android hands a notification over after it is posted, so it can ring or show for a moment before Ruwano
  removes it. A missed call stays, from a hidden app too (council, 2026-12-25). Silencing one app while the others stay is gone
  (owner, 2026-12-25). Android's own warnings, from parts with no icon, still come.
- Hidden, closed and paused apps are silent only after the access was given once, by turning "Other apps' notifications" off.
- In the trial, Android's App info page for Ruwano, opened from that switch, is closed when the person hid or paused
  the Settings app: that page has Force stop, so it passes only from Protection.
- A message set aside comes back when the pause or the break was to end. Ended sooner by hand, it still waits for that time:
  Android gives an app no call that brings it back earlier.
- The website filter works in browsers and the chosen apps only (owner, 2026-12-22). An app that is not chosen is not
  filtered, also when it shows web pages. Android's key icon stays while the filter is on, and another VPN cannot run
  beside it.
- "Links inside apps" closes a page by its screen's name. An app that draws web pages inside its own screen (many
  Flutter and React Native apps, DPC for one) is caught only when the page is touched: until then a page that is not on
  the social list (`core/LinkSites`) can be read. Reading the window would not help: DPC's page is not in it as a web
  page. A page that holds on to Back is covered after three touches within 30 seconds (not seen on a phone yet).
- In those apps an ad or an article made as a web page also goes back when touched, and signing in with Facebook or
  another site on the list stops working. While such an app is in front, the sites are closed for every app in the filter.
- Not checked: a Facebook link itself in DPC (none was found; LinkedIn was used), and "Links inside apps" in Arabic.
- To check on a phone: change the filter's apps while it runs (lookups keep working, no "filter is off" notice),
  install a browser while it runs (it is filtered at once), close a Custom Tab and a WebView screen in a chosen app.
- A browser set to a custom DNS-over-HTTPS address that is not on the list and not named "doh."/"dot." goes around
  the filter, and nothing on the phone can see it.
- Limits of Android that code cannot close (council review, 2026-12-09):
  - The screen cover sees nothing in a window marked secure (WhatsApp's profile photos, incognito tabs, many video
    apps): screen sharing shows it black. Since 2026-12-19 such a screen is covered whole instead, so a secure video
    app the cover works in shows only the page that says so. A secure dialog that closes without another screen coming to
    the front keeps the cover up to 30 seconds (10 without Usage access); a secure screen that stays open shows for a
    moment that often, when the cover comes down to look again. Android 14 and later with the cover helper on: neither
    happens, Ruwano asks Android about the window once a second.
  - Android 9 to 13: the shared screen contains Ruwano's own covers, and Android has no way to leave them out. Whether a
    covered face is still there stays a guess from the page around it (`docs/research/screen-cover-competitors.md`).
  - Android's own "Stop sharing" control ends the screen cover at any time.
    The wait guards Ruwano's own switch only.
  - A picture-in-picture window, a chat bubble or a freeform window over Ruwano's Home is not looked at by the screen
    cover, and an app already in picture-in-picture keeps its small window when it is closed. The "not available" page
    no longer tells the app the person left it, so fewer apps start picture-in-picture when they are closed.
  - On Android 12+ an app can hide other apps' overlay windows while it is in front (HIDE_OVERLAY_WINDOWS): covers
    drawn as Ruwano's own overlay (no Settings guard) are then not seen.
- Guardian without a device owner: USB debugging left on lets adb turn off the Settings guard and the watcher with no
  Settings screen, and a private space (Android 15) or work profile runs apps Ruwano cannot see. With a device owner,
  private spaces and profiles cannot be added; adb is not turned off, so the owner can still install test builds.
  Decided (council, 2026-12-25, all three): adb is never turned off by Ruwano, also with a device owner. A Guardian's phone already
  refuses a factory reset, so a broken build with adb off would leave no way back. To change it later: add
  `DISALLOW_DEBUGGING_FEATURES` to `guardianRestrictions()` in `DeviceProtection`, which also clears it when protection ends.
  Still open: a warning on Protection while USB debugging is on, for a Guardian only. It needs new words in both languages (owner),
  and a way through the Settings guard to Developer options, or the person cannot follow it.

## Screen cover: women open for a moment after a swipe (measured 2026-12-23)

- Files on the owner's phone (Android 9), "Women" chosen, a picture of 14 labelled people moved by the same swipes, 24 seconds
  each time. Five of its seven women (the model knows the other two badly) were open for 15.0% of the time they were on the
  screen in three recordings before the changes of this evening, and for about 8% after them: 7.7% in six recordings, and 8.4% in eight
  of the final version, which does the same with tidier code. One recording can say 5% and the next 14% with nothing changed, so
  only several together count. On a page that stands still the open times of these women together went from 8.2 s to about 2 s
  in a recording.
- What took the time, and is fixed: each cover was a window of its own, and Android took 0.2-0.3 s to place eight of them; on a
  page that moved without a rest the loop waited 0.3-0.7 s for a frame newer than the newest; a move that nothing could measure
  was searched for 0.2 s in vain; and rows of cards that look alike were taken for one another.
- What is left: a face that scrolls in is open until a look finds it, mostly 0.3 to 0.9 s on this phone. Covers whose place is lost come
  down so that the page under them can be seen. And a wrong answer stays while the page stands: once in about four
  recordings a woman was open for 2 to 4 s because the model was in doubt about that one picture of her.
- The two women the model is often wrong about: F 2, a blurred photo with glasses, and F 9, glasses. F 4 is now and then
  just under the bar. A face cut off by the top edge is told right less often; asking the larger model every time did not
  make that better (1,400 faces cut in several ways, on a computer).
- Android 14 and later can take a picture of the page without the covers, so no cover has to come down there to look under it.
  That path is checked by unit tests only: no phone newer than Android 9 was tried.
- This page is a hard one: a picture that is moved reports no scrolling, so Ruwano has only the pixels to go by. Lists in
  apps mostly do report it. The same measurement in a list has not been made.

## Needs a phone test (other apps' notifications, 2026-12-25)

- Switch "Other apps' notifications" off: a chat message goes, its call and its missed call stay, and no empty group is left in the shade.
- The access taken away in Android: the switch is on again, with the warning under it.
- An APK installed by hand on Android 13 or newer: "Allow restricted settings" is where the row says.

## Needs a phone test (marks on seven screens, 2026-12-25)

- "Ruwano's notifications" off while the filter runs: the line and "Notice settings in Android" show; in Guardian mode the PIN
  comes first and the page of the "Protection" channel opens and is not covered.
- Turning that channel off on Android 9: whether Android then shows its own "Ruwano is running" notice instead (nobody tried).
- "Other apps' notifications" off with messages already in the shade: they go at once.
- Home at a large font: the name under the "Just for today" box, with "All apps" level beside it.

## Needs a phone test (website filter, 2026-12-25)

- Airplane mode with Protection open: the row says that the filter cannot reach its service. Back online, it says "Running" within
  about a minute without opening a site; the same from Wi-Fi to mobile data, and after signing in to a public Wi-Fi.
- No app under "Apps it filters": the row, the page and the summary all say so, also offline, and the Quick Settings button is off.
- With the access, a missed call in a hidden app: its notification stays.

## Needs a phone test (council, 2026-12-23)

- A phone that loses its date with a flat battery, in a break: the break goes on from where it was.
- Guardian, the filter turned off from Android: the page that says apps are closed has "Turn on filter", and it needs no PIN.
- Guardian, a closed app opened from recent apps: "Guardian unlock" and the PIN lead to that app in the approved list.
- Settings guard on and App guard off: the notice about the last minutes of a daily limit comes.
- With the access: a message of an app paused for 30 minutes comes back when the pause is over.
- Android 13 and later: "Add to quick settings" in Help.

## Needs a phone test (from the council review of 2026-12-03)

- The Settings guard tells generic `SubSettings` pages apart by their title (Android Settings' own strings, and
  Ruwano's service names). Seen on Android 9 (Infinix): Settings search -> Accessibility, and Ruwano's own on/off page.
  Check in Guardian mode on Android 12-15 and on Samsung: search "Accessibility", "VPN", "Device admin", "Users".
- The screen cover with a chosen app in picture-in-picture or split screen, after a rotation during a scroll, and over
  the lock screen: these may leave a face open; not changed yet.
- The DNS filter with a browser set to DNS over HTTPS by address (1.1.1.1, 8.8.8.8): it should fall back to the
  phone's lookups. Also Wi-Fi to mobile data in the middle of browsing.

## Needs a phone test (council round 2, 2026-12-04)

- Guardian Ready page: Back, the back arrow and Home keep it until uninstall protection is on; after a switch into
  Guardian without it, the page shows again.
- Screen cover: a cover over a still page stays past 30 seconds while the page around it does not change; scrolling a
  comment sheet over a feed does not move the feed's covers; a dark-mode switch while a face is found still covers it.
- Guardian: an app that hid its launcher icon, opened by a dialer code, is covered (package visibility by MAIN).
- With the access, in Guardian: after Ruwano's process restarts, chat messages stay; with the filter down they
  come back once it runs again.
- Guardian: Android's "Display over other apps" screen is covered (list and Ruwano's own page, also from Settings
  search); "Allow display over other apps" on Protection and in the screen cover opens it until the
  person is back, opens another app, leaves the screen off for a minute, or 10 minutes pass. Check on
  Android 9 and on Android 12-15 (the list opens instead of Ruwano's page) and on Samsung ("Appear on top").
- Android 13+: Ruwano in Arabic on an English phone (and the reverse) keeps its language for the Home date after a
  restart.

## Needs a phone test (Bedtime, 2026-12-04)

- Bedtime starting while an app is open closes it within a second; the screen turns into the Just for today page at the
  start minute. Check across midnight and on the day the clocks change.
- The trusted person's Call during Bedtime opens the phone app with the number; a call back after a missed call does not
  (the phone app is closed). The lock screen's Emergency call works.
- A morning alarm set in the phone's own clock app rings and can be stopped during Bedtime (Samsung, Xiaomi, Pixel). An
  alarm app downloaded from the store passes only while it holds the next alarm.
- Changing the time zone moves Bedtime's hours with it (they are local hours). Not guarded, on purpose (council, 2026-12-25): held to
  the old zone, every app would be closed by day after a flight. A device owner's Guardian phone cannot change it (Android 9 and later).
- Delay your decision (a break, 2026-12-11) closes every app like Bedtime, Phone and Camera too: check the trusted
  person's Call opens the phone app, an alarm rings and its notification stays, and an incoming call can be answered.
- "Emergency call" on the break and bedtime pages (2026-12-11): check it opens Android's emergency screen (or the keypad)
  on Samsung, Xiaomi and Pixel and is not covered. A notification set aside in a break comes back when it ends.
- "Your break is over" shows once after a break that ran to its end; "Choose someone now" in the break's confirm opens
  the contact picker.
- The alarm pass is wider than "while it rings": the phone's own clock app, and an app holding the next alarm, open at
  any time during Bedtime and a break. Narrowing it needs the ringing state, read on a phone (council review, open).
- Picture-in-picture video started before a break or Bedtime may keep playing over the page (council review, open).

## Needs a phone test (note, activity, report, 2026-12-04)

- The note shows on the "Not available" page over a closed app, on a paused app's page in the launcher and on a covered
  settings screen; an Arabic note on an English phone reads right to left.
- Guardian Activity: disconnect Ruwano's VPN in Android settings and reconnect it (one "stopped" line, then one "on
  again" line with the time it stopped); turn uninstall protection off and on; enter a wrong PIN; change the date by an
  hour.
- Copy report on Help pastes into a chat app; on Android 13+ Android shows its own "Copied" bubble as well.


## Screen cover: open from the council review (2026-12-13, not fixed yet)

- Memory: with Women or Men chosen, the larger judge (45 MB; CLIP's 94 MB before 2026-12-23) is not freed under memory
  pressure. (Low-RAM phones do not load it, 2026-12-13.)
- Front app: any class named like
  "Recents" keeps the app before it; Gboard's GIF search over Ruwano's own screens is not looked at; an app shown over
  the lock screen is not looked at (`LookRunner`).
- Right after a rotation an old-orientation cover can show until the next frame.
- A new consent given just as the cover is stopping can be dropped.

## Screen cover while scrolling: open from the phone test (2026-12-23)

Owner's Android 9 phone, DPC's page of experts, three swipes, recorded and read frame by frame.

- A face that scrolls in stays open until the next look finds it: about 0.3 to 1.3 seconds on this phone. The page settled
  0.9 to 1.6 seconds after the start of a swipe in the last two recordings.
- A photo cut off by the search field or the tabs can stay open while its face is mostly hidden: the detector does not find
  half a face. In the last two recordings that was chins and hair, and once the lower half of a face.
- During the swipe itself the covers run behind their faces. It was up to 0.3 seconds while each cover was a window of its own;
  all are drawn in one window since 2026-12-23, and it was not measured again in this app.
- On Android 9 to 13 a cover comes down over a still page now and then to look under it, and its face can show for a
  moment.
- A face is looked for again when its cover is beside a pale photo and the way back is not clear, so it can show for a moment.
- A cover can end about 10 pixels (of 800) short of its photo until the page moves again: hair at the top edge stayed open on
  one photo in the last recording.
- Right after a scroll a cover can be a few pixels off for about half a second, until the second check puts it right. After
  the first scroll of a list it was 28 pixels.
- The blocks of a cover can show colors of the page beside the photo: its picture was taken while the page moved.
- The cover of a face in the header of an app (which does not scroll) goes with the page on a scroll, until the next look.
- The rows of an app that do not scroll are known after two moves of the page. In the first scroll covers can pass over the
  search field.
- All of this was tried in one app (DPC) on one phone. The rules about photo edges, bars and equal heights were made from
  that app's page. Before the cover is recommended for other apps, try a feed of one column (Instagram or Facebook), an app
  whose title bar hides on a scroll, WhatsApp and an app with a black theme.
- When the check after a scroll cannot tell where a cover belongs, the cover comes down and the face can show until the next
  look. The same goes for all covers at the first scroll of some lists, whose first report does not say how far they moved.
- After a tap on a card the covers of the old page lay over the new one while it loaded: 1.6 seconds in the recording.
- The cover of a small round photo is wider than the photo: on the profile page in DPC it hid the first letters of the name.
- A cover can stand about 10 pixels (of 800) over a title or search bar when its face was found partly under the bar.
- DPC marks its video page as secure, so on this phone the whole page is covered, and for under 10 seconds more after
  going back.
- Not tried on a phone: a moving video with people in it, WhatsApp with this version, and Android 10 and later.
- From the review of 2026-12-22, checked by unit tests or by reading only: a page opened right after a scroll, a swipe to
  the side over full-width photos, a sheet that scrolls over a page, a look that fails for lack of memory (Android 14+),
  and the first tick on "Apps it filters" on a slow start.
- Women or Men: how well they are told apart was measured on the phone with test pages (94 in 100 of the faces found, see
  `tools/face-judge/README.md`). Tried live with "Women" on one phone in an app that shows men only (DPC) and on a picture of 28 people in Files: men are open once
  judged. Not tried live: "Men", and changing the choice while covers are up (it is
  behind the PIN). With the new larger model (2026-12-23), measured on labelled pictures: 91 in 100 faces in ordinary photos, 98 in 100 women
  in a veil and men in a turban (286 pictures), and 87 in 100 people whose face does not count, are told right. Not measured: real feeds. About one woman in
  ten stays uncovered at "High", one in twenty at "Highest"; of people judged by the body alone one in seven and one in ten.
- After a fast swipe one cover can take in two photos, one above the other: a man under a woman stayed covered with her for as long
  as the page stood, when the detector did not find his face from the side (owner's phone, 2026-12-23, also before the new model).
- A photo cut off by the top of the screen, under an app's see-through bar, can get a cover as wide as its row: it took in the
  photo beside it, or the name beside a profile picture (Files, owner's phone, 2026-12-23). It stayed for as long as the
  page stood.
- With Women or Men, the cover of a body found while the page moved can sit beside its photo, over a button, for up to about
  1.6 s after the page stops (seen once in nine stops, owner's phone, 2026-12-23).
- From the council review of 2026-12-23, checked by unit tests or by reading only: a bar that hides on a scroll, two people
  in one picture, Women or Men only, black pages, and the clear looks of Android 14 and later.
- Filter and links, not tried on a phone: the sites of social apps while the phone is locked, a browser installed while the
  filter is on, the "Apps it filters" row with no app chosen, and the notice before links inside apps are closed.
- After the update from 0.6.14 the filter works in browsers and the suggested apps only, before in every app. The app does
  not say so by itself; it shows on "Apps it filters" (owner's decision).
- Links inside apps: closing a browser tab that was left open with Home, and a Facebook link in a chosen app just after
  Facebook was used in a browser. The owner's phone has no browser, so neither can be tried there.

## Needs a phone test (cover on and off from the button, 2026-12-13)

- Turn the cover on from the button: it stays, filled, and fades after 3 seconds. A tap says "Touch and hold..."; a
  touch and hold turns it off (Test: at once, and the button turns back to the outline over a chosen app; Guardian: the Protection page asks for the PIN). Drag still works.
- With covering in every app, the button shows over every app while the cover runs, never over Ruwano's screens or the
  lock screen.
- The Quick Settings tile while the cover runs: "On. Tap to turn off", same prices as the button.
- Pull the shade: the protection notice shows "Turn cover off" while the cover runs, and not after it stops.
- TalkBack on the button while the cover runs: "Screen cover is on..." and a "Turn the screen cover off" action.
- A face cover drawn over the button: the button comes back on top.
- Battery: with covering in chosen apps, the cover stays quick when coming back to a chosen app from another app.

## Needs a phone test (skills sweep, 2026-12-17)

- Pixel and Blur covers while scrolling and after a rotation, and the Settings guard's cover windows on Android 12+
  (pictures are now made on the capture loop).
- "Emergency call" on the break and bedtime pages still opens Android's emergency screen (only the phone's own app is
  asked now), on Samsung, Xiaomi and Pixel too.
- TalkBack: the radio groups, app rows, Protection feature headings, the paused cover, and the lines read out after
  Save and on errors.
- In Arabic: the voice-note time, the journal "day · time" line, the cover strength slider, the pack chips row, the
  number of a trusted contact with no name, and the Protection state label at 200% font.
- The explicit-image check still works after changing the cover choices while it runs.
- The trusted person's WhatsApp button with a number saved in Arabic digits.
- Voice note with music playing in another app (music pauses, then resumes), and a call arriving mid-note.
- Approved apps while the list loads, after a load error (Retry), and with a search that finds nothing.
- Tap the time-limit warning: Ruwano opens.

## Photo cover, after the 2026-12-18 phone test

- Needs a phone test: zoom a photo in and out slowly and quickly, and drag it while zoomed. The cover should grow,
  shrink and move with the face. Watch that scrolling a feed is not slower than before (a pinch is now also tried
  when a move fits only roughly).
- The cover that once stopped by itself after about 10 s: the likely cause, the recheck after 10 s when covers hide
  nearly the whole screen (`BLIND_HOLD_MS`), now waits up to a minute when the app reported no scroll. Needs a phone
  test: open a photo full screen and leave it for a minute; the cover should stay. If it still drops at 10 s, logcat
  tag `RuwanoCover` will show whether the line was `blind-recheck` or something else.

## Small UX touches, 2026-12-19

- Needs a phone test: search the app list for something that is not there and tap Clear search; take an app off Home
  favorites, then tap Undo (it comes back in its place) and once let the note go by itself; open an empty journal. In
  Arabic too, and with TalkBack (the favorites note is read when it appears).

## Faster face finding (8-bit model), 2026-12-23

- Measured on one phone with a slow processor (MT6765, Android 9). Newer phones were not measured; the 8-bit model may gain
  less there. How it was measured: `tools/face-judge/README.md`.
- Finding whole people still takes about 0.75 to 1.25 seconds on that phone, and is now the slowest part of a full look.

## Needs a phone test (cover helper, 2026-12-22)

Built, unit tests and static checks pass; not on a device yet. The clean picture cannot be tried on the owner's Android 9 phone: it
needs a phone or an emulator with Android 14 or later.

- Android 14+: turn on the cover and the cover helper. A covered face that stays keeps its cover for minutes; close the
  photo and the cover goes within about a second. Logcat tag `RuwanoCover` says `clear found=`. A debug build with a file
  `no_clear` in its cache folder leaves the clean pictures out, to compare.
- Android 14+: with a dialog, split screen, the keyboard, the notification shade and picture-in-picture open, covers go
  on as before. WhatsApp's profile photo stays covered without a flash and opens up after going back.
- Android 14+, updated from a version with "Exact scroll tracking" on: no picture is taken until the new notice is
  accepted. The helper stays on after the update.
- Android 12 and 13 with the helper on and the Settings guard off: a black cover shows no trace of the face.
- Any version, also Android 9: a full-screen video with people and a moving camera gets covers.
- Battery and heat after 15 minutes of scrolling with the helper on.

## Needs a phone test (skills sweep, rounds 5 to 10, 2026-12-18)

- Blur cover over a page that scrolls and over a video for a few minutes: it stays a blur of the page, not a dark
  smear. Pixel blocks look a little softer than before.
- A daily limit with an app on screen at midnight, also in split screen: the time counts once.
- System Back and the on-screen arrow on every launcher page, especially Settings after Privacy, Help or Hidden apps.
- TalkBack: Cancel and Keep it on buttons, break lengths, a voice-only journal entry, segmented choices.
- Protection: enter the PIN, change something, press Home while it saves. Protection must not come back unlocked.
  The same for a wrong PIN and for a PIN entered for an Android settings screen.
- Filter on overnight: lookups still answer quickly after the phone sat idle (threads start again on demand).
- Screen cover with the screen off and on again: covers come back at once, no blank flash.

- Voice note: start recording with music playing (it pauses); a call arriving while recording, as a banner and full
  screen (the note stops and is kept); play a note while another app takes the sound.
- Protection status with Ruwano's notifications off in Android: the new line and its step, then back again after turning
  them on.
- PIN pad with a Bluetooth keyboard: digits, Backspace, nothing typed during a lockout, Back still leaves.
- Home: tap just under the date opens the calendar; the clock and favorites sit where they did.

- Journal: a call while recording shows the "stopped early" line under the kept note; a slow first open shows a spinner.
- Change PIN shows "Your new PIN is saved."; the PIN prompt shows a thin bar while it checks.
- Turn Ruwano's notifications off, use an app until near its limit, turn them on: the warning still comes that day.
- Breathing dialog at 200% font and in landscape scrolls to its last line.

- Two apps near their limits on the same day: two warnings stay side by side.
- An app closed for the night while its daily limit also runs out: the curtain comes down after the limit is lifted.
- PIN prompt and PIN setup with a Bluetooth keyboard: Enter presses OK or Next, and does nothing during a lockout.

- Personal note: Remove shows the confirm line, Keep cancels; the app menu's pause list has Back.
- Pick a contact with no number as the trusted person: a message says so.

## Skills sweep: where it ended (2026-12-18)

Finished after round 10 and a close-out (PR #77). Done in the close-out: one time-limit notice per app, the closed-app
curtain keeping its kind current, Enter to submit on the PIN pad. Turning on a time limit already asks for notifications
(since PR #75), so that note was out of date. Left on purpose, because each needs a phone first or could lock someone out:
- PBKDF2 at about 600k with a versioned format: a slower check on old phones, and a mistake would stop every saved PIN
  from working. Needs timing on a low-end phone and a migration test.
- BIOMETRIC_STRONG with a key tied to the journal: a product choice, and it needs a phone with a fingerprint to test.
- The Blur preview in Settings matching the real cover: it is a drawing, and matching it needs the two side by side on a
  phone.

## Needs a phone test (cover button, 2026-12-13)

- With covering in chosen apps and the cover off, opening a chosen app shows a round button at the right edge (needs
  "Display over other apps"). One tap shows the cover's notice, then Android's prompt; the button can be dragged up and
  down. Opening another app takes the button and the "screen cover is off" notice away; the keyboard or the shade over
  the chosen app leaves them. Ruwano's Home in front also takes the button away.
- The "Screen cover" Quick Settings button: on a locked phone it asks to unlock first; it shows On only while the
  cover runs. On Android 9, the notice mentions "Don't show again"; ticking it lets a later start skip the prompt.

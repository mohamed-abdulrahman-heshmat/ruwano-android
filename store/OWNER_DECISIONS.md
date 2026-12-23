# Owner decisions

Decisions taken without asking during the 0.6.2 pass. One line each: what, why, alternatives. Change any of
them by telling the developer; nothing here is final.

## Screen cover (problem 1)

- **Whole-screen cover for explicit pictures is kept.** When the explicit-picture model judges the whole screen as explicit, the whole screen is covered for 4 seconds and checked again every 0.7 s. Why: it is the only protection when no person box is found (close-ups). Measured on the launcher, Settings and a text page: the model answered "neutral" 0.84-1.00 and never asked for the cover. Alternatives: cover only person boxes (misses close-ups); let the user switch it off (already possible: "Explicit pictures" switch).
- **Ruwano's own screens are not scanned and never covered** (home screen, its settings, the "not available" page; not in split screen). Why: they are text only, and the owner expects them fully visible. Cost: a picture in a notification pulled down over Ruwano's home is not covered until another app is in front. Alternative: scan them like any app.
- **Doubtful faces (score under 0.60) get a second look**, alone in their own square, and are dropped when the face model finds nothing there. Why: text and patterns scored 0.36-0.45 as faces in one piece of the screen. Real faces on the test page were confirmed (0.34 -> 0.97). Alternative: raise the score bar (loses small real faces).
- **Some app icons are still taken for faces** (on the Pixel launcher: 1-3 round icons, scores 0.42-0.57, confirmed by the second look). Sensitivity default left at "High". Why: raising the bar would also uncover small real faces. Alternatives: default "Medium"/"Low" (setting exists), or never cover areas smaller than an icon.
- **A person box covers the whole person**, so a photo that is mostly one person is covered almost entirely; text next to it stays open. Left as is.

### Options of the reference app, and what Ruwano has (nothing built in this pass)

- Blur strength: **exists** ("Strength" 1-10, for Pixelate and Blur).
- Smart blur / Full blur: **partly**. Ruwano has cover styles Pixelate, Blur, Black, Gray over the found areas only; there is no "blur the whole picture" style.
- Grayscale: **exists** ("No colors" for Pixelate and Blur).
- Images / videos / both: **does not exist**. Ruwano covers what is on the screen, picture or video alike.
- Per-platform choice (Facebook, Instagram, YouTube, Google): **exists since 0.6.8**. The cover works only in the
  apps the person chooses ("Apps to cover"), and asks for them before it first starts.
- In-app browser mode vs system-wide mode: **system-wide only**. Ruwano has no browser of its own.
- Male / female choice: **exists** (Everyone, Women, Men), plus faces / people / both and a sensitivity level.

## Consent screens (problem 2)

- **The screen-capture notice is shown every time the cover is switched on**, not only the first time. Why: Android asks every time too, and "once" would need a stored flag that a reviewer cannot see. Alternative: show once and remember.
- **The usage-access notice is shown every time the "Allow usage access" step is pressed.** Same reason.
- **The capture notice says Ruwano "sees everything shown on the screen, in every app, including messages and notifications".** Why: that is what screen sharing gives, and the notice must not be softer than the truth. Alternative: softer wording.

## Turning protection off (problem 3)

- **"Forget VPN" in Android settings cannot be blocked, and is not.** Android gives every user this control and no normal app can take it away. Ruwano now answers honestly: the tunnel closes cleanly, a lasting "The website filter is OFF" notice appears (also when Android's permission is found missing later, for example after a restart), the shared notice no longer says "on", the home screen says "not running", and one tap on the notice starts turning it on again. Alternative: device-owner mode (already supported, set up over USB) keeps the VPN locked on.
- **Why Settings Guard did not react in the owner's test:** it matches Android screens by class name. The VPN page opened by walking through Settings is the generic `SubSettings` screen, which the guard cannot tell from any other settings page; only the page opened directly (`Settings$VpnSettingsActivity`) is recognised (both checked on the Android 14 emulator). Not changed: widening the guard would mean blocking more settings screens through accessibility, which the rules for this pass forbid.
- **Policy risk of Settings Guard in Self-lock mode:** decided by the owner after 0.6.2, see "Settings Guard: Android settings screens in Guardian mode only" below.
- **The 24-hour waits now run on a guarded clock** (website filter off, app watcher off, taking an entry off "Your list"). Before, setting the phone's date a day ahead ended a wait at once. Guarded time advances only while the phone runs, so time the phone is switched off is not counted: a wait can take longer than 24 hours, never less. Alternative: trust the phone's date.
- **Turning the app watcher off in Self-lock mode now takes 24 hours**, like the website filter. Before it was immediate, which let closed apps and daily limits be bypassed in one tap. Guardian mode is unchanged (behind the PIN, at once).
- **Not changed, by design or by Android:** pauses, daily limits and "step away" still follow the phone's date (a new day gives a new daily limit; changing the date can end them early). "Show" on the Hidden apps page is immediate (hiding is tidying, pausing is the lock). The screen cover can be switched off at once (Android itself offers "stop sharing" at any time, and consent is needed every session). Clearing the app's data in Android settings, or revoking usage access / overlay / accessibility there, removes protection at once unless uninstall protection or device-owner mode is on; Ruwano then shows the item as off.
- **Audit of in-app paths:** notification taps and the quick-settings tile only open Ruwano; no notification action, tile, or exported screen turns anything off; there are no deep links. Guardian-mode changes are behind the PIN.

## Memory and restart (problem 4)

- **Models are loaded only when the chosen options need them.** The judges (women / men; CLIP until 2026-12-23) are loaded only in Women or Men mode and let go when the mode goes back to Everyone; the explicit-picture model only while that switch is on; the person model is skipped when nothing uses it. ONNX Runtime no longer keeps its working memory between runs. Detection code and thresholds are untouched; unit tests are identical. Measured with `dumpsys meminfo` (debug build, Android 14 x86_64 emulator, which adds about 100 MB for ARM translation): idle with filter 160 MB; cover on, Everyone 485 -> 300 MB; Women / Men 485 -> about 440 MB. Alternative not taken: unloading CLIP under memory pressure (would cover everyone until it reloads).
- **Not done: `largeHeap`** (forbidden), smaller models, lower capture resolution (would change detection).
- **What comes back by itself:** the website filter and the app watcher, after a restart of the phone (measured: tunnel up 40 s after boot, app not opened), after the task is swiped away (they never stop), and after Android ends the app's process: at the next start of the process, which is the moment Ruwano's home screen is shown again or, at the latest, the 15-minute periodic check. Android 14 was seen NOT to restart the VPN service by itself after the process was killed (the service stays listed, nothing starts it), so Ruwano now starts it from every process start and from the periodic check.
- **What needs the person:** the screen cover, always. Android asks for screen-sharing permission at every start, so after a process kill, a restart, or Android stopping the sharing, the cover is off and a notice "The screen cover is OFF" says so. If Android itself forgot the VPN permission, the filter needs one tap on its notice.
- **Known and not fixable from the app:** while the process is dead, Android can keep showing the old "Ruwano protection is on" notice of the dead service until the process starts again.

## "Your list" page (problem 5)

- **In the code the three site groups are OFF by default**, and so are "Check new sites online" and "Close in-app browser tabs" (checked on a fresh install on the emulator: all switches off). No code path turns them on. On the owner's phone they were on because they were switched on there. If nobody did that by hand, say so and it will be traced.
- **Each group now has one line that says what the list holds**, with the number of names taken from the list. The reason each group exists is not written anywhere in the code or docs, so no reason is given in the app. Proposed "why", for the owner to confirm or replace: AI sites: they can produce explicit text and pictures on request, which a name filter cannot see; social media: endless feeds where explicit content appears without being searched for; shopping: not related to adult content, it is a self-control (impulse buying, time) group.
- **Shopping looks unrelated to the app's purpose** (protection from adult content). It is off by default, so it was left in. Options: keep as a self-control extra; move the three groups under a heading like "Self-control"; remove Shopping.
- **The AI group also closes general assistants** (ChatGPT, Gemini, Claude, Copilot, Perplexity) and Hugging Face, not only companion and image sites. Left as is; option: split into "AI companions and image makers" and "AI assistants".
- **Top line now says what waits and what does not:** adding an item is immediate; removing an item takes 24 hours and it stays closed until then. Defaults and the 24-hour logic were not changed.

## Encrypted DNS (problem 6)

- **Lookups now go by DNS over HTTPS to the same resolver** (Cloudflare for Families, `1.1.1.3` and `1.0.0.3`, certificate name `family.cloudflare-dns.com`). What is filtered is unchanged (the adult test name is closed on both paths). The resolver is reached by IP address, so no plain lookup is made at any point.
- **No fallback to plain DNS.** When neither address answers, apps get SERVFAIL and the app shows the filter as not reachable; nothing leaves unencrypted. Why: a silent fallback would break the promise in the consent text and the Play declaration. Cost: on a network that blocks HTTPS to these addresses, sites do not open while the filter is on. Alternatives: fall back to plain DNS with a visible warning; add a second provider.
- **It never hangs:** one lookup gets 5 seconds in all; an address that failed rests 15 seconds, so later lookups fail in about 0.1 s (measured on the emulator: first 5.1 s, then 0.14 s) and recover by themselves.
- **Answers are remembered in memory** for the time the resolver gives, at most 5 minutes, at most 300 names, never written to storage. Why: a new encrypted connection costs several round trips. Alternative: no cache (slower, fewer names in memory).
- **Latency, measured from the development PC to 1.1.1.3** (20 names, same protocol as the app): plain DNS median 36 ms; DNS over HTTPS on an open connection median 105 ms; with a new connection 249 ms. Not measured on a phone.
- **No new library:** the HTTPS exchange is about 100 lines of the app's own code on Android's TLS. Alternative: add OkHttp (HTTP/2, larger app, one more dependency).
- **Not verified:** Android 8-9 phones. The resolver's certificate is issued by SSL.com; if an old phone does not trust that issuer, every lookup fails (visible as "filter not reachable"), with no silent downgrade.

## Site check and identifiers (problem 7)

- **The optional online check now sends a fixed `User-Agent: Ruwano`** instead of Android's default (which named the phone model and Android build). The service answered normally with it (HTTP 200, checked with a public test name). What the check sends was not changed: the main part of the site name, to `dnsforfamily.com`, at most once a week per name, only when the person turned the check on.
- **Options for the site check, not built:** (a) send nothing: remove the check and rely on the resolver and the built-in list; (b) ask per use: a prompt before each new name (many prompts); (c) resolve through the encrypted resolver only: the same question answered by Cloudflare for Families, which Ruwano already uses, so the second service is no longer needed; (d) keep as is (current).
- **Every outgoing request was checked** (search of the code and of the release dependencies): there are two, the DNS-over-HTTPS lookups (no User-Agent, no cookie, no identifier; headers are covered by a test) and the site check. No device identifier, advertising id, account or install id exists anywhere in the app.
- **Models are not downloaded.** All five are inside the app (so there is no download to protect with HTTPS or a hash): the larger people judge 44.9 MB (since 2026-12-23; CLIP before it was 94 MB), the small face judge 16.9 MB, explicit-picture model 8.3 MB, person model 4.4 MB, face model 0.1 MB, the same for every phone. Native libraries per CPU type: arm64-v8a 31.7 MB, armeabi-v7a 21.8 MB (uncompressed). Play delivers one CPU type per phone; the test APK carries both.

## Settings Guard: Android settings screens in Guardian mode only (owner decision, after 0.6.2)

**Decision (the owner's):** in Self-lock mode Settings Guard no longer covers any Android Settings screen. It
covers them in Guardian mode only, where a parent or guardian set the protection up behind a PIN.

**Why:** Google's policy page "Permissions and APIs that Access Sensitive Information" (answer/16558241, re-read
on 2026-11-14) says the Accessibility API cannot be used to "Change user settings without their permission or
prevent the ability for users to disable or uninstall any app or service unless authorized by a parent or
guardian through a parental control app or by authorized administrators through enterprise management
software". In Self-lock mode nobody but the person authorised the restriction, so the exception does not
apply. The page on the AccessibilityService API (answer/10964491) does not carry this list; it covers the
`isAccessibilityTool` flag, the disclosure, the declaration and autonomous actions.

**What changed (nothing new is covered in any mode):**
- Self-lock mode: these are no longer covered: Accessibility, Device admin apps, VPN, Private DNS, Developer
  options, Usage access, the default home app choice, and Android's VPN disconnect dialog
  (`vpndialogs.ManageDialog`). Install screens were already Guardian-only.
- Self-lock mode: the guard no longer turns the website filter back on after a window change. It did this
  within 5 seconds of "Disconnect", which undid the person's choice through accessibility events. The person
  now sees the "website filter is OFF" notice and decides.
- Guardian mode: unchanged.
- Still covered in Self-lock mode (apps, not Android settings screens): apps the person hid or paused or whose
  daily time is used up, also when opened from inside another app, and in-app browser tabs when the person
  closed them in "Your list". Another home app was already not covered in Self-lock.
- The disclosure before Android's Accessibility settings is now one text per mode and lists exactly what is
  covered in that mode. The card text, the service description in Android's Accessibility settings and the
  in-app privacy text say the same.
- The 24-hour waits inside Ruwano are unchanged: turning off the website filter, turning off the app watcher
  and removing an entry from "Your list" still take 24 hours in Self-lock mode.

**What this means in Self-lock mode, said plainly:** Android's own Settings can now switch the protection off at
once (turn off the Accessibility service, forget the VPN, take back usage access, deactivate device admin).
The 24-hour wait is a delay on Ruwano's own switches, not a lock on the phone. The texts in the app and the
store already say so.

**Applies to every build.** There are no build flavors; one APK/AAB goes everywhere, so the side-loaded test
build behaves the same as the Play build.

**Alternatives that were open:**
- (a) Keep the old behaviour and explain it to the reviewer as self-chosen control. Rejected: the policy text
  names only a parent/guardian or an enterprise administrator; a refusal or a later removal from Play is likely.
- (b) Guardian-only for Android settings screens. **Chosen.**
- (c) Ship the old Self-lock behaviour outside Play only, in a second build flavor. Not built: two builds to
  test and sign, and the side-loaded one would still behave differently from what the Play listing says.
  Can be added later if the owner wants it.
- (d) Remove Settings Guard from Self-lock mode entirely. Not chosen: covering hidden/paused apps opened from
  inside other apps is not a settings screen and is what the person asked Ruwano to do; it stays opt-in and
  can be turned off in Android at any time.
- (e) Replace it in Self-lock with a 24-hour wait on Android's settings screens. Not possible honestly: a wait
  on an Android screen would still be accessibility blocking it.

**Still worth knowing (not changed, outside the accessibility service):** in both modes the app watcher (usage
access, not accessibility), the start of the app's process and the 15-minute check start the website filter
again if it is wanted and Android still allows Ruwano's VPN. After "Forget VPN" Android does not allow it, so
the filter stays off and the OFF notice is shown. After a plain "Disconnect" the filter can come back within
seconds while the app watcher runs. The VpnService policy does not forbid this; if the owner wants
"Disconnect" in Self-lock to stay disconnected too, that is a separate small change.

## Resolver reachable over IPv6 too (audit, 0.6.3)

- **Found during the final audit:** on 2026-11-14 the development PC's home network stopped reaching every
  Cloudflare IPv4 address (1.1.1.3, 1.0.0.3, 1.1.1.1, 104.16.248.249, 162.159.36.1: all time out after the
  router), while the same resolver answered over IPv6. With only the two IPv4 addresses, a phone on such a
  network gets no site names at all while the filter is on (safe, but no internet).
- **Done:** the resolver's published IPv6 addresses are added, alternating with IPv4
  (`1.1.1.3`, `2606:4700:4700::1113`, `1.0.0.3`, `2606:4700:4700::1003`), and the address that answered
  last is asked first. Same resolver, same certificate name check, no plain fallback.
- **Limit:** a network that blocks Cloudflare on both IPv4 and IPv6, or a phone with no IPv6 on a network
  that blocks the IPv4 addresses, still gets no names (the OFF state is visible in the app). Alternative not
  built: a second filtering resolver (another company, to disclose in the app and the privacy policy).

## Every feature serves protection from adult content (owner decisions, 0.6.6)

The owner reviewed every feature against the app's purpose (people with a problem with pornography) and decided:

- **"Your list" > AI group:** split. It now holds only AI made for sexual chat and pictures: companion and
  role-play chat (Character.AI, JanitorAI, CrushOn, Candy.ai, Replika, Chai, SpicyChat, Perchance) and picture
  makers widely used for explicit images (Civitai, PixAI, Tensor.art, SeaArt, NovelAI, Promptchan). General
  assistants (ChatGPT, Gemini, Claude, Copilot, Perplexity, Grok, DeepSeek) and general picture makers
  (Midjourney, Leonardo, DreamStudio...) and Hugging Face were taken out. Anyone can still add a site by hand.
- **"Your list" > Social media:** kept, optional; its line now says it closes the feeds where explicit content
  appears without being searched for.
- **"Your list" > Shopping:** removed (not related to adult content). A saved Shopping switch from an older
  version no longer closes anything; it was off by default.
- **"Your list" > Sites and Words:** kept; renamed "Close a site" and "Close every site whose name has a word",
  with examples and a warning that a short word can close an innocent site.
- **Gambling sites:** no longer closed (they were closed for everyone, in both modes). Dating and hook-up sites
  stay closed.
- **Yahoo:** only Yahoo search is closed (it cannot be forced to SafeSearch). Before, all of yahoo.com was
  closed, Yahoo Mail included, by mistake.
- **Screen cover:** never covers Android's lock screen, nor the app watcher's "not available" screen, as on
  every other Ruwano screen.

Side effect, said plainly: in Self-lock mode, a person who had the AI group or Shopping on gets the removed sites
back at once, without the 24-hour wait. The owner accepted this: those sites are not adult content.

Reviewed and kept as serving the purpose: the website filter (Cloudflare for Families), SafeSearch and YouTube
Restricted, closing search engines without SafeSearch, closing encrypted DNS and in-app browser tabs (ways
around the filter), dating sites, the child-mode app and picture-host packs (Telegram, Discord, Reddit, X,
Snapchat, Pinterest, Imgur, Tumblr), Settings guard, uninstall protection, the app watcher, the screen cover and
explicit-picture check, pause and daily limits (for apps that bring temptation), and the recovery tools (step
away, urge tips, breathing, day counter, journal, what Ruwano closed).

## Stopping a removal wait needs no PIN (owner decision, 0.6.6)

A child who chose "Forgot PIN" in a weak moment could not take it back: stopping the wait asked for the PIN.
Stopping it only keeps protection on, so it now needs no PIN in either mode, and Home shows "Keep protection
on" under the countdown. Known consequence: in Guardian mode the child can also stop a wait the parent started
because the parent forgot the PIN; the parent then starts it again. The owner accepted this: it errs on the
side of protection.

## Self-lock to Guardian takes the person's own wait (0.6.12, decided for the owner)

The owner asked the developer to decide. A whole-app review council found that in Self-lock the person could
switch to Guardian with any PIN and loosen everything at once (filter, watcher, list, limits), skipping the wait
they chose. The switch now starts a wait of the person's own delay (24 h, 48 h or 7 days); nothing changes while it
runs, it can be called off, and then the guardian's PIN is created as before. Cost: someone handing their phone to
a child waits once.

## The Settings guard stays on during a removal wait (owner decision, 0.6.12)

A review council of 0.6.11 found that the guard stood down for the whole 48-hour wait in Guardian mode, and
"Forgot PIN" starts that wait without the PIN. A child could start it, use the screens the guard covers (VPN and
its disconnect dialog, the installer, Device admin apps, the home app choice), then stop the wait with "Keep
protection on" and leave no trace. The guard now stays on until Finish. The way out still works: Finish releases
the device admin itself and clears the mode, and the uninstall screen is never covered. The guardian disclosure
and the Play Console answers say so.

## CLIP replaced by a model trained for this one question (2026-12-23)

- **TinyCLIP ViT-M/32 (Microsoft, MIT), trained further on FairFace and Open Images, in 8 bits, replaces CLIP** for people
  whose face does not show and for faces the small model is unsure of. On the same 1,500 pictures of people it is right on
  87 in 100, CLIP was on 83; of 1,500 faces in ordinary photos 91.5 in 100 are told right, 90.3 before. The file is 45 MB (94 before),
  and one answer takes 0.17 s on the owner's phone (0.44 before), so every phone's install is about 50 MB smaller.
- **Bars for a person without a face: 0.7, 0.5 and 0.3** (Low, High, Highest). They were 0.7, 0.6 and 0.45, taken from Ruwano for
  Windows and meant for CLIP's answers. At High 88 in 100 of the chosen people are covered (70 before) and 13 in 100 of
  the others by mistake (9 before). The higher number of mistakes is the price for covering more of the chosen ones.
- **A face is asked again below 0.92 sure** (0.82 before), as the second answer is cheaper now. Both answers count the same. With the
  larger one counting for more, photos came out 0.2 in 100 better and faces cut off at the hair about 0.7 worse.
- **Known price:** on faces cut tight out of portraits, pasted on test pages, the new pair is right on 94.3 in 100 and the old
  one was on 94.9 (750 faces, within the error of the measurement; 93.7 and 94.4 on 1,260 others). Ordinary photos and people gain more.
- Alternatives measured and not taken: HGNetV2 B4 (less right than TinyCLIP at the same training), and one model for everything
  (0.17 s for every face instead of 0.08 s).
- The pictures the model learned from are licensed for this (CC BY 4.0 labels and faces, CC BY 2.0 pictures) and are not in the app.

## CLIP in 8-bit math, and answers tied to the face (0.6.7)

- **CLIP runs in 8-bit integer math.** 2.2-2.5 times faster on the owner's phone (730-957 -> 337-388 ms a face).
  Its answers differ from the 4-bit file's on 4-9 of 1515 faces, fewer than the 4-bit file's own answers move
  when a face is cut 2-3 pixels further over (33-60). Costs: the APK grows by 31 MB and CLIP holds about 30 MB
  more memory while Women or Men is chosen. Alternatives measured and not taken: the 4-bit file on 8 threads
  (456 ms, but it takes every core while the person uses the phone); 8-bit everywhere without the two 4-bit
  layers (326 ms, but 2-3 times more changed answers); 8-bit without SmoothQuant (answers changed on about 2% of
  faces, mostly towards covering fewer women).
- **A face under a cover is never judged.** It waits, covered, until the screen shows it again. Before, it was
  judged from the cover. A face that waits longest when more than eight wait at once is let go, also covered.
- **An answer stays only while its place shows the same picture.** Measured on 600 faces: another face keeps
  the answer 1.5% of the time (before: every time it came to the same place), and a fast-moving face loses its
  answer 3% of the time and is covered while it is judged again. A stricter check would let fewer faces keep
  another's answer but cover moving men more often. The place is checked at its own coordinates, not by
  comparing two findings of the face: the detector's boxes differ from look to look, which made answers come
  and go on the owner's phone.
- **Known, not solved yet:** after a finger swipe on a list of profile pictures, some women show for 1-3 s
  before covered again (the owner's phone needs 0.15-0.3 s for a quick look and 0.35-0.4 s for CLIP, and most
  swipes there are not measured, so covers do not follow them). Before 0.6.7 it was up to 8 s, and 20 s on a
  jump. 0.6.8 measures more scrolls and checks moved answers strictly (screenshots: 2 of 46 with a woman open,
  7 of 46 before), but a frame-by-frame recording shows more: a woman fully open in 113 of 301 and 136 of 295
  frames of the swipe test. The cause is a full look that holds the capture loop 1.2-2.7 s on that phone; see
  "Covering in chosen apps" below for the comparison with another app.
- **Known, not changed:** on a page of large face photos, in "Whole people only", the person detector draws
  person boxes in different places on each look; each new box is covered while CLIP judges it (about half a
  second), so large covers come and go there. The explicit-picture model also flagged one portrait on the test
  page as explicit (porn 0.65) for a few seconds. Both come from how the detectors see that page; 0.6.7 did
  not change the detectors or their thresholds.

## Covering in chosen apps (owner request, 0.6.8)

- **The person chooses the apps** (owner, 2026-11-17: "All apps" as the default was not the best). Turning the
  cover on with no app chosen asks "Where should the cover work?" first; suggested apps (browsers, social, video,
  photos, news) come first and can be added with one tap, but nothing is chosen for the person. In the other apps
  nothing is looked for (less battery), and their screens are not covered. Settings saved before have no apps
  yet, so the next start asks. With every chosen app removed, the cover works in every app (the safe mistake)
  and the page says so.
- **Which app is in front comes from usage events only** (Usage access, already disclosed for the app watcher
  and daily limits; its notice now names this use too). Not from the Settings guard: on the emulator an app
  brought back to the front sent the guard no window change of its own, only the keyboard's, and a chosen app
  stayed uncovered for 8 s in a test that trusted it. Read every 0.25 s on a thread of its own.
- **When Ruwano cannot tell which app is in front** (no Usage access, nothing read yet), the cover works in
  every app, and the cover options say so. Covering too much is the safe mistake.
- **Kept over an app:** the keyboard, the notification shade, system dialogs and the share sheet keep the app
  under them; Recents keeps the app before it (its pictures of a chosen app are covered); a Custom Tab opened
  from a chosen app counts as that app. A chosen app's picture-in-picture video over another app, and split
  screen, are not handled: the app that came to the front last decides.
- **Reminder** (on by default with Chosen apps): a notice when a chosen app opens while the cover is off, at most
  once in 15 minutes per app. It comes from the Settings guard or the App watcher, which see apps open while the
  cover is off; the guard's descriptions (in-app notice, Android's service text, Play declaration text) now
  name it. The notice opens Ruwano; in child mode turning the cover on still needs the PIN.
- **Android 14 and later share the whole screen.** Android's "single app" choice is not offered: the cover
  draws over the whole screen and chooses apps itself.
- **Compared with that other app on the owner's phone** (black-box: its settings file, its window list, the same
  swipe test; none of its code was used). It runs one detector that tells women from men in one pass on the
  GPU, draws all covers in one full-screen accessibility overlay, and takes its covers off while the page moves.
  Frame by frame on the swipe test: a woman fully open in 83 of 155 frames there, 113 of 301 and 136 of 295 in
  Ruwano 0.6.8 before this change. Its covers sat to the right of the faces on that phone and it covered men
  too with the owner's settings. Ruwano's face and person models on the phone's GPU (MediaPipe) were not
  faster: faces 41 ms against 31 ms on the processor, and the person model failed. So Ruwano stays on the
  processor. 0.6.8 stops a full look when the page starts to move (see the changelog for the emulator numbers).
- **Decided 2026-11-17 (the owner left the decisions to Claude): on Android 12 and later the Settings guard
  draws the covers.** Android draws a window that another app puts over the screen without taking touches at
  80% opacity (`alpha=0.8` on every cover on the Android 14 emulator, and Android logs that it lowered it), so
  under a pixelated or black cover the face showed faintly; Android 12 stops the touches on such a window
  instead. While the Settings guard is on, the covers are now its windows, which Android draws fully and which
  let touches through, as the other app does. Without the guard nothing changes. The owner's Android 9 phone
  was never affected. No new permission.
  - **Owner action before the next upload:** paste the new declaration text from
    `store/play-console-answers.md` section 2 into Play Console (App content > Accessibility API), and in the
    review video (script B) let the guard's notice show its new sentence.
  - **Risk:** a reviewer could read it as going around Android's 80% limit, which protects taps. Ruwano's
    covers lie only over faces and people the screen cover found, pass every touch to the app, run only while
    the person's own screen cover runs, and the declaration says so. If Play objects, set
    `ACCESSIBILITY_COVERS_FROM` in `CoverHost.kt` above any Android version: the covers go back to Ruwano's own
    windows and the texts can return to the 0.6.7 wording.
- **Swipes (0.6.8):** a long scroll that was measured no longer takes its covers down two looks later; old
  covers stay until the moved page was looked at; faces of a full look are covered before the person model
  runs. Emulator timed test: a woman's picture open 2.72 s per test instead of 3.76 s on average (13 and 10
  runs, 28% less, varies a lot); on the owner's phone 6.19 s instead of 7.85 s (four runs each, 21% less, not
  yet certain with so few runs; see the changelog). Still open: the quick look after a swipe finds only sure faces, small ones wait for the full look
  (about 1-2 s on the emulator). Not measured on a phone yet.

## Guardian mode covers "Display over other apps" (2026-12-04)

- Taking that access stops the app watcher, as taking Usage access does, so Guardian mode covers it the same way,
  with the same two-minute window from Protection. The disclosure names it; the Play Accessibility declaration and
  its video must say the same. Self-lock and Trial leave it open, as every Android screen.

## A Self-lock wait never carries over into Guardian mode (0.6.7)

- Waits started in Self-lock (website filter off, app watcher off, an entry off the list) are called off when
  the phone switches to Guardian, at every start of the app in Guardian mode, and when one comes due in
  Guardian mode. The guardian loosens at once behind the PIN, and Guardian pages show no countdown, so such a
  wait could only end protection unseen.

## The cover helper looks under the covers (2026-12-22)

- The owner asked for the best solution found in open-source apps after every tester complained about the cover. The
  choice is Hisn's and Dechainer's way: on Android 14 and later an accessibility service takes a picture of the open
  app without the covers. See `docs/research/screen-cover-competitors.md`.
- It is in the optional second service (now "Cover helper"), not in the Settings guard. The guard's promise that it
  reads names only (D-14) stays true.
- It takes no picture before a yes to a new notice. People who turned the service on before see the new notice in the cover's settings; until they accept it, no picture is taken.
- **Owner action before the next upload:** paste the new declaration text from `store/play-console-answers.md`
  section 2, publish the new privacy policy, and show the new notice in the review video (script B).
- **Risk:** Play looks closely at accessibility services that take pictures. If Play objects, delete `res/xml-v34`,
  return false from `ClearView.supported`, and go back to the older texts: the cover then works as on Android 12 and 13.

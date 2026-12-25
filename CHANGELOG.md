# Changelog

## Unreleased

### A lost cover is found again sooner (2026-12-25)
Measured on a computer. Not tried on a phone.
- **When the page moved and nobody can say by how much,** looking for where the picture around a cover went takes about an eighth of the
  time: 113 ms to 12 for a page that moved, 240 to 30 for a pinch or another page (median of 75 each, on one core of a computer). On the
  phone this search ran out of its time and the cover stayed where it was.
- It finds the same: every one of 300 made pages of photos (still, moved, pinched, another page) gave the same answer as before, to the pixel.
  A place that is already worse than one that counts is given up on early, and what lies under covers is marked once.

### Covers are the person, not the whole photo (2026-12-25)
The owner: "it covers too much". Measured on 3,600 photos of COCO with the app's own models on a computer. Not tried on a phone.
- **When a photo shows nobody else, its cover is the person:** from the photo's upper to its lower edge, two faces to each side of
  the face. With "Face only" it is the face and a third around it; it was the whole photo until now, with both choices.
- **The whole photo stays covered** until a full look has searched it for people, when there is any sign of somebody else in it, and on a
  moving page. Once somebody was seen it stays whole, so a cover does not jump in and out.
- 509 of 1,214 photos with a covered face get the smaller cover. Of 4,239 people in them, 11 that only the whole photo hid are open
  now; looked at one by one, none shows a face (an arm at the edge, a driver behind a windscreen).
- "Face only" for everyone now also runs the person model, once for a photo it found a face in, to know that.

### One set of words with Windows (2026-12-25)
Asked for by the owner. Not tried on a phone.
- **The same thing has the same name** on the phone, on Windows and in the browser extension, in English and Arabic: "Website filter /
  فلتر المواقع", "Daily limit / الحد اليومي", "lower protection / تخفيف الحماية", "Needs a look / يحتاج إلى مراجعة". The list is in `DESIGN.md`, "Words".
- **The name is Ruwano in Arabic too,** and other product names keep their Latin letters.
- **Sentences that were not true now are:** who can end a break early, which apps Settings guard covers, what is saved on the phone, what the
  usage access and "display over other apps" are for, and what the support report holds.
- The support report says "app guard" and "try it first", the names the app shows.

### The owner's marks on seven screens (2026-12-25)
From the owner's phone test, drawn in Figma first. Not tried on a phone.
- A settings row shows its value under its name.
- "Just for today" no longer repeats "Stand up..." under your notes.
- "Guardian options" has "Asks for the PIN" as a second line.
- Links with an arrow now look like small buttons.
- "Show Just for today on Home" has no icon; the Home button has its name under it.
- "Change day" and "Pick a day" are as wide as the card.
- With "Ruwano's notifications" off, Settings says the protection notice still shows and opens Android's page for it (PIN first with a Guardian).
- Shorter hints under the two notification switches.

### "Other apps' notifications" acts at once (2026-12-25)
Found by the owner's phone test. Not tried on a phone.
- **Turning it off now also clears what already shows,** not only what arrives later.
- **Ruwano asks Android to bind its listener again** at its start and every 15 minutes, when the access is given and it is not bound.

### A darker page (2026-12-25)
Asked for by the owner. Not tried on a phone.
- **The page, cards, fields and second button are darker, and the main text a little softer** (Brand tokens 2.3.4). The launch screen
  follows. Secondary text, yellow and the status colors did not change.

### Notifications are two switches (2026-12-25)
Asked for by the owner. Not tried on a phone.
- **Settings has two switches and no pages:** "Ruwano's notifications" (reminders and protection alerts; with a Guardian, turning it off
  needs the PIN) and "Other apps' notifications" (off: only calls, missed calls, alarms and ongoing ones come through).
- **Gone:** both notification pages, the per-app ticks, the "Quiet notifications" switch and the notification rows of Protection. Hidden,
  closed and paused apps are now always silent once Ruwano has the notification access.
- **Updating:** Ruwano's switch stays off only for someone who had both of the old ones off. Ticks are dropped. The privacy policy's
  paragraph about permissions says what the new switch does.

### "Just for today" is a button with waves (2026-12-25)
Asked for by the owner. Not tried on a phone.
- **On Home it is a small square with three waves** in the bottom corner, on one row with "All apps". The words in the middle of Home are gone.
  TalkBack still reads "Just for today", and the switch for it in Settings shows the same waves.

### Shorter texts (2026-12-25)
Asked for by the owner. Not tried on a phone.
- **73 long texts are shorter, in English and Arabic:** explanations, help, permission notices and the closed pages. Names of pages and
  features did not change. The privacy policy and the notification texts did not change.

### Quick Settings icons and three buttons (2026-12-25)
From the open decisions of the Figma file, decided by a council review. Not tried on a phone. No text changed.
- **Quick Settings:** the website filter's button has a globe and the screen cover's a crossed eye. Both had an icon that said something else.
- **Approving many apps at once leads with "Cancel":** it is the yellow button, and "Approve" an outline. Hiding them all did not change.
- **The last tip of the tutorial ends in one button, Done.** "Skip" did the same there.
- **A pressed outline button is a little darker,** so its pink words stay easy to read.

### The website filter says one thing everywhere (2026-12-25)
Decided by a council review at the owner's request. Not tried on a phone. No text changed.
- **"Cannot reach its service" goes away when the service is back.** It stayed until a browser looked up a site. Ruwano now asks again when
  the network changes, while one of its pages is open (after 10, 20, 40, then every 60 seconds), and at the check every 15 minutes.
- **The Protection row, the filter's page, the summary, the end of setup and the Quick Settings button name the same state.** With no app to
  filter the page could say "Running" while the row said that there is nothing to filter. The Quick Settings button is on only when the
  filter was seen to work.
- **"Running" waits for both checks:** that lookups reach the filter, and that its service answers.
- **Quiet notifications keeps a missed call,** as its text says, also from a hidden app.

### Other apps' notifications (2026-12-25)
Asked for by the owner. Not tried on a phone; the words are drafts.
- **A page to turn off the notifications of any app:** tick it, and Ruwano removes its notifications as they arrive, whether or not
  Quiet notifications is on. Calls, missed calls, alarms and ongoing notifications still come through. Android's notification access
  is asked for at the first tick, after a notice. Without it the page says that nothing is turned off.
- **Settings has a group "Notifications":** Ruwano's own, other apps', and Quiet notifications. With a Guardian the page is on
  Protection, under "Closed apps and links", behind the PIN.

### The same parts and the same spaces everywhere (2026-12-25)
Asked for by the owner, from the Atomic Design review of the Figma file "Ruwano Android". Not tried on a phone.
- **A question that turns protection down leads with the way out:** it is the yellow button on top, and turning off is an outline under it. So
  for the alerts, the website filter, App guard, quiet notifications and all protection. Removing something did not change.
- **"Forgot PIN" and "Turn off protection" end in an outlined button,** not a filled pink one.
- **Every gap comes from the brand's steps** (4, 8, 12, 16, 24, 32, 48), and a test keeps it so. The clock on Home stands a little higher.
- **One frame for every page and one for every step,** one chip of each kind, one title of a card, one bar while something is saved.

### A calmer page, clear buttons, and Ruwano's notifications (2026-12-25)
Asked for by the owner, from the Figma file "Ruwano Brand" (2.3.2). Not tried on a phone.
- **The page is a darker gray,** so cards, fields and the second button stand out from it. The cover's "Black" preview shows real black.
- **Links are for websites only.** Inside the app a step is a button, small where it is quiet, and what opens a page has an arrow. The way
  out of a dialog is a button too.
- **A warning is an orange triangle, an error a pink circle with a cross, and what works a green check,** with the words in white: a warning no
  longer looks like the button that turns something off.
- **Call and WhatsApp keep their place** whatever the length of the name, and so do the actions on the approved apps.
- **Ruwano's notifications can be turned off inside Ruwano:** the reminders, and the alerts that protection stopped, which ask first. With a
  Guardian the alerts are on Protection, behind the PIN. Phone checks says so when they are off, and the activity log is written either way.
- **The activity log says when the alerts were turned off in Android settings,** which needs no PIN. Ruwano sees it at its next check.
- **The cover's reminder has a channel of its own in Android.** It shared one with the alerts.

### New colors, sizes and font (2026-12-25)
Asked for by the owner: the design tokens of the Figma file "Ruwano Brand" (2.3.0). Not tried on a phone.
- **Dark gray with one yellow** in place of near-black with violet, on every screen, the cover's button and its cover. Words on yellow are
  always dark. The violet glow on Home and the logo's gradient behind the breathing circle are gone.
- **The new Ruwano logo:** the app icon, its one-color version for themed icons, the first screens, and the icon of notifications and of the
  cover's Quick Settings button.
- **IBM Plex Sans Arabic** in place of Readex Pro, with taller lines and no letter spacing.
- **Text that can be tapped is underlined,** "Cancel" and "Keep" included, so color is not its only sign.
- **A chosen card has a yellow border and no tint.** Text fields and the search are 52dp high, chips have smaller corners, and a keyboard's
  focus shows as a ring.
- **Text sizes that were outside the brand's scale now follow it:** app names on Home and in the app list, the date, AM and PM, the PIN's
  digits, the break and bedtime pages, "not available" pages, the setup summary and the main button. The line under a row's name is smaller.
- **Every "pick one" mark, switch and status mark has the brand's size.** The digit pad's keys stand 12dp apart, as in the brand file.
- **Every warning and error has a dot before its words,** so color is not its only sign. "Turn off" inside a feature is an outlined button.
- `design/design-tokens.json` keeps its roles for Windows; where its light theme cannot follow Figma yet is written in the script.

### Old code nothing used is gone (2026-12-25)
Asked for by the owner. Not tried on a phone.
- **The waits of the old "On my own" mode are out of the code,** with their screens, texts (24 in each language) and tests. That mode was
  removed on 2026-12-16, and nothing could start such a wait since. A wait saved by an old version is ignored: the protection stays on.
- **A status that no screen showed is no longer worked out** each time Ruwano checks its protection.
- **Two slow reads left the main thread:** the first Protection card's checks every three seconds, and a new app's name when it is installed.

### Protection no longer closes the step it asks for (2026-12-24)
Reported by the owner. Not tried on a phone.
- **An Android page opened from Protection stays open until the step is done:** until the person is back in Ruwano, at most 10 minutes. It
  was 2 or 3 minutes, and it closed on a guardian who was still looking for Ruwano in the list.
- **Every such button is treated alike.** Quiet notifications (and "Allow notifications") did not say that an Android page was opening:
  Protection closed behind it, and with it the page, when the Settings app is not approved. An app's Android page and the daily limit's
  steps, from the guardian's options, had the same fault, and so did choosing Ruwano as the Home app.
- **The step ends sooner where it should:** back in Ruwano, Home, another app, or the screen off for a minute. A short screen time-out does
  not end it. A guarded page that is still in front then closes by itself. For everyone without the PIN nothing changed.
- **A closed page says that the PIN leads back to it.** The quiet notifications switch says so when the phone has no such page.

### A shorter Just for today (2026-12-24)
Asked for by the owner. Not tried on a phone.
- **The page keeps the help for a hard moment:** the note, the one thing to do, breathing, someone you trust, and a break. The day counter
  and the journal are two rows under it, and the counter has a page of its own. How it counts did not change.
- **A trusted person takes one line,** the name with Call and WhatsApp beside it. A long name or large text puts them under it.
- **A break and bedtime still show the count on the page,** to read only.

### After the review of the pages above (2026-12-24)
Not tried on a phone.
- **A screen Ruwano cannot see is covered also with a side handle or another app's floating button over it.** An app's own black page still
  stays open.
- **Links chosen to be closed that nothing closes are said on the first Protection page,** and the messages name the page to open.
- **A gallery that is the camera too can be covered.** One of the phone's tools that shows web pages inside itself waits under "More apps".
- **An app that gets the internet with a later update joins a chosen filter list** when it is installed, as before.
- **Choosing pages:** a search says why a browser cannot be taken out of the filter, "More apps" is no row when there is nothing else in
  the list, a newly installed app shows once Ruwano knows what it is, and at large text the count of approved apps keeps its place.

### Only the apps that fit (2026-12-24)
Reported by the owner: the pages for the filter, links and the cover listed every app on the phone. Not tried on a phone.
- **Each page offers only the apps where it does something.** The filter and links leave out apps that never use the internet and the
  phone's own tools (Settings, Phone, Contacts, Camera, Clock, Calendar, Calculator). Links also leave out browsers. The cover leaves out
  the phone's own tools.
- **The apps that fit come first, as "Suggested":** browsers, social apps, and for the filter also apps with a screen of their own for web
  pages. For links those stay under "More apps", with the reason: in a bank or a shop that page is where one pays or signs in. The others
  wait, closed, under "More apps", because Android does not tell everything about an app. The last line says which apps are not in the list,
  also when a search does not find one.
- **It is read from what each app declares to Android,** on the phone, so it works for apps of any country. The list of known apps that say
  nothing about themselves is longer (messengers, video and dating apps used around the world). While nothing was chosen, the filter works
  in those too, and a newly installed one joins the cover, as the known ones did before.
- **An app chosen before stays in the list,** so it can be taken out. Approved apps still lists every app: it decides what shows on the phone.

### The same parts everywhere (2026-12-24)
Asked for by the owner. Not tried on a phone.
- **Choosing apps works the same on all four pages:** approved apps, the apps the filter works in, links inside apps, and the apps to
  cover. Each has the search, how many are chosen, a short explanation, then the chosen apps first and the other apps after them.
  Approved apps was one long list; newly installed apps now have a group of their own there. The cover's "Done" is gone: every tick was
  already saved, as on the other pages.
- **A list that is loading, or could not be read, says so on all of them,** with Retry. The filter's and the links' pages did not open
  until the list was read.
- **"Approve all" and "Clear all" show only when they would change something.**
- **Rows, dialogs and questions look alike:** one letter size for names and one for the line under them, lines between the rows of a card,
  "Close" at the end of every menu, and the same coral button with "Keep" under it before anything is deleted.

### One search field (2026-12-24)
Asked for by the owner. Not tried on a phone.
- **Every list of apps is searched with the same field as the All apps list:** a lens, a cross that clears what was typed, and "Clear
  search" when nothing was found. Before, the lists for the website filter, links inside apps and the screen cover had none of these.
- **A drag on the list puts the keyboard away** on those pages too.

### A short Protection page (2026-12-24)
Asked for by the owner. Not tried on a phone.
- **Protection is one page of rows instead of five screens:** what works now and the one next step, then a row for each part with its
  real state. A row opens a page of its own: the website filter, closed apps and links, the screen cover, the two guards, bedtime, your
  note, the locks, the phone checks, and the mode with turning protection off. The PIN is asked once for all of them.
- **"Just for today" on Home opens the page and starts nothing.** The breathing began by itself, before the person had chosen it.
- **Just for today is tighter:** no "Right now" label under the title, and each person's buttons sit next to their name.

### Screen cover: black screens and emoji (2026-12-24)
Two problems the owner met in WhatsApp. The fixes are not tried on a phone.
- **The page over a screen Ruwano cannot see looks like Ruwano:** its background, letters and a short title, with the reason and the way out
  below. The phone's Back button stays in sight. It was a gray block with one line, over that button.
- **An app's own black page is no longer covered:** a photo or video that is still loading, with a Back arrow and a name on it.
- **An emoji gets no cover.** The face finder took it for a person. In a test with Android's emoji, four in five of those it had taken for
  faces are now left alone, nearly all of the yellow ones, and 2 in 1,000 photographed faces were taken for a drawing.

### The hard moment (2026-12-24)
Three features chosen by the owner after two rounds with a council of three reviewers. Not tried on a phone.
- **One thing to do:** "Stand up. Go where there are people or light." It is on Just for today, on the "Not available" page of someone
  who protects themselves, and at the end of the minute of breathing. The six lines that took turns there are gone.
- **Your note is on Just for today too,** above that line. Not during a break or bedtime, when the page is Home.
- **A second person you trust,** for when the first does not answer. Both can be called during a break. The one already chosen stays.
- **Texts that promised too much are plainer:** that an urge passes within minutes, that the next time gets easier, that explicit
  pictures are covered in every case. The website filter and the screen cover now say that they can miss some.

### Ruwano's WhatsApp channel, waiting for its link (2026-12-24)
- A row in Settings opens the channel, which has posts and the dates of the 3-month groups, after saying what others may see. Until the
  link is put in `core/ChannelLink.kt`, it says that the channel is not open yet. It is not shown with a Guardian.

### Two quiet lines (2026-12-24)
Asked for by the owner, their form settled by a council of three reviewers. Not tried on a phone.
- **"Just for today" on Home, for who asks for it:** a switch in Settings, off by default. One tap opens that page.
- **The end of setup says how the website filter is:** off, on, not checked yet, or in need of a look. "On" needs a real check. Its button opens
  the Protection page and starts nothing.

### The features Ruwano already has, next to other apps (2026-12-23)
Eleven changes chosen by the owner after a comparison with 26 apps and a council of three reviewers. Not tried on a phone.
- **Help on the "not available" page with a Guardian too:** a "Just for today" button, at a hidden, closed or paused app and at
  a closed link. Nothing on that page speaks of an urge, since a child may be holding the phone.
- **Fixed: "Just for today" from the quick settings could take the place of the last setup page,** and with it the uninstall
  protection step that a Guardian's setup needs. The request now waits until that page is left.
- **Your own note comes before the reason** on the "not available" page, in larger type. A guardian's note stays after it.
- **A setback in plain words:** "I stopped in time", "I went back, and I want to go on", "Start over". What each does to the count
  is unchanged.
- **One violet button on Just for today:** Call is now a quiet button like WhatsApp.
- **Help opens one answer at a time.** The hard moment is open from the start.
- **Bedtime's hours show an arrow,** so they look like something to tap.
- **The language is chosen on the first page of setup.**
- **Protection starts with what works now and one next step.** Only what was checked is named, and there is no score.
- **The screen cover has a page of its own,** opened from Protection. Whom it covers comes first.
- **The day counter:** the count, then all the days so far, then "Next stop: 30 days".
- "App watcher" is now called "App guard", and "Make it real" is "Add a Guardian".
- **From the review of these changes:** the summary says what is on and not checked yet, sees an App guard that Android stopped
  and a filter with no app to filter. A paused app tapped on Home offers "Just for today" too. "Set as Home app" no longer
  closes Protection and asks for the PIN again.

### Ideas from other apps: the day counter (2026-12-23)
From the store pictures of 26 other apps (`docs/research/support-apps-2026-12.md`). Not tried on a phone.
- **The counter says what comes next:** "11 days to go until 30 days."
- **A setback does not take the days away:** under the count stand all the days counted so far. Only their sum is kept, not
  when a run ended or how many there were.

### Last look before this version goes up (council and code review, 2026-12-23)
Three reviewers and a code review read every change since 0.6.14. No crash and no lost data were found. Seven faults were, and
are fixed. 1043 unit tests, 0 failed, 40 screenshot tests skipped; detekt, ktlint and lint pass.
On the owner's phone (Android 9) this version was installed twice: the filter came back by itself each time, and the covers
follow a scroll as before (women open 7.3% of the time, two recordings). The other fixes were not seen on a phone.
- **Fixed: another VPN taking over at the moment the filter's app list changed could leave browsers without internet.** A stop
  and a change of the list now wait for each other.
- **The filter no longer waits for the list of its apps when it starts.** It waited until the names of all apps were read. It
  now opens with the list of the last time, kept on the phone only, and brings it up to date right after. After an install
  it was up 0.6 s (no list kept yet) and 0.7 s (with the list) after Ruwano's process started: no gain was seen there. A
  restart of the phone, where the names are read cold, was not measured.
- **Fixed: a web page could stay open under the words "links are closed"** when the first page handed on to a second one.
- **Fixed: the covers could stop following a scroll exactly after the cover helper was turned off and on,** until the next restart.
- **Fixed: the approved list gave the note "it may open empty" to the wrong apps.** It asks for the apps that the filter really
  works in.
- **"Quiet notifications" says what really happens:** messages of an app paused for longer than a day are removed, and ending a
  pause early does not bring its messages back sooner.

### Screen cover in a scroll: faces open for less time (2026-12-23)
Measured on the owner's phone (Android 9) with a picture of labelled people and the same swipes each time. The women the model
knows were open for 15.0% of the time they were on the screen before, and for about 8% now (14 recordings). On a page that
stands still: 8.2 s in a recording before, about 2 s now. How it was measured, and what is left, is in `KNOWN_ISSUES.md`. 1035 unit tests, 0 failed, 40 screenshot
tests skipped; detekt, ktlint and lint pass.
- **All covers are drawn in one clear window** while the Settings guard or the cover helper runs. Android took 0.2-0.3 s to
  place eight separate ones, and the faces were open for that long.
- **Fixed: the cover stood still for 0.3-0.7 s on a page that kept moving.** It waited for a frame newer than the newest one.
- **Fixed: a move that nothing could measure was searched for 0.2 s each time.** It gives up after 0.1 s unless it has found one.
- **Fixed: one row of cards was taken for the next** when they look alike. The photos of the faces themselves are asked first.
- **Fixed: a face stayed open for 2-3 s on a page that stood still,** until the page moved again. Covers that had come down were
  still counted as being in the picture.

### Do the features do what they say? (council, 2026-12-23)
Three reviewers read the whole app and a benchmark of 20 others: does each feature really work, what is missing, and one who
argued against the design. Each finding below was checked in the code first. 1021 unit tests, 0 failed, 40 screenshot
tests skipped; detekt, ktlint and lint pass. The changed pages were looked at as pictures drawn on the laptop, some in both
languages. What still needs a phone is in `KNOWN_ISSUES.md`.
- **Fixed: a break of 30 minutes could last for years.** After a flat battery some phones start with an old date. Ruwano's guarded
  time went back with it, and a break, a pause or a wait that was running froze there, with every app closed. Now it goes on
  from where it was.
- **Fixed: a daily limit that never ran out.** Without Android's usage access Ruwano cannot count the time, and nothing said so.
  The limit's own page says it now and opens the permission.
- **Fixed: "every app closes" was not true without Settings guard or the app watcher:** an app opened from recent apps stayed open
  in a break, at bedtime, paused or hidden. Those pages now say so where you set them.
- **Fixed: no warning before the time was up** when only Settings guard was on. The app closed in the middle of use.
- **Fixed: the filter said "Running" while browsers could open nothing,** because the network does not let it reach its service.
- **Fixed: Telegram, X, Reddit and the like stayed missing after protection was turned off.** So did their notifications.
- **Fixed: a tap that did nothing:** the clock, the date or the trusted person's WhatsApp, when that app is not available. The
  page that says why opens now.
- **Fixed: messages of a paused app, or one out of time, were lost** with "Quiet notifications" on. They come back when
  the pause or the day is over. Removed as before: those of hidden and closed apps, and of an app paused for longer than a day.
- **The filter went off with a Guardian: one tap turns it on again,** without the PIN, from the page that says apps are closed.
  When Private DNS goes around it, the page says that instead.
- **From a closed app's page the PIN leads to that app** in the approved list, not to the top of a long list.
- **A search for a closed app says that it is closed** and why. Telegram gave "No apps found".
- **The approved list says when an app would open empty** because the filter closes its sites with a Guardian (Pinterest, for one).
- **"You cannot end it early" is gone from the trial,** where a break ends in one tap.
- **Help is easier to find:** Settings says "Help now" beside "Just for today", the tutorial names it, and the first answer
  in Help tells how to have it in the phone's quick settings. Android 13 and later add the button on a tap.
- Clearer Arabic for "Guardian unlock" and for the setup step before the PIN.
- **The women and men model stays as it is.** Training it further, for portraits cut at the hair, made no difference larger than
  chance (`tools/face-judge/README.md`).

### Women and men told apart (2026-12-23)
Measured on the owner's phone (Infinix X650C) with labelled faces the model was not trained on, put on pages of 360 x 800: of the same
411 people over ten, 95 in 100 were told right, 89 before; with the larger model that came later the same day, 94 in 100 of 750 others. How, and what is not measured: `tools/face-judge/README.md`.
996 unit tests, 0 failed, 29 screenshot tests skipped; detekt, ktlint and lint pass. "Women" was tried live on that phone in
two apps. In DPC, which shows men only, they are open on a page that stands still, on posters with small faces too. In Files,
on a picture of 28 labelled people, women are covered and men open once judged, except those the model is wrong about. After
a scroll a new face is covered for about half a second until it is judged; the longest was 1.6 s. Not tried live: "Men", and
changing the choice while covers are up.
- **Fixed: a photo cut off by the edge of the screen stayed half open** when a scroll brought the rest of it. Its cover now
  takes in the rest as soon as a frame shows it.
- **Fixed: the cover of a small photo or a round profile picture took in the names and pictures around it,** 4 to 18 times
  its size. It is about as large as the picture now (measured on 200 pictures on test pages).
- **Fixed: one doubtful "body" could cover four photos** for as long as the page stood, when one of them had a cover.
- **Fixed: a woman could come open for two seconds after a scroll** when her cover had lost its answer. A face found on a
  moving page is now cut out and judged unless it is recognised by its look, and no cover comes down while a long look runs.
- **Covers keep up better after a fast swipe:** a search for the page's move that failed is not repeated on every frame,
  and it stops after 0.2 seconds instead of 0.3. In 89 searches on the phone, none that took longer found every cover's place.
- **Fixed: covers came down for up to a second on a page that had stopped moving.** Some apps draw their photos sharper
  once a scroll ends. Every part of the screen changed a little, and Ruwano took it for another page. It now also checks
  whether the edges on the page are where they were. On the owner's phone this moment came four times in one recording and
  the covers stayed. The time women are open after a swipe did not get measurably shorter with these two changes: see
  `KNOWN_ISSUES.md`.
- **Fixed: with Women chosen, men stayed covered after a scroll** for as long as the page stood. The answer about a face
  could only be used once the face was seen again, and its own cover hid it. Now the answer goes with the face and its cover.
- **Fixed: faces were cut out of the wrong picture in a scroll,** the newest one instead of the one they were found in. Half
  a face was judged, and a man came out as a woman.
- **A face that was judged is known again in a scroll** by how it looks, so its cover does not come and go. Another person
  passes for it about once in a thousand (30,000 pairs of a man and a woman).
- **A body follows its face** when the face is clear, and is not judged by itself: 0.4 to 0.8 s less on that phone.
- **Faces no longer wait for the check for explicit pictures** to finish.
- **Fixed: another choice of people** also counts for the covers that are up.
- **Fixed: the face was cut out too wide** before it was judged, so it came out smaller than the model knows.
- **New: a face the model is unsure of gets a second look** by the larger model before anything is decided. It stays covered
  until then.
- **A new larger model in the place of CLIP,** trained for this one question: TinyCLIP (Microsoft, MIT), trained further on FairFace
  and Open Images. It answers for people whose face does not show and for faces the small model is unsure of. On the same
  pictures, none of which it learned from: 87 in 100 people told right (83 before), 91.5 in 100 faces in ordinary photos
  (90.3 before). On faces cut off at the hair it is not better: 94.3 on the phone's test pages, 94.9 with CLIP.
  One answer takes 0.17 s on that phone by itself (0.44 before), about 0.27 s while the cover runs (0.49 before).
- **More people without a clear face are covered:** at "High" 88 in 100 of the chosen ones (70 before), and 13 in 100 of the others by
  mistake (9 before).
- **Fixed: one cover over three profile pictures.** A photo whose end is not seen now stops where the next photo begins. In a
  list, the cover of a woman under a see-through bar took in the man below her and half of the next one, and stayed.
- **The app is about 50 MB smaller** (release APK 102 MB): the new model has 45 MB, CLIP had 94.
- **Fixed: "Highest" did almost the same as "High".** It now covers more of the chosen people (95 women in 100 against 91)
  and more of the others by mistake (9 or 10 men in 100 against 4 or 5).
- **Faces are judged before bodies,** so a face no longer waits for every body found before it.
- **A cover that is up no longer comes and goes** when the answer wavers around the bar.

Pages:
- **Cover options say what is chosen** while closed ("Women · Faces and people · Pixelate"). They sit
  right under "Apps to cover", above the reminder and the cover helper.
- **Which people:** says that the phone guesses and can be wrong, that children are not covered with Women or Men, and that
  everyone is covered until it has guessed. **Detection sensitivity** says which mistake it trades for which.
- **Links inside apps:** the finer points are folded under "More about this", so the apps show at once.

### Council review of the whole branch (2026-12-23)
Four reviewers read the branch, each from another side: privacy and policy, the filter and links, the correctness of the
cover, and one who argued against its design. Each finding was checked in the code before it was fixed. 962 unit tests, 0
failed, 19 screenshot tests skipped; detekt, ktlint and lint pass. The cover was tried on one phone (Infinix X650C, Android 9)
in one app (DPC): in both runs every whole photo was covered once the page stood still, with the names, buttons and search
field free. A profile opened right after a scroll had its photo covered in full. The fixes to the filter, the links and the
notices have not been tried on a phone.

Cover:
- **Fixed: a feed of one column.** Two photos of the same height by chance no longer decide the height of the next one,
  which could move its cover off the face. Heights are learnt only where photos stand side by side, and only when three
  quarters of them agree.
- **Fixed: a face cut open by a bar that is gone.** When the title bar of an app hides, or another page opens right after a
  scroll, Ruwano still cut covers where the bar had been. A face that was found is now always covered in full.
- **Fixed: two people in one picture.** The cover of one of them no longer goes because the other one has a cover.
- **Fixed: Women or Men only.** A cover that the page had confirmed no longer turns into a guess at the next step.
- **Fixed: a face half open after a scroll** was left out of the very look that should have covered it.
- **Fixed: two covers over one photo** could both stay for as long as the page stood. The one found last stays now.
- **Fixed: covers that jumped off a page** that had stopped suddenly.
- **Fixed on Android 14 and later:** two looks that differed a little no longer take turns without end on a still page.
- **Fixed: black pages.** An edge of a photo that was not seen no longer counts as seen in a black dark theme.

Filter and links:
- **Fixed: social apps lost their sites while the phone was locked,** and messages with them, when their links are closed.
- **Fixed: a browser installed a moment ago** joins the filter at once.
- **Fixed: screens that show photos or files** and have "Browser" in their name are no longer closed as web pages.
- **Changed: "Apps it filters" says so** when no app is chosen and the filter does nothing.
- **Changed: closing links inside apps explains itself first** and starts only after Continue, also for people who already
  had the Settings guard on.
- **Changed: notices and store answers** now name everything the guard, the cover and the filter do.

### Faster face finding and a second review of the cover (2026-12-23)
The cover code was reviewed once more; nine faults were fixed, then four more that the phone runs showed. 957 unit tests, 0
failed, 19 screenshot tests skipped; detekt, ktlint and lint pass. Tried on one phone (Infinix X650C, Android 9) in one app
(DPC), with the same swipes. In the two runs of this version every whole photo with a face was covered once the page
stood still. What stayed open was a strip of a photo cut off by the search field or the tabs, once with the lower half of a
face in it. After the very first scroll one cover lay over the search field. What is left is in `KNOWN_ISSUES.md`.
- **Faster: finding faces.** The face model now uses 8-bit numbers (the same YuNet from OpenCV Zoo, no new library). On the
  phone a quick look takes 109 ms instead of about 300, and finds as many faces: on 630 real faces 12 to 70 pixels wide both
  found the same share within 1 point, with 2 false finds instead of 3. In the app a quick look takes 106 to 177 ms, before
  230 to 340. Finding whole people is as slow as it was (about 1 second), so the page settles only a little sooner.
- **Fixed: covers 28 to 49 pixels beside their faces after a scroll.** Covers that hide most of the page made its last bit
  of scrolling look like none, and Ruwano did not believe the app's report of it.
- **Fixed: a cover over a name and a button that stayed there.** Two covers part of a photo apart are no longer both taken
  for right; the next look decides.
- **Fixed: faces open for half a second more after a cover was moved.** The look that was running is kept; only what it
  found on the moved photos is left out.
- **Fixed: photos cut off by the search field or the tabs** are no longer taken for whole ones, which moved covers off
  the face.
- **Fixed: sizes learnt from other photos.** One photo seen twice no longer makes a rule, a tall photo is not cut to its
  neighbours' height, and a small picture does not get the width of a wide one.
- **Fixed: whole people.** Their cover no longer goes when only their face is found, or when the photo's cover is cut back
  beside a face that gets none.
- **Fixed: apps that do not report scrolls.** A face found while such a page moves is checked again when it stops, and
  covers that followed a sideways swipe stay up.
- **Fixed: a title bar that is gone** no longer cuts covers at the top of the next page.

### Last audit of the cover (2026-12-23)
All of the new cover code was read again and tried on the phone after each fix, with the same swipes in DPC (Infinix X650C,
Android 9). Runs of the version below still showed covers over the search field, covers over names and buttons, and once
part of an open face. 947 unit tests, 0 failed, 19 screenshot tests skipped; detekt, ktlint and lint pass. In the last two
recordings every face was covered at each of the six stops, and the search field, the tabs, the names and the buttons were
free. What is left is in `KNOWN_ISSUES.md`.
- **Fixed: the cause of most wrong covers.** On a slow phone a picture taken during a scroll still shows the covers at their
  old places. Ruwano took those for part of a photo or for a page that changed. It now leaves out every place where the
  picture may still show a cover, and checks the covers only on a picture that shows them where they are.
- **Fixed: a cover that was moved wrongly stayed there.** A cover that had to move is checked once more after it.
- **Fixed: the search field covered again after a fast swipe.** One late picture no longer makes Ruwano forget which rows of
  an app stay while its page scrolls.
- **Fixed: covers longer or shorter than their photo.** Photos on a page are mostly equally high: a cover whose photo was
  partly hidden takes the height of the others.
- **Fixed: a cover for a person inside a photo that is covered already** stuck out over the name below.
- **Fixed: covers that a thin light rim around a photo took down** after a small swipe.

### Covers all over the page after a scroll (2026-12-22)
The owner saw it on the phone after the review below had said the covers were right. They were not: recordings of the same
three swipes in DPC (Infinix X650C, Android 9) showed covers 20 to 75 pixels beside their faces, over names, buttons, the
search field and the tabs. 929 unit tests, 0 failed, 19 screenshot tests skipped; detekt, ktlint and lint pass. In the last
two recordings every face was covered once the page stood still, and the search field and the tabs stayed free. What is left
is in `KNOWN_ISSUES.md`.
- **Fixed: covers beside their faces.** A face found while the page moves was placed by a guess, and stayed wrong. The place
  is now put right when the app reports it, and once more against the edges of the photo when the page stands still.
- **Fixed: covers over the search field and the tabs.** Ruwano learns which rows of an app stay while its page scrolls and
  cuts the covers there, also when a cover already lies on them.
- **Fixed: covers twice as tall as the photo.** The search for a photo's edge ran on into the next card on light photos, on
  photos partly under another cover, and when the head touches the top of its photo.
- **Fixed: two covers for one face** after a fast scroll. The one whose place was a guess goes.
- **Fixed: covered faces showed for about 0.2 seconds when a new face was found.** Every cover moved on to another window.
  Each cover now keeps its own.
- **Fixed: the first scroll of a list** left the covers behind, as the app's first report says no distance.

### Review of the whole round before the merge (2026-12-22)
Every change since 0.6.14 was read again and twelve faults were fixed, each rule with a unit test where it has no Android
in it. 903 unit tests, 0 failed, 19 screenshot tests skipped; detekt, ktlint and lint pass. On the owner's phone (Infinix
X650C, Android 9) the three swipes in DPC were recorded five times. The first three showed a fault of this review's own (a
scroll could lose its first 50 pixels) and one from before; both are fixed. This note first said that the covers
rested on their faces in the last two recordings; that was wrong (see the section above). The other fixes were not tried on a phone (see `KNOWN_ISSUES.md`).
- **Cover, moving video:** small faces and whole people are looked for again at the latest after twelve quick looks. Covers
  that moved all the time used to put that look off for good.
- **Cover, scrolling:** a page opened right after a scroll is seen as a new page within half a second; a swipe to the side
  is no longer taken for a page that stood still; a scroll of a sheet over the page is not added to the page's next scroll;
  covers no longer end 45 pixels beside their faces when the pixels and the app disagree;
  a move of one pixel back is no longer read as a jump; the first scroll after turning the cover on starts fresh.
- **Cover, other:** a look that failed (a phone short of memory) no longer counts as "nobody there"; places of covers that
  were never drawn are watched again.
- **Links inside apps:** a browser tab left open with Home is closed when its app is opened again. Facebook and similar
  sites no longer open from the phone's memory of another app's lookup: while any app has its links closed, those answers
  are kept for 5 seconds.
- **Apps it filters:** a tick made while the app list loads no longer drops the suggested apps.
- **Notices:** the cover helper's notices name all the numbers it uses, in both languages.

### The covers follow a scroll (2026-12-22)
Phone test of the cover on the owner's phone (Infinix X650C, Android 9) in DPC. 886 unit tests, 0 failed, 19 screenshot
tests skipped; detekt, ktlint and lint pass. The same three swipes were recorded before and after: faces were open for
about 3.5 to 4 seconds after a swipe, now mostly for about 1 second or less. What is left is in `KNOWN_ISSUES.md`.
- **Fixed: covers did not follow a scroll in Flutter apps.** They report where the list is, not how far it moved, and
  Ruwano read that as a move of 1 pixel. The move is now the difference between two places.
- **Fixed: nothing was covered for up to 3.4 seconds** while Ruwano searched for where the covers belong. The search now
  stops at its limit of 0.3 seconds.
- **Fixed: covers stood still while the page scrolled** when they hid most of it. Ruwano now goes by the app's own word
  then, makes up for reports that come late, and forgets in time where old covers were.
- **Fixed: covers slid to their place** instead of being there. Android's move animation is off for them.
- **Faster:** a long look at a page that has scrolled on ends early, and a quick look at the new page starts.
- Checked on still pictures: all six faces on the page were covered, the first about 3 seconds after turning on.
- The privacy policy and the Play answers say that the cover helper also uses where a list is and how long it is.

### The cover sees under itself on Android 14 and later (2026-12-22)
Owner's user test: everyone complained about the cover. Fifteen open-source apps with the same feature were compared at
code level (`docs/research/screen-cover-competitors.md`). Built, unit tests and static checks pass; not on a device.
- **The cause:** a shared screen shows Ruwano's own covers, so a covered face was not found again. Covers stayed over
  nothing, or came down over a face to look.
- **Android 14 and later:** with the cover helper on, Ruwano looks at a picture of the app without the covers. A cover
  stays while its face is there and goes when it is gone. A secure screen stays covered without the moment it showed
  every 30 seconds. The picture is looked at in memory and dropped.
- **Android 12 and later:** the cover helper also draws the covers, so they hide fully. Before, without the Settings
  guard, Android drew them at 80% and a face showed faintly. The cover settings now say so.
- **Every version:** a film that fills the screen and moves all the time is covered. Before, each frame threw away the
  look that was running, so on a slower phone nobody in it was covered.
- **"Exact scroll tracking" is now "Cover helper"**, with new notices. People who already use it are asked once more
  before it takes any picture.

### Phone test of the filter and of links inside apps (2026-12-22)
Owner's phone (Infinix X650C, Android 9), with the DPC app from the user test. 866 unit tests, 0 failed, 19 screenshot
tests skipped; detekt, ktlint and lint pass.
- **Fixed: the filter worked in every app on a phone without a browser.** "No browser" was taken for "Android did not
  answer". Checked on the phone: Android lists only the chosen apps, Play Store and Ruwano for the filter.
- **Fixed: DPC's links stayed open.** DPC draws web pages inside its own screen, with no screen name to go by. Now the
  filter closes Facebook, Instagram, LinkedIn, X, TikTok and similar sites while a chosen app is in front, and the
  Settings guard goes back when a web page in it is touched. Checked: a LinkedIn link did not load, and the first touch
  went back to the event with "Links are closed inside DPC". DPC's own event page opened and closed on the first touch.
- The notices, the privacy page and the Play answers say that the guard also uses the kind of the part in use.

### The filter works in chosen apps; links inside apps can close (2026-12-22)
Owner's user test. Built, unit tests and static checks pass; the phone test is above.
- **Website filter:** it works in every browser and in the apps chosen under "Apps it filters", no longer in every app.
  Until someone chooses, these are the browsers, Google's search and the apps the screen cover suggests. This also
  changes phones that already run the filter. A new browser joins by itself. The filter does not stop while the list
  changes. It is ready before an app opens, so no first second goes unfiltered; the key icon stays while it is on.
- **Links inside apps:** new under "Also close", off until apps are chosen. When a chosen app opens a link in a browser
  tab or in its own web page screen, the Settings guard goes back to the app and says why. It needs the Settings guard
  and reads screen names only. The chosen apps are in the filter too.
- The notices, the privacy page and the Play answers say what the filter covers and that the guard can go back.

### Small UX touches from Pencil and Paper's articles (2026-12-19)
Owner's pick of three ideas (empty states; user control and freedom). Not built with Gradle, not on a device.
- **App list:** a search that finds nothing offers "Clear search" under "No apps found".
- **Home favorites:** taking an app off favorites shows "Removed from favorites" with Undo for a few seconds; Undo puts
  it back in its old place.
- **Journal:** with no entries yet, a line says what the journal is for and that it stays on the phone, encrypted.

### Screens the cover cannot see are covered whole (2026-12-19)
- **Secure screens:** an app can mark a screen secure, and Android then shows it to the screen cover as pure black.
  WhatsApp does this for profile photos (opened from a chat or from the chat list) and for the contact page, so the
  cover found no face there and the photo stayed open (owner's phone test, 2026-12-19). Now a screen that stays black
  for 0.15 s in an app the cover works in is covered whole, in plain gray, with a line that says why. The cover comes
  down when another screen comes to the front (going back), when the app reports a scroll, and after 30 seconds
  (10 without Usage access) to look again; it goes up again at once if the screen is still black. Black-theme pages still show text, so they are not covered. On the owner's phone
  (2026-12-19): up 0.4 s after a WhatsApp profile photo opened, down 0.5 s after going back.
- **Cover follow:** following covers on a frame that cannot be seen is skipped, and following stops after 0.3 s on one
  frame. On a black frame each search had tried every pinch size: two covers held the capture loop for 4 s, so the
  whole cover went up 5 s late (owner's phone, 2026-12-19).

### Faster face finding (2026-12-19)
- **Face detector:** ran on XNNPACK, the engine in ONNX Runtime tuned for phone processors. Measured on a phone on
  2026-12-23, the 8-bit model on the plain engine is about three times as fast, so XNNPACK is out again (see the top).

### Agent skills, round 11 (2026-12-19)
Skills: aldefy compose-expert (production crash playbook, deprecated patterns), skydoves compose-performance-skills.
Most of what they check was already in place (list keys, lifecycle-aware collection, R8). Not built with Gradle, not on
a device.
- **Journal:** a damaged journal file with one entry id on two lines no longer crashes the journal page each time it
  opens; the first line is kept.

### Photo cover follows a pinch (2026-12-19)
- **Zoom:** a cover over a photo that is zoomed in or out now grows or shrinks and moves with the face. Before, it
  stayed at its old place and size until the next look, and faces showed for 5 to 19 seconds (owner's phone test,
  2026-12-18). Not built with Gradle, not on a device.
- **Full-screen photo:** covers that hide the whole page no longer come down for a recheck after 10 seconds when the
  app reported no scroll meanwhile; they stay up to a minute. The recheck showed the face until the next look, and the
  cover seemed to stop by itself (owner's phone test, 2026-12-18). Android 9 and newer, with the scroll helper on.

### Close-out before the final build (2026-12-18)
The open items from the skills sweep, settled where it was safe without a phone. Not built with Gradle, not on a device.
- **Time-limit warning:** each app has its own notice, so a second app's warning no longer replaces the first one's.
- **Closed-app curtain:** remembers what it is up for while it stays up, so a curtain that went up for a closed app and
  stayed while a daily limit ran out comes down once the limit no longer applies.
- **PIN pad:** Enter on a hardware keyboard presses OK (or Next in setup), with the same rules as the button.

### Agent skills sweep, round 10 (2026-12-18)
Skills: ux-audit and council, on what round 9's audit left. No existing copy reworded. Not built with Gradle, not on a device.
- **Personal note:** Remove asks first, like removing a journal voice note (a removed note cannot be brought back).
- **App menu:** the pause lengths have a Back button to the rest of the menu, in the normal and the Guardian menu.
- **Trusted person:** a contact that cannot be read now says so instead of nothing happening.
- **Silent buttons:** Help's App info and Notifications, and Protection's battery and notification steps, say when the
  phone has no such page.
- **Empty lists:** the screen cover's app list says "Loading apps…" or "No apps found" instead of an empty page; the
  journal's loading mark is named for TalkBack.

### Agent skills sweep, round 9 (2026-12-18)
Skills: ux-audit (Nielsen's heuristics), uxui-principles, ux-persuasion-engineer (its guardrails only), better-accessibility,
and council for two choices. No existing copy reworded, no wait or gate touched. Not built with Gradle, not on a device.
- **Says what happened:** a calm line when a call or another app stops a voice recording (what was said is kept); a
  short "Your new PIN is saved." after Change PIN; a thin progress bar while the PIN prompt checks the PIN.
- **Loading:** the screen cover's app list and a slow journal read show a loading mark instead of an empty area.
- **Time-limit warning:** the day is no longer marked as warned while Ruwano's notifications are off, so turning them
  on again while the limit is still close still gives that day's warning.
- **Large font:** the breathing dialog scrolls, so its last line is not cut off at 200% or in landscape.
- **Toasts:** the new-app note in Guardian mode and "no clock or calendar app" stay long enough to read.

### Agent skills sweep, round 8 (2026-12-18)
Skills: android-ninja notifications, permissions and media; krutikjain kotlin-core and compose-foundations; Chris Banes
compose-focus-navigation. Not built with Gradle, not on a device.
- **Voice notes:** music in another app pauses while recording instead of playing into the note; a call or another app
  taking the sound stops the recording like Stop, and what was said is kept. A note that fails while playing now says so
  and plays again on the next tap (it could crash before).
- **Protection status:** a new line says when Ruwano's notifications are off, so it cannot say when protection stops,
  with a step that opens Android's notification page for Ruwano. It only informs and never changes the status.
- **PIN pad:** digits and Backspace from a hardware keyboard or a remote type into the pad, through the same path as a
  tap (nothing while the pad is locked).
- **Home date:** a 48dp tap target (it was about 28dp); nothing on Home moves.
- **Guardian wait:** a damaged saved file can no longer read back a Guardian wait, or a running one, shorter than 48 hours.

### Agent skills sweep, round 7 (2026-12-18)
Skills: android-ninja performance and coroutines, krutikjain state-management and concurrency, council for the
Protection save race. Not built with Gradle, not on a device.
- **Protection stays locked after Home.** Pressing Home while a save, a wrong-PIN check or a PIN for an Android screen
  was still running could open Protection again by itself, still unlocked, or leave the screen pass and the session
  PIN behind. Whether the person left is now read in the same step that sets the page.
- **An Android screen asked for with the PIN** no longer opens by itself on the next visit after Home.
- **Personal note:** two quick saves are written one at a time, so the page shows the note that is on the phone.
- **Battery and memory:** the filter's eight lookup threads end after 30 idle seconds instead of staying all night; the
  screen cover lets go of its spare frame pictures while the screen is off; a finished filter no longer stays in
  memory through its notification callback.

### Agent skills sweep, round 6 (2026-12-18)
Skills: android-ninja accessibility, i18n, theming and navigation; krutikjain testing-unit, mobile-frontend-design and
navigation-deeplinks; Chris Banes compose-ui-testing-patterns (ideas only). Not built with Gradle, not on a device.
- **Daily limits:** an app in front at midnight was counted twice in split screen or after a restart, so it closed early.
  Fixed in `TimeLimits`, with tests that fail without the fix.
- **Back:** the on-screen arrow and the system Back now take the same way back on every launcher page. Before, after
  Privacy, Help, Hidden apps or Just for today, the first system Back on Settings did nothing.
- **Ready page:** its back arrow shows disabled while a required step is not done (it did nothing but looked active).
- **TalkBack:** repeated Cancel and Keep it on buttons say which app or wait they are for; missing headings marked; a
  segmented choice on two rows is one radio group; break lengths are read as words; a voice-only journal entry says
  "Voice note" once.
- **Arabic:** a trusted contact saved with no name keeps its number in order.
- **Design tokens:** Protection's list rows use the shared card inset (they were 2dp off); Privacy uses the theme's type
  roles (its headings are now bold, 1sp larger).
- **Tests:** 128 new edge-case tests for the DNS and IP wire code, app prefs, days and clocks, the lock codec and the
  screen cover rules (722 core tests).

### Agent skills sweep, round 5 (2026-12-18)
New skills: Chris Banes' Compose and Kotlin skills, android-ninja graphics and security, krutikjain security and state,
and the council skill for the Blur decision. Not built with Gradle and not verified on a device.
- **Blur cover no longer smears.** The screen capture includes Ruwano's own covers, so each change elsewhere on the
  screen cut a new picture of the cover itself and blurred it again, until it turned into a flat, darker smear. A cover
  that stays, or moves with its face, now keeps its picture (council; `core/CoverPicture.reusable`, unit-tested).
- **Pixel and Blur pictures average every pixel.** Each small pixel is the average of all the frame pixels it stands for,
  so the picture no longer shimmers while the page moves and one bright pixel can no longer fill a block. The blur
  rounds instead of cutting down, so it no longer darkens (android-graphics). Pixel blocks look a little softer.
- **Crash guards on background threads:** the filter's lookup pool after a stop, the periodic checkpoint (which also
  no longer skips the 15-minute health check when a checkpoint fails) and the usage refresh (kotlin-concurrency-and-flow).
- **Support tile** no longer shares its pending intent with the Protection tile (android-security-best-practices).
- **Quiet notifications** log a failing check instead of hiding it (no app names in the log).
- **Trusted contact picker** no longer opens by itself when a break starts or ends on Just for today; the wrong-PIN buzz
  no longer repeats after a rotation (compose-state-and-effects).
- **App-name search fields** on Approved apps and Apps to cover skip autocorrect and close the keyboard on Search.

### Agent skills sweep (2026-12-17)
Advice from agent skills listed on skills.sh, applied to the code. Not verified on a device.
- **Cover pictures off the main thread.** Pixel and blur covers are cut, scaled and blurred on the capture loop, so a
  draw no longer makes Home wait (anr-audit-and-fix; closes the open item in `KNOWN_ISSUES.md`).
- **Emergency call opens only the phone's own emergency screen.** Another app could claim that action before; the keypad
  is still the fallback (android-intent-security).
- **TalkBack:** radio groups are announced as groups, app rows say "button", Protection feature cards are one heading
  with their state, the paused-app cover no longer reads as one unnamed button, and save and error lines are read out
  when they appear (android-accessibility).
- **Wide screens:** the "Not available" page and the paused cover keep the reading width (adaptive).
- **Smoother screens:** lists set content types, the cover-apps picker and Home's clock stop recomputing on every
  frame, Home's glow is drawn from a cache, and the page bar no longer recomposes on every fade frame
  (jetpack-compose-performance, compose-performance-audit).
- **Play policy:** the Settings Guard disclosure names every screen it covers (Users, Reset options), and the store
  answers and privacy policy match the code (play-policy-insights). Keep rules are explained (r8-analyzer).
- **More unit tests** for LockEngine, FrictionPolicy, AccessPolicy, ProtectionHealth, pending screens, breaks and
  pauses, bedtime, Arabic search, PIN hashes and clocks (testing-setup).
- **Explicit-image check is safer:** the model is read on the thread that loads and closes it, so a closed model never
  runs, and the CLIP model no longer leaks when its text file fails to load (litert-runtime). The protection state
  loads on the I/O thread pool (kotlin-coroutines).
- **Arabic and RTL:** four lines built by joining translated parts now use one format string each, and a long state
  label on Protection ends in "…" instead of being cut (i18n-localization, localization-design).
- **Copy fixes:** two Arabic lines that said "you don't have to see it" now say "you should not see it", the journal
  has one Arabic name, one colloquial Arabic line is now standard Arabic, and English spelling and quote marks are
  consistent (ux-writing).
- **Small fixes from a third round:** WhatsApp to the trusted person works when the number was saved with Arabic
  digits (owasp-mobile-top-10). The breathe-first wait restarts in full if the dialog switches to another app, and
  Home's favorite rows keep their own state when one moves (jetpack-compose). A cover picture is freed at once when
  scaling it runs out of memory, and a zero screen height can't stop the scroll tracking (effective-kotlin).
- **Fourth round:** tapping the time-limit warning opens Ruwano, and each notification channel has a description in
  Android's settings (android-workmanager-notifications). Approved apps shows loading, "could not load" with Retry, and
  "no apps found" instead of a blank "0 of 0"; Apps to cover says "no apps found"; turning the phone keeps the breathing
  minute open on the Not available page (android-ui-states-validation, android-compose-state-effects). A voice note
  pauses other apps' music while it plays and pauses itself for a call (android-media-files-sharing). Home's first
  frame no longer waits on two old settings files on a normal start (android-performance-observability).

### Protection apps benchmark, mobile (2026-12-14)
- **"Hard moment? Breathe now" on Home.** A quiet link above All apps opens Just for today with the breathing minute
  already running: one tap in the hard moment.
- **Late night on the Ready page.** A line says whether bedtime covers 11 PM to 1 AM, the hardest hours for many. With
  bedtime off, "Turn on" asks to check the hours, then saves them.
- **Quick picks on Approved apps.** Calls and messages, Study, and Banks and payments approve a group in one step,
  after a list of the apps to confirm. Only apps on the phone; sharing apps are never in a pick.
- **A breath before chosen apps.** Long-press an app, "Breathe before it opens": tapping it in Ruwano waits 5 seconds
  (15 from 11 PM to 1 AM) before Open. It closes nothing.
- **Since you last looked.** Guardian: Protection's Activity row and page say how many lines are new and how many need a
  look. Opening the page marks them read.

### Screen cover on and off from the same place (2026-12-13)
- **The cover button stays while the cover runs.** Before, it went away once the cover started, and the cover could not
  be turned off from it. Now it stays, filled to show the cover is on, and fades after 3 seconds; it still answers
  while faded. Touch and hold turns the cover off; a plain tap only says so, so a touch by mistake while scrolling does
  not take the cover away. Turning it off costs what the switch in settings costs: off now in the trial, the 90-minute
  wait in Self-lock, the Protection page and its PIN in Guardian mode. Once off, the button stays over a chosen app,
  ready to turn the cover on again.
- **The Quick Settings button is a switch now.** A tap while the cover runs turns it off, at the same price.
- **The protection notice has "Turn cover off"** while the cover runs: a way out if the button is out of reach.
- The button goes back on top when a cover is drawn over it.
- **Less battery while the cover rests.** On Ruwano's screens, the lock screen and apps not chosen, each tick copied a
  whole frame eight times a second for nothing; the newest frame is now only kept as Android sent it, and copied once
  when the cover looks again.
- **Low-memory phones** no longer load the large CLIP model for the women / men choice. The face judge stands in, or
  everyone is covered.

### Screen cover council review (2026-12-13)
- **Quick Settings button "Screen cover".** One tap turns the cover on with the saved choices; it never turns it off,
  so it needs no PIN. It shows "On" only while the cover really runs.
- **Help before Android's prompt.** The notice now starts with what to tap ("Start now") and why Android's message
  mentions passwords. On Android 9 and lower it also tells about the "Don't show again" box. The last line no longer
  says "this switch", which was wrong when the notice opened from the button or a notification.
- **An emptied app list no longer skips the wait.** Removing the last chosen app (from the list or the phone) and then
  choosing other apps counted as a first setup and applied at once. It now waits like every change that covers less.
- **The cover button** goes when Ruwano's Home opens and when its app or reminders are changed; a refused start leaves
  it there; TalkBack reads it as a button. The reminder sounds once.
- Guardian mode: the "Display over other apps" message says to ask the person with the PIN.

### Screen cover button (2026-12-13)
- **One tap to turn the cover on.** When a chosen app opens while the screen cover is off, a small round button shows
  over it at the right edge. A tap turns the cover on; the notice alone was easy to miss. It can be dragged up and down.
- **The "cover is off" notice no longer outlives the app.** Opening another app takes the button and the notice away, so
  it never names an app that is not in front.

### UX review (2026-12-11)
- **Cover pages.** The guardian's PIN is a small "Guardian unlock" link under the main button, in the same place on every
  cover page. The "Need this app now?" line that repeated it is gone.
- **Bedtime page.** No "Bedtime settings" link under "Rest now". At the end of the page: "Guardian unlock" with a
  guardian, nothing in Self-lock, and a small settings link in the trial so a test at the wrong hours never traps anyone.
  The day counter is read-only at night (no "Log a setback" or "Change day"). Choosing bedtime hours reads them back
  with their length before saving, and warns when saving starts bedtime at once.
- **Delay your decision** (was "Step away"). A break now closes every app like bedtime, Phone and Camera too; the
  trusted person's Call, a ringing alarm and incoming and emergency calls still pass. The break page is the bedtime
  page: the same header, the same activities, the read-only counter. Both pages show one encouraging line, a new one
  on each visit.

### Two additions to Delay your decision (2026-12-11)
- **"Your break is over."** A break that runs to its end says so once, with how long the person held on, and offers
  the journal. It waits until closed, so a phone asleep through the end still shows it.
- **No one to call.** Starting a break with no trusted person chosen says so in the confirm dialog, with "Choose
  someone now"; the person may also start anyway.

### Council review of the UX round (2026-12-11)
- **Emergency call** is a quiet link at the end of the break and bedtime pages, in every mode. Phone is closed then,
  and a phone with no screen lock has no Emergency call on its lock screen.
- **Ending a break.** The guardian ends it from Protection, behind the PIN ("Guardian unlock" on a break's pages now
  leads somewhere). The trial ends it from the break page at once. Self-lock still cannot end it early.
- **Notifications in a break or at bedtime are set aside until it ends**, not removed: a missed call or a reminder is
  there afterwards. An alarm's notice stays, but a hidden or paused app's "alarm" is still quiet, as by day.
- **An alarm app with no icon** passes a break as it passes bedtime. AlarmManager is asked only while apps are held.
- **The bedtime read-back** survives a rotation, and its Self-lock note says what is true (part of the current bedtime
  is left open) instead of "shorter". The encouraging line no longer changes on a rotation.

### Council review fixes (2026-12-09)
- **An app left open is closed when bedtime, a break or a closed gate begins.** The watcher judged only an app that came
  to the front in the last 15 seconds, so a browser left on one page stayed usable all night. The app still in front is
  now judged again on every check.
- **The filter check can say "goes around" again.** Android answers a second failed lookup of the same name from memory,
  without the reason, so a phone whose lookups went around the filter (Private DNS set to strict) never read so, and the
  Guardian gate never closed. Each try now asks a name of its own.
- **The PIN prompt.** A right PIN still being checked when Home was pressed opened Protection for whoever opened the
  prompt next. A check from an earlier visit now opens nothing, and the prompt does not open while one runs.
- **Daily limits after a restart.** An app opened today and left open when the phone died counted until now (up to six
  hours). It now counts nothing past its last report after a crash, and up to the shutdown after a normal one.
- **Shortcuts follow the app's rules.** The Home clock and date, Phone and Camera on a break, and the trusted person's
  WhatsApp opened their apps even when those were paused, hidden or not approved.
- **Guardian App info** from an app's options opened Android's page and closed it at once (its pass ended first).
- **Pickers.** On Android 10+ the Home picker, the default-app page and an app's "make me the default" dialog are
  covered in Guardian mode while Ruwano is Home; a new default phone app passed every screen during a call.
- **Bedtime and breaks** hold an installed app with no launcher icon in every mode, and the call pass at bedtime is
  given only to the phone's own call apps, not any app named "dialer".
- **Settings guard.** Settings page titles are read in the phone's language (Ruwano can have its own on Android 13+),
  and every window change is seen (Android sent only the last one within 100 ms).
- **Screen cover.** Two scroll reports at the same moment no longer move the covers off the screen.
- **Smaller fixes.** The DNS filter's reader of an earlier run ends after a quick restart, a spare network takes over
  when the one in use goes, the guarded clock saves one mark at a time, unfinished voice recordings are removed at
  start, voice notes are set aside before a new journal starts, the daily-limit notice comes once a day after a
  restart, a damaged PIN lock is never longer than the longest real one, Back from the journal list goes where the arrow
  goes, a break or bedtime closes the page and menus under it, the paused page says when the pause is over, a rotation
  in the journal editor does not delete an entry, and TalkBack no longer reads an icon's letter.
- **Search** finds apps typed with Persian ya and kaf, Arabic-Indic digits and a separate hamza mark.
- **Arabic copy.** The Settings guard description no longer says «يمنع».

### Phone test fixes (owner, 2026-12-08)
- **Face unlock works at bedtime.** The phone's face unlock (Infinix `com.transsion.faceid`, a system app with a
  launcher icon) keeps a window on the lock screen and over apps. Bedtime treated that window as the app being opened
  and covered it, so the phone could not be unlocked by face. A system app's window that is not one of its screens is
  no longer judged; its own screens, Settings and every installed app are covered as before.
- **The Journal opens at bedtime.** On Android 9 and 10 the Journal lock asks for the screen lock through Android's
  "confirm your screen lock" screen, which lives in Settings; bedtime covered it as Settings ("Settings is paused").
  That check screen now passes, for any app that asks for it; the rest of Settings stays covered.
- **The screen cover comes back without the PIN.** Android forgets the screen-sharing permission at every restart of
  the phone, and in Guardian mode the cover's switch is behind the PIN, so the child had to ask the guardian after every
  restart. Tapping the "screen cover is off" notice (or the reminder in a cover app) now shows the cover's notice and
  Android's prompt, and starts the cover with the choices already saved. It only turns the cover on; nothing there can
  change the choices or turn anything off. Without "Display over other apps" Ruwano opens as before.
- **Note card.** Save and Remove end the editing (the cursor and the keyboard go away), so "Saved" is not contradicted
  by a blinking cursor. "Saved" sits right under the text box, beside the count, instead of under Remove. The text box
  follows the note's own direction: an Arabic note starts on the right on an English page.
- **Activity page.** It sat under the status bar (the back arrow touched the clock) and had no background of its own;
  it now keeps clear of the system bars like every other page.

### Protection page fixes (owner's review on the phone, 2026-12-04)
- **Bedtime time picker.** The hour and minute digits were drawn at the Home clock's 88sp and were cut off (the minutes
  showed as one clipped "0"); they now use the 56sp step, so both digits fit. AM/PM, the dial hand and the chosen field
  are Ruwano violet instead of Material's default rose. The dialog title says "Bedtime starts at" / "Bedtime ends at".
- **Bedtime card.** The switch comes first, with a two-line description under it instead of a six-line paragraph above
  it. The Self-lock note is shorter.
- **Note card.** The text box was the card's own color and vanished; it is now a raised box. Save shows only when there
  is a change, and the character count only while typing.
- **Status: battery.** The warning is one line, and the button says what to do there: Set battery to "No restrictions"
  (it still opens app info).
- **Everywhere.** A disabled secondary button keeps its raised fill and dims only its words; before, inside a card it
  vanished and its label read as stray gray text. Text-box placeholders are muted, so an empty box never reads as filled.

### Three features from Ruwano for Windows (owner's decision, 2026-12-04)
- **A note on the "Not available" page.** Protection has a new card, "Note on the 'Not available' page": a few words,
  up to 280 characters, shown on every "Not available" page (a closed, paused or used-up app, and the Guardian's
  covered screens), in place of the rotating calm line. Written by the person it reads "You wrote"; written in Guardian
  mode (behind the PIN) it reads "A note for you" and only the guardian can change it. Saving is instant: a note closes
  nothing.
- **Activity, for the guardian.** In Guardian mode Protection has an "Activity" row (behind the PIN) with what happened
  to protection, newest first, by day: the website filter stopping while it should be on and how long it was off, the
  filter turned off on Protection, uninstall protection turned off in Android settings and back on, the app watcher
  losing a permission, the screen cover stopped outside Ruwano, a wrong PIN, "Forgot the PIN?" starting the wait,
  the wait to turn protection off started or cancelled, and the phone's date changed by 30 minutes or more. Lines that
  need a look are amber. It never records apps or sites, stays on the phone, keeps the newest 300 lines, is written
  only in Guardian mode and is emptied when Guardian mode ends. Times are on the calendar clock, so moving the date does
  not move them. The privacy policy lists it.
- **Copy report, on Help.** "Report for support" copies Ruwano's own reading of the phone (version, Android version and
  phone model, mode, home app, uninstall protection, battery, website filter, Settings guard, app watcher, screen
  cover, switches, and how many apps are approved, hidden, paused or limited) in English, so whoever helps can read it.
  No app names, no sites, no PIN, and nothing is sent.

### Bedtime (owner's request, 2026-12-04)
- **New on Protection: Bedtime.** The hours are chosen (start and end, 30 minutes to 12 hours, across midnight). Every
  night between them every app is closed, Phone, Camera and Settings too, and their notifications are quiet (calls and
  alarms never). Home becomes the Just for today page under a countdown: breathing, the trusted person (Call only), the
  day counter and the journal. "Bedtime settings" on that page leads to Protection.
- It is protection: turning it on, starting earlier or ending later applies at once. A shorter bedtime or turning it
  off is a loosening: behind the PIN in Guardian mode, the usual wait and confirmation in Self-lock, at once in the
  trial. Ending protection turns it off.
- The hours are read on the calendar clock (the phone's date without the jumps made in Android's settings), so moving
  the clock to the morning does not end it.
- The trusted person's Call opens the phone app for two minutes. The phone's own clock app stays open so a morning
  alarm can ring and be stopped. An incoming call, and the lock screen's emergency call, always work.

### Step away: no Settings, and the activities on the page (owner's review, 2026-12-04)
- During a break Settings is now held like the other apps (Ruwano could be removed from it in the middle of a break).
  Phone and Camera stay. The break page is now the Just for today page under the countdown, so breathing, the trusted
  person (Call only) and the journal are one tap away while the urge passes.

### One design for every part of Ruwano (owner's decision, 2026-12-04)
- **Android is the source of truth** for Ruwano's colors, type, buttons and words. `design/design-tokens.json`
  writes them out, with every string in English and Arabic, for Windows, the logo and the product map;
  `tools/design_tokens.py` makes it and CI checks it on every push.
- **Two colors pass WCAG AA now.** Text on the violet buttons was 4.4:1; the brand violet is one step darker
  (`#7B4BFF`, 4.5:1). Outlines of unselected choices were 2.9:1; they are a little lighter (`#636174`, 3.3:1 on the
  background, 3.0:1 on cards). Nothing else changes.

### Guardian: "Display over other apps" is covered (owner's decision, 2026-12-04)
- Taking "Display over other apps" from Ruwano stops the app watcher, and the Settings guard left that Android
  screen open. In Guardian mode it is now covered like Usage access: the list, one app's page, and the page found by
  its title from Settings search. "Allow display over other apps" on Protection, and the screen cover's switch there,
  give the guardian two minutes on it; Home or leaving Protection ends the window. The "not available" page's PIN
  button leads back to it.
- The Settings guard disclosure (English and Arabic) names the screen. The Play Accessibility declaration needs the
  same sentence.

### Clearer buttons (owner's review, 2026-12-03)
- **Support is now "Just for today"** ("لليوم فقط"): the Settings row, the page title and the Quick Settings tile.
- **One main action per card.** The day counter starts with "Start today" as the main button and "Pick a day" as a
  link under it; while counting, "Log a setback" is the button and "Change day" the link. Starting the count again
  and deleting a journal entry are confirmed like every decision dialog: the action as a button, the way out as a
  link under it.
- **Help:** "Open app info" and "Open notification settings" sit inside the answers that point to them, not as two
  equal buttons at the end of the page.
- **Cover options** opens in place, so its row shows an arrow that turns up and down (not the side arrow of a row
  that opens another page), and TalkBack says whether it is open. The group titles inside are gray like other
  section labels: violet text is only what can be tapped.

### Day counter (owner's review, 2026-12-03)
- **The count is white**, like the Step away countdown: a big violet number read as a link. Violet stays for what
  can be tapped.
- **"Best" shows only when it is longer than the current run**; "Best: 2 days" under "2 days" said nothing new.
- **What was just logged** is a gray status line with a mark, not violet text.
- **Starting the count over** is confirmed with a coral button: it removes the count, like every step that removes
  something.

### Journal (owner's review, 2026-12-03)
- **The list:** each entry's words lead in white; when it was written and the mood follow in gray, not violet (violet
  read as a link). The time is shown, with "Today" and "Yesterday", so entries of one day are told apart. "New entry"
  stays above the list instead of scrolling away, and no line is drawn under the last entry.
- **Writing:** a new entry opens with the keyboard up. Save stays above the keyboard; before, the field pushed it off
  the screen while typing. Save is filled only when there is something new to save.
- **Voice notes:** "Record your voice" under the field records up to three minutes. The note is encrypted with the
  journal's key as soon as recording stops and the plain recording is deleted; it plays from memory and never
  leaves the phone. An entry can be a voice note alone. The microphone permission is asked on the first tap of
  Record, and if it was refused for good the page points to App info. The list shows a microphone and the length
  on entries with a note. The privacy policy, the in-app privacy page and the Play answers say so.
- **Mood:** the chosen mood shows a check mark and a violet outline, not a full violet fill that competed with Save.
- **An entry opened again** is titled by when it was written, and Delete sits at the end of the entry, away from
  Save. Confirming a delete takes the place of Save.

## 0.6.14 (versionCode 22)

Includes the work of 0.6.13 below (never released on its own). Not tested on a phone yet.

### Release audit before the Play launch
Every item, with its evidence, is in `docs/RELEASE_AUDIT.md`. In short:
- **Play documents match the code.** Privacy policy, network list, Play Console answers and the go-live checklist
  name one recipient (Cloudflare for Families, for site names, while the filter is on), describe the scroll
  service and quiet notifications, and say per mode who can turn the VPN off. The removed online check is gone
  from all of them. Exact scroll tracking shows a disclosure before Android's Accessibility screen.
- **Child mode is harder to get around.** Settings screens Ruwano opens are passed only for permission steps, and
  in child mode only while Protection is open. As device owner in child mode, Ruwano also refuses installs from
  outside Play, new users and profiles, and date, time and private DNS changes. Apps not on the approved list stay
  closed, also when opened from inside another app. If Ruwano's device admin is turned off, Protection says
  when.
- **Safer stops and starts.** A stop that arrives while a service is still starting no longer ends the app. Turning
  protection off finishes each step even if one fails. A missing save no longer turns child mode into a fresh
  install. The calendar day follows time-zone changes and network time.
- **Fewer surprises.** Turning off the website filter or the guard in child mode, removing an approved app, a long
  pause, hiding an app and turning off quiet notifications each ask first. A journal draft is kept when the phone
  locks. From the trial, "Protect yourself with waits" now asks how long the wait is (24 hours, 48 hours or 7
  days) instead of keeping 48 hours in silence.
- **Quiet notifications** also quiet apps whose time is used up today, and all but the essential apps during a step away.
- **Smaller fixes:** a notification icon of its own, private notifications on the lock screen, open-source notices
  on the Privacy page, headings and button roles for TalkBack, a 16 KB page-size check in CI, and the daily
  reminder left over from older versions turns itself off.


### Cover people on screen: it follows a scroll by what Android reports, and takes in the whole picture
Measured on the owner's phone (Infinix X650C, Android 9); not yet on other phones.
- **A scroll is measured by Android's own report.** Once covers hid most of a page (a grid of photos, half of them
  covered), too little of it was left to measure the scroll from the screen's pixels: 0 of 23 scrolls in Files were
  measured, and the covers stayed behind. A new service, "Ruwano screen cover: scroll" (`CoverScrollService`), hears
  how far a list scrolled (`AccessibilityEvent.scrollDeltaY`, Android 9 and later), in the apps chosen for the cover
  and while it runs. The cover moves with it ([ScrollTimeline]): in the Play Store, 19 of 22 scrolls measured, from
  none. It reads no window content, text or pictures, and asks for no more than that. Apps whose lists do not report
  (Files' photo grid) keep the pixel measure. The service is optional: "Turn on exact scroll tracking" in the cover's
  settings opens Android's Accessibility screen, which child mode closes, for three minutes (`GuardPass.Accessibility`).
- **The photo, not only the face, is covered** ([PhotoBounds]): the frame of the picture is found from its long
  straight edges and joined to the face's box, cut back where it would take in a face that gets no cover.
- **Looks run beside the capture loop** (`LookRunner`): a look takes 0.2-2 s; the loop kept ticking at about 127 ms
  and the answers are moved by the scrolls that came meanwhile.
- **The app's own bars no longer outweigh the page** when the scroll is measured from pixels (`StaticBands`).
- Tried and dropped: a safe browser inside Ruwano (too slow, one browser only), a veil over the page while it
  scrolls, a lower bar for the pixel measure (wrong shifts stretched the covers).

### Cover people on screen: a faster, more exact face scan and judge
Measured on the owner's phone (Infinix X650C, Helio P35) and on test screens (FairFace faces of known sex pasted at
28-180 pixels on 360 x 800 screen shots the models never saw, 586 faces); not yet on real feeds. See
`tools/face-judge`.
- **The faces are found by YuNet** (OpenCV Zoo, MIT, 0.2 MB) in two looks at 1.5 times, in place of 15-20 BlazeFace
  looks at squares of the screen. Found: 95.5 of 100 faces from 28 to 180 pixels (the old scan: 95.1 with its
  scores cut at 0.5; 98.4 at the 0.2 it ran with, which also made 12.7 false faces a screen), with 0.01 false faces
  a screen. A full look is about 400 ms of detector time (two runs of 200 ms, measured outside the app) instead of
  0.8-1.5 s. A quick look at a moving screen is one look at the whole screen: 78 of 100 faces, where the old quick
  look found 65 before it dropped its doubtful faces.
- **The face is judged by a small network, not CLIP.** MobileNetV3-Large (17 MB), trained on FairFace to say woman
  or man and child or adult, on faces cut as the app cuts them and shown small, soft and on real screens. 66 ms a
  face on the phone where CLIP took 357 ms. On FairFace faces it is right 93.1 of 100 times, 91.8 at 32 pixels (CLIP
  with its layers: 86.3 at 32 pixels, 82.3 at 24); it is least sure of Black faces (87) and of children under three.
  People without a face still go to CLIP, loaded as before.
- **Women covered at equal mistakes** (test screens, the cover for women): at 6 men in 100 covered by mistake,
  70 of 100 women were covered before and 83 are now; at 10 men in 100, 80 before and 85 now.
- Not measured: real feeds, other phones, veiled faces. An 8-bit version of an earlier judge, at half the time,
  lost 4.6 points and is not used.
- A debug build brings the old scan back with a file named `engine_old` in the app's cache folder, to compare.

### Colors and type ("Nocturne")
- **The accent is violet `#C6A8FF`**, for what is chosen or tappable: links, selected cards, PIN dots. Filled
  buttons and switches use the brand violet `#7C4DFF` with white text. **Good** `#6EE7B7` appears only when a real
  check passed; **Amber** `#FFC870` and **Coral** `#FF9585` keep their meaning.
- **Deep ink background** `#09080D` with surfaces `#16151E` and `#211F2C`, from the logo's indigo; no shadows.
- **Readex Pro**, one family for Arabic and English. DESIGN.md has the full system.
- Corrected on 2026-12-04: this entry said Brand Orchid `#DAA8ED`. That colour was on `main` from 2026-11-22 until
  the Nocturne redesign (PR #41, 2026-11-27) replaced it, before 0.6.14 was versioned; 0.6.14 ships the colors
  above (`RuwanoTheme.kt`).

## 0.6.12 (versionCode 20)

### Protection
From a whole-app review council (five Opus specialists), checked against the code:
- **Cancel on Android's VPN dialog no longer turns the website filter off.** When the filter had stopped and was
  turned on again, a refusal saved it as off: in child mode that took no PIN, opened every approved app and ended
  the "filter is off" notice; in Self-lock it skipped the day's wait. A refusal now changes nothing.
- **Protection no longer reopens by itself after Home.** A PIN change, a removal start or a cancel that finished
  saving after Home was pressed (or the screen turned off) opened Protection again, unlocked.
- **The filter and the app watcher start again after Ruwano is updated.** They stayed down until Home was
  pressed or the 15-minute check ran.
- **Switching from Self-lock to protecting a child takes the person's own wait.** Child mode loosens at once
  behind a PIN, and the person sets that PIN: an instant switch let them turn off the filter, the watcher and
  their list in a weak moment, skipping the 24 hours, 48 hours or 7 days they chose. The first tap now starts that
  wait; nothing changes meanwhile, it can be called off, and when it ends the switch goes on as before
  (`GuardianSwitchWait`, tested).

### Stability
- **The home screen can no longer freeze on a language or font change.** The Latin-digit resources were made
  while holding a lock that Android's own resources lock could wait on, from the other side.
- **The website filter's answers expire on time after the phone sleeps.** The cache used a clock that stops in
  deep sleep, so overnight answers outlived their time by hours.
- **The "filter is off" alert comes once, not every five seconds.** Once swiped away (Android 14 and later) it
  came back with sound every five seconds; it now repeats at most every 30 minutes. In Self-lock mode the app
  watcher no longer restarts the filter behind the person's back, as the Settings guard already did.
- **Turning the filter on asks for notifications (Android 13 and later)**, so its "filter is off" alert can be
  seen. A phone without Android's VPN dialog no longer crashes the home screen when the filter is turned on.
- **The app watcher shows "On" only while it really runs.** It showed "On" once it was wanted and allowed,
  though Android 15 can refuse to start it from the background; it now says "Not running yet" until it runs.
- **A screen-cover model that fails to load is not tried again at every frame**, which burned the processor
  while the cover found nothing.

### Privacy
- **The online check no longer keeps a list of visited sites.** Its answers were saved by site name with the
  date, up to 2000 of them, and nothing removed them, although the privacy texts said a week and "no history".
  Open answers now stay in memory only; a site found to be adult is saved as a one-way code (SHA-256), never its
  name; names saved by earlier versions are turned into codes or dropped; and every answer is deleted when the
  website filter is turned off (`SiteList.storedKey`, tested). The privacy texts say exactly this, and that site
  names go to the filtering services the person turns on.
Found by a review council (three models) of 0.6.11, checked against the code:
- **A child can no longer turn off the device admin that stops Ruwano being uninstalled.** Android's
  "Deactivate this device admin app" screen is the same one that adds an admin, and the guard left it open so
  Ruwano could add itself. From there a child could turn the admin off, clear Ruwano's storage and start setup
  again in Self-lock. In child mode the screen is now closed while Ruwano is an admin; it stays open while it is
  not, so Ruwano can add itself (`SettingsGuard`, tested).
- **"Forgot PIN" no longer switches the Settings guard off** (owner's decision). It needs no PIN, and the guard
  stood down for the whole 48-hour wait: anyone holding the phone could start the wait, use the VPN, install and
  settings screens it covers, then tap "Keep protection on" with no trace. The guard now stays on until Finish.
  The way out still works: Finish releases the device admin itself, and the uninstall screen is never covered.
  The Settings guard disclosure says so.
- **Public DNS servers are no longer routed into the filter** (they were for a day in this version's work):
  every other packet to them was dropped without an answer, so apps that check the connection with a socket to
  8.8.8.8:53 said they were offline. Encrypted DNS services are still closed by name.
- **The filter no longer makes the phone look metered on Wi-Fi** (Android 10 and later count a VPN as metered
  unless it says otherwise): Wi-Fi-only updates and backups run again.
- **The website filter is "Running" only when a real check passes.** Every 15 seconds while Ruwano is open, the
  phone looks up a name only the filter answers (`DnsRules.CANARY_NAME`, ending in the reserved ".invalid"). If
  the answer is not the filter's, the lookups go around it (Android's Private DNS, another app): Settings and the
  Protection page say so in amber with how to fix it, the Quick Settings button shows off, and the protection
  check counts it as a problem (`LookupsBypassFilter`, tested). This replaces an earlier guess from Android's
  Private DNS setting, which gave false alarms on Android 9. In child mode the Private DNS screen opens while
  such a bypass is found, so the parent can set it back.

### Words
Also from the review council:
- **"Locked" is now "closed"**, as `PRODUCT.md` asks: "This page is closed", "Installing is closed"
  («هذه الصفحة مغلقة»، «التثبيت مغلق»). The child-mode card says "A PIN protects your choices", as the Arabic did.
- **Two Arabic buttons in Approved apps say what they do:** «إلغاء الكل» ("cancel everything") is
  «إلغاء التحديد», like the checked apps in the hint above it, and «تشغيل الآن» is «استئناف الآن» (resume).

### Words and screens (whole-app review)
- **Arabic times use the right case.** A length that stands alone or is the subject now uses the nominative
  dual: «بقيت ساعتان اليوم»، «الحد اليومي: ساعتان», and the step-away countdown. After «بعد» it stays
  «بعد ساعتين». English lengths are written in full words ("2 hours 5 minutes"), which TalkBack reads well.
- **Step away and a Self-lock pause say they cannot be ended early** before they start.
- **The child no longer gets urge lines or the breathing button** on the not-available page; they stay for the
  person in Self-lock mode, at an app or link they closed.
- **The cover page tells the truth during the removal wait:** the guard stays on, so it no longer tells a person
  who forgot the PIN to use it, but to finish in Ruwano when the wait ends.
- **Help no longer gives the child Ruwano's app page** (where Ruwano can be stopped), which the child's own menu
  hides; in child mode it says a parent opens those settings.
- **Back in the journal keeps what was typed** instead of throwing it away.
- **Parent words on the child's phone:** the new-apps notice, the third tip, the install message and the screen
  cover notice now speak to whoever holds the phone, and say what a parent does.
- **Arabic titles that begin with an app name stay right-to-left** («تطبيق YouTube غير متاح»).
- **Copy:** setup's first line no longer assumes a child; "Installing apps is not available here"; feminine
  agreement for the screen cover; one Arabic name for usage access; «الخطوة 2 من 3»; and smaller Arabic fixes.
- **TalkBack:** page titles and section titles are headings; the Hidden apps "Show" button and the limit button
  name their app ("Daily limit for WhatsApp: 2 hours").

### Disclosures and documents
- **The Settings guard disclosure (English and Arabic) says exactly what it does now:** it never covers the
  uninstall screen itself, but in child mode it covers the screen that turns off Ruwano's device admin while
  uninstall protection is on, and it stays on during the removal wait; its only action is going Home if Ruwano's
  page cannot open. The Arabic no longer reads as if it covered the uninstall screen.
- **The device admin line no longer says it can be turned off only in Android settings** (Finish releases it),
  and the screen cover's disclosure says it also estimates whether a face is a child.
- **Play Console answers, privacy policy, network list, go-live checklist, README and PRODUCT.md** were brought in
  line with the code: the Data safety answer (collected and shared), the device admin screen, the guard during
  the removal wait, the Home action, the filter check name, the foreground service types, and no more browser.

### TalkBack
- **Errors are read out.** A wrong PIN, a lockout, a PIN that is too short or does not match, a site name
  Ruwano cannot use, and a save that failed were shown in color only: with TalkBack the button seemed to do
  nothing. A lockout is read once with its wait, not at every second (`spokenWhenShown`).
- **Buttons that repeat on every row say what they act on:** "Remove: example.com" in your list, "Add limit:
  Calculator" and "Resume now: Calculator" in Approved apps, and the Ready screen's "Fix" with its item. A list
  read as "Remove, Remove, Remove" did not say which one goes.
- **The clock's tap is offered too:** TalkBack's actions on the clock now include "Open alarms", not only the
  long press for Protection. The notices at the bottom of the home page are read as buttons, and the mode card
  in setup no longer reads "check mark" after it already said "selected".

### Your list
- **The add field types like a site name.** No autocorrect, a keyboard for links (sites) or Latin letters
  (words), and the keyboard's action key adds the entry, as the Add button does.
- **An Arabic word gets a reason.** Typed on an Arabic keyboard, it got the general "cannot use" line; it now
  says to use Latin letters a-z, digits and dashes (`CustomBlocks.hasNonLatinLetters`, tested).

### Fixed
Turning the phone kept the page but dropped what was typed or reached on it (found by reading the code after
the rotation fixes of 0.6.10 and 0.6.11):
- **The search in the app list, Approved apps and the screen cover's app choice keeps its text.**
- **The home page tour continues where it was** ("Tour 2 of 3"). It started again at the first tip.

Also found by reading the code:
- **Journal and stats dates use 0-9 on an Arabic phone.** They are formatted with the process's default
  language, which ignores the Latin-digit setting of 0.6.10: Android sets it before Ruwano starts, so
  dates such as the journal's showed ٠-٩. Ruwano now gives the default language Latin digits when it starts.
- **Arabic times use the right plural.** Every count came before one fixed word: «3 ساعة و5 دقيقة»,
  «2 ساعة». Each unit now has its Arabic plural forms: «3 ساعات و5 دقائق», «ساعتين», «يوم و4 ساعات»
  (`DurationParts`, tested). This covers the removal countdown, the filter and app watcher waits, the
  closed list, pauses and daily limits. A zero part is left out in both languages: "48 h", not "48 h 0 min".
- **The protection notice follows a language change.** The silent notice of the website filter, the app
  watcher and the screen cover kept the old language until a service started again, which can be days.

## 0.6.11 (versionCode 19)

### Fixed
Found by the USB test of 0.6.10 on the same Infinix X650C:
- **The Protection page keeps its place when the phone turns.** It jumped back to the top: the step that
  shows the removal countdown ran again after a rotation, as if the wait had just started or stopped.
- **The Approved apps count fits on one line in Arabic.** «تمت الموافقة على 20 من 20» took two lines next to
  the two buttons. It now says «20 من 20 معتمدة», like the page title, and «الموافقة على الكل» is
  «اعتماد الكل».
- **A language change reaches the home clock at once.** After switching the phone to Arabic while Ruwano was
  open, the clock still said "AM 12:00, Sun, Nov 22" until the phone restarted. The Latin-digit change of
  0.6.10 gave the app's own context a fixed configuration, and Android takes the default language from it.
  The app now makes its Latin-digit resources again when the phone's configuration changes, as the services
  already did. Notifications and the app list's sort order follow the new language too.

## 0.6.10 (versionCode 18)

### Fixed
- **An app hidden in Self-lock now shows in child mode as soon as the guardian approves it.** Before, the
  Self-lock "Hide" still won over the approval, and the app came back only after switching to Self-lock and
  showing it on the Hidden apps page. Each mode now has one control: Hide and the Hidden apps page in
  Self-lock, the Approved apps list in child mode. A hidden app stays hidden in Self-lock (owner's test of
  0.6.9, tested in `AccessPolicy`, `AppVisibility` and `ForegroundPolicy`).

Found by a USB test of 0.6.9 on an Infinix X650C (Android 9):
- **Back on the home page does nothing.** Before, on Android 11 and older, it closed Ruwano and Android showed
  its Recents screen ("No recent items") until Home was pressed.
- **Turning the phone no longer restarts setup or closes Protection.** Android creates the screen again on a
  rotation, and Ruwano took that for leaving the app (checked on the Infinix, except during setup).
- **Back from Protection returns to the page it was opened from** (Settings, the app list), not to the home
  page. Settings also keeps its place after Privacy policy, Help or Support.
- **A search that finds nothing says only "No apps found".** In child mode it also showed the guardian's
  "Checked apps appear on your child's phone" hint and an "Approved apps" button.
- **A long menu row keeps space between its lines** ("Guardian options (asks for the PIN)" touched).
- **Arabic app names with an invisible direction mark sort in their place.** On an Arabic phone Google Keep
  is named "ملاحظات Keep" with a right-to-left mark (`U+200F`) in front. The mark made it a Latin name, so it
  sat after WhatsApp in the app list and in Approved apps. Search ignores such marks too.
- **The keyboard no longer pushes "Your list" under the status bar.** Android 9 panned the whole window to
  show the field; the page now shrinks above the keyboard instead (`adjustResize`).
- **Digits are 0-9 everywhere, also in Arabic** (owner's choice). On an Arabic phone the PIN pad, counts such
  as "٢٠ من ٢٠" and times showed ٠-٩, while the clock and the numbers inside texts ("48 ساعة") were 0-9, sometimes
  on the same screen. The app, its activities and its services now format with Latin digits; language, plurals
  and right-to-left layout are unchanged (`LatinDigits`, tested).
- **The Protection page names "Cover people on screen" once.** A section title with the same words sat right
  above the switch.
- **No more "blocked" words**, as `PRODUCT.md` asks: ten texts, each in English and Arabic, said "Blocks", "Blocked",
  «محظور», «ممنوع» or «يحجب», including the website filter's line in Settings. They now say Filters, Closed or
  Not available («يرشّح»، «مغلق»، «غير متاح»).

## 0.6.9 (versionCode 17)

### Launcher icon
- **The Ruwano brand mark is the launcher icon**: white mark with a cyan neuron on purple. It is a vector, so it
  stays sharp at every size, and Android 13+ themed icons use its one-color layer.

### Version
- **Version 0.6.9.** Every change below landed after 0.6.8 but kept the 0.6.8 number, so on a phone the new
  build could not be told from the old one in App info.

### Build
- Each push publishes the debug APK as the `debug-latest` pre-release. Release files do not count against the
  Actions storage quota, so a full quota no longer holds back a test build.

### Text only again (owner's decision)
- **"Show app icons" in Settings → General, off at first.** Anyone who wants icons turns it on; they then show
  wherever an app is named: Home, the app list, Hidden apps, Approved apps, the screen cover's app picker, app
  menus, and the paused and closed covers. While it is off no icon is loaded, and turning it off lets the loaded
  ones go.
- **Control icons stay, whatever the setting**: the back arrow, the Settings gear, and Phone and Camera on Step
  Away. They are buttons, not app logos.
- **App icons are gone from every screen**: Home favorites, the app list, Hidden apps, Approved apps, the
  screen cover's app picker, the app menu title, the paused cover and the closed-app cover. DESIGN.md calls the
  text-only design a confirmed choice; icons had come back in an earlier performance pass.
- **App names on Home and in the app list are one size again, 26sp** (DESIGN.md "Tappable row"). They were
  24sp on Home and 22sp in the list. Each row is at least 48dp tall.
- **The icon cache is removed** (`AppIconCache`). Ruwano no longer draws every app's icon into memory after
  the list loads.

### TalkBack
- **"Show all apps" works with TalkBack.** The app list opened only by swiping up, and TalkBack keeps
  one-finger swipes for itself. The clock and every favorite now carry a "Show all apps" action in TalkBack's
  actions menu.
- **App rows say what tap and long-press do**: "Open" and "App options", on Home and in the app list.
- **The ⚠ mark next to "Could not load apps" is no longer read aloud**; the words carry the message.

### Type
- **"Your list" group headings are 22sp**, the Title size of every other section heading (were 20sp), and
  TalkBack can jump between them as headings.
- DESIGN.md names the 20sp "Settings row" role (menu rows and switch-row labels), so it is not read as a
  wrong title size.

### Cleaner code (no visible change except where noted)
- **Every on/off row is one shared `SwitchRow`.** The whole row is the switch, and every label is the 20sp
  Settings-row size; "Remind me", "Pictures of private parts" and "Your list" switches were 17-18sp.
- **One loader for app icons**, started with the app: covers in their own window find the icon ready, and
  turning the setting on no longer loads each icon twice. Rows redraw only when that one setting changes.
- Shared helpers: `ruwanoAccentButtonColors()` for every jade button, `Modifier.pageBody()` for every page
  column, `CustomBlocks.siteKeys()` / `wordKeys()` / `entryOf()` instead of "site:" and "word:" strings.
- `LauncherPages.kt` (1,300 lines) is split by topic: Settings, support and Step Away, help and privacy, app
  dialogs and covers, app pages, and first-run pages.

### Speed
- **"Cover people on screen" no longer makes a new 2.6 MB picture for every frame on phones that pad rows.**
  The reuse added earlier did not work there: the trimmed copy could not go back into the pool. Fewer pauses
  for garbage collection while the cover runs.
- **Debug builds are smaller and build faster.** The very large material-icons-extended library was used for
  one camera icon; that icon is now part of Ruwano and the library is gone.
- **Journal and "Your list" draw only the rows on screen.** The journal has no size limit, and own sites and
  words can reach 500 entries; both pages built every row at once. They are lazy lists now, and the sites
  and words are sorted once per change instead of on every redraw.

### Landscape, tablets and large fonts
- **Pages stay a readable width when the screen is wide.** In landscape, on a tablet or an unfolded phone,
  every page ran edge to edge: long lines, and switches far from their labels. Pages now stop at 600dp and sit
  in the middle. A phone held upright is narrower than that and looks the same as before.
- **The PIN pad stays phone-sized** (400dp at most) instead of stretching across a landscape screen.
- **Nothing on the PIN screens is cut at a large font size.** The digit keys, the dots and the error line under
  them had fixed heights; a two-line error or a big font size clipped them. They grow with the text now.

### Color tokens (no visible change)
- **Every screen takes its colors from `RuwanoTheme.kt`.** 138 uses of `Color.White`, `Color.Black`,
  `Color.LightGray` and `Color.DarkGray` now use the named tokens, with the same values.
- **One Switch style and one Checkbox style**: `ruwanoSwitchColors()` and `ruwanoCheckboxColors()` replace 7
  copies of the same colors. DESIGN.md names the rule.

## 0.6.8 (versionCode 16)

### Screen cover: only in the apps you choose (owner's request)
- **The cover works in the apps the person chooses** (owner: choosing is better than every app by default).
  "Apps to cover" sits right under the cover's switch, with the chosen apps and "Choose apps". Turning the cover
  on with no app chosen opens "Where should the cover work?" first, and the cover starts only with one app or
  more. The page shows the chosen apps, then suggested ones (browsers, apps Android files as social, video,
  photos or news, and a few well-known apps full of pictures of people) with "Add all suggested", then the
  rest A to Z, with a search; nothing is chosen for the person. In every other app, on the Home screen and in
  Ruwano nothing is looked for, which also saves battery; the covers of a chosen app come down when it leaves
  the front. When every chosen app was removed from the phone, the cover works in every app and says so.
  Earlier test builds had a choice "All apps / Chosen apps"; it is gone. Emulator: the suggestions showed
  Chrome, Messages, Photos and YouTube; "Continue" stayed off until an app was ticked, then Android's
  screen-sharing notice came.
- **Which app is in front comes from Android's usage events** (Usage access, which the app watcher and the
  daily limits already use). They are read every 0.25 s on a thread of their own, so a look that holds the
  capture loop for seconds cannot keep a chosen app's covers over the next app: the change is seen 0.1-0.25 s
  after the next app comes to the front (emulator log). The covers then come down as soon as the main thread
  is free: 0.4-1.3 s after the start command on the emulator, read with `dumpsys` (itself 0.2-0.4 s a reading),
  and up to 4 s while the emulator was short of memory (2.5 GB, swapping) and drawing covers took its main
  thread 1-2 s. With the reading inside the capture loop it took up to 3.7 s. Not measured on a phone yet.
- **What sits over an app keeps it covered:** the keyboard, the notification shade, system dialogs and the
  share sheet, and Recents (its pictures of the apps are covered while a chosen app was in front). A link
  that a chosen app opens inside itself (Custom Tab) stays covered.
- **Without Usage access the cover works in every app**, and the page says so with a button that shows
  Ruwano's usage-access notice and opens Android's screen.
- **The settings guard does not decide it.** On the emulator (Android 14), an app brought back to the front
  sent the guard no window change of its own, only the keyboard's; trusting the guard left a chosen app
  uncovered for 8 s in a test. The guard is used for the reminder only (below).
- When the cover starts working again in a chosen app, it looks at the screen as it is at once: Android sends
  a frame only when the screen changes, and a still page might have sent none.
- A chosen app that was removed from the phone leaves the list at once (also when the cover starts). Before,
  only the cover's options page dropped it: with every chosen app removed and that page not opened, the cover
  covered nothing. Owner's phone: with the only chosen app removed, the cover worked in every app again.
- On the owner's phone (Android 9): covers in the chosen test app (3, 2 and 4 cover windows), none in the
  other test app, in Settings or on Home; leaving the chosen app, its covers were gone in 0.27-0.52 s (six
  rounds).
- Tested on the emulator with two copies of a test app showing the same faces, one of them chosen: covers in
  the chosen one each time it came back (8, 6, 6 cover windows), none in the other one (also with the keyboard
  up) and none on the Home screen; covers kept with the keyboard up and on Recents; with Usage access taken
  away, covers in both. 12 new unit tests (`CoverPlacesTest`).

### Reminder when a chosen app opens while the cover is off
- With "Remind me when the cover is off" (on by default), opening one of the chosen apps
  while the cover is off shows a notice: "You opened (app) while the screen cover is off. Open Ruwano to turn
  it on." At most once in 15 minutes per app. It needs the Settings guard or the App watcher, which see apps
  open while the cover is off; the page says so when both are off. On Android 13 and later Ruwano asks for
  the notification permission when the reminder or the app list is set, and a reminder that could not show
  does not count. Tested on the emulator: shown for the chosen app (opened anew and brought back), not for
  the other. The Settings guard's descriptions (in-app notice and Android's service text) now say it shows
  this reminder.

### Screen cover: fully opaque on Android 12 and later
- Android 13 and later draw a window that an app puts over other apps, and that lets touches through, at 80%
  opacity (Android's log: "setting alpha to 0.80 to let touches pass through"); Android 12 stops the touches
  instead. Under every cover the face showed faintly on the Android 14 emulator.
- **While the Settings guard is on, on Android 12 and later, the covers are the guard's windows**
  (`TYPE_ACCESSIBILITY_OVERLAY`, `CoverHost`), which Android draws fully and which let touches through.
  Without the guard they stay Ruwano's own windows, as before; turning the guard off or on moves them on the
  next pass (emulator: back as Ruwano's windows 0.1 s after the guard went off). A cover that Android refuses
  as the guard's window is drawn as Ruwano's own. Android 9-11 are unchanged.
- Tested on the emulator (Android 14): `alpha=1.0` on all 8 covers of the test page, in place over the faces;
  no cover over the notification shade 1 s after it opened; covering in chosen apps unchanged (7, 5 and 6 covers
  in the chosen app, none in the other app and on Home; covers gone from the other app 0.6-1.4 s after it came
  to the front).
- The Settings guard's descriptions (in-app notices in English and Arabic, Android's service text) and the
  Play declaration text say so. No permission was added. Decided under the owner's go-ahead of 2026-11-17 (see
  `store/OWNER_DECISIONS.md`).

### Android 14 and later: the whole screen is shared
- Android 14 offers to share a single app instead of the screen. The cover needs the whole screen (it
  chooses apps itself), so Ruwano asks for the whole screen and that choice is not offered.

### Screen cover: scrolls and swipes
- **Scrolls are measured from the edges of the picture** (`ScrollShift.ByEdges`): only blocks where the
  picture changes from one row to the next are compared, to the pixel. On frames of a real scroll of a
  comment list with covers on the screen, 51 of 81 scrolls were measured (15 before) and none wrongly; 0 of
  728 pairs of different screens were taken for a scroll; 3.4 ms a comparison on the PC (5.3 ms before).
- **After a move of the page that could not be measured, answers are checked strictly** before they are used
  again (`FaceLook.SURE` 0.9): on a list, a woman who scrolled into a man's place read 0.78 against his look
  and took his answer. Moving men are judged again more often.
- **A cover that just came down gets a quick look** at what it hid, on the first frame drawn without it,
  instead of a full one that held the loop up to 2 s.
- **Covers are drawn by the GPU** (`FLAG_HARDWARE_ACCELERATED`) and are not moved again when already in place.
- **A full look on a still screen stops when the page starts to move.** Before each model run it checks the
  newest frame; when 30% or more of the page outside the covers changed (`FrameCells.moved`), the look ends and
  the next pass follows the move with a quick look. The full look after four quick ones on a screen that never
  stops (a video) still runs to the end, and a video in a part of the page does not stop a look. Emulator, the
  same swipe test recorded frame by frame, twice each: pictures open in 45 and 48 of 181-189 frames (67 and 70
  without the change); women open in 44 and 43 frames (45 and 45), so no gain there yet. The log shows why: after
  a scroll that could not be measured, the faces found at their new places lay partly under the old covers and
  were taken for the covers themselves, then the old covers came down, and the faces stayed open until the next
  look (about 1 s). The changes below follow from that log.
- **A long scroll that was measured keeps its covers.** It changes most of the screen, so it was also taken
  for a new screen: the covers that had moved with their faces were marked to go, and two looks later they came
  down while their faces, under them and so not found again, stayed open. Now only a move that could not be
  measured counts as a new screen.
- **The covers of a page that moved stay until the page has been looked at** (`CoverTracker.update`, `looked`).
  Before, they came down on the ticks that only waited for a frame without the old covers, before any look.
- **After a move that could not be measured, a face found half under a cover that stayed where it was counts**;
  only one that lies almost wholly (90%) under the covers is taken for a picture of a cover. What was found
  before such a move is forgotten (it kept the old covers up as if found again), and what was found before a
  measured scroll moves with it (before, a tick without a look put the covers back where they were).
- **The faces of a full look are covered as soon as the face model is done**, before the person model runs
  (0.7-1.6 s more on the emulator).
- Emulator, a timed test: the test page's frames streamed to the PC and stamped as they arrive, two swipes and a
  fling in 17 s, the seconds in which a woman's picture is fully open (covers drawn fully, see below): 3.76 s
  on average before these changes (10 runs, median 3.79) and 2.72 s after (13 runs, median 2.58), 28% less
  (one-sided permutation test p = 0.04). Runs vary a lot (0.8-6.2 s), mostly with how many swipes could be
  measured on the slow emulator. What is left: the quick look after a swipe finds the sure faces only, the
  small ones wait for the full look.
- The owner's phone (Android 9), the same page and swipes, the build with and without these changes, cover
  set to women: timed (frames streamed over the cable, which loads that phone) 6.19 s against 7.85 s on
  average (four runs each: 6.19, 7.79, 5.58, 5.18 against 8.55, 8.30, 4.99, 9.55; 21% less, p = 0.11 with so
  few runs); frame by frame on the phone, a woman open in 34% of the frames against 36% (three runs each).
  A gain, smaller than on the emulator, and not yet certain on that phone.
- Measured on the owner's phone with screenshots about once a second: a woman open in 2 of 46 shots (7 of 46
  in 0.6.7). A frame-by-frame recording of the same test afterwards showed that screenshots miss most of a
  swipe: a woman was fully open in 113 of 301 and 136 of 295 recorded frames. For comparison, another
  covering app on the same phone and page: 83 of 155 (it takes its covers off while the page moves). The
  cause in Ruwano: a full look holds the capture loop 1.2-2.7 s on that phone, and a swipe that starts during
  it is not followed. Next step in `.claude/progress.md`.

### Final pre-release audit (2026-11-17)
- **Language row fixed on Android 13 and later.** Ruwano did not list its languages (`localeConfig`), so Android
  refused to show the app's language page ("Not allow to display Locale Settings UI") and the row did nothing.
  Now English and Arabic are listed; Android 14 and 16 emulators show the page and switch Ruwano to Arabic.
- **Only English and Arabic texts are shipped** (`localeFilters`): the libraries' texts in some 80 more languages
  are left out (the debug APK is about 650 KB smaller, the release about 240 KB).
- **A frame that does not fit in memory is dropped** instead of ending the process that also runs the home
  screen, the website filter and the settings guard (the cover loop caught only other errors).
- The journal is read and written on a thread of its own (Android's Keystore can be slow on some phones); a
  save that was started is never dropped.
- The app picker keeps clear of the system bars and the keyboard on every Android version; "and N more" uses
  plural forms (Arabic has six); the "80%" in the guard's notices is no longer read as a format code.
- After Android's VPN consent the filter is locked the same way as without it (device owner only).
- **The privacy page inside the app was out of date:** it did not mention the screen cover (which sees the
  screen) or the optional online check, and said that nothing but a few settings is saved. It now matches
  `store/privacy-policy.md`: what is saved (the journal encrypted), the website filter, the online check, the
  screen cover, the settings guard and the app watcher, the permissions. The store policy now says the cover
  looks only in the chosen apps.
- **"Turn off protection" named the wrong wait in Self-lock:** the confirmation always said 48 hours, while
  Self-lock waits the time chosen at setup (24 hours, 48 hours or 7 days). It now names the real one; the help
  answer about uninstalling says the same.
- Removed code nothing used: the DNS-over-TLS framing (replaced by HTTPS), and two helpers only tests called;
  the rules they checked are now tested on the code in use.
- Checked and found fine: 16 KB memory pages (every 64-bit native library aligned; the models load and run on an
  Android 16 emulator with 16 KB pages), every component's `exported` flag and permission, backups off, HTTPS
  only, every notification intent immutable, no site or app name in logs, PIN hashing (PBKDF2, constant-time
  compare, growing lockout), the journal's encryption, PIN and journal screens kept out of screenshots, no secret
  in the repository, English and Arabic texts complete (433 each, matching placeholders). On Android 16: upgrade
  from 0.6.2 keeps the saved state, screen sharing survives lock and unlock, covers drawn by the settings guard are
  fully opaque, a daily limit survives an update of its app.

### Speed (code audit, 2026-11-17)
- **The screen cover reuses its frame pictures**: a new 2.6 MB picture for every captured frame, several a
  second while the page moves, kept Android collecting garbage every few seconds on the owner's phone.
- **App names are kept between reloads of the app list**: the list is loaded again after any install, update
  or removal, and reading every app's name loads its resources; now only the app that changed (or all of them
  after a change of language) is read again.
- **The app watcher asks Android for its two accesses every 5 s**, not every second all day.
- The home clock's formats are made once per language, not at every redraw.
- Read and found fine: the website filter (answers kept for their lifetime, encrypted connections reused,
  strict timeouts), the settings guard (memory reads only per window change), the refresh while Ruwano is open
  (cheap every second, Android checked every 15 s), the app list (built once, icons cached). Not changed: the
  scroll measurement of the cover (0.2-0.4 s a frame on slow phones), tuned on recorded swipes; changing it
  needs measuring on the phone first.

### Launcher
- Black system bars with light icons on every Ruwano screen.
- Updating an app no longer shows the "new app" notice.
- Home: its content scrolls when it does not fit (large font or display size); a long swipe up opens the app
  list. The app menu says when Home is full instead of offering "Add", and offers "Move up on Home".
- App list: pulling down at the top closes it; dragging the list hides the keyboard; the keyboard's Go key
  opens the first result; no autocorrect in the search.
- The text of the app menu, the guardian's app options and the limit dialog scrolls on small screens.
- Logs name only the kind of an error, never an app, a site or the error's message.

## 0.6.7 (versionCode 15)

### Screen cover: women / men judging (owner: "faces missed, covers stay, slow")
- **CLIP runs 2.2-2.5 times faster.** `clip_vision_int8.onnx` replaces `clip_vision_q4.onnx`: the same
  weights in 8-bit integer math (`tools/clip-int8`: SmoothQuant folded into the layer norms, dynamic int8;
  fc2 of layers 0 and 9 stay 4-bit). The owner's phone (Helio P35, Cortex-A53, no fast float or int8 dot
  product) took 730-957 ms a face, now 337-388 ms. Checked on that phone on 1515 FairFace faces against the
  4-bit file: embeddings cosine 0.998 (lowest 0.993); face answers changed on 7, 4 and 9 faces at Relaxed,
  Balanced and Strict, and child answers on none. The 4-bit file's own answers change on 33-60 of the same
  faces when each is cut 2-3 pixels further over, as between two screen frames. Costs 31 MB more in the APK
  (94 MB file) and about 30 MB more memory while Women or Men is chosen. The tool rebuilds the file byte for
  byte; `check_int8.py` and `Embed.java` repeat the phone check.
- **Faces are judged from the frame that shows them.** A face that was not judged on the frame where it was
  found (CLIP busy, more than four faces, CLIP still loading) was judged later from the newest frame, where
  Ruwano had covered it: CLIP saw the blur or the plain colour, and its answer about that could uncover a
  woman or keep a man covered. Faces are now cut out the moment they are found and wait in a queue (eight at
  most); a face under a cover is never cut out. Each answer is used as soon as it is ready, one face at a
  time (in 8-bit math a face's answer must not depend on the faces sent with it).
- **An answer stays only while its place shows the same picture.** Answers are kept by place; after a scroll
  too fast to measure, the next profile picture in a list sat where the one before had been and took its answer
  (a woman took a man's and stayed open, renewed on every frame). Each answer now keeps the look of its place
  (8 x 8 brightness, independent of light), and every frame checks the place at the same coordinates: when the
  picture there changed, the answer goes and the face is judged itself. Blocks under covers are left out of
  the look; a place mostly under its own cover is not checked and its answer stays alive, so a covered woman is
  not judged again when her cover comes down. On 600 FairFace faces: a person talking frame to frame always
  keeps the answer, fast movement loses it 3% of the time (judged again), another face keeps it 1.5% of the time
  (every time before). Answers for pictures still being judged go through the scrolls measured meanwhile.
  A first version compared the looks of two findings of a face instead: on the owner's phone the detector draws
  each face's box a little differently every time (up to a fifth of a small face), answers came and went, and a
  man whose two boxes differed stayed covered. Checking the place itself fixed both (seen on the phone).
- **Covers that came down no longer hide the whole screen from the detector.** What is found under a cover
  that just came down is not believed until a frame drawn without it arrives. That wait was shared by all
  covers and ended only when the last change had been drawn; while covers kept changing it never ended, the
  list grew until it took in the whole screen, and nothing found was believed: on a list of profile pictures a
  woman stayed open 20 s and more after a jump (owner's phone). Each cover now waits on its own, 1.5 s at most.
- **The status bar no longer counts as the page changing.** The phone's network speed in the status bar
  changes every second or two; every still page counted as changed, was looked at again from scratch, and the
  covers kept changing. The status bar rows are left out of the change test.
- **Quick looks while the screen moves.** A full look takes 1.5-2.2 s on the owner's phone and the capture
  stands still meanwhile. Every other look was a full one, so during and right after a swipe the covers stood
  still for two seconds. Now a changing screen gets quick looks (sure faces, 0.15-0.3 s) and the full look comes
  once it is still, or after four quick ones on a screen that never stops (a video).
- **Covers move with a measured scroll** and stay over their faces (they stayed where they were on the screen,
  over whatever scrolled in under them). In every mode, not only Women or Men.
- **A face is cut out for CLIP only with no cover on it.** A fifth of a blur over a woman's face made CLIP
  answer 0.30 for a face it answers 0.78-0.88 for when clear.
- Measured on the owner's phone, a list of profile pictures with different names, women and men alternating,
  screenshots about once a second: on the still page the women stayed covered and the men open for the whole
  minute; after a finger swipe some women showed for 1-3 s before their covers came back (before these fixes:
  up to 8 s, and 20 s on a jump). Most scrolls are still not measured on that page (1 of 15), so covers do not
  follow a swipe there yet; the next step is in `.claude/progress.md`.
- Diagnostics (`setprop log.tag.RuwanoCover DEBUG`): one line per judged face with CLIP's time and how long the
  face waited; per pass, what the look found and dropped (under a cover, just came down), answers dropped by
  the place check, why covers came down, and why a scroll was not measured.

### Launcher speed
- Ruwano's own code and the Compose parts that draw and scroll lists are now in the app's baseline profile
  (`app/src/main/baseline-prof.txt`), which Google Play uses to compile them at install. On the owner's phone,
  installed the way Play does (APK with its `.dm`), the app list's first scroll after install had 13.7% slow
  frames instead of 19.9%, later scrolls 12.3% instead of 13.7% (near the noise). For scale: 23.6% with
  nothing compiled ahead, 9.3-11.9% with everything compiled.

### Protection
- **Fix: a Self-lock wait no longer ends protection in Guardian mode.** Turning off the website filter or the
  app watcher, or taking an entry off the list, waits a day in Self-lock mode. A wait started before a switch to
  Guardian kept running there, where those pages show no countdown, and turned the protection off a day later
  unseen (a likely cause of the app watcher found off on the owner's phone; not provable from the phone). The
  switch to Guardian now calls those waits off, and so does every start of the app, and every wait that comes
  due, in Guardian mode. What they would have turned off stays on.
- The CLIP file now ships with its MIT licence notice, as the explicit-picture model's does.

## 0.6.6 (versionCode 14)

### Every feature serves protection from adult content (owner review)
- "Your list" > AI group now holds only AI for sexual chat and pictures (16 names). General assistants such as
  ChatGPT, Gemini and Claude, and general picture makers, are no longer closed by it.
- "Your list" > Social media: same list, its line says why (feeds where explicit content appears unasked).
- "Your list" > Shopping group removed.
- "Your list" > Sites and Words renamed "Close a site" and "Close every site whose name has a word", with
  examples and a warning about short words (EN, AR).
- Gambling sites are no longer closed. Dating and hook-up sites stay closed.
- Fix: only Yahoo search is closed; Yahoo Mail and the rest of yahoo.com were closed by mistake.
- Screen cover: never on Android's lock screen (its clock and face-unlock picture got covers on the owner's
  phone), nor on the app watcher's "not available" screen.
- Decisions and the Self-lock side effect in `store/OWNER_DECISIONS.md`.

### Taking back a removal, and the home page
- Stopping a removal wait needs no PIN in either mode (it only keeps protection on), and Home shows a
  "Keep protection on" button right under the countdown. A child who chose "Forgot PIN" in a weak moment can
  take it back at once (owner request). Help and the Forgot PIN page say so (EN, AR). Checked on the phone.
- The date on Home is short and in each locale's own order and words ("Mon, Nov 16"), from Android's
  best pattern for weekday, day and month.
- Support page: "When an urge comes" and breathing come first; "Step away" now says what it does (a break
  from the phone, only Phone and Camera open, protection stays on) instead of "Pause Ruwano".
- Settings: the "Open Protection" link lines up with its text.

### Screen cover
- Women/men judging: faces are sent to CLIP first, then people with no face, then people whose face is also
  waiting. Before, the largest areas went first, so big body boxes kept faces waiting and their covers up for
  seconds on a slow phone.
- Women/men answers move with the page: the scroll between two frames is measured (`ScrollShift`: rows with
  detail in both frames, matched by brightness, the parts under covers left out) and the stored answers shift
  with it, so a face keeps its answer instead of waiting for CLIP again, covered. Used only when the measure is
  clearly sure (one shift fits best, by a margin, at most a quarter screen per frame); otherwise nothing moves
  and faces wait as before. On the owner's phone: 102 px measured on two real frames; shifts measured live while
  scrolling. Faces that appear new still wait for CLIP (seconds on that phone): covered meanwhile.
- Child mode: the "not available" page no longer shows "You set this up on a calm day" (said to someone who
  protects themselves), nor does the daily line.

## 0.6.5 (versionCode 13)

### Guardian options for one app (owner report)
- Guardian mode, long-press an app > "Guardian options": after the PIN the launcher now shows that app's own
  options: Pause, Daily time limit (applies at once), Remove from the child's apps, Uninstall (apps that can be
  uninstalled) and App info. Before, the PIN opened the general Protection page and the app's options never
  showed, so the guardian could not uninstall the app from there.
- Only that app is unlocked: the options close when one is used, on Close, or when the person leaves Ruwano,
  and the next time the PIN is asked again. The PIN is not kept for this (unlike the Protection page).
- EN and AR texts.

### Launcher and battery (audit on the owner's phone)
- **The app list opens about 3x faster.** It was built again on every swipe up: 100-133 ms frames on the
  owner's phone. It is now built once in the background after Home is drawn and then only shown or hidden;
  measured 36-53 ms. It still opens empty-searched, at the top and without the keyboard; while hidden it is
  not drawn, cannot be touched and is not read by TalkBack (checked: taps on Home do not reach it).
- App icons are kept at 96 px at most (adaptive icons came at up to 192 px): less memory and less to upload.
- The app watcher skips its once-a-second check while the screen is off.
- Measured, no change needed: back to Home from another app 86-116 ms; no crash or ANR from Ruwano in the
  phone's records; no wake lock held by Ruwano; about 6% of one core at rest on Home with the cover on;
  website names resolve in 0.24-0.44 s (0.14-0.19 s cached, including the network round trip).

### Screen cover (owner report: covers in wrong places, faces missed, slow, covers stay)
Measured on the owner's phone (Infinix X650C, Helio P35, Android 9, 720x1600) with a test feed page.
- **Covers no longer freeze.** When covers filled most of the screen (a feed of large photos of people), the
  only open parts were thin gaps between them, too thin for the change check; the loop then rested, and the
  covers stayed over content that had scrolled away (measured: 8+ s, page moved ~1000 px). The gaps are now
  compared pixel by pixel (`OpenView`), and covers that leave nothing open are looked at again after 10 s
  instead of never. Seen on the phone: the re-check fires on the scroll and the covers follow.
- **Covers go up about 10x faster after a change.** A full look took 1.1-2.5 s on this phone (the person model
  alone 0.35-0.7 s a run). The first look at a screen that just changed is now a quick one: faces on the whole
  screen and the large pieces, sure faces only. Measured: about 0.18 s. The full look (small faces, doubtful
  faces looked at twice, whole people) follows on the next passes; at most every other look is a quick one.
- **"Whole people only" covers a face that has no body around it.** The person model finds no body around a
  small face (a profile picture), so in "Women" + "Whole people only" a woman's profile picture stayed open
  even when judged a woman (f=0.66-0.71). Such a face is now covered as a face. Seen on the phone.
- Diagnostics for a connected phone: `adb shell setprop log.tag.RuwanoCover DEBUG` turns on a short line per
  look (times, counts, boxes, explicit scores; never pictures or app names) in any build. Off by default.
- Known, not changed: judging women/men (CLIP) takes seconds on this phone, so a box waiting for it stays
  covered meanwhile (the safe side). 1 of 43 explicit checks on ordinary portraits scored above the Medium bar.

## 0.6.4 (versionCode 12)

### Speed (owner report: the app feels slow)
- Coming back to the home screen no longer waits for the protection checks. Starting the website filter
  and the app watcher (permission checks, service starts) now runs on a background thread, at app start and
  at every return to the home screen. The app watcher is no longer started again while it already runs:
  that repeated its start, and its notice, on the main thread at every Home press.
- The protection notice's channel is made, and old channels removed, once per process (and again after a
  language change) instead of at every service start (four calls into Android each time, on the main thread).
- The boot count behind the waits and the PIN lock is read once per process instead of every second while
  the app is open and on every window change.
- Website filter: up to 8 lookups are answered at once (was 4) and up to 8 open connections to the resolver
  are kept (was 4), so a page that asks for many names queues them less. Threads and kept connections are
  equal on purpose: 16 threads were tried and opened connections in every burst that were closed again.
  Same resolver, same encryption, no plain fallback.
- Measured on the Android 14 emulator, 12 runs each, alternating builds: cold start 1195 ms average (0.6.3:
  1271 ms); return to the home screen with the app watcher on 254 ms (0.6.3: 302 ms). The emulator is noisy;
  a real phone is not measured yet.

### Fixes
- App icons that were not loaded yet when the list was drawn stayed as first letters until the row was
  drawn again. Rows now show each icon as soon as it is loaded, the first ones after a dozen icons.
- Starting the protection after the phone boots can no longer crash the app when Android refuses a start.
- Any app installed, updated or removed (also background updates by the store) dropped every icon at once.
  Now only that app's icon is loaded again.

## 0.6.3 (versionCode 11)

### Settings Guard (Play Accessibility API policy)
- Self-lock mode: Settings Guard no longer covers any Android Settings screen (Accessibility, Device admin
  apps, VPN and its disconnect dialog, Private DNS, Developer options, Usage access, home app choice) and no
  longer turns the website filter back on after "Disconnect". Guardian mode is unchanged. Nothing new is
  covered in any mode; the in-app 24-hour waits are unchanged. Decision and alternatives in
  `store/OWNER_DECISIONS.md`.
- The text shown before Android's Accessibility settings is now one per mode and lists exactly what is
  covered in that mode; the card, the service description and the privacy text say the same (EN, AR).

### Website filter
- The resolver is also reached at its IPv6 addresses (`2606:4700:4700::1113`, `::1003`), alternating with the
  IPv4 ones, and the address that answered last is asked first. A network that blocks Cloudflare's IPv4
  addresses (seen on the development PC's home network on 2026-11-14) no longer leaves the phone without
  any site names. Same resolver, same certificate check, still no plain fallback.

### Small fixes
- Privacy text: repeated word removed.

## 0.6.2 (versionCode 10)

Fixes from the owner's test of 0.6.1 on a phone. Decisions taken along the way are in `store/OWNER_DECISIONS.md`.

### Cover people on screen
- Covers no longer stay over the launcher, Settings or text pages. A cover was held while the screen around it
  looked still from one look to the next; on a phone that looks about once a second, a switch to another app
  is one change followed by a still screen, so the covers of the old screen stayed. Now the screen around a
  cover is compared with how it looked when the cover went up, and a wholly new screen takes the old covers
  down on the next look.
- A cover that was just taken down could still be in the next captured frame, be found as a face, and get a
  cover of its own over nothing. Findings under a cover that just came down now wait for a frame drawn after it.
- Ruwano's own screens are not scanned and never covered.
- A doubtful face (score under 0.60) is looked at a second time, alone; text and patterns no longer pass.
- Memory: CLIP is loaded only for the women / men choice, the explicit-picture model only while its switch is
  on. Emulator, "Everyone": 485 MB to 300 MB.
- A notice says when the cover ended without being switched off (Android asks again at every start).

### Consent
- A notice with an explicit continue action is shown before Android's screen-sharing prompt and before
  Android's Usage access screen, every time.

### Website filter
- Lookups leave the phone encrypted (DNS over HTTPS) to the same resolver. No fallback to plain DNS.
- After "Forget VPN" or "Disconnect" in Android settings the app says that the filter is OFF (notice, home
  screen, shared notice), and one tap starts turning it on again.
- The filter and the app watcher are started again at every start of the app's process and by the 15-minute
  check; Android 14 did not restart the filter by itself after ending the process.

### 24-hour waits
- The waits run on a guarded clock: setting the phone's date ahead no longer ends them.
- Self-lock: turning the app watcher off takes 24 hours, like the website filter.

### Privacy
- The optional online site check sends a fixed User-Agent instead of the phone model and Android build.

### "Your list"
- Each site group has a line that says what it closes; the top line says that adding is immediate and
  removing takes 24 hours.

## 0.6.1 (versionCode 9)

Final verification before the user test. No new features and no interface changes.

### Privacy
- MediaPipe (the face and person models) reported usage counts to Google through the `datatransport` library.
  The parts that send are removed from the manifest; every report is now dropped. The build fails if they return.
- `store/network-requests.md` lists every request the app makes.

### Battery and stability of "Cover people on screen"
- Looking at the screen in pieces costs about 2.6 times the old single look (emulator: 0.9 s to 2.4 s per frame),
  and redrawing a cover made Android send a new frame, so the loop never stopped while a cover was up.
  Now a still screen is looked at until every piece had its turn, then only while an answer from CLIP or the
  explicit-picture check is owed, then not at all. With "Everyone" on a still page the emulator went from
  constant work to 0% CPU.
- The newest frame is kept, so an answer that arrives after the last frame is still applied. Before, a still
  screen could keep a cover that CLIP had cleared, or miss the explicit-picture check.
- A finding that lies under one of Ruwano's own covers is no longer covered a second time.
- Severe / critical thermal status halves / quarters the rate.

### Build and release
- Guava 33.8.0-android and protobuf-javalite 4.28.2 replace the versions MediaPipe brings (4 advisories in the OSV scan).
- activity-compose 1.10.1, core-ktx 1.17.0, work-runtime-ktx 2.10.5. Lifecycle, Compose and newer versions of
  these stay: they need Kotlin 2.1, compileSdk 37 / AGP 9.1, or pull Compose 1.9.
- A release APK for phone testing is signed with a throwaway key only on request (`-Pruwano.testOnlyKeystore`);
  its version ends in `-TEST-ONLY` and it cannot be bundled for Play.
- CI: read-only permissions, actions pinned to release commits, a clear error when a signing secret is missing.
- `store/`: release steps, Play Console answers, privacy policy draft, review video script, tester notes.

## 0.6.0 (versionCode 8)

Store-readiness pass. Every check is green: detekt, ktlint, Android lint (0 errors), unit tests, debug and
release builds; the R8 release build was run on an Android 14 emulator.

### Play Store blockers fixed
- Native libraries now support 16 KB memory pages (required for apps that target Android 15+): MediaPipe 0.10.29,
  LiteRT 1.4.2 (replaces tensorflow-lite 2.16.1), ONNX Runtime 1.22.0. MediaPipe 0.10.35 was tried and crashed in
  native code.
- Release builds use R8 (code shrinking, obfuscation, resource shrinking) with keep rules in `app/proguard-rules.pro`.
  Without the Flogger rule no model loaded; found and fixed on the emulator.

### Security
- HTTPS only (network security config, system certificate authorities only).
- The online site check reads at most 16 KB, follows no redirects.
- Debug and verbose logs are stripped from release builds.

### Cover people on screen
- Faces and people are also looked for in square pieces of the screen. Before, the whole tall screen was squeezed
  into the models' small inputs and feed-sized faces were missed.
- Each cover watches only the screen around itself. Before, one cover coming down uncovered all the others.
- A cover that went up on CLIP's word stays until the screen around it changes.
- A person is covered together with their covered face.
- Pixelate draws real blocks (it drew a soft blur on Android 10+).
- CLIP is memory-mapped from the APK instead of copied into memory (64 MB less RAM); the loop idles with the screen off.

### Code quality
- detekt and ktlint are set up (`config/detekt.yml`, `.editorconfig`) and run in CI with lint and tests.

### Not verified
- Speed, heat and battery on a real phone (the emulator translates ARM code and is many times slower).
- The release bundle signed with the real upload key (a throwaway local key was used for the R8 check).

## 0.5.0 (versionCode 7)

"Cover people on screen" now uses the same models and calibration as Ruwano for Windows.

### Changed
- Women / men are judged by CLIP ViT-B/32 (OpenAI, MIT; 4-bit ONNX by Xenova), run on the phone by ONNX Runtime 1.20, with the face and child layers Ruwano for Windows fitted on FairFace. The face crop is widened by half its size each side (hair, scarf). A face CLIP is unsure of is judged together with its body; a person whose face does not show (veil, from behind, far away) is judged on the body. Children are never covered for being a woman or a man.
- Measured on 1,515 adult FairFace validation faces (no explicit pictures used), "Women" chosen:

| | Women covered | Men covered by mistake | Middle Eastern women covered |
|---|---|---|---|
| 0.4.1 model (UTKFace) | 77.5 % | 20.7 % | 81.1 % |
| CLIP, Low | 85.6 % | 1.5 % | 83.0 % |
| CLIP, High / Medium (default) | 90.0 % | 1.7 % | 88.7 % |
| CLIP, Highest | 93.9 % | 3.0 % | 92.5 % |

- A face or person waits under a cover until CLIP has judged it, then the cover comes off if it is not the chosen group. CLIP runs on its own thread; each area is judged once while it stays on screen.
- The UTKFace model (non-commercial dataset) is removed.

### Added
- Explicit pictures: the nsfwjs MobileNetV2 model (Infinite Red, MIT), converted from Ruwano for Windows' copy to TFLite (answers within 0.001 of the original), with Windows' video-frame thresholds. Checked on the whole screen and on each person, about every 0.7 s; covered whatever the women/men choice is. On by default, can be switched off.
- Guardian mode: the cover's switch and all its choices moved to the Protection page (behind the PIN). Settings shows only whether it runs.
- Cover options reordered: who to cover, explicit pictures, faces or people, sensitivity, then style.

### Not verified
- Speed on a real phone. On a computer emulator CLIP runs through ARM translation and takes tens of seconds, so timing there means nothing. Checked there: the app starts, the cover runs, CLIP and the explicit model load, a man was left uncovered and both women stayed covered.
- How well the explicit model catches explicit pictures was not measured (no explicit pictures are downloaded, the owner's rule).
- APK size is now about 123 MB (CLIP is 64 MB).

## 0.4.1 (versionCode 6)

Fixes for user test 3 (eight findings). Not tested on a phone yet.

### Fixed
- Long-press menu, Uninstall did nothing: the app lacked Android's `REQUEST_DELETE_PACKAGES` permission. Uninstall is no longer offered for apps that came with the phone.
- Long-press menu in Guardian mode: the child now gets "Add to favorites" and "Guardian options (asks for the PIN)" only. Uninstall and App info (Force stop, Disable) are gone from the child's menu.
- Website filter switch in two places: Settings now only turns it on and shows its state. Turning it off is on the Protection page only: at once behind the PIN in Guardian mode, after a 24-hour wait in Self-lock mode (it can be cancelled; the filter works during the wait).
- "Your list": the line "Off unless you turn it on" is removed; room was added under the last row and the page moves above the keyboard.
- Notifications: the website filter, the app watcher and the screen cover now share one silent notice ("Ruwano protection is on") instead of one each. Old channels are deleted.

### Added
- Alert notification when the website filter is disconnected from Android's settings while it should be on. The guard and the watcher already bring it back within seconds when Android still allows it.
- Device owner only: Android keeps the filter connected (always-on) and closes its VPN settings.
- "Cover people on screen" options: style (Pixelate, Blur, Black, Gray), strength 1 to 10, colors or no colors, what to cover (faces, whole people, both), sensitivity (Highest 30, High 40, Medium 45, Low 50).
- "Cover people on screen" → "Who to cover": Everyone, Women or Men. An open model (MIT licence, `models/gender_classifier.tflite`, from shubham0204/Age-Gender_Estimation_TF-Android, trained on UTKFace) guesses from the face, on the phone. Only a face the model is at least 80% sure belongs to the other group is left uncovered; an unsure face, a face too small to judge and a person whose face does not show are covered. The guess is averaged over frames. Before a commercial release check the UTKFace terms (non-commercial research).
- Warning for apps with unfiltered content inside (Telegram, X, Reddit, Discord, Tumblr, VK): in Approved apps for the guardian, in the long-press menu for the self-locker.
- Help: why the key icon and the screen-sharing mark cannot be hidden, with a button to Ruwano's notification settings.

### Limits that stay (stated in the app)
- Android shows every VPN in its settings and lets the user disconnect it. Only a device owner can lock it; otherwise the Settings guard closes those screens and the filter restarts itself.
- Content inside an app (Telegram search, channels) cannot be filtered without reading the screen, which D-14 rules out. The app can be hidden, paused, time-limited or left unapproved. Links opened inside an app still pass through the website filter.
- The key icon and the screen-sharing mark are Android's own.

## 0.4.0 (versionCode 5)

Features brought over from Satr (the owner's own Kotlin rebuild of HaramBlur), written again to fit Ruwano.

### Added
- Website filter: a short list of adult sites shipped with the app. Optional, off by default ("Your list" → "Check new sites online"): each new site name is checked once by the public DNS for Family site check; a site it calls adult is closed from the next visit (answers kept a week on the phone).
- Daily time limits per app (15 min to 3 h). A notice 5 minutes before; when the time is up the app is covered until midnight. In Self-lock a longer limit, or no limit, starts the next day. Self-lock: from the app's long-press menu. Child mode: in Approved apps. Needs Settings guard or the app watcher.
- Quick Settings button: shows whether the website filter is running and opens Ruwano. It switches nothing off.
- Settings → "Cover people on screen": with Android's screen-sharing consent, faces and people in any app are covered with pixel blocks, checked on the phone (MediaPipe face and person models, Apache 2.0). Nothing is recorded or sent.

### Added from the competitor review (`COMPETITOR_GAPS.md`)
- Protection → "Your list": optional site groups (AI chat and image sites, social media, shopping), closing in-app browser tabs, and your own sites and words in site names. Adding is instant; removing waits 24 hours in Self-lock and needs the PIN in child mode.
- The "not available" page shows a calm line that changes each visit, and a one-minute breathing exercise.
- Support: breathing exercise, best run of the day counter ("Start again" keeps it, no record of restarts), counts of sites and apps Ruwano closed (numbers only), an encrypted private journal with an optional mood word, and an opt-in daily calm line.
- Help: what to do when the phone stops Ruwano to save battery (Xiaomi, Oppo, Samsung and others), with a button to Ruwano's app page.
- Ruwano now asks for notification permission (Android 13+) when a time limit or the daily line is switched on.

### Audit of this version
- Self-lock: a time limit could be lifted in the moment it ran out. Loosening now waits for the next day (asymmetric locking).
- The online site check sent site names to a second service by default. It is now opt-in (privacy rule D-21).
- Time used today is worked out from the day's screen events; Android's ready-made totals are not cut at midnight.
- "Sites closed" no longer counts browsers probing encrypted-DNS endpoints, and now counts sites the resolver closed.
- "Cover people on screen" follows a rotated screen, and its covers allocate nothing while drawing.
- The journal page is kept out of screenshots, Recents and screen sharing.
- Nothing is copied to the cloud or to a new phone (Android 12+ data-extraction rules).
- Logs no longer name an app that failed to open or load its icon (D-21).
- The Settings guard checks time limits without reading Android's usage data on the main thread.
- New Arabic text follows the app's Standard Arabic wording.
- Removed 5 unused texts; lint: 0 errors.

### Known limits
- "Cover people on screen" cannot be locked: Android lets anyone stop screen sharing from the notification shade. It makes the APK about twice as big (34 MB instead of 16 MB), ARM phones only, and uses battery.
- With the online check on, the first visit to a new adult site that the filtering resolver misses still opens; it is closed after the answer arrives.
- In Self-lock, waits that use the phone's clock (list removals, looser limits, pauses) can be cut short by changing the phone's date. The protection lock itself does not use the clock.
- This build has ARM code only, so the CI emulator step (x86_64) may not install it; that step was already allowed to fail.

## 0.3.1 (versionCode 4)

Fixes from the second user test. Each finding, its cause and its fix are in `USER_TEST_2.md`.

### Fixed
- "Step 1: Allow usage access" now opens the Android screen. Settings guard used to close that screen for the guardian too. After you allow access and come back, the step shows ✓ (P2).
- "Turn off protection" and "Switch to protecting myself" now ask in a dialog. The question used to appear below the last button, off the screen, so the button looked dead (P4).
- Privacy policy opens inside the app and has real text. It used to open an empty web page (P3).
- The odd pink shape beside the clock is gone, and the date is no longer cut (P5).
- Settings guard is shown as "On" only when it is really running. If Android lists it as on while it is not running, the page says "Not working" and tells you how to fix it (P13).
- Every install screen of the system installer is covered in child mode, whatever it is called on that Android version (P13).
- A closed app or screen now shows a page that says what happened and stays until you leave it. Before, you were sent Home with no message (P14).

### Changed
- "Protection status" is removed from Settings. A problem is now one plain sentence on the home page, and each state is shown where you change it. The website filter no longer shows "Running" when the filtering service cannot be reached (P6).
- App list: the side strip of letters is removed. The search field and the Settings button share the top row, and the last row scrolls fully into view (P7).
- Step away: one centered message with the time left as the large element, the end time on one line, and Phone and Camera as icon buttons (P8).
- Child mode: turning the website filter off needs the PIN. The switch in Settings opens the PIN screen, and "Turn off the website filter" is on the Protection page (P12).

### Added
- Child mode: if another home app replaces Ruwano, Settings guard or the app watcher covers it and sends the child back to Ruwano. On a phone where Ruwano is the device owner, Android keeps Ruwano as the home app (P9).
- Settings guard closes Android's "Disconnect VPN" dialog, and a website filter that was disconnected from Android's screens starts again by itself (P10, P11).
- Protection page, child mode: "Allow installing for 10 minutes", so the guardian can install an app, or an update of Ruwano, while Settings guard is on (P1, P13).
- The notification of the website filter is short enough to read, and tapping it opens Ruwano (P10).

### Known limits
- "The app wasn't installed" (P1) comes from Android, and its reason is not confirmed: it needs a look at the phone (`USER_TEST_2.md` says how). Two real causes were found. The 0.1.0 test builds were each signed with a different key, and Android refuses an update signed with a different key; builds since 0.2.0 share one debug key. And in 0.3.0, Settings guard in child mode also stopped an update of Ruwano itself.
- Without Settings guard or the app watcher, Ruwano cannot stop another home app or a VPN change: Android gives a normal app no way to do that. The Protection page says so.
- Settings guard matches screens by class name only (brief D-14). The VPN and home-app pages that open inside Android's Settings list share one class name with every other settings page, so they are not closed. The result is handled instead: another home app is covered, and the filter restarts or the apps close.

## 0.3.0 (versionCode 3)

### Fixed
- The app no longer closes when you tap "Allow usage access" or "Allow display over other apps" on phones that lack those screens. You see a message instead (P1).
- The Ready, Protection and Status screens no longer show protection as complete when it is not. In child mode, they warn when blocked apps can still open, or apps can still be installed, from inside other apps (P2, P3).
- Settings guard now also stops a child from allowing "install unknown apps" and from installing APK files (child mode only) (P3).
- The website filter (DNS) is now off until you turn it on. The screens show whether it is really running (P5).

- "Turn on uninstall protection" opens the Android screen again.
- Updating from an older version keeps a website filter that was already on.

### Added
- A paused app shows "Parent: enter PIN". After the PIN, Approved apps has "Resume now" for that app.
- In child mode, the home screen tells you when newly installed apps are waiting for your approval.
- On a phone where Ruwano is the device owner, Android itself now blocks installs from outside Play Store in child mode.

### Changed
- Dialogs and buttons use Ruwano's own colors everywhere (no purple defaults).
- Ready: the title follows the real state. Every line says on or off, with a real Fix button and a Continue button (P6).
- Protection: grouped into clear sections. Actions that weaken protection are in coral at the end. Each permission step shows ✓ once granted (P7).
- Approved apps: checkboxes, search, an "N of M approved" count, Approve all and Clear all, and warnings for app stores and chat apps. Arabic names come first on an Arabic phone (P8).
- A paused app now shows a full-screen notice with the time left, without blaming the child (P9).
- Simpler wording in English and Arabic, a privacy card, higher-contrast text, an aligned back arrow, and 48dp touch targets (P10, P11).

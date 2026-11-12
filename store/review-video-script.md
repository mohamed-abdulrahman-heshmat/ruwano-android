# Review video script

One short screen recording per sensitive capability, on a real phone, English interface, release build.
Show the whole path from opening the app. Do not cut between the disclosure and the Android prompt.
Screen names below are the English labels in the app; check them on the phone before recording.

## A. Website filter (VpnService, foreground service: specialUse)

1. Open Ruwano. Go to the Protection page (enter the PIN if asked).
2. Tap the switch of the website filter.
3. **The reviewer must see** the dialog "Before you turn this on": the text says Android will ask for a VPN,
   that only site names are checked, and that Cloudflare for Families checks them. Pause two seconds.
4. Tap "Continue". **Must see** Android's own VPN connection request. Tap OK.
5. **Must see** the key icon in the status bar and Ruwano's ongoing notification.
6. Open a browser, open a normal site (loads), then a site from the closed list (does not load).
7. Back in Ruwano: turn the filter off. **Must see** the notification leave.

## B. Settings Guard (AccessibilityService)

1. Protection page > strong layer > Settings Guard switch.
2. **Must see** the dialog "Before you turn on Settings Guard": it says the service receives app package and
   settings screen class names, uses them on the phone only, and what for. Pause two seconds.
3. Tap the continue action. **Must see** Android's accessibility settings; turn on "Ruwano"; accept Android's
   own warning.
4. Go back. Open a closed app or the screen that would remove the protection. **Must see** Ruwano's
   "not available" page appear over it, and nothing being tapped or typed by the app.
5. Show how to turn it off (PIN, or the wait in Self-lock).

## C. App cover (usage access, foreground service: specialUse)

1. Protection page > strong layer. **Must see** the text "Ruwano only reads which app is open, and stores nothing".
2. Turn it on. **Must see** Android's usage access screen; allow Ruwano.
3. Close an app in Ruwano, then open that app from another place. **Must see** the black cover.

## D. Cover people on screen (MediaProjection, foreground service: mediaProjection, overlay)

1. Settings (or Protection for a guardian) > "Cover people on screen". **Must see** the card text: covers
   faces and people, checked on the phone, nothing recorded or sent, Android asks before each start.
2. If asked, allow "Display over other apps" (**must see** Android's screen for it).
3. Tap the switch. **Must see** Android's "start recording or casting" prompt; choose the entire screen; start.
4. **Must see** Android's screen-sharing mark in the status bar and Ruwano's notification.
5. Open a photo with people in a gallery or browser. **Must see** covers drawn over faces and people.
6. Stop it from the switch (or from Android's mark). **Must see** covers and the mark disappear.

**BLOCKER (NEEDS OWNER):** step D1 has no separate disclosure dialog with an explicit "I agree" action before
Android's prompt, unlike A and B. Record this video only after that is decided.

## E. Uninstall protection (device admin), if it is kept

1. Protection page > the uninstall protection row. **Must see** the explanation, then Android's device admin
   screen. Activate.
2. Show that it can be turned off again with the PIN.

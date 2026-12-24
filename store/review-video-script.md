# Review video script

One short screen recording per sensitive capability, on a real phone, English interface, release build.
Show the whole path from opening the app. Do not cut between the disclosure and the Android prompt.
Google asks for 90 seconds or less per video, and for the declining path as well as the accepting one.
Screen names below are the English labels in the app (0.6.8); check them on the phone before recording.

## A. Website filter (VpnService, foreground service: specialUse)

1. Open Ruwano. Go to the Protection page (enter the PIN if asked).
2. Tap "Turn on the website filter".
3. **The reviewer must see** the dialog "Before you turn this on": the text says Android will ask for a VPN,
   that only site names are checked, that Cloudflare for Families checks them, and that they are sent
   encrypted. Pause two seconds.
4. Tap "Not now". **Must see** that nothing starts. Tap "Turn on the website filter" again: the dialog returns.
5. Tap "Continue". **Must see** Android's own VPN connection request. Tap OK.
6. **Must see** the key icon in the status bar and Ruwano's ongoing notification "Ruwano protection is on".
7. Open a browser, open a normal site (loads), then a site from the closed list (does not load).
8. Show that the user stays in control: Android Settings > Network & internet > VPN > Ruwano > "Forget VPN".
   **Must see** the key icon leave and Ruwano's notice "The website filter is OFF". Tap the notice: the
   dialog from step 3 opens again.

## B. Settings Guard (AccessibilityService)

Record it twice, once per mode, because the guard does different things in each. Use a phone set up in
Guardian mode ("Protecting a child") for B1, and one set up in Self-lock mode for B2.

### B1. Guardian mode (parental control)

1. Protection page (enter the PIN) > "Stronger protection" > "Settings guard" > "Turn on settings guard".
2. **Must see** the dialog "Before you turn on Settings Guard". Scroll it slowly: it says the service uses
   only app and screen names and, in apps whose links are closed, the kind of the part in use; that it does not read
   the text on the screen, saves and sends nothing; and it lists what it covers in
   child mode, including the Android settings screens that can switch protection off, and that it never
   covers the uninstall screen. Pause on the list.
3. Tap "Not now" once (nothing opens), then turn on again and tap "Continue to Accessibility settings".
   **Must see** Android's accessibility settings; turn on "Ruwano"; accept Android's own warning.
4. Go back. Open an app that is not approved. **Must see** Ruwano's "not available" page over it, and nothing
   being tapped or typed by the app.
5. Open Android's VPN page directly (for example long-press a VPN quick settings tile, if the phone has one,
   or a Settings search result that opens it), or Settings > Accessibility. **Must see** Ruwano's page
   "This page is closed ... Parent: change protection from the Protection page in Ruwano, with your PIN."
   Check the path on the phone first: a page reached by walking through Settings menus is shown by the generic
   `SubSettings` screen and is not recognised (see `play-console-answers.md`, section 2).
6. Show how the parent turns it off: Protection page with the PIN.

### B2. Self-lock mode

1. Protection page > "Stronger protection" > "Settings guard" > "Turn on settings guard".
2. **Must see** the dialog: it lists only apps that are not available and in-app browser tabs, and says that
   it never covers Android settings screens and can be turned off in Android at any time. Pause on it.
3. "Continue to Accessibility settings", turn on "Ruwano", accept Android's warning.
4. Hide an app in Ruwano, then open it from another app. **Must see** Ruwano's page over it.
5. Open Android Settings > Accessibility. **Must see** the screen open normally, with no Ruwano page; turn
   "Ruwano" off there. **Must see** it go off at once.
6. Open Android Settings > VPN directly. **Must see** it open normally.

### B3. Links inside apps (Settings Guard)

1. Protection page > "Closed apps and links" > "Links inside apps". Tick an app that opens web pages inside itself.
2. **Must see** the dialog "Before you close links inside an app". Pause on it. Tap "Not now" once (**must see** the app stay
   unticked), tick it again, then tap "Continue".
3. Open that app and a link in it. **Must see** the app go back by itself and the note "Links are closed inside ...".

### B4. Cover helper (second AccessibilityService, optional)

Use a phone with Android 14 or later: only there does the service take pictures.

1. Screen cover settings > "Cover helper". **Must see** the dialog "Before you turn on the cover helper": pictures of the
   open app without the covers, looked at on this phone only, dropped at once, never saved or sent. Pause on it.
2. Tap "Not now" once (nothing opens), then "Continue". **Must see** Android's accessibility settings; turn on "Ruwano
   screen cover helper"; accept Android's own warning.
3. Turn the screen cover on (section D) and scroll a page with photos of people. **Must see** the covers move with it.

## C. App watcher (usage access, foreground service: specialUse)

1. Protection page > "Stronger protection" > "App watcher" > "Step 1: Allow usage access".
2. **Must see** the dialog "Before you allow usage access": Ruwano reads which app is in front and how long
   each app was in front today, uses it on the phone only, saves and sends nothing. Pause two seconds.
3. Tap "Not now" once (nothing opens), tap the step again, then "Continue to Usage access settings".
   **Must see** Android's usage access screen; allow Ruwano.
4. Back in Ruwano, allow "Display over other apps" (step 2), then turn the app watcher on.
5. Close an app in Ruwano, then open that app from another place. **Must see** the black cover.

## D. Cover people on screen (MediaProjection, foreground service: mediaProjection, overlay)

1. Settings (or Protection for a guardian) > "Cover people on screen". If asked, allow "Display over other
   apps" first (**must see** Android's screen for it).
2. Tap the switch. The first time, **must see** "Where should the cover work?": tick a browser (or "Add all
   suggested") and tap "Continue". **Must see** the dialog "Before you turn on the screen cover": Android will ask to share
   the screen; Ruwano sees everything shown on the screen in every app, including messages and
   notifications; it is used on the phone only to find faces, people and explicit pictures; nothing is
   saved, recorded or sent; how to stop it. Pause three seconds.
3. Tap "Not now". **Must see** the switch stay off and no Android prompt. Tap the switch again.
4. Tap "Continue to Android's screen sharing". **Must see** Android's own screen-sharing prompt; choose the
   entire screen; start.
5. **Must see** Android's screen-sharing mark in the status bar and Ruwano's notification.
6. Open a photo with people in a gallery or browser. **Must see** covers drawn over faces and people only;
   text and the rest of the page stay visible. Go to the home screen: no covers.
7. Stop it from the switch (or from Android's mark). **Must see** covers and the mark disappear.

## E. Uninstall protection (device admin), if it is kept

1. Protection page > the uninstall protection row. **Must see** the explanation, then Android's device admin
   screen. Activate.
2. Show that it can be turned off again with the PIN.

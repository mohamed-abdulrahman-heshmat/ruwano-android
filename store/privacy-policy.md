# Ruwano privacy policy

For version 0.6.14. It matches `store/network-requests.md` and the code on `main`; change them together.
**NEEDS OWNER:** owner or company name, contact email, effective date, and the public address where this is published.

## Short version

Ruwano has no accounts, no ads, no analytics and no crash reporting. It keeps its settings on your phone.
One thing leaves the phone, and only while you have the website filter on: the names of the sites that your
browsers and the apps you chose look up, sent encrypted to a filtering DNS service. Nothing else is sent.

## What leaves your phone

### Website filter (only while it is on)

Every app asks a "DNS resolver" for the address of a site before connecting. While the website filter is on, it
works in every browser and in the apps chosen for it (in every app only when Android does not tell Ruwano which
apps are browsers). Ruwano sends the questions of these apps (the site name, for example `example.com`, and the record type) to **Cloudflare
for Families** (`family.cloudflare-dns.com`, at `1.1.1.3` and `1.0.0.3`, or their IPv6 addresses) instead of
your internet provider's resolver. Ruwano uses Android's VPN service for this: the VPN carries only these
lookups. Your other traffic does not pass through Ruwano.

The questions are sent encrypted (DNS over HTTPS). If the encrypted connection cannot be made, Ruwano does not
send them unencrypted; sites then do not open until the connection works again or the filter is turned off.
Cloudflare sees the site name and your IP address, as any DNS resolver does. Ruwano does not see or send the
pages you open, what you type, or anything after the site name. Ruwano does not store the names; it remembers
recent answers in memory for at most a few minutes, so the same question is not sent again. Cloudflare's own
privacy policy applies to what Cloudflare receives.

Ruwano also checks, on the phone, that lookups really reach the filter, with a made-up name that only Ruwano
answers. That check never leaves the phone.

## What stays on your phone

Each permission below is asked for only when you turn on the feature that needs it. Before Android's own
screen opens, Ruwano shows what the permission lets it see and what it does with it, and asks you to continue.

- **Screen cover** (screen sharing). While "Cover people on screen" is on, Ruwano sees what is shown on the
  screen. It looks at the picture in memory, on the phone, to find faces, people and explicit pictures and
  draw covers over them, only while one of the apps you chose for the cover is on the screen (in every app
  when you chose none, or while it cannot tell which app is open). Pictures are never saved, recorded, logged
  or sent. Android asks for your permission to share the screen each time the cover starts.
- **Cover helper** (a second accessibility service, optional, for the screen cover). It works only while the
  screen cover is on, in the apps where the cover works. It uses how far a list scrolled (a number of pixels), or
  where the list is, how long it is and how many items it has, and whether the kind of view is named, so the covers
  move with the picture, and on Android 12 and later it draws the covers, so they hide fully. On
  Android 14 and later, after you agree in Ruwano, it also takes pictures of the open app without the covers, and
  uses the place and size of the open windows to know which one to look at. Ruwano looks at each picture in memory,
  on the phone, only to find faces, people and explicit pictures under the covers, and drops it at once. Pictures
  are never saved, recorded, logged or sent. The helper does not read text or what you type.
- **Which app is open** (usage access). With the app watcher on, Ruwano reads which app is in front and how
  long each app was in front today, to close apps that are not available, to keep daily time limits, and to
  use the screen cover only in the apps you chose. Nothing of this is stored beyond today's totals, and nothing
  is sent.
- **Settings Guard** (accessibility service). When a window changes, it uses only the name of the app and the
  name of the screen. While an app whose links you closed is in front, it also uses the kind of the part of the
  screen in use (for example "web page"). It covers apps that are not available, and only in Guardian mode the Android settings
  screens that would switch the protection off and the install screens. In the apps whose links you closed, it
  goes back when the app opens a web page inside itself. On Android 12 and later it also draws
  the screen cover's blocks while the cover runs, because Android shows them fully only from this service. It
  does not read the text on the screen or what you type, and nothing is stored or sent.
- **Notifications** (only if you allow notification access, by turning off "Other apps' notifications"). Android gives
  Ruwano each new notification. Ruwano looks only at which app sent it and what kind it is, such as a call or an alarm.
  With "Other apps' notifications" off, it removes other apps' notifications, except calls, missed calls, alarms and
  ongoing ones. With the access, it also removes a notification when its app is hidden or closed in Ruwano, or paused
  for longer than a day, and sets it aside in Android when the app is out of time today or its pause ends within a day.
  It does not read the title or text, and no notification is stored or sent. Calls and Ruwano's own notices are never
  removed.
- **Your settings**, PIN (stored as a salted hash), your lists, limits, the apps chosen for the screen cover,
  the journal (encrypted with a key kept in Android's keystore) and the day counter. They are not included in
  Android backups.
- **Journal voice notes** (optional). The microphone is used only while you record a note in your journal, after
  you tap "Record your voice" and allow it in Android's own prompt. The note is encrypted with the journal's key
  as soon as you stop, kept only on this phone, never sent anywhere and not in Android backups. Deleting the entry
  or the note deletes the recording.
- **Someone you trust** (optional). If you choose one person to call in a hard moment, Android's own contact
  picker opens and hands Ruwano only the name and number you picked. Ruwano has no contacts permission and
  never sees the rest of your contacts. The name and number leave the phone only when you tap Call or
  WhatsApp, which opens that app with the number.

## Who can turn things off

- **Self-lock mode** (you protect your own phone). Android lets you disconnect or forget Ruwano's VPN, stop
  screen sharing and take back any permission in its own settings at any time. Ruwano shows a notice when the
  filter or the screen cover stops this way. Inside Ruwano, turning a protection off waits for the delay you
  chose (90 minutes for one feature; 24 hours to 7 days to turn protection off completely) and then asks you
  to confirm. This is a delay you chose, not a lock on your phone.
- **Guardian mode** (a parent protects a child's phone, behind a PIN). Settings Guard covers the Android
  settings screens that would switch the protection off, including the VPN screens, so on that phone the
  filter can be turned off from Ruwano with the PIN. The guardian can always turn protection off completely
  with the PIN.
- **Device owner** (optional, set up once by an adult with a computer). Android then keeps the filter
  connected and the app installed, and in Guardian mode also refuses installs from outside the app store, new
  users, a guest, profiles, erasing the phone (factory reset), and date, time and private DNS changes. "Finish
  turning off" in Ruwano gives all of this back to Android.

## What Ruwano does not do

No advertising, no tracking, no selling or sharing of data, no usage statistics sent to anyone, no browsing
history, no location, no photos or camera access, no microphone except while you record a voice note yourself,
and no access to your contacts beyond the one person you pick yourself.

## Children

Ruwano is set up by an adult: a guardian for a child's phone, or an adult for their own phone. It asks for no
personal information from anyone.

## Removing your data

Uninstalling Ruwano removes everything it kept on the phone. Ruwano keeps nothing about you anywhere else.

## Changes and contact

This policy changes when the app changes what it sends. **NEEDS OWNER:** contact address.

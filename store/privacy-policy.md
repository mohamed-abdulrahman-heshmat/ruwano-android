# Ruwano privacy policy

Draft for version 0.6.8. It matches `store/network-requests.md`; change both together.
**NEEDS OWNER:** owner or company name, contact email, effective date, and the public address where this is published.

## Short version

Ruwano has no accounts, no ads, no analytics and no crash reporting. It keeps its settings on your phone.
Two things leave the phone, both only when you turn the matching feature on: the names of the sites your
phone looks up (to a filtering DNS service, encrypted), and, if you switch on the extra online check, site
names sent to a second checking service.

## What leaves your phone

### 1. Website filter (when it is on)

Every app asks a "DNS resolver" for the address of a site before connecting. While the website filter is on,
Ruwano sends these questions (the site name, for example `example.com`) to **Cloudflare for Families**
(`family.cloudflare-dns.com`, at `1.1.1.3` and `1.0.0.3`, or its IPv6 addresses) instead of your internet provider's resolver. The
questions are sent encrypted (DNS over HTTPS). If the encrypted connection cannot be made, Ruwano does not
send them unencrypted; sites then do not open until the connection works again or you turn the filter off.
Cloudflare sees the site name and your IP address, as any DNS resolver does. Ruwano does not see or send the
pages you open, what you type, or anything after the site name. Ruwano does not store the names; it
remembers recent answers in memory for a few minutes so that the same question is not sent again.
Cloudflare's own privacy policy applies to what Cloudflare receives.

### 2. Extra online check (off unless you turn it on in "Your list")

For a site that is not on Ruwano's own list, Ruwano asks **DNS for Family** (`dnsforfamily.com`) whether the
site is an adult site. It sends only the main part of the site name (for example `example.com`), over an
encrypted connection, at most once a week per site. As with any web request, the service also sees your IP
address. Ruwano does not send your phone model, Android version or any identifier with it. Ruwano keeps no
list of the sites you visit: a site found to be adult is saved on your phone only as a one-way code that does
not show its name, so the question is not repeated; other answers are forgotten when the phone restarts; and
all answers are deleted when you turn off the website filter.

## What stays on your phone

- **Screen cover.** When you turn on "Cover people on screen", Ruwano first shows what it will see and asks
  you to continue; then Android asks for your permission to share the screen, each time. While it is on,
  Ruwano sees everything shown on the screen, in every app. It looks at the picture in memory, on the phone,
  to find faces, people and explicit pictures and draw covers over them. It looks for people only while one of
  the apps you chose for the cover is on the screen (in every app while it cannot tell which app is open, or
  when every chosen app was removed). Pictures are never saved, recorded, logged or sent.
- **Which app is open.** With the app watcher on, Ruwano reads which app is in front and how long each app was
  in front today (usage access), to cover apps you or a guardian closed, to keep daily time limits and, if
  you chose apps for the screen cover, to cover people only in those apps. With
  Settings Guard on, it receives the name of the app and of the screen that opened (accessibility service),
  to cover closed apps and, only in child mode set up by a parent, the Android settings screens that would
  switch the protection off, and to remind you when an app you chose for the screen cover opens while the
  cover is off. On Android 12 and later it also draws the screen cover's blocks while the cover runs, because
  Android shows them fully only from this service. It cannot read the
  text on the screen or what you type. Nothing of this is stored or sent. Ruwano shows what each of these
  permissions gives it, and asks you to continue, before Android's own screen opens.
- **Notifications (only with "Quiet notifications" on).** After Ruwano shows what it will see and you
  continue, you allow Notification access in Android's settings. Android then gives Ruwano each new
  notification. Ruwano looks only at which app sent it and whether it is a call, and removes it when that app
  is hidden, paused or closed in Ruwano. It does not read the title or text, and nothing is stored or sent.
  Calls and Ruwano's own notices are never removed.
- **Your settings**, PIN (stored as a salted hash), your lists, the apps chosen for the screen cover, journal
  (encrypted with a key kept in Android's keystore) and counters. They are not included in Android backups.
- **Someone you trust (optional).** If you choose one person to call in a hard moment, Android's own contact
  picker opens and hands Ruwano only the name and number you picked. Ruwano has no contacts permission and
  never sees the rest of your contacts. The name and number stay on the phone; they leave it only when you tap
  Call or WhatsApp, which opens that app with the number.

## You stay in control

Android lets you disconnect or forget Ruwano's VPN, stop screen sharing, and take back any permission in its
own settings at any time, and Ruwano does not prevent that. When the website filter or the screen cover
stops this way, Ruwano shows a notice that it is off. Inside Ruwano, in Self-lock mode, turning the website
filter or the app watcher off and removing an entry from your list wait 90 minutes and then ask you to confirm,
and turning protection off completely waits as long as you chose (24 hours to 7 days); this is a delay you
chose, not a lock on your phone.

## What Ruwano does not do

No advertising, no tracking, no selling or sharing of data for marketing, no usage statistics sent to anyone,
no location, photos, microphone or camera access, and no access to your contacts beyond the one person you
pick yourself.

## Children

Ruwano is set up by an adult: a guardian for a child's phone, or an adult for their own phone. It asks for no
personal information from anyone.

## Removing your data

Uninstalling Ruwano removes everything it kept on the phone. Ruwano keeps nothing about you anywhere else.

## Changes and contact

This policy changes when the app changes what it sends. **NEEDS OWNER:** contact address.

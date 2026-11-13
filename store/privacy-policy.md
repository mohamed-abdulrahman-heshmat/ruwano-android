# Ruwano privacy policy

Draft for version 0.6.1. It matches `store/network-requests.md`; change both together.
**NEEDS OWNER:** owner or company name, contact email, effective date, and the public address where this is published.

## Short version

Ruwano has no accounts, no ads, no analytics and no crash reporting. It keeps its settings on your phone.
Two things leave the phone, both only when you turn the matching feature on: the names of the sites your
phone looks up (to a filtering DNS service), and, if you switch on the extra online check, site names sent to
a second checking service.

## What leaves your phone

### 1. Website filter (when it is on)

Every app asks a "DNS resolver" for the address of a site before connecting. While the website filter is on,
Ruwano sends these questions (the site name, for example `example.com`) to **Cloudflare for Families**
(`1.1.1.3` and `1.0.0.3`) instead of your internet provider's resolver. Cloudflare sees the site name and your
IP address, as any DNS resolver does. These questions are sent as plain DNS, not encrypted. Ruwano does not
see or send the pages you open, what you type, or anything after the site name. Ruwano does not store the
names. Cloudflare's own privacy policy applies to what Cloudflare receives.

### 2. Extra online check (off unless you turn it on in "Your list")

For a site that is not on Ruwano's own list, Ruwano asks **DNS for Family** (`dnsforfamily.com`) whether the
site is an adult site. It sends only the main part of the site name (for example `example.com`), over an
encrypted connection, at most once a week per site. As with any web request, the service also sees your IP
address and a standard header that names your phone model and Android version. The answers are kept on your
phone for one week so the question is not repeated.

## What stays on your phone

- **Screen cover.** When you turn on "Cover people on screen", Android asks for your permission to share the
  screen with Ruwano each time. Ruwano looks at the screen picture in memory, on the phone, to find faces,
  people and explicit pictures and draw covers over them. Pictures are never saved, recorded, logged or sent.
- **Which app is open.** With the strong layer on, Ruwano reads which app is in front (usage access) and, with
  Settings Guard on, the name of the screen that opened (accessibility service). It uses them at that moment
  to cover closed apps and the settings that would switch the protection off. It cannot read the text on the
  screen or what you type. Nothing of this is stored or sent.
- **Your settings**, PIN (stored as a salted hash), your lists, journal and counters. They are not included in
  Android backups.

## What Ruwano does not do

No advertising, no tracking, no selling or sharing of data for marketing, no usage statistics sent to anyone,
no location, contacts, photos, microphone or camera access.

## Children

Ruwano is set up by an adult: a guardian for a child's phone, or an adult for their own phone. It asks for no
personal information from anyone.

## Removing your data

Uninstalling Ruwano removes everything it kept on the phone. Ruwano keeps nothing about you anywhere else.

## Changes and contact

This policy changes when the app changes what it sends. **NEEDS OWNER:** contact address.

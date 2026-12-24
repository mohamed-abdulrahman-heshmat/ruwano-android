# Network requests made by Ruwano after 0.6.14

Source: a search of the code on `main` (`core/DohClient.kt`, `core/DnsRules.kt`, `data/RuwanoVpnService.kt`,
`data/FilterCheck.kt`), the manifest and the release dependency list. No analytics, crash reporting, ads,
WebView, Play services or Firebase component is in the release manifest. The models are inside the app; nothing
is downloaded. The online site check of 0.6.8 ("Check new sites online", DNS for Family) was removed; no code
for it is left.

## What the app sends

| # | To | When | What is sent | How often | Protection |
|---|----|------|--------------|-----------|------------|
| 1 | `https://family.cloudflare-dns.com/dns-query`, reached at `1.1.1.3`, backups `2606:4700:4700::1113`, `1.0.0.3`, `2606:4700:4700::1003` (Cloudflare for Families), TCP port 443 | Only while the website filter is on | Each DNS lookup made by the apps the filter works in (`core/FilterApps.kt`): every browser, the apps the person chose or the suggested ones, the apps whose links are closed, and Ruwano itself; by any app only when Android does not tell Ruwano which browsers the phone has. It holds the site name and the record type, as a DNS-over-HTTPS POST (RFC 8484). Headers: `Host`, `Content-Type`, `Accept`, `Content-Length` only. No `User-Agent`, no cookie, no identifier. Pages, addresses after the name, and content never pass through Ruwano. | Every lookup that is not already remembered. One lookup of `cloudflare.com` each time the filter starts, to check that the resolver answers. | **Encrypted (TLS).** The certificate must be valid for `family.cloudflare-dns.com`. The resolver is reached by IP address, so no plain lookup is made to find it. No fallback to plain DNS: if the resolver cannot be reached, apps get an error answer (SERVFAIL). Cloudflare sees the phone's IP address, as with any DNS resolver. |

Safe search: lookups for Google, Bing and YouTube hosts are answered with the addresses of
`forcesafesearch.google.com`, `strict.bing.com` and `restrict.youtube.com`. These are lookups sent to the same
resolver as row 1, not extra connections.

Filter check: `filter-check.ruwano.invalid` is looked up through Android to see whether lookups reach the
filter. Ruwano's own filter answers it on the phone. Only when lookups go around the filter does the phone's
other resolver receive this made-up name, which says nothing about the person (the result is how Ruwano knows
the filter is bypassed).

## What the app does not send

- Screen pictures. "Cover people on screen" works in memory on the phone. Frames are never written to storage,
  logged or put into error messages. Log lines with box positions and model scores exist in debug builds only.
- App names, window names, scroll distances, the list of installed apps, notifications, the PIN, the journal,
  the day counter, the trusted person's name or number.
- Usage statistics. MediaPipe (the face and person models) would report usage counts to Google through the
  `datatransport` library. Its manifest parts are removed, so each report is dropped before it is stored or sent;
  the build fails if they return (`verify<Variant>NoTelemetry`).
- Any device identifier. The app has no advertising id, install id, account, or phone model in any request.

## Opened by the person, not sent by the app

- Call or WhatsApp to the trusted person opens that app with the number.
- The row for Ruwano's channel (once a link is set) opens WhatsApp. Ruwano adds nothing about the person.
- The privacy policy is shown inside the app. **NEEDS OWNER:** the same text must also be published at a public
  address for the Play listing.

## Kept on the phone (not sent)

- Answers of the resolver: in memory only, for the time the resolver allows and at most 5 minutes, at most
  300 names. Never written to storage; gone when the filter stops.
- Counters of closed sites and apps (numbers only, no names).

## Where this differs from "nothing leaves the device"

Row 1 only: site names go to Cloudflare whenever the filter is on, encrypted. This is disclosed in the app
before the VPN starts, and in the Play Data safety form (see `store/play-console-answers.md`).

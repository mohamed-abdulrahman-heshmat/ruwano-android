# Network requests made by Ruwano 0.6.8

Source: a search of the code, the merged release manifest, the release dependency list and the strings in the
release code, on branch `release/store-ready`. No analytics, crash reporting, ads, WebView, Play services or
Firebase component is in the release manifest. The models are inside the app; nothing is downloaded.

## What the app sends

| # | To | When | What is sent | How often | Protection |
|---|----|------|--------------|-----------|------------|
| 1 | `https://family.cloudflare-dns.com/dns-query`, reached at `1.1.1.3`, backups `2606:4700:4700::1113`, `1.0.0.3`, `2606:4700:4700::1003` (Cloudflare for Families, IPv4 and IPv6), TCP port 443 | Only while the website filter is on | Each DNS lookup made on the phone by any app: the site name and the record type, as a DNS-over-HTTPS POST (RFC 8484). Headers: `Host`, `Content-Type`, `Accept`, `Content-Length` only. No `User-Agent`, no cookie, no identifier. Nothing else from the traffic; pages, addresses after the name, and content never pass through Ruwano. | Every lookup that is not already remembered. One extra lookup of `cloudflare.com` each time the filter starts (to check the resolver answers). | **Encrypted (TLS).** The certificate must be valid for `family.cloudflare-dns.com`. The resolver is reached by IP address, so no plain lookup is made to find it. There is no fallback to plain DNS: if the resolver cannot be reached, apps get an error answer (SERVFAIL). The phone's IP address is visible to Cloudflare, as with any DNS resolver. |
| 2 | `https://dnsforfamily.com/api/checkHost?hostnames[]=<name>` (HTTPS GET) | Only if the person turned on "Check new sites online" in "Your list" (off by default) and the website filter is on | The registrable part of the site name only, for example `example.com` for `news.example.com` (last two labels, three for names like `example.co.uk`). It is in the URL query. Headers: `User-Agent: Ruwano` (a fixed word, the same on every phone) and `Accept: application/json`. No phone model, no Android version, no account, no identifier. | At most once a week per site name. Names on an internal never-ask list, local names and IP addresses are not sent. | HTTPS, redirects not followed, answer limited to 16 KB. |

Safe search: lookups for Google, Bing and YouTube hosts are answered with the addresses of
`forcesafesearch.google.com`, `strict.bing.com` and `restrict.youtube.com`. These are lookups sent to the same
resolver as row 1, not extra connections.

The site check in row 2 looks up `dnsforfamily.com` like any other app, so that lookup is also row 1.

## What the app does not send

- Screen pictures. "Cover people on screen" works in memory on the phone. Frames are never written to storage,
  logged or put into error messages. Log lines with box positions and model scores exist in debug builds only.
- App names, window names, the list of installed apps, the PIN, the journal, counters.
- Usage statistics. MediaPipe (the face and person models) would report usage counts to Google through the
  `datatransport` library. Its manifest parts are removed, so each report is dropped before it is stored or sent;
  the build fails if they return (`verify<Variant>NoTelemetry`).
- Any device identifier. The app has no advertising id, install id, account, or phone model in any request.

## Opened by the person, not sent by the app

- "Privacy policy" in Settings opens `https://ruwano.app/privacy` in the browser. **NEEDS OWNER:** this address
  must exist before release.

## Kept on the phone (not sent)

- Answers of the resolver: in memory only, for the time the resolver allows and at most 5 minutes, at most
  300 names. Never written to storage; gone when the filter stops.
- Answers of the online check: no list of sites. Open answers stay in memory only, for a week at most. A site
  found to be adult is saved as a one-way code (SHA-256 of the name), never the name, at most 2000
  (`ruwano_sites` preferences). Every answer is deleted when the website filter is turned off (0.6.12).
- Counters of closed sites and apps (numbers only, no names).

## Where this differs from "nothing leaves the device"

1. Row 1: site names go to Cloudflare whenever the filter is on, encrypted. Disclosed in the app before the
   VPN starts.
2. Row 2: site names go to DNS for Family when the online check is on. Opt-in. Options for the owner are in
   `OWNER_DECISIONS.md` (send nothing, ask per use, use the encrypted resolver only, keep).

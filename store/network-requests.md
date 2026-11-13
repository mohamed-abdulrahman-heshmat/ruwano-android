# Network requests made by Ruwano 0.6.1

Source: a search of the code, the merged release manifest, the release dependency list (117 packages) and the
strings in the release code, on branch `release/store-ready`. No analytics, crash reporting, ads, WebView,
Play services or Firebase component is in the release manifest. The models are inside the app; nothing is downloaded.

## What the app sends

| # | To | When | What is sent | How often | Protection |
|---|----|------|--------------|-----------|------------|
| 1 | `1.1.1.3`, fallback `1.0.0.3` (Cloudflare for Families), UDP port 53 | Only while the website filter is on | Each DNS lookup made on the phone by any app: the site name and the record type. Nothing else from the traffic; pages, addresses after the name, and content never pass through Ruwano. | Every lookup. One extra lookup of `cloudflare.com` each time the filter starts (to check the resolver answers). | **Not encrypted** (plain DNS). The phone's IP address is visible to Cloudflare, as with any DNS resolver. |
| 2 | `https://dnsforfamily.com/api/checkHost?hostnames[]=<name>` (HTTPS GET) | Only if the person turned on the online check in "Your list" (off by default) and the website filter is on | The registrable part of the site name only, for example `example.com` for `news.example.com` (last two labels, three for names like `example.co.uk`). It is in the URL query. Android's default `User-Agent` header is also sent; it contains the phone model and Android build. No account, no identifier made by Ruwano. | At most once a week per site name. Names on an internal never-ask list, local names and IP addresses are not sent. | HTTPS, redirects not followed, answer limited to 16 KB. |

Safe search: lookups for Google, Bing and YouTube hosts are answered with the addresses of
`forcesafesearch.google.com`, `strict.bing.com` and `restrict.youtube.com`. These are lookups sent to the same
resolver as row 1, not extra connections.

## What the app does not send

- Screen pictures. "Cover people on screen" works in memory on the phone. Frames are never written to storage,
  logged or put into error messages. The log line with box positions exists in debug builds only.
- App names, window names, the list of installed apps, the PIN, the journal, counters.
- Usage statistics. MediaPipe (the face and person models) would report usage counts to Google through the
  `datatransport` library. Its manifest parts are removed, so each report is dropped before it is stored or sent;
  the build fails if they return (`verify<Variant>NoTelemetry`).

## Opened by the person, not sent by the app

- "Privacy policy" in Settings opens `https://ruwano.app/privacy` in the browser. **NEEDS OWNER:** this address
  must exist before release.

## Kept on the phone (not sent)

- Answers of the online check: site name plus open/closed, for one week, at most 2000 names
  (`ruwano_sites` preferences). Cleared when the filter is turned off by the guardian.
- Counters of closed sites and apps (numbers only, no names).

## Where this differs from "nothing leaves the device"

1. Row 1: site names go to Cloudflare whenever the filter is on. Disclosed in the app before the VPN starts.
2. Row 2: site names go to DNS for Family when the online check is on. Opt-in. **NEEDS OWNER** (behaviour not
   changed in this pass). Options: (a) keep as is; (b) send a fixed `User-Agent` so the phone model is not sent;
   (c) remove the online check and rely on the resolver and the built-in list; (d) replace it with a list on the
   phone. A hash of the name is not possible with this service: its API takes plain names.
3. Row 1 is plain DNS. **NEEDS OWNER:** Google Play's VpnService policy says apps "must encrypt the data from
   the device to the VPN tunnel endpoint". Ruwano's tunnel ends on the phone itself, but a reviewer may read
   the rule as covering the lookups. Option: DNS over TLS or HTTPS to `family.cloudflare-dns.com`.

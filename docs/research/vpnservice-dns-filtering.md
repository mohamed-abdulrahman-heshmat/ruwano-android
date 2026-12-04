# VpnService DNS-only filtering with the disclosed resolver

Issue: #3. Context: `docs/project-brief.md` section 8.1, `docs/adr/0004-disclosed-external-dns-resolver.md`.
All sources accessed 2026-11-07. Status tags: VERIFIED (stated by a primary source), UNVERIFIED (not stated by a primary source I could read; needs a device test or another source).

## Short answer

A DNS-only VpnService is feasible and the Android API supports the shape. It is reliable only for lookups that go through the system resolver. It cannot see or stop encrypted DNS that apps send straight to an IP (DoT, DoH by IP), unless those IPs are also routed into the tunnel and dropped. Cloudflare for Families does adult and malware blocking, but its docs do not mention SafeSearch or YouTube Restricted Mode, so those rewrites must be done by Ruwano inside the tunnel. Several behaviours (queries reaching a virtual DNS IP, Private DNS interaction, captive portals, battery) have no primary-source statement and need the device spike.

## 1. Routing only DNS

- VERIFIED: routes select traffic by destination address: "Add at least one route if you want the system to send traffic through the VPN interface. Routes filter by destination addresses." [VPN guide](https://developer.android.com/develop/connectivity/vpn) (2026-11-07). Longest prefix wins ([VpnService.Builder](https://developer.android.com/reference/android/net/VpnService.Builder), 2026-11-07).
- VERIFIED: `addDnsServer` sets the DNS servers for the VPN connection; "If none is set, the DNS servers of the default network will be used." Same Builder page.
- VERIFIED gotcha: "if no address, route or DNS server of a specific family (IPv4 or IPv6) is added to this VPN, then all outgoing traffic of that family is blocked. If any address, route or DNS server is added, that family is allowed." `allowFamily(int)` lets a family fall through to the underlying network. Same Builder page. Consequence: an IPv4-only config blocks all IPv6 traffic unless `allowFamily(AF_INET6)` (or an IPv6 address) is set. Test both ways.
- VERIFIED: traffic not routed into the VPN is not touched by it. Excluded apps in per-app lists behave "as if the VPN wasn't running"; lists must be set before `establish()` ([VPN guide](https://developer.android.com/develop/connectivity/vpn)).
- Design that follows (my inference, not a documented recipe): `addAddress` for the tun interface, `addDnsServer(<virtual IP>)`, `addRoute(<virtual IP>/32)`, `allowFamily` for the other family, no default route. UNVERIFIED: that the system resolver sends queries to that virtual IP through the tun on all Android versions and OEMs. No primary source describes a DNS-only split. Needs a spike on API 24+ devices.
- VERIFIED: the app must `protect()` its own upstream socket to avoid a loop, after `prepare()`, before `establish()` ([VPN guide](https://developer.android.com/develop/connectivity/vpn)). Forwarding to Cloudflare over a protected socket is therefore allowed.

## 2. Resolver facts (ADR 0004)

All from [Cloudflare 1.1.1.1 setup](https://developers.cloudflare.com/1.1.1.1/setup/) (2026-11-07):
- VERIFIED: malware and adult blocking: IPv4 1.1.1.3 / 1.0.0.3, IPv6 2606:4700:4700::1113 / ::1003. Malware only: 1.1.1.2 / 1.0.0.2, 2606:4700:4700::1112 / ::1002.
- VERIFIED: DoH `https://family.cloudflare-dns.com/dns-query`; DoT `family.cloudflare-dns.com` port 853.
- VERIFIED: a blocked domain resolves to `0.0.0.0` (not NXDOMAIN). Test domains `nudity.testcategory.com`, `malware.testcategory.com`.
- VERIFIED: the page does not mention SafeSearch, YouTube Restricted Mode, or how categories are built. Miscategorization goes through a Cloudflare Radar feedback form.
- Android Private DNS hostnames are the same ([Cloudflare Android setup](https://developers.cloudflare.com/1.1.1.1/setup/android/), 2026-11-07).
- UNVERIFIED: Cloudflare's logging/retention terms for the Families endpoints (the page only says "same privacy commitments as the standard resolver"). The ADR 0004 disclosure text must cite Cloudflare's privacy page, which I did not fetch.

## 3. SafeSearch and YouTube rewrites

Cloudflare does not provide these, so Ruwano's tunnel must answer those names itself.
- Google SafeSearch: VERIFIED. Set `www.google.com` as a CNAME for `forcesafesearch.google.com`, and do the same for other Google country domains users visit; it applies to every browser on the network ([Google Search Help](https://support.google.com/websearch/answer/186669), 2026-11-07).
- Bing: VERIFIED via search-result summary only (page body not read directly): `www.bing.com` CNAME `strict.bing.com`; also `edgeservices.bing.com` for the Edge sidebar ([Microsoft Support](https://support.microsoft.com/en-us/bing/blocking-explicit-content-with-safesearch), 2026-11-07). `nochatstrict.bing.com` appears only in a Tech Community thread: UNVERIFIED.
- YouTube: VERIFIED. CNAME `www.youtube.com`, `m.youtube.com`, `youtubei.googleapis.com`, `youtube.googleapis.com`, `www.youtube-nocookie.com` to `restrict.youtube.com` (Strict) or `restrictmoderate.youtube.com` (Moderate). Do not CNAME `youtube.com`, `s.ytimg.com`, `youtu.be`, `googleapis.com`, `youtubeeducation.com`. Google says the HTTP-header option is not supported for core applications, and the setup is not recommended for ISP customer networks ([Google Workspace Help](https://knowledge.workspace.google.com/admin/youtube/control-youtube-content-available-to-users), 2026-11-07). Strict hides comments ([Workspace Help](https://knowledge.workspace.google.com/admin/youtube/manage-your-organizations-youtube-settings), 2026-11-07).
- UNVERIFIED: whether the YouTube Android app and in-app WebViews honor the CNAME. Test on device.
- The rewrite needs DNS message parsing and synthesis in the tunnel (RFC 1035, not fetched). It only affects lookups that reach our tunnel; apps with their own encrypted DNS skip it (section 4).

## 4. DoT/DoH bypass handling

- VERIFIED consequence of section 1: with only the virtual DNS IP routed, an app talking DoT/DoH to a public IP goes around the tunnel and Ruwano never sees it. The Builder docs offer no port-based routing, only destination prefixes. So "drop port 853" cannot be done by port. Options: (a) add routes for known public resolver IP prefixes into the tun and drop those packets (needs a maintained IP list; source UNVERIFIED); (b) answer NXDOMAIN or `0.0.0.0` for known DoH hostnames (works only when the app resolves the name through us; fails for hardcoded or bootstrap IPs).
- Firefox canary `use-application-dns.net`: Mozilla's support page did not load (UNVERIFIED from that page). Mozilla's bug tracker describes the mechanism: an error or an answer with no A/AAAA disables Firefox's default-on DoH, and it applies only to default-enabled DoH, not to users who turned DoH on themselves ([bug 1614751](https://bugzilla.mozilla.org/show_bug.cgi?id=1614751), via search summary 2026-11-07). Partially verified.
- Chrome Secure DNS and other browser DoH behaviour: no primary source fetched. UNVERIFIED.
- Android Private DNS: VERIFIED. Strict when `LinkProperties.getPrivateDnsServerName()` is non-null; opportunistic when null and `isPrivateDnsActive()`; apps doing their own lookups must follow this ([LinkProperties](https://developer.android.com/reference/android/net/LinkProperties), 2026-11-07, via summary). UNVERIFIED: which wins when a VPN supplies its own DNS server and the user has strict Private DNS. AOSP `DnsManager.java` and netd `PrivateDnsConfiguration.cpp` hold the answer; the main-branch URL I tried returned 404, and third-party discussion was contradictory. Spike needed. This also decides whether "Private DNS to the same resolver" (brief 8.1 backup) is viable, and it cannot do SafeSearch rewrites since Cloudflare provides none.
- The brief's "no promise against obfuscated VPNs" stays right; nothing here lets us verify more.

## 5. Wi-Fi/mobile switch and captive portals

- VERIFIED: `VpnService.Builder.setUnderlyingNetworks(Network[])` sets the networks for the VPN's upstream connections. Null/empty semantics were not in the text I could read: UNVERIFIED. Track default-network changes with `ConnectivityManager` callbacks ([Read network state](https://developer.android.com/develop/connectivity/network-ops/reading-network-state), 2026-11-07).
- UNVERIFIED: whether a protected upstream socket survives a network switch. Plan: re-create the socket on each network change and measure the gap.
- VERIFIED: `NET_CAPABILITY_CAPTIVE_PORTAL` marks a probed captive network; after login it gains `NET_CAPABILITY_VALIDATED` and loses the captive flag (same page).
- VERIFIED: the Android CDD requires captive-portal detection on any network type, cleartext DNS for portal sign-in under strict Private DNS, and that apps are not routed through the captive network during sign-in if another network exists ([CDD 7.4.5.3](https://android.googlesource.com/platform/compatibility/cdd/+/refs/heads/master/7_hardware-compatibility/7_4_data-connectivity.md), 2026-11-07). The CDD never mentions VPNs, so how portal sign-in behaves while our VPN owns DNS is UNVERIFIED. Portals often need their own unfiltered DNS first.
- The failure policy `[OPEN]` in brief 8.1 cannot be settled by sources. Signals available: captive flag, validated flag, resolver reachability. Choices stay fail-open with visible status, or fail-closed in Guardian mode.

## 6. onRevoke and VPN conflicts

- VERIFIED: only one VPN service per user/profile; starting another stops the existing one ([VPN guide](https://developer.android.com/develop/connectivity/vpn), [VpnService](https://developer.android.com/reference/android/net/VpnService)).
- VERIFIED: `onRevoke()` is called when the user disconnects or forgets the VPN, turns off always-on, or another app takes over; it may not run on the main thread; when called, "an alternative network interface is already routing traffic". Close the tun fd. The network is also restored if the app crashes or is killed.
- Consequence (inference): after revoke, traffic flows unfiltered, so protection is silently gone. Set Needs attention from `onRevoke()`, and also check periodically for a kill without `onRevoke()` (`prepare()` non-null; detecting another VPN via `TRANSPORT_VPN` is UNVERIFIED here).
- VERIFIED: `establish()` returns null if not prepared or revoked; call `prepare()` every time because another app may have become the VPN since.
- VERIFIED: always-on VPN (Android 7.0+) starts the service at boot; "Block connections without VPN" blocks all non-VPN traffic and is queryable with `isLockdownEnabled()`; apps lose connectivity before the VPN connects ([VPN guide](https://developer.android.com/develop/connectivity/vpn)). UNVERIFIED: how lockdown treats traffic that a DNS-only tun does not route. Test before recommending lockdown.
- The system shows a key icon and notification; a non-dismissible app notification is expected. Disclose this in the UI.

## 7. Battery and foreground service

- VERIFIED: on Android 8.0+ the VPN service must promote itself to the foreground or be shut down ([VPN guide](https://developer.android.com/develop/connectivity/vpn)).
- VERIFIED: from Android 14 a foreground service needs a declared type; `systemExempted` is allowed for "VPN apps (configured using Settings > Network & Internet > VPN)" ([FGS types](https://developer.android.com/develop/background-work/services/fgs/service-types), 2026-11-07). What Play expects for VpnService: UNVERIFIED (Play policy page not fetched).
- Battery cost: no primary numbers. UNVERIFIED. Only DNS packets enter the tunnel, so per-packet work is small; costs are wakeups on lookups and a held foreground service. The brief's Windows latency claim is vendor-style; measure on Android (added per-lookup latency; daily battery share via `dumpsys batterystats`).

## Spike list (all UNVERIFIED above)

1. System resolver reaches a /32-routed virtual DNS IP across API 24-36 and OEMs.
2. Private DNS strict/automatic versus VPN-provided DNS.
3. Upstream socket and `setUnderlyingNetworks` behaviour on Wi-Fi/mobile handover.
4. Captive-portal sign-in with our VPN active.
5. Lockdown with DNS-only routes.
6. YouTube app and WebView honoring the CNAME rewrites.
7. Chrome/Firefox/other browser DoH behaviour; source for a known-resolver IP list.
8. Cloudflare privacy/retention page for the ADR 0004 disclosure.
9. Battery and latency numbers.
10. Play policy for VpnService and its foreground service type.

package com.ruwano.launcher.core

sealed interface DnsDecision {
    /** Ask the filtering resolver as usual. */
    data object Allow : DnsDecision

    /** Answer "no such name": the site or app is Closed. */
    data object Closed : DnsDecision

    /** Look up [target] instead and answer with its addresses (SafeSearch, YouTube Strict). */
    data class Rewrite(val target: String) : DnsDecision
}

/**
 * Seam 3 of the brief: (domain, mode) to allow, Closed or rewrite.
 * Domain packs follow brief D-24; the app and image-host packs apply in Guardian mode only (Self-lock keeps
 * the adult's own apps; the resolver still filters adult sites for both modes).
 */
object DnsRules {
    /** Cloudflare for Families (malware and adult content). Disclosed in the UI, brief D-12. */
    const val RESOLVER_PRIMARY = "1.1.1.3"
    const val RESOLVER_SECONDARY = "1.0.0.3"

    /** The same resolver's published IPv6 addresses, for networks that cannot reach the IPv4 ones. */
    const val RESOLVER_PRIMARY_V6 = "2606:4700:4700::1113"
    const val RESOLVER_SECONDARY_V6 = "2606:4700:4700::1003"

    /**
     * The order the lookups try them in. IPv4 and IPv6 alternate, so a network that blocks one family
     * still gets an answer within one lookup's time (seen on a home network that dropped every Cloudflare
     * IPv4 address while IPv6 worked).
     */
    val RESOLVER_ADDRESSES = listOf(RESOLVER_PRIMARY, RESOLVER_PRIMARY_V6, RESOLVER_SECONDARY, RESOLVER_SECONDARY_V6)

    /**
     * Well-known public resolvers that an app, a browser's secure DNS, or Android's Private DNS could ask
     * instead of the phone's own resolver, which is the filter (council review of 0.6.11). The tunnel routes
     * them too: a plain lookup sent to one of them is answered by the filter like any other, and anything else
     * sent to them (DNS over HTTPS or TLS) goes nowhere, so the app falls back to the phone's resolver or
     * fails, and never gets around the filter. IPv4 only, like the tunnel. Never the filtering resolver.
     */
    val PUBLIC_RESOLVERS = listOf(
        "1.1.1.1", "1.0.0.1", "1.1.1.2", "1.0.0.2", // Cloudflare (the unfiltered and malware-only ones)
        "8.8.8.8", "8.8.4.4", // Google
        "9.9.9.9", "149.112.112.112", "9.9.9.10", "149.112.112.10", "9.9.9.11", "149.112.112.11", // Quad9
        "208.67.222.222", "208.67.220.220", // OpenDNS
        "94.140.14.14", "94.140.15.15", "94.140.14.140", "94.140.14.141", // AdGuard
        "76.76.2.0", "76.76.10.0", // Control D
        "194.242.2.2", "194.242.2.3", // Mullvad
        "185.222.222.222", "45.11.45.11", // DNS.SB
        "77.88.8.8", "77.88.8.1", // Yandex
        "8.26.56.26", "8.20.247.20", // Comodo
        "4.2.2.1", "4.2.2.2", // Level 3
    )

    /** The name in the resolver's certificate. Lookups go to the addresses above over HTTPS, see [DohClient]. */
    const val RESOLVER_HOST = "family.cloudflare-dns.com"

    private const val GOOGLE_SAFE = "forcesafesearch.google.com"
    private const val BING_STRICT = "strict.bing.com"
    private const val YOUTUBE_STRICT = "restrict.youtube.com"

    private val googleHost = Regex("^(www\\.)?google\\.[a-z]{2,3}(\\.[a-z]{2})?$")
    private val bingHosts = setOf("bing.com", "www.bing.com")
    private val youtubeHosts = setOf(
        "www.youtube.com", "m.youtube.com", "youtubei.googleapis.com", "youtube.googleapis.com",
        "www.youtube-nocookie.com",
    )

    /** Encrypted-DNS endpoints and the Firefox canary: closing them keeps lookups on this tunnel. */
    private val encryptedDns = listOf(
        "dns.google", "dns.google.com", "cloudflare-dns.com", "mozilla.cloudflare-dns.com", "one.one.one.one",
        "dns.quad9.net", "dns9.quad9.net", "doh.opendns.com", "dns.adguard.com", "dns.nextdns.io",
        "doh.cleanbrowsing.org", "use-application-dns.net",
    )

    /** Other search engines (Google stays open). */
    private val searchEngines = listOf(
        "duckduckgo.com", "yandex.com", "yandex.ru", "search.brave.com", "startpage.com", "ecosia.org",
        "search.yahoo.com", "ask.com", "baidu.com",
    )

    private val imageHosts = listOf("pinterest.com", "pinimg.com", "imgur.com", "tumblr.com")

    private val appPacks = listOf(
        "telegram.org", "t.me", "telegram.me", "discord.com", "discord.gg", "discordapp.com", "discordapp.net",
        "reddit.com", "redd.it", "redditmedia.com", "redditstatic.com", "x.com", "twitter.com", "t.co", "twimg.com",
        "snapchat.com", "snap.com", "sc-cdn.net",
    )

    /** Hook-up and dating sites. Gambling is not closed: not the app's purpose (owner decision, 0.6.6). */
    private val dating = listOf("tinder.com", "bumble.com", "badoo.com", "okcupid.com", "match.com", "hinge.co")

    // Pre-computed lists to eliminate allocations in the high-frequency packet loop
    private val guardianBlocked = imageHosts + appPacks

    fun decide(name: String, mode: Mode): DnsDecision {
        val host = name.trim('.').lowercase()
        // Order matters: the first rule that fits decides.
        return when {
            host.isEmpty() -> DnsDecision.Allow
            encryptedDns.any { inDomain(host, it) } -> DnsDecision.Closed
            googleHost.matches(host) -> DnsDecision.Rewrite(GOOGLE_SAFE)
            host in bingHosts -> DnsDecision.Rewrite(BING_STRICT)
            host in youtubeHosts -> DnsDecision.Rewrite(YOUTUBE_STRICT)
            searchEngines.any { inDomain(host, it) } -> DnsDecision.Closed
            dating.any { inDomain(host, it) } -> DnsDecision.Closed
            mode == Mode.Guardian && guardianBlocked.any { inDomain(host, it) } -> DnsDecision.Closed
            else -> DnsDecision.Allow
        }
    }

    /**
     * Encrypted-DNS endpoints are closed all day by browsers probing them. That is the filter keeping lookups
     * on the tunnel, not a site the person tried to open, so it is not counted as "closed".
     */
    fun isPlumbing(name: String): Boolean {
        val host = name.trim('.').lowercase()
        return encryptedDns.any { inDomain(host, it) }
    }

    private fun inDomain(host: String, domain: String) = host == domain || host.endsWith(".$domain")
}

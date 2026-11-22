package com.ruwano.launcher.core

sealed interface DnsDecision {
    /** Ask the filtering resolver as usual. */
    data object Allow : DnsDecision

    /** Answer "no such name": the site or app is Closed. */
    data object Closed : DnsDecision

    /** Look up [target] instead and answer with its addresses (SafeSearch, YouTube Strict). */
    data class Rewrite(val target: String) : DnsDecision

    /** Answer [DnsRules.CANARY_ADDRESS]: the phone's own check that its lookups reach this filter. */
    data object Canary : DnsDecision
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

    /** The name in the resolver's certificate. Lookups go to the addresses above over HTTPS, see [DohClient]. */
    const val RESOLVER_HOST = "family.cloudflare-dns.com"

    /**
     * The real check that the phone's lookups reach the filter (council review of 0.6.12). Only this filter
     * answers this name, with [CANARY_ADDRESS]; on any real resolver the reserved ".invalid" ending has no
     * answer. So a lookup of it that does not come back with that address went around the filter: Android's
     * Private DNS, another app, or anything else. Guessing from Android's Private DNS setting gave false alarms
     * on Android 9, which does not apply it to a VPN at all.
     */
    const val CANARY_NAME = "filter-check.ruwano.invalid"
    val CANARY_ADDRESS: List<Int> = listOf(10, 111, 222, 9)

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
            host == CANARY_NAME -> DnsDecision.Canary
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

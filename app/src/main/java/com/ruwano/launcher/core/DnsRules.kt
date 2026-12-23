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

    /** [CANARY_NAME] under a label of its own ([nonce]), so no lookup is answered from an earlier one. */
    fun canaryName(nonce: Long): String = "c" + java.lang.Long.toHexString(nonce) + "." + CANARY_NAME

    /**
     * The address this filter answers for [host], a canary name: 10.x.y.z, with x.y.z from an HMAC of the name's first
     * label under this install's own [secret]. A resolver someone runs to fake the check cannot know the secret (it
     * stays in Ruwano's private storage), so the fixed [CANARY_ADDRESS] it could copy no longer passes (council review).
     */
    fun canaryAddress(host: String, secret: ByteArray): ByteArray {
        val label = host.lowercase().removeSuffix(".").substringBefore('.')
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(secret, "HmacSHA256"))
        val h = mac.doFinal(label.toByteArray(Charsets.US_ASCII))
        return byteArrayOf(CANARY_ADDRESS[0].toByte(), h[0], h[1], h[2])
    }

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
        "quad9.net", "doh.opendns.com", "doh.familyshield.opendns.com", "dns.adguard.com", "adguard-dns.com",
        "nextdns.io", "cleanbrowsing.org", "controld.com", "dns.sb", "dns0.eu", "dns.mullvad.net",
        "doh.xfinity.com", "private.canadianshield.cira.ca", "dns.alidns.com", "doh.pub", "dns.switch.ch",
        "use-application-dns.net", "odvr.nic.cz", "dot.sb", "doh.applied-privacy.net", "dns.digitale-gesellschaft.ch",
        "ordns.he.net", "doh.libredns.gr", "dns.twnic.tw", "doh.ffmuc.net", "dns.njal.la",
        // Discovery of Designated Resolvers (RFC 9462): it hands a browser an encrypted resolver to use instead.
        "resolver.arpa",
    )

    /**
     * Public resolvers a browser or app can be set to use by address ("https://1.1.1.1/dns-query", DNS over TLS to
     * 9.9.9.9, plain lookups to 8.8.8.8). Their addresses are routed into the filter's tunnel: plain lookups to them
     * are answered by the filter, anything else to them goes nowhere, so the browser falls back to the phone's
     * lookups. Ruwano's own resolver ([RESOLVER_ADDRESSES]) is never in this list.
     */
    val PUBLIC_RESOLVERS_V4 = listOf(
        "8.8.8.8", "8.8.4.4", "1.1.1.1", "1.0.0.1", "1.1.1.2", "1.0.0.2", "9.9.9.9", "149.112.112.112",
        "9.9.9.10", "149.112.112.10", "9.9.9.11", "149.112.112.11", "208.67.222.222", "208.67.220.220",
        "208.67.222.123", "208.67.220.123", "94.140.14.14", "94.140.15.15", "94.140.14.140", "94.140.14.141",
        "185.228.168.9", "185.228.169.9", "185.228.168.168", "185.228.169.168", "76.76.2.0", "76.76.10.0",
        "45.90.28.0", "45.90.30.0", "194.242.2.2", "193.110.81.0", "185.253.5.0", "223.5.5.5", "223.6.6.6",
        "119.29.29.29", "1.12.12.12", "120.53.53.53", "185.222.222.222", "45.11.45.11", "101.101.101.101",
        "64.6.64.6", "156.154.70.1", "77.88.8.8", "77.88.8.1", "193.17.47.1", "185.43.135.1", "74.82.42.42",
        "185.95.218.42", "185.95.218.43", "146.255.56.98",
    )

    /** The same for IPv6. The tunnel drops what it gets for these; nothing goes around it to them. */
    val PUBLIC_RESOLVERS_V6 = listOf(
        "2001:4860:4860::8888", "2001:4860:4860::8844", "2606:4700:4700::1111", "2606:4700:4700::1001",
        "2606:4700:4700::1112", "2606:4700:4700::1002", "2620:fe::fe", "2620:fe::9", "2620:fe::10", "2620:fe::11",
        "2620:119:35::35", "2620:119:53::53", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff", "2001:148f:ffff::1",
        "2001:148f:fffe::1", "2001:470:20::2",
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
            host == CANARY_NAME || host.endsWith(".$CANARY_NAME") -> DnsDecision.Canary
            encryptedDns.any { inDomain(host, it) } || encryptedDnsByName(host) -> DnsDecision.Closed
            googleHost.matches(host) -> DnsDecision.Rewrite(GOOGLE_SAFE)
            host in bingHosts -> DnsDecision.Rewrite(BING_STRICT)
            host in youtubeHosts -> DnsDecision.Rewrite(YOUTUBE_STRICT)
            searchEngines.any { inDomain(host, it) } -> DnsDecision.Closed
            dating.any { inDomain(host, it) } -> DnsDecision.Closed
            mode == Mode.Guardian && guardianBlocked.any { inDomain(host, it) } -> DnsDecision.Closed
            else -> DnsDecision.Allow
        }
    }

    /** Closed in Guardian mode whatever is approved: the picture hosts and the sharing apps' sites. */
    fun closedInGuardian(name: String): Boolean = guardianBlocked.any { inDomain(name, it) }

    private fun inDomain(host: String, domain: String) = host == domain || host.endsWith(".$domain")

    /**
     * A resolver not on the list but named as one ("doh.example.net", "dot.example.net"): a browser set to it sends every
     * lookup around the filter, and nothing on the phone can see that afterwards.
     */
    private fun encryptedDnsByName(host: String) =
        host.startsWith("doh.") || host.startsWith("dot.") || host.startsWith("dns-over-https.") || host.startsWith("dns-over-tls.")
}

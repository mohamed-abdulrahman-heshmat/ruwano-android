package com.ruwano.launcher.core

/**
 * Site names the website filter closes on its own, on top of the filtering resolver: a short list shipped with
 * the app, and answers from the online site check kept for a week. Pure, so it is unit-tested.
 */
object SiteList {
    const val CACHE_MS = 7L * 24 * 3600 * 1000

    /**
     * Never sent to the online check: very common services that are not adult sites. This keeps most lookups
     * on the phone and the check fast.
     */
    private val neverAsk = setOf(
        "google.com", "gstatic.com", "googleapis.com", "googleusercontent.com", "googlevideo.com", "youtube.com",
        "ytimg.com", "ggpht.com", "android.com", "gvt1.com", "gvt2.com", "app-measurement.com", "doubleclick.net",
        "facebook.com", "fbcdn.net", "instagram.com", "cdninstagram.com", "whatsapp.com", "whatsapp.net",
        "microsoft.com", "windows.com", "live.com", "office.com", "bing.com", "apple.com", "icloud.com",
        "amazon.com", "amazonaws.com", "cloudfront.net", "akamaihd.net", "akamaized.net", "cloudflare.com",
        "wikipedia.org", "wikimedia.org", "samsung.com", "xiaomi.com", "miui.com", "huawei.com", "oppo.com",
        "linkedin.com", "licdn.com", "tiktokcdn.com", "netflix.com", "spotify.com", "dnsforfamily.com",
    )

    fun normalize(name: String): String = name.trim().trim('.').lowercase()

    /** "a.b.example.com" gives a.b.example.com, b.example.com, example.com. */
    fun suffixes(host: String): List<String> {
        val parts = host.split('.')
        if (parts.size < 2) return listOf(host)
        return (0..parts.size - 2).map { parts.drop(it).joinToString(".") }
    }

    fun parse(lines: Sequence<String>): Set<String> =
        lines.map { normalize(it) }.filter { it.isNotEmpty() && !it.startsWith("#") }.toHashSet()

    fun listed(host: String, list: Set<String>): Boolean = suffixes(normalize(host)).any { it in list }

    /** Whether a name may be sent to the online check at all: a real public name, not a common service. */
    fun worthAsking(name: String): Boolean {
        val host = normalize(name)
        if (!host.contains('.') || host.length > 253) return false
        if (host.endsWith(".arpa") || host.endsWith(".local") || host.endsWith(".lan")) return false
        if (host.all { it.isDigit() || it == '.' || it == ':' }) return false
        return suffixes(host).none { it in neverAsk }
    }

    /** The name to check online: the registrable part (last two labels, three for short country pairs). */
    fun checkName(name: String): String {
        val parts = normalize(name).removePrefix("www.").split('.')
        if (parts.size <= 2) return parts.joinToString(".")
        val tld = parts.last()
        val second = parts[parts.size - 2]
        val keep = if (tld.length == 2 && second.length <= 3) 3 else 2
        return parts.takeLast(keep).joinToString(".")
    }

    /** A saved verdict, encoded as "1:time" (closed) or "0:time" (open). */
    /**
     * How a site the online check closed is saved on the phone: a one-way code (SHA-256) of its [checkName], never
     * the name. The saved list then shows no sites, only codes Ruwano can match a new lookup against.
     */
    fun storedKey(checkName: String): String =
        // Hex by hand: String.format would take the phone's digits, which are not 0-9 in every language.
        java.security.MessageDigest.getInstance("SHA-256").digest(checkName.toByteArray(Charsets.UTF_8))
            .joinToString("") { b -> "${HEX[(b.toInt() shr 4) and 0xf]}${HEX[b.toInt() and 0xf]}" }

    private const val HEX = "0123456789abcdef"

    /** A key written by [storedKey], not a site name saved by an earlier version. */
    fun isStoredKey(key: String): Boolean = key.length == 64 && key.all { it in '0'..'9' || it in 'a'..'f' }

    data class Verdict(val blocked: Boolean, val checkedAtMs: Long) {
        fun fresh(nowMs: Long) = nowMs - checkedAtMs in 0 until CACHE_MS
        fun encode() = (if (blocked) "1:" else "0:") + checkedAtMs

        companion object {
            fun decode(s: String?): Verdict? {
                if (s == null || s.length < 3 || s[1] != ':') return null
                val t = s.substring(2).toLongOrNull() ?: return null
                return when (s[0]) {
                    '1' -> Verdict(true, t)
                    '0' -> Verdict(false, t)
                    else -> null
                }
            }
        }
    }

    /**
     * Reads the online check's answer: `{"success":true,"result":{"name":true}}`. Null when the answer is not
     * usable, so the caller keeps what it had.
     */
    fun parseAnswer(name: String, success: Boolean, result: Map<String, Boolean>?): Boolean? {
        if (!success || result == null) return null
        val want = normalize(name)
        return result.entries.any { (k, v) -> v && normalize(k).removePrefix("www.") == want }
    }
}

/**
 * What the optional online check sends besides the site name: the same few headers from every phone. The
 * User-Agent is a fixed word, so the service does not learn the phone model or the Android version.
 */
object SiteCheckRequest {
    const val USER_AGENT = "Ruwano"
    val HEADERS: Map<String, String> = mapOf("User-Agent" to USER_AGENT, "Accept" to "application/json")
}

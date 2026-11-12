package com.ruwano.launcher.core

/** Optional groups of sites the person can close in one switch. */
enum class SitePack(val key: String, val domains: List<String>) {
    Ai(
        "ai",
        listOf(
            "openai.com", "chatgpt.com", "oaiusercontent.com", "character.ai", "c.ai", "janitorai.com", "crushon.ai",
            "candy.ai", "replika.com", "replika.ai", "chai-research.com", "spicychat.ai", "poe.com", "perchance.org",
            "civitai.com", "midjourney.com", "leonardo.ai", "nightcafe.studio", "playgroundai.com", "dreamstudio.ai",
            "stability.ai", "pixai.art", "tensor.art", "seaart.ai", "getimg.ai", "novelai.net", "promptchan.ai",
            "deepai.org", "gemini.google.com", "claude.ai", "copilot.microsoft.com", "perplexity.ai", "grok.com",
            "deepseek.com", "huggingface.co",
        ),
    ),
    Social(
        "social",
        listOf(
            "facebook.com", "fbcdn.net", "fb.com", "messenger.com", "instagram.com", "cdninstagram.com", "tiktok.com",
            "tiktokcdn.com", "tiktokv.com", "byteoversea.com", "musical.ly", "snapchat.com", "snap.com", "sc-cdn.net",
            "x.com", "twitter.com", "twimg.com", "t.co", "reddit.com", "redd.it", "redditmedia.com", "redditstatic.com",
            "tumblr.com", "pinterest.com", "pinimg.com", "threads.net", "likee.video", "kwai.com", "bigo.tv", "vk.com",
        ),
    ),
    Shopping(
        "shopping",
        listOf(
            "amazon.com", "amazon.eg", "amazon.sa", "amazon.ae", "noon.com", "aliexpress.com", "alibaba.com",
            "temu.com", "shein.com", "jumia.com.eg", "ebay.com", "etsy.com", "wish.com", "namshi.com",
        ),
    ),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
    }
}

/**
 * The person's own list: sites, words in site names, optional site packs and in-app browser tabs.
 * Asymmetric locking: adding is instant. Removing is instant in Guardian mode (the page is behind the PIN)
 * and waits [REMOVE_DELAY_MS] in Self-lock mode. Each entry maps to the time its removal takes effect, or
 * null while it stays. Pure, so it is unit-tested.
 */
data class CustomBlocks(val entries: Map<String, Long?> = emptyMap()) {
    companion object {
        const val REMOVE_DELAY_MS = 24L * 3600 * 1000
        const val TABS = "tabs"

        /**
         * Opt-in: ask the public DNS for Family check about new site names. Off by default, because it sends
         * site names to one more service than the disclosed resolver (privacy rule D-21).
         */
        const val ONLINE_CHECK = "check"
        const val MAX_ENTRIES = 500
        private val siteName = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")
        private val wordShape = Regex("^[a-z0-9-]{3,40}$")

        fun siteKey(s: String) = "site:$s"
        fun wordKey(w: String) = "word:$w"
        fun packKey(p: SitePack) = "pack:${p.key}"

        /** "https://www.Example.com/page" gives "example.com"; null when it is not a site name. */
        fun cleanSite(input: String): String? {
            var s = input.trim().lowercase()
            s = s.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':').trim('.')
            s = s.removePrefix("www.")
            return if (s.length in 4..253 && siteName.matches(s)) s else null
        }

        /** Words are matched inside site names, which use Latin letters, digits and dashes only. */
        fun cleanWord(input: String): String? {
            val w = input.trim().lowercase()
            return if (wordShape.matches(w)) w else null
        }
    }

    fun add(key: String): CustomBlocks =
        if (key !in entries && entries.size >= MAX_ENTRIES) this else copy(entries = entries + (key to null))

    /** Guardian: gone now. Self-lock: still closed until the delay ends. A pending removal is not restarted. */
    fun remove(key: String, immediate: Boolean, nowMs: Long): CustomBlocks = when {
        key !in entries -> this
        immediate -> copy(entries = entries - key)
        entries[key] != null -> this
        else -> copy(entries = entries + (key to nowMs + REMOVE_DELAY_MS))
    }

    fun active(key: String, nowMs: Long): Boolean = key in entries && (entries[key]?.let { it > nowMs } ?: true)

    fun removingAt(key: String): Long? = entries[key]

    /** Drop entries whose removal time has come. */
    fun prune(nowMs: Long): CustomBlocks {
        val keep = entries.filterValues { it == null || it > nowMs }
        return if (keep.size == entries.size) this else copy(entries = keep)
    }

    fun sites(nowMs: Long): List<String> = keys("site:", nowMs)
    fun words(nowMs: Long): List<String> = keys("word:", nowMs)
    fun packs(nowMs: Long): List<SitePack> = keys("pack:", nowMs).mapNotNull { SitePack.of(it) }
    fun tabsClosed(nowMs: Long) = active(TABS, nowMs)
    fun onlineCheck(nowMs: Long) = active(ONLINE_CHECK, nowMs)

    private fun keys(prefix: String, nowMs: Long) =
        entries.keys.filter { it.startsWith(prefix) && active(it, nowMs) }.map { it.removePrefix(prefix) }.sorted()

    /** Whether a looked-up name is closed by this list. */
    fun closes(name: String, nowMs: Long): Boolean {
        val host = SiteList.normalize(name)
        if (host.isEmpty()) return false
        if (entries.isEmpty()) return false
        val suffixes = SiteList.suffixes(host)
        for ((key, due) in entries) {
            if (due != null && due <= nowMs) continue
            val hit = when {
                key.startsWith("site:") -> key.substring(5) in suffixes
                key.startsWith("word:") -> host.contains(key.substring(5))
                key.startsWith("pack:") -> SitePack.of(key.substring(5))?.domains?.any { it in suffixes } == true
                else -> false
            }
            if (hit) return true
        }
        return false
    }
}

/** One `key<TAB>due` line per entry; an empty due means it stays. */
object CustomBlocksCodec {
    private val PREFIXES = listOf("site:", "word:", "pack:")

    fun encode(b: CustomBlocks): String =
        b.entries.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}\t${it.value ?: ""}" }

    fun decode(text: String?): CustomBlocks {
        if (text.isNullOrBlank()) return CustomBlocks()
        val map = text.lines().mapNotNull { line ->
            val parts = line.split('\t')
            val key = parts[0].trim()
            val known = key == CustomBlocks.TABS || key == CustomBlocks.ONLINE_CHECK || PREFIXES.any { key.startsWith(it) }
            if (!known) {
                null
            } else {
                key to parts.getOrNull(1)?.toLongOrNull()
            }
        }.toMap()
        return CustomBlocks(map)
    }
}

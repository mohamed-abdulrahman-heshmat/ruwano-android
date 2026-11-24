package com.ruwano.launcher.core

/** Optional groups of sites the person can close in one switch. */
enum class SitePack(val key: String, val domains: List<String>) {
    /**
     * AI made for sexual chat and pictures: companion and role-play chat, and picture makers widely used for
     * explicit images. General assistants (ChatGPT, Gemini, Claude...) are not in it (owner decision, 0.6.6);
     * a person can still add any site by hand.
     */
    Ai(
        "ai",
        listOf(
            "character.ai", "c.ai", "janitorai.com", "crushon.ai", "candy.ai", "replika.com", "replika.ai",
            "chai-research.com", "spicychat.ai", "perchance.org", "civitai.com", "pixai.art", "tensor.art",
            "seaart.ai", "novelai.net", "promptchan.ai",
        ),
    ),

    /** Feeds where explicit content shows up without being searched for: the common way back to it. */
    Social(
        "social",
        listOf(
            "facebook.com", "fbcdn.net", "fb.com", "messenger.com", "instagram.com", "cdninstagram.com", "tiktok.com",
            "tiktokcdn.com", "tiktokv.com", "byteoversea.com", "musical.ly", "snapchat.com", "snap.com", "sc-cdn.net",
            "x.com", "twitter.com", "twimg.com", "t.co", "reddit.com", "redd.it", "redditmedia.com", "redditstatic.com",
            "tumblr.com", "pinterest.com", "pinimg.com", "threads.net", "likee.video", "kwai.com", "bigo.tv", "vk.com",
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

        /** Key prefixes: an own site name, an own word, a site group. The text after the prefix is the entry. */
        const val SITE = "site:"
        const val WORD = "word:"
        const val PACK = "pack:"
        private val siteName = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")
        private val wordShape = Regex("^[a-z0-9-]{3,40}$")

        fun siteKey(s: String) = SITE + s
        fun wordKey(w: String) = WORD + w
        fun packKey(p: SitePack) = PACK + p.key

        /** The site name or word a key stands for ("site:example.com" gives "example.com"). */
        fun entryOf(key: String): String = key.substringAfter(':')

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

        /**
         * Letters other than a-z, such as an Arabic word typed on an Arabic keyboard. Neither a site name nor a
         * word can use them here, and the error then says so instead of the general "cannot use" line.
         */
        fun hasNonLatinLetters(input: String): Boolean = input.lowercase().any { it.isLetter() && it !in 'a'..'z' }
    }

    /**
     * Adds [key]. [MAX_ENTRIES] counts own sites and words only: a full list must never stop a site group or
     * the in-app tabs switch, which close more.
     */
    fun add(key: String): CustomBlocks {
        val full = isOwnEntry(key) && key !in entries && entries.keys.count(::isOwnEntry) >= MAX_ENTRIES
        return if (full) this else copy(entries = entries + (key to null))
    }

    private fun isOwnEntry(key: String) = key.startsWith(SITE) || key.startsWith(WORD)

    /** Guardian: gone now. Self-lock: still closed until the delay ends. A pending removal is not restarted. */
    fun remove(key: String, immediate: Boolean, nowMs: Long): CustomBlocks = when {
        key !in entries -> this
        immediate -> copy(entries = entries - key)
        entries[key] != null -> this
        else -> copy(entries = entries + (key to nowMs + REMOVE_DELAY_MS))
    }

    fun active(key: String, nowMs: Long): Boolean = key in entries && (entries[key]?.let { it > nowMs } ?: true)

    fun removingAt(key: String): Long? = entries[key]

    /** Every pending removal is called off: the entries stay ([com.ruwano.launcher.data.LooseningWaits]). */
    fun keepAll(): CustomBlocks = if (entries.values.all { it == null }) this else copy(entries = entries.mapValues { null })

    /** Drop entries whose removal time has come. */
    fun prune(nowMs: Long): CustomBlocks {
        val keep = entries.filterValues { it == null || it > nowMs }
        return if (keep.size == entries.size) this else copy(entries = keep)
    }

    fun sites(nowMs: Long): List<String> = keys(SITE, nowMs)
    fun words(nowMs: Long): List<String> = keys(WORD, nowMs)
    fun packs(nowMs: Long): List<SitePack> = keys(PACK, nowMs).mapNotNull { SitePack.of(it) }

    /** Keys of every own site, A to Z, including those whose removal is waiting (the list page shows them). */
    fun siteKeys(): List<String> = entries.keys.filter { it.startsWith(SITE) }.sorted()

    /** Keys of every own word, A to Z, including those whose removal is waiting. */
    fun wordKeys(): List<String> = entries.keys.filter { it.startsWith(WORD) }.sorted()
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
                key.startsWith(SITE) -> key.removePrefix(SITE) in suffixes
                key.startsWith(WORD) -> host.contains(key.removePrefix(WORD))
                key.startsWith(PACK) -> SitePack.of(key.removePrefix(PACK))?.domains?.any { it in suffixes } == true
                else -> false
            }
            if (hit) return true
        }
        return false
    }
}

/** One `key<TAB>due` line per entry; an empty due means it stays. */
object CustomBlocksCodec {
    private val PREFIXES = listOf(CustomBlocks.SITE, CustomBlocks.WORD, CustomBlocks.PACK)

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

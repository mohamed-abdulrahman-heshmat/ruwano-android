package com.ruwano.launcher.core

import java.net.URLEncoder

/** Pure rules for the Ruwano browser (brief 8.2). No Android types, so they are unit-tested. */
object BrowserRules {
    const val MAX_NOTE = 280
    const val SEARCH_URL = "https://www.google.com/search?q="

    private val adHosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "adnxs.com", "criteo.com", "taboola.com", "outbrain.com", "pubmatic.com", "rubiconproject.com",
        "popads.net", "propellerads.com", "exoclick.com", "trafficjunky.com", "juicyads.com", "adsterra.com",
        "mgid.com", "revcontent.com", "moatads.com", "amazon-adsystem.com",
    )

    fun isAdHost(host: String?): Boolean {
        val h = host?.lowercase()?.trim('.') ?: return false
        return adHosts.any { h == it || h.endsWith(".$it") }
    }

    /**
     * What the address bar means: a web address gets https, anything else is a search.
     * Only http and https are ever opened (no file:, javascript: or intent: addresses).
     */
    fun toUrl(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) return text
        val scheme = Regex("^[a-z][a-z0-9+.-]*:", RegexOption.IGNORE_CASE).find(text)
        if (scheme != null && !text.contains(' ') && !Regex("^[^/]+:\\d+").containsMatchIn(text)) return null
        val looksLikeHost = !text.contains(' ') && text.contains('.') && !text.startsWith(".") && !text.endsWith(".")
        return if (looksLikeHost) "https://$text" else SEARCH_URL + URLEncoder.encode(text, "UTF-8")
    }

    /** Fail-closed (brief 8.2): an image is shown only when a model is ready and judged it safe. */
    fun concealImage(modelReady: Boolean, judgedSafe: Boolean?): Boolean = !(modelReady && judgedSafe == true)

    const val CONCEAL_CSS =
        "img,video,picture,canvas,iframe,svg image,[style*='background-image']{filter:blur(28px) grayscale(1)!important;}"

    /** The calm page shown when a site is Closed. [note] is the guardian's personal note, cut to [MAX_NOTE]. */
    fun filterPage(title: String, body: String, note: String?, rtl: Boolean): String {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val cleanNote = note?.trim()?.take(MAX_NOTE).orEmpty()
        val noteHtml = if (cleanNote.isEmpty()) "" else "<p class='n'>${esc(cleanNote)}</p>"
        return "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'>" +
            "<style>body{background:#000;color:#eee;font-family:sans-serif;padding:32px;line-height:1.5}" +
            "h1{font-size:22px;font-weight:600}.n{color:#78CDAA;margin-top:24px}</style></head>" +
            "<body dir='${if (rtl) "rtl" else "ltr"}'><h1>${esc(title)}</h1><p>${esc(body)}</p>$noteHtml</body></html>"
    }
}

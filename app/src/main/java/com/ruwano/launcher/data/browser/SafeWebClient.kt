package com.ruwano.launcher.data.browser

import android.graphics.Bitmap
import android.util.LruCache
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.ruwano.launcher.core.CoverSettings
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The page's side of the safe browser: every request for a picture is answered here, with the picture already covered
 * ([ImageFilter]). A picture is fetched by the app, with the page's own headers and cookies, judged, and handed to the
 * page; the page never gets the original. When the fetch fails the page gets nothing, never the unfiltered picture.
 * Answers are kept in memory by address, so a picture that scrolls back, or appears twice, is not judged again.
 */
class SafeWebClient(
    private val filter: ImageFilter,
    private val settings: () -> CoverSettings,
    private val onPage: (url: String, title: String?) -> Unit,
    private val onLoading: (Boolean) -> Unit,
) : WebViewClient() {
    private class Answer(val bytes: ByteArray, val mime: String)

    /** The browser's user agent, set on the main thread: the page's threads may not ask the WebView for it. */
    @Volatile var agent: String = ""

    private val cache = object : LruCache<String, Answer>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Answer) = value.bytes.size
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (!request.method.equals("GET", ignoreCase = true) || !isPicture(request)) return null
        val url = request.url.toString()
        if (!url.startsWith("http")) return null
        val key = url + "|" + settings().hashCode()
        val answer = cache.get(key) ?: fetch(url, request.requestHeaders, agent)?.also { cache.put(key, it) }
            ?: return empty(404)
        return WebResourceResponse(answer.mime, null, 200, "OK", CORS, ByteArrayInputStream(answer.bytes))
    }

    /** A request the page makes for a picture: its Accept says so (<img>, CSS backgrounds, posters). */
    private fun isPicture(r: WebResourceRequest): Boolean {
        val accept = r.requestHeaders.entries.firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value ?: return false
        return accept.contains("image/") && !accept.contains("text/html")
    }

    private fun fetch(url: String, headers: Map<String, String>, agent: String): Answer? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = TIMEOUT_MS
        c.readTimeout = TIMEOUT_MS
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", agent)
        for ((k, v) in headers) if (!k.equals("Range", ignoreCase = true) && !k.equals("User-Agent", ignoreCase = true)) c.setRequestProperty(k, v)
        CookieManager.getInstance().getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
        val mime = (c.contentType ?: "").substringBefore(';').trim().lowercase()
        if (c.responseCode !in 200..299) {
            null
        } else if (!mime.startsWith("image/") || mime.contains("svg")) {
            // Not a picture to judge (a vector drawing, something else): the page gets it as it is.
            Answer(c.inputStream.use { it.readBytes() }, mime.ifEmpty { "application/octet-stream" })
        } else {
            val bytes = c.inputStream.use { readLimited(it) }
            val out = bytes?.let { filter.filter(it, settings()) }
            if (bytes == null) null else if (out == null) Answer(bytes, mime) else Answer(out.bytes, out.mime)
        }
    } catch (expected: java.io.IOException) {
        null
    } catch (expected: RuntimeException) {
        null
    }

    private fun readLimited(s: java.io.InputStream): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(BUFFER)
        while (true) {
            val n = s.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > MAX_BYTES) return null
        }
        return out.toByteArray()
    }

    private fun empty(status: Int) = WebResourceResponse("text/plain", "utf-8", status, "Not found", CORS, ByteArrayInputStream(ByteArray(0)))

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        onLoading(true)
        onPage(url, null)
        view.evaluateJavascript(GUARD, null)
    }

    override fun onPageFinished(view: WebView, url: String) {
        onLoading(false)
        onPage(url, view.title)
        view.evaluateJavascript(GUARD, null)
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val BUFFER = 16 * 1024
        const val MAX_BYTES = 12 * 1024 * 1024
        const val CACHE_BYTES = 32 * 1024 * 1024
        val CORS = mapOf("Access-Control-Allow-Origin" to "*")

        /**
         * Pictures the app never sees as requests (data: and blob: addresses) are blurred whole by the page itself
         * while they are larger than an icon, and again as the page adds more.
         */
        const val GUARD = "(function(){if(window.__ruwanoGuard)return;window.__ruwanoGuard=true;" +
            "function g(i){var s=i.currentSrc||i.src||'';if(/^(data|blob):/.test(s)&&(i.naturalWidth>=64||i.width>=64)){" +
            "i.style.setProperty('filter','blur(28px)','important');}}" +
            "function a(){var l=document.images;for(var k=0;k<l.length;k++){g(l[k]);}}" +
            "a();new MutationObserver(a).observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['src']});" +
            "document.addEventListener('load',function(e){if(e.target&&e.target.tagName==='IMG')g(e.target);},true);})();"
    }
}

package com.ruwano.launcher.data

import android.content.Context
import android.util.Log
import com.ruwano.launcher.core.SiteCheckRequest
import com.ruwano.launcher.core.SiteList
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

/**
 * The website filter's own list on top of the filtering resolver.
 *
 * 1. A short list shipped with the app (works offline).
 * 2. Only when the person switched it on in "Your list" (off by default, privacy rule D-21): for any other
 *    site, one question to the public DNS for Family site check, in the background. The first
 *    visit goes through; once the answer says "adult", the site is closed from then on. Answers are kept for
 *    a week on the phone. Only the site name is sent, never the page; nothing is logged.
 */
object SiteCheck {
    private const val FILE = "ruwano_sites"
    private const val ASSET = "adult_sites.txt"
    private const val ENDPOINT = "https://dnsforfamily.com/api/checkHost?hostnames[]="
    private const val TIMEOUT_MS = 6000
    private const val MAX_SAVED = 2000
    private const val MAX_ANSWER_BYTES = 16 * 1024

    @Volatile private var local: Set<String>? = null
    private val verdicts = ConcurrentHashMap<String, SiteList.Verdict>()
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "ruwano-sitecheck").apply { isDaemon = true } }

    @Volatile private var loaded = false

    private fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            local = runCatching {
                context.assets.open(ASSET).bufferedReader().useLines { SiteList.parse(it) }
            }.getOrElse {
                Log.w(TAG, "Site list missing", it)
                emptySet()
            }
            val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            sp.all.forEach { (k, v) -> SiteList.Verdict.decode(v as? String)?.let { verdicts[k] = it } }
            loaded = true
        }
    }

    /** Closed by the shipped list, or by an earlier answer of the online check. Fast; safe on the DNS threads. */
    fun blocked(context: Context, name: String): Boolean {
        load(context)
        val host = SiteList.normalize(name)
        if (SiteList.listed(host, local.orEmpty())) return true
        return verdicts[SiteList.checkName(host)]?.blocked == true
    }

    /** Ask the online check about [name] once a week at most. Returns at once. */
    fun checkLater(context: Context, name: String) {
        if (!SiteList.worthAsking(name)) return
        load(context)
        val key = SiteList.checkName(name)
        val now = System.currentTimeMillis()
        if (verdicts[key]?.fresh(now) == true) return
        if (!pending.add(key)) return
        val app = context.applicationContext
        worker.execute {
            try {
                ask(key)?.let { save(app, key, SiteList.Verdict(it, System.currentTimeMillis())) }
            } finally {
                pending.remove(key)
            }
        }
    }

    private fun ask(name: String): Boolean? = try {
        val url = URL(ENDPOINT + URLEncoder.encode(name, "UTF-8"))
        val c = url.openConnection() as HttpsURLConnection
        // The answer is read from this host only, and never more than a small, fixed amount.
        c.instanceFollowRedirects = false
        c.connectTimeout = TIMEOUT_MS
        c.readTimeout = TIMEOUT_MS
        // A fixed set of headers: Android's default User-Agent would name the phone model and Android build.
        SiteCheckRequest.HEADERS.forEach { (name, value) -> c.setRequestProperty(name, value) }
        try {
            if (c.responseCode != 200) {
                null
            } else {
                val json = JSONObject(readBounded(c.inputStream))
                val result = json.optJSONObject("result")?.let { r -> r.keys().asSequence().associateWith { r.optBoolean(it) } }
                SiteList.parseAnswer(name, json.optBoolean("success"), result)
            }
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        // Offline or the service is down: the site stays open, the resolver still filters it. Never log the name.
        Log.d(TAG, "Site check unavailable: ${e.javaClass.simpleName}")
        null
    }

    /** Reads at most [MAX_ANSWER_BYTES]; a longer answer is not this service's and is refused. */
    private fun readBounded(input: java.io.InputStream): String = input.use { stream ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > MAX_ANSWER_BYTES) throw java.io.IOException("answer too long")
        }
        out.toString("UTF-8")
    }

    private fun save(context: Context, key: String, v: SiteList.Verdict) {
        verdicts[key] = v
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (verdicts.size > MAX_SAVED) {
            // Keep closed sites; forget the oldest open answers.
            val drop = verdicts.entries.filter { !it.value.blocked }.sortedBy { it.value.checkedAtMs }
                .take(verdicts.size - MAX_SAVED).map { it.key }
            drop.forEach { verdicts.remove(it) }
            sp.edit().apply { drop.forEach { remove(it) } }.apply()
        }
        sp.edit().putString(key, v.encode()).apply()
    }

    /** Forget every online answer (the guardian turned the filter off). */
    fun clear(context: Context) {
        verdicts.clear()
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

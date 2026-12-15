package com.ruwano.launcher.data

import android.content.Context
import android.util.Base64

/**
 * This install's own key for the filter check ([com.ruwano.launcher.core.DnsRules.canaryAddress]): 32 random bytes,
 * made once and kept in Ruwano's private storage, never sent anywhere. The filter and the check run in the same app,
 * so both read the same key; nobody outside it can.
 */
object CanarySecret {
    private const val FILE = "filter_check"
    private const val KEY = "secret"
    private const val BYTES = 32

    @Volatile private var cached: ByteArray? = null

    @Synchronized
    fun get(context: Context): ByteArray {
        cached?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY, null)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }
        val secret = saved?.takeIf { it.size == BYTES } ?: ByteArray(BYTES).also {
            java.security.SecureRandom().nextBytes(it)
            prefs.edit().putString(KEY, Base64.encodeToString(it, Base64.NO_WRAP)).commit()
        }
        cached = secret
        return secret
    }
}

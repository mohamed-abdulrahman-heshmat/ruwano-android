package com.ruwano.launcher.data

import android.content.Context
import android.provider.Settings

/**
 * Android's Private DNS (Android 9 and later). Set to a named server, Android sends every lookup to that server
 * over an encrypted connection, so the website filter no longer sees them while its tunnel still runs (council
 * review of 0.6.11). "Off" and "Automatic" keep using the phone's resolver, which is the filter.
 */
object PrivateDns {
    private const val MODE = "private_dns_mode"
    private const val SPECIFIER = "private_dns_specifier"
    private const val MODE_NAMED = "hostname"

    /** The named server, or null when Private DNS is off or automatic, or Android does not let Ruwano read it. */
    fun namedServer(context: Context): String? = try {
        val resolver = context.contentResolver
        if (Settings.Global.getString(resolver, MODE) != MODE_NAMED) {
            null
        } else {
            Settings.Global.getString(resolver, SPECIFIER)?.takeIf { it.isNotBlank() }
        }
    } catch (expected: SecurityException) {
        null
    }
}

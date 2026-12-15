package com.ruwano.launcher.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.ruwano.launcher.core.DnsRules
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Asks the phone's own resolver for [DnsRules.CANARY_NAME], as any app would. The answer comes back with
 * [DnsRules.CANARY_ADDRESS] only when the lookup went through this filter. Blocking: run it off the main thread,
 * and only while the filter runs.
 */
object FilterCheck {
    /**
     * true: lookups reach the filter. false: they go around it. null: the check could not run, which includes a phone
     * with no working network: a lookup fails there whatever the filter does, and must not read as "goes around".
     */
    // "Goes around" closes every app in Guardian mode, and a resolver timeout can look the same (EAI_NODATA): the
    // second try must say so too. One answer that reaches the filter is enough.
    fun lookupsReachFilter(context: Context): Boolean? = once(context).takeIf { it == true } ?: once(context)

    /**
     * One try. Only an answer that the name does not exist counts as "goes around": a timeout or a lookup the filter
     * dropped while busy says nothing, and must not close the apps (the gate closes on "goes around").
     */
    private fun once(context: Context): Boolean? = try {
        // A new name each try: Android keeps a failed lookup for about 10 s and answers the second try from memory,
        // without the resolver's reason, so a lookup that went around the filter never read as "goes around".
        val name = DnsRules.canaryName(System.nanoTime())
        val answers = InetAddress.getAllByName(name)
        // Only the address this install's filter derives for this very name counts (see DnsRules.canaryAddress).
        val expected = DnsRules.canaryAddress(name, CanarySecret.get(context))
        answers.any { a -> a.address.contentEquals(expected) }
    } catch (expected: UnknownHostException) {
        // Some other resolver answered "no such name": only this filter knows the name.
        Log.w(TAG, "Filter check: no answer (" + expected.message + ")")
        if (noSuchName(expected) && hasNetwork(context)) false else null
    } catch (e: SecurityException) {
        Log.w(TAG, "Filter check not allowed", e)
        null
    }

    // GaiException is not in the public SDK; its message names the getaddrinfo error ("... EAI_NODATA (...)").
    private fun noSuchName(e: UnknownHostException): Boolean {
        val text = e.cause?.message ?: return false
        return "EAI_NODATA" in text || "EAI_NONAME" in text
    }

    /** A network other than this filter's own that Android has found to reach the internet. */
    @Suppress("DEPRECATION")
    private fun hasNetwork(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        return cm.allNetworks.any { n ->
            val c = cm.getNetworkCapabilities(n)
            c != null && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    }
}

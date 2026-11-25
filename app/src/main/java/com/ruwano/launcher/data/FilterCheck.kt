package com.ruwano.launcher.data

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
    /** true: lookups reach the filter. false: they go around it. null: the check could not run. */
    fun lookupsReachFilter(): Boolean? = try {
        val answers = InetAddress.getAllByName(DnsRules.CANARY_NAME)
        val reach = answers.any { a ->
            a.address.size == 4 && a.address.indices.all { (a.address[it].toInt() and 0xff) == DnsRules.CANARY_ADDRESS[it] }
        }
        if (!reach) Log.w(TAG, "Filter check: answers " + answers.joinToString { it.hostAddress.orEmpty() })
        reach
    } catch (expected: UnknownHostException) {
        // Some other resolver answered: only this filter knows the name.
        Log.w(TAG, "Filter check: no answer (" + expected.message + ")")
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Filter check not allowed", e)
        null
    }
}

package com.ruwano.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import androidx.core.content.ContextCompat

/** Starts and stops the DNS-VPN and remembers that the person wants it on, so it comes back after a restart. */
object VpnController {
    private const val FILE = "ruwano_vpn"
    private const val KEY = "wanted"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun wanted(context: Context): Boolean = prefs(context).getBoolean(KEY, false)

    /** Call only when [VpnService.prepare] returned null (the system already allows this app's VPN). */
    fun start(context: Context) {
        prefs(context).edit().putBoolean(KEY, true).apply()
        launch(context)
    }

    fun stop(context: Context) {
        prefs(context).edit().putBoolean(KEY, false).apply()
        context.applicationContext.stopService(Intent(context.applicationContext, RuwanoVpnService::class.java))
    }

    /** Bring the tunnel back when it is wanted, allowed and not running (after reboot, process death). */
    fun ensure(context: Context) {
        if (!wanted(context) || VpnStatus.running.value) return
        if (VpnService.prepare(context.applicationContext) != null) return
        launch(context)
    }

    private fun launch(context: Context) {
        try {
            ContextCompat.startForegroundService(
                context.applicationContext,
                Intent(context.applicationContext, RuwanoVpnService::class.java),
            )
        } catch (e: IllegalStateException) {
            // Android refused a start from the background; the next time the app opens it retries.
            Log.w(TAG, "DNS filter start refused", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "DNS filter start refused", e)
        }
    }
}

/** Restarts the DNS filter after the phone boots. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            VpnController.ensure(context)
            StrongLayer.ensure(context)
        }
    }
}

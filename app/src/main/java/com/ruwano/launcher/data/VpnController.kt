package com.ruwano.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import kotlinx.coroutines.flow.update

/** Starts and stops the DNS-VPN and remembers that the person wants it on, so it comes back after a restart. */
object VpnController {
    private const val FILE = "ruwano_vpn"
    private const val KEY = "wanted"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** True when the person switched the filter on in an earlier version (used once, to migrate old saves). */
    fun startedBefore(context: Context): Boolean = prefs(context).getBoolean(KEY, false)

    fun wanted(context: Context): Boolean {
        val sp = prefs(context)
        val enabledInPrefs = com.ruwano.launcher.data.AppPrefsStore.prefs.value.dnsEnabled
        if (!sp.contains(KEY)) return enabledInPrefs
        return sp.getBoolean(KEY, true) && enabledInPrefs
    }

    /** Call only when [VpnService.prepare] returned null (the system already allows this app's VPN). */
    fun start(context: Context) {
        prefs(context).edit().putBoolean(KEY, true).apply()
        launch(context)
    }

    fun stop(context: Context) {
        prefs(context).edit().putBoolean(KEY, false).apply()
        FilterOffAlert.clear(context.applicationContext)
        ActivityStore.filterTurnedOff(context)
        // The tunnel must be closed by the service: Android keeps a VPN bound, so stopService alone did not end it.
        val app = context.applicationContext
        val intent = Intent(app, RuwanoVpnService::class.java)
        // A start still on its way must reach startForeground first, or Android ends the whole app (audit R3).
        if (RuwanoVpnService.starting && startServiceSafely(app, intent.setAction(STOP_ACTION), "DNS filter stop")) return
        RuwanoVpnService.stopRunning()
        app.stopService(intent)
    }

    /** Bring the tunnel back when it is wanted, allowed and not running (after reboot, process death). */
    fun ensure(context: Context) {
        if (!wanted(context) || VpnStatus.running.value) return
        if (VpnService.prepare(context.applicationContext) != null) {
            // Android no longer allows Ruwano's VPN (it was forgotten, or another VPN was chosen). Only the
            // person can allow it again, so the phone says that the filter is off instead of staying silent.
            FilterOffAlert.show(context.applicationContext)
            return
        }
        // Refused: Android does not let this start from the background right now. The phone says that the
        // filter is off; opening Ruwano, or the next check, starts it.
        if (!launch(context)) FilterOffAlert.show(context.applicationContext)
    }

    /**
     * [ensure] for places that must never fail: the start of the app's process and the periodic check.
     * Android does not always restart the filter by itself after it ended the app's process to free memory
     * (seen on Android 14: the service stays listed and is never started again), so every start of the
     * process, for whatever reason, brings the filter back.
     */
    fun ensureQuietly(context: Context) {
        try {
            ensure(context)
        } catch (e: RuntimeException) {
            android.util.Log.w(TAG, "Could not restart the DNS filter", e)
        }
    }

    /**
     * [ensure], at most once every few seconds. Called from the guard and the watcher, which run often, so
     * a filter that was disconnected from Android's own VPN screens comes back without opening Ruwano.
     */
    fun ensureThrottled(context: Context) {
        if (VpnStatus.running.value) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastEnsureMs < ENSURE_EVERY_MS) return
        lastEnsureMs = now
        try {
            ensure(context)
        } catch (e: RuntimeException) {
            android.util.Log.w(TAG, "Could not restart the DNS filter", e)
        }
    }

    @Volatile private var lastEnsureMs = 0L
    private const val ENSURE_EVERY_MS = 5_000L

    private fun launch(context: Context): Boolean {
        RuwanoVpnService.starting = true
        val ok = startServiceSafely(context, Intent(context.applicationContext, RuwanoVpnService::class.java), "DNS filter")
        if (!ok) RuwanoVpnService.starting = false
        return ok
    }
}

/**
 * Starts the website filter and the app watcher when they are wanted, on a background thread. Each start is
 * several calls into Android (permission checks, starting a service). Done on the main thread they delayed
 * the first frame after the app starts and every return to the home screen.
 */
object ProtectionStarter {
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "ruwano-start").apply { isDaemon = true }
    }

    fun ensureAsync(context: Context) {
        val app = context.applicationContext
        worker.execute {
            try {
                LooseningWaits.dropInGuardian(app)
            } catch (e: RuntimeException) {
                android.util.Log.w(TAG, "Could not check the loosening waits", e)
            }
            VpnController.ensureQuietly(app)
            try {
                StrongLayer.ensure(app)
            } catch (e: RuntimeException) {
                android.util.Log.w(TAG, "Could not start the app watcher", e)
            }
        }
    }
}

/** The "filter is OFF" notice was tapped: the launcher starts the turn-on steps when it sees a new request. */
object FilterFix {
    private val _asked = kotlinx.coroutines.flow.MutableStateFlow(0)
    val asked: kotlinx.coroutines.flow.StateFlow<Int> = _asked

    /** Called from the notice's tap and the launcher at once: counted with [update], so no tap is lost between them. */
    fun ask() {
        _asked.update { it + 1 }
    }

    fun done() {
        _asked.value = 0
    }
}

/** Restarts the DNS filter and the app watcher after the phone boots, and after Ruwano itself is updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // An update stops the process with every service; without this the filter stayed down, with no notice,
        // until Home was pressed or the 15-minute check ran (council review of 0.6.12).
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // Never crash at boot: a refused start only means the next check (or opening Ruwano) starts it.
            VpnController.ensureQuietly(context)
            try {
                StrongLayer.ensure(context)
            } catch (e: RuntimeException) {
                android.util.Log.w(TAG, "Could not start the app watcher at boot", e)
            }
        }
    }
}

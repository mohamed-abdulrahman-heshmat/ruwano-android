package com.ruwano.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.core.AppInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One cached list of launchable apps for the whole process (launcher, approved-apps screen, app watcher).
 * The package manager is queried once at start and again only when apps or the language change, instead of
 * every time a screen opens. Loading runs on one background thread; overlapping requests are coalesced.
 */
object AppCatalog {
    private const val MAX_RETRIES = 3
    private const val RETRY_DELAY_MS = 2_000L

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val executor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "ruwano-apps") }
    private val queued = AtomicBoolean(false)
    private val registered = AtomicBoolean(false)

    /** Register the change receivers (once per process) and load the list. */
    fun init(context: Context) {
        val app = context.applicationContext
        if (registered.compareAndSet(false, true)) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) = refresh(app)
            }
            val packages = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            // System broadcasts still reach a not-exported receiver; other apps cannot trigger reloads.
            ContextCompat.registerReceiver(app, receiver, packages, ContextCompat.RECEIVER_NOT_EXPORTED)
            ContextCompat.registerReceiver(
                app,
                receiver,
                IntentFilter(Intent.ACTION_LOCALE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        refresh(app)
    }

    /** Reload in the background. A request made while one is already waiting is merged into it. */
    fun refresh(context: Context) {
        if (!queued.compareAndSet(false, true)) return
        attempt(context.applicationContext, 0)
    }

    /**
     * A cold start that throws (an OEM package-manager quirk, a transient `SecurityException`) used to
     * leave [_apps] empty forever: nothing but a package-change broadcast ever called [refresh] again, so
     * a failed first load meant no app list for the rest of the process's life. Retries a few times with
     * a short delay instead; package-change broadcasts still coalesce into whichever attempt is pending.
     */
    private fun attempt(app: Context, retry: Int) {
        executor.execute {
            if (retry == 0) queued.set(false)
            try {
                _apps.value = AppRepository.loadApps(app)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not load the app list (attempt ${retry + 1})", e)
                if (retry < MAX_RETRIES) {
                    executor.schedule({ attempt(app, retry + 1) }, RETRY_DELAY_MS, TimeUnit.MILLISECONDS)
                }
            }
        }
    }
}

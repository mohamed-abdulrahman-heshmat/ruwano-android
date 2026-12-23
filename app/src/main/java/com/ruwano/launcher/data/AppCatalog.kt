package com.ruwano.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.core.AppInfo
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    /** True while the first (or a retrying) load is still in flight. */
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Set when the first load fails after all retries; cleared on the next successful load. */
    private val _loadError = MutableStateFlow<Throwable?>(null)
    val loadError: StateFlow<Throwable?> = _loadError.asStateFlow()

    private val executor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "ruwano-apps") }
    private val queued = AtomicBoolean(false)
    private val registered = AtomicBoolean(false)

    /** Register the change receivers (once per process) and load the list. */
    fun init(context: Context) {
        val app = context.applicationContext
        if (registered.compareAndSet(false, true)) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    val action = i.action
                    val pkg = i.data?.schemeSpecificPart
                    // An update arrives as "added" too, marked as replacing: nothing new was installed then.
                    val update = i.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                    if (action == Intent.ACTION_PACKAGE_ADDED && pkg != null && !update) {
                        try {
                            val pm = c.packageManager
                            val info = pm.getApplicationInfo(pkg, 0)
                            val label = pm.getApplicationLabel(info).toString()
                            val msg = c.getString(installedText(c), label)
                            // Long: in Guardian mode it is two sentences, too many to read in two seconds.
                            android.widget.Toast.makeText(c, msg, android.widget.Toast.LENGTH_LONG).show()
                            val result = goAsync()
                            Thread {
                                try {
                                    val added = runCatching {
                                        com.ruwano.launcher.data.screen.CoverSuggestions.addIfSuggested(c, pkg, label)
                                    }.getOrDefault(false)
                                    runCatching { FilterScope.joinIfSuggested(c, pkg, label) }
                                        .onFailure { Log.w(TAG, "Could not update the filter's apps: " + it.javaClass.simpleName) }
                                    // Again, after the list changed: the first request may have read it before.
                                    RuwanoVpnService.appsChanged(pkg)
                                    if (added) {
                                        val text = c.getString(com.ruwano.launcher.R.string.cover_auto_added, label)
                                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                                            android.widget.Toast.makeText(c, text, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    }
                                } finally {
                                    result.finish()
                                }
                            }.start()
                        } catch (expected: android.content.pm.PackageManager.NameNotFoundException) {
                            // Removed again before its name could be read: say it with the package name.
                            val fallbackMsg = c.getString(installedText(c), pkg)
                            android.widget.Toast.makeText(c, fallbackMsg, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                    // Only the app that changed gets a new icon and name; the others stay, so the list never goes
                    // back to bare names while the phone updates apps in the background. A new language: every name.
                    if (pkg != null) AppIconCache.forget(app, pkg)
                    if (action == Intent.ACTION_LOCALE_CHANGED) {
                        com.ruwano.launcher.AppRepository.forgetLabels(null)
                    } else if (pkg != null) {
                        com.ruwano.launcher.AppRepository.forgetLabels(pkg)
                    }
                    // A removed app is no longer one the screen cover works in (see CoverSettingsStore).
                    if (action == Intent.ACTION_PACKAGE_REMOVED && !update) {
                        runCatching { com.ruwano.launcher.data.screen.CoverSettingsStore.forgetRemoved(app) }
                            // The class only: a message could name the app (no app names in the log).
                            .onFailure { Log.w(TAG, "Could not update the cover's apps: " + it.javaClass.simpleName) }
                    }
                    // A new browser joins the filter; a removed app that came back has to be given to it again.
                    if (pkg != null) RuwanoVpnService.appsChanged(pkg.takeIf { action == Intent.ACTION_PACKAGE_ADDED && !update })
                    refresh(app)
                }
            }
            val packages = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            // In Android 14+ (API 34+), package broadcasts from the system framework need RECEIVER_EXPORTED
            val packageFlag = if (Build.VERSION.SDK_INT >= 34) {
                ContextCompat.RECEIVER_EXPORTED
            } else {
                ContextCompat.RECEIVER_NOT_EXPORTED
            }
            try {
                ContextCompat.registerReceiver(app, receiver, packages, packageFlag)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to register package receiver with flag $packageFlag, trying fallback", e)
                try {
                    ContextCompat.registerReceiver(app, receiver, packages, ContextCompat.RECEIVER_NOT_EXPORTED)
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to register package receiver", t)
                }
            }
            try {
                ContextCompat.registerReceiver(
                    app,
                    receiver,
                    IntentFilter(Intent.ACTION_LOCALE_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to register locale receiver", e)
            }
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
                val loaded = AppRepository.loadApps(app)
                _apps.value = loaded
                _loading.value = false
                _loadError.value = null
            } catch (e: Exception) {
                Log.w(TAG, "Could not load the app list (attempt ${retry + 1}): " + e.javaClass.simpleName)
                if (retry < MAX_RETRIES) {
                    executor.schedule({ attempt(app, retry + 1) }, RETRY_DELAY_MS, TimeUnit.MILLISECONDS)
                } else {
                    _loading.value = false
                    _loadError.value = e
                }
            }
        }
    }
}

/** In child mode a new app shows only after a parent approves it, so the toast does not promise it is ready. */
private fun installedText(c: Context): Int =
    if (LockEngineProvider.get(c).mode == com.ruwano.launcher.core.Mode.Guardian) {
        com.ruwano.launcher.R.string.app_installed_guardian
    } else {
        com.ruwano.launcher.R.string.app_installed_success
    }

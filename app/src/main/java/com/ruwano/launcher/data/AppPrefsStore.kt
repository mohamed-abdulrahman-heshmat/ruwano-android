package com.ruwano.launcher.data

import android.content.Context
import android.util.Log
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.core.AppPrefsCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One shared, persisted [AppPrefs] for the whole process (launcher UI, approval screen, watcher service). */
object AppPrefsStore {
    private const val FILE = "ruwano_apps"
    private const val KEY = "prefs"
    private const val KEY_UNREADABLE = "prefs_unreadable"

    @Volatile private var appContext: Context? = null
    private val _prefs = MutableStateFlow(AppPrefs())
    val prefs: StateFlow<AppPrefs> = _prefs.asStateFlow()

    /**
     * "Show app icons" alone. Every app row reads it; with [prefs] each row would redraw whenever any choice
     * changed (a favorite, an app marked seen).
     */
    private val _showIcons = MutableStateFlow(false)
    val showIcons: StateFlow<Boolean> = _showIcons.asStateFlow()

    /** Load once at start. Safe to call repeatedly. */
    fun init(context: Context) {
        if (appContext != null) return
        synchronized(this) {
            if (appContext != null) return
            val app = context.applicationContext
            val sp = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            // Nothing saved yet: a new install, not an update.
            val hadSaved = sp.contains(KEY)
            _prefs.value = try {
                AppPrefsCodec.decode(
                    sp.getString(KEY, null),
                    legacyDnsOn = VpnController.startedBefore(app),
                    legacyAiOn = app.getSharedPreferences("ruwano_blocks", Context.MODE_PRIVATE).getString("list", null)
                        ?.lines()?.any { it.startsWith("pack:ai\t") } == true,
                )
            } catch (e: Exception) {
                // The saved value has an unexpected type or format. Keep a copy before the next save replaces it,
                // so the person's favorites and choices are not silently destroyed.
                Log.e(TAG, "App preferences unreadable; kept a copy and started fresh", e)
                try {
                    sp.edit().putString(KEY_UNREADABLE, sp.all[KEY]?.toString()).apply()
                } catch (t: Throwable) {
                    Log.e(TAG, "Could not backup unreadable prefs", t)
                }
                AppPrefs()
            }
            _showIcons.value = _prefs.value.showIcons
            // Set last: a caller on another thread that sees it set also sees the saved prefs, never the defaults.
            appContext = app
            // Once, on an update only: Phone, Camera and Settings join the approved list, so a child who had them keeps
            // them. A new install approves nothing by itself: the guardian chooses (Phone, Camera and Settings are apps
            // like any other). A failed or empty read is not marked done, so it runs again at the next start.
            if (!_prefs.value.essentialsKept && !hadSaved) {
                update { it.copy(essentialsKept = true) }
            } else if (!_prefs.value.essentialsKept) {
                val essentials = runCatching { com.ruwano.launcher.AppRepository.essentialPackages(app) }.getOrDefault(emptySet())
                if (essentials.isNotEmpty()) update { it.keepEssentials(essentials) }
            }
        }
    }

    /** Apply [change] to the current value, save it, and publish it. */
    @Synchronized
    fun update(change: (AppPrefs) -> AppPrefs) {
        val next = change(_prefs.value)
        if (next == _prefs.value) return
        _prefs.value = next
        _showIcons.value = next.showIcons
        appContext?.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            ?.edit()?.putString(KEY, AppPrefsCodec.encode(next))?.apply()
    }
}

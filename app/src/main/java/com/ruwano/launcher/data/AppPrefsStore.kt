package com.ruwano.launcher.data

import android.content.Context
import android.util.Log
import com.ruwano.launcher.core.ActivityKind
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.core.AppPrefsCodec
import com.ruwano.launcher.core.PrefsRecovery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One shared, persisted [AppPrefs] for the whole process (launcher UI, approval screen, watcher service). */
object AppPrefsStore {
    private const val FILE = "ruwano_apps"
    private const val KEY = "prefs"
    private const val KEY_UNREADABLE = "prefs_unreadable"

    /**
     * Kept in a file of its own: a save was written at least once. A damaged [FILE] reads as empty, and this tells
     * that apart from a new install.
     */
    private const val FILE_SAVED = "ruwano_apps_saved"
    private const val KEY_SAVED = "saved"

    @Volatile private var markedSaved = false

    /** True when this start found the saved choices lost and began again from [PrefsRecovery.fresh]. */
    @Volatile var lostAtStart: Boolean = false
        private set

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
            val marks = app.getSharedPreferences(FILE_SAVED, Context.MODE_PRIVATE)
            val hasSave = sp.contains(KEY)
            val savedBefore = marks.getBoolean(KEY_SAVED, false)
            // The filter's own on/off record, written each time it is switched on or off (its own file). Read only when
            // it decides something (a lost save, or a save from before the `dns` key): each file read here holds up the
            // first frame of Home.
            val filterWanted by lazy { VpnController.startedBefore(app) }
            var readFailed = false
            val read = try {
                val saved = sp.getString(KEY, null)
                AppPrefsCodec.decode(
                    saved,
                    legacyDnsOn = AppPrefsCodec.takesLegacy(saved, "dns") && filterWanted,
                    // The old custom list, for a save from before the `ai` key only: every save since writes that key.
                    legacyAiOn = AppPrefsCodec.takesLegacy(saved, "ai") &&
                        app.getSharedPreferences("ruwano_blocks", Context.MODE_PRIVATE).getString("list", null)
                            ?.lines()?.any { it.startsWith("pack:ai\t") } == true,
                )
            } catch (e: Exception) {
                // The saved value has an unexpected type or format. Keep a copy before the next save replaces it,
                // so the person's favorites and choices are not silently destroyed.
                Log.e(TAG, "App preferences unreadable; kept a copy and started again", e)
                try {
                    sp.edit().putString(KEY_UNREADABLE, sp.all[KEY]?.toString()).apply()
                } catch (t: Throwable) {
                    Log.e(TAG, "Could not backup unreadable prefs", t)
                }
                readFailed = true
                null
            }
            val lost = PrefsRecovery.lost(readFailed, hasSave, savedBefore)
            lostAtStart = lost
            _prefs.value = if (lost) PrefsRecovery.fresh(filterWanted) else read ?: AppPrefs()
            // Nothing saved yet: a new install, not an update. A lost save is not a new install.
            val hadSaved = hasSave || lost
            if (hasSave && !savedBefore) markSaved(app)
            _showIcons.value = _prefs.value.showIcons
            // Set last: a caller on another thread that sees it set also sees the saved prefs, never the defaults.
            appContext = app
            if (lost) {
                // Saved at once, so the next start reads these choices and does not count the loss again.
                saveNow(app, _prefs.value)
                ActivityStore.record(app, ActivityKind.ListsReset)
            }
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
        appContext?.let { saveNow(it, next) }
    }

    /** Tests only: forget what was loaded, as a new process would. */
    internal fun forgetForTest() = synchronized(this) {
        appContext = null
        markedSaved = false
        lostAtStart = false
        _prefs.value = AppPrefs()
        _showIcons.value = false
    }

    private fun saveNow(app: Context, value: AppPrefs) {
        app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, AppPrefsCodec.encode(value)).apply()
        markSaved(app)
    }

    private fun markSaved(app: Context) {
        if (markedSaved) return
        app.getSharedPreferences(FILE_SAVED, Context.MODE_PRIVATE).edit().putBoolean(KEY_SAVED, true).apply()
        markedSaved = true
    }
}

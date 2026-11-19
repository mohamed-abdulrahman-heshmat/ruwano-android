package com.ruwano.launcher.data.screen

import android.content.Context
import androidx.core.content.edit
import com.ruwano.launcher.core.CoverSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps the cover choices on the phone. The running cover reads [settings] on every frame, so a change shows at once. */
object CoverSettingsStore {
    private const val FILE = "ruwano_cover"
    private const val KEY = "settings"
    private val _settings = MutableStateFlow(CoverSettings())

    @Volatile private var loaded = false

    val settings: StateFlow<CoverSettings> = _settings.asStateFlow()

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _settings.value = CoverSettings.decode(prefs(context).getString(KEY, null))
            loaded = true
        }
    }

    /** [settings], read from the phone first if this is the first use. */
    fun loaded(context: Context): StateFlow<CoverSettings> {
        init(context)
        return settings
    }

    fun update(context: Context, change: (CoverSettings) -> CoverSettings) {
        init(context)
        val next = change(_settings.value)
        _settings.value = next
        prefs(context).edit { putString(KEY, next.encode()) }
    }

    /**
     * Drops chosen apps that are no longer on the phone ([CoverPlaces.installedOnly]); called when an app is
     * removed and when the cover starts. With none left, the cover works in every app.
     */
    fun forgetRemoved(context: Context) {
        init(context)
        val pm = context.packageManager
        val now = _settings.value
        val kept = com.ruwano.launcher.core.CoverPlaces.installedOnly(now) { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
        if (kept !== now) update(context) { it.copy(apps = it.apps.intersect(kept.apps)) }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

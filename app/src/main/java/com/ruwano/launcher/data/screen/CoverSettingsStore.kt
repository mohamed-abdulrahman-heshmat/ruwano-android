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

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

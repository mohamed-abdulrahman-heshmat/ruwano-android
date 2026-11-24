package com.ruwano.launcher.data

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList

/**
 * G-01: the app's own language, chosen inside Ruwano. Android 13 and later keep it as the per-app language
 * ([LocaleManager]), the same setting Android's own page changes. Older versions have no per-app language, so
 * Ruwano keeps the choice and [LatinDigitsContext] applies it to every screen and service it draws.
 */
object AppLanguage {
    /** The languages offered, as tags. Null in the list is "System default". */
    val CHOICES: List<String?> = listOf(null, "ar", "en")

    private const val FILE = "app_language"
    private const val KEY = "tag"

    /** The chosen tag on Android 12 and older, or null for the phone's language. Read on every wrap. */
    @Volatile var override: String? = null
        private set

    fun init(c: Context) {
        if (Build.VERSION.SDK_INT >= 33) return
        override = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)
    }

    /** The current choice: a tag from [CHOICES], or null for the phone's language. */
    fun current(c: Context): String? = if (Build.VERSION.SDK_INT >= 33) {
        val list = c.getSystemService(LocaleManager::class.java)?.applicationLocales
        if (list == null || list.isEmpty) null else list[0].language.takeIf { it in CHOICES }
    } else {
        override
    }

    /**
     * Applies [tag] at once. Returns true when the caller must recreate its activity (Android 12 and older);
     * Android 13 and later recreate the activities themselves.
     */
    fun set(c: Context, tag: String?): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            c.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
            return false
        }
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, tag).commit()
        override = tag
        LatinDigitsContext.applyToDefault()
        return true
    }
}

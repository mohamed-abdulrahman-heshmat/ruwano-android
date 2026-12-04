package com.ruwano.launcher.data

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import com.ruwano.launcher.core.LatinDigits

/**
 * Applies [LatinDigits] to what Android formats strings with: `getString(id, count)` and the date and time formats
 * take their digits from the configuration's locale.
 *
 * - The activities wrap their base context ([wrap]). Android creates them again on a configuration change.
 * - The app and the services return [Cache] resources from `getResources()` instead. Services keep their own
 *   base context, because Android ties their windows and connections to it. The app's context lives as long as
 *   the process, and Android takes the default locale from it after a language change: a wrapped context keeps
 *   the configuration it was made with, and the home clock stayed in the old language.
 */
object LatinDigitsContext {
    fun configuration(base: Configuration): Configuration = Configuration(base).apply { setLocales(latin(base.locales)) }

    fun wrap(base: Context): Context = base.createConfigurationContext(configuration(base.resources.configuration))

    /**
     * The process's default locales with Latin digits. `java.text` and `String.format` use them, and so does
     * `DateFormat.getMediumDateFormat` (the journal and the stats date), which ignores the context. Android sets
     * them from the plain app context before the app starts, so on an Arabic phone they formatted ٠-٩. After a
     * language change Android sets them again from the app's [Cache] resources, which already have Latin digits.
     */
    fun applyToDefault(context: Context? = null) {
        // The phone's own languages, not the process default: that default already carries an earlier choice, so
        // going back to "System default" kept the clock and date in it (phone test). On Android 13 and later the
        // language chosen for Ruwano comes first: without it a cold start put the phone's language back (the date on
        // Home, the order of the app list).
        runCatching {
            val chosen = if (android.os.Build.VERSION.SDK_INT >= 33 && context != null) {
                context.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }
            } else {
                null
            }
            LocaleList.setDefault(latin(chosen ?: android.content.res.Resources.getSystem().configuration.locales))
        }
    }

    private fun latin(phone: LocaleList): LocaleList {
        // The language chosen in Ruwano on Android 12 and older ([AppLanguage]); 13 and later apply it themselves.
        val list = AppLanguage.override?.let { LocaleList.forLanguageTags(it) } ?: phone
        return LocaleList.forLanguageTags((0 until list.size()).joinToString(",") { LatinDigits.of(list[it]).toLanguageTag() })
    }

    /** Latin-digit resources for a service, made again when the phone's configuration changes (language, font size). */
    class Cache {
        private class Made(val forConfig: Configuration, val language: String?, val resources: Resources)

        @Volatile private var made: Made? = null

        /**
         * No lock while the resources are made: Android holds its own resources lock while it asks the app for its
         * resources after a configuration change, and making them takes that lock too. With a lock here, a worker
         * thread making them and the main thread waiting for this lock could block each other for good (council
         * review of 0.6.12). Two threads may now both make them once; either result is right.
         */
        fun of(base: Context?, own: Resources): Resources {
            base ?: return own
            val current = own.configuration
            val language = AppLanguage.override
            made?.let { if (it.forConfig == current && it.language == language) return it.resources }
            val snapshot = Configuration(current)
            return base.createConfigurationContext(configuration(snapshot)).resources.also { made = Made(snapshot, language, it) }
        }
    }
}

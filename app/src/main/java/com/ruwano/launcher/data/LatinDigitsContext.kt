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
 * - The app and the activities wrap their base context ([wrap]).
 * - Services keep their own base context, because Android ties their windows and connections to it. They
 *   return [Cache] resources from `getResources()` instead.
 */
object LatinDigitsContext {
    fun configuration(base: Configuration): Configuration = Configuration(base).apply {
        val list = base.locales
        setLocales(LocaleList.forLanguageTags((0 until list.size()).joinToString(",") { LatinDigits.of(list[it]).toLanguageTag() }))
    }

    fun wrap(base: Context): Context = base.createConfigurationContext(configuration(base.resources.configuration))

    /** Latin-digit resources for a service, made again when the phone's configuration changes (language, font size). */
    class Cache {
        private var madeFor: Configuration? = null
        private var resources: Resources? = null

        @Synchronized
        fun of(base: Context?, own: Resources): Resources {
            base ?: return own
            val current = own.configuration
            val made = resources
            if (made != null && madeFor == current) return made
            return base.createConfigurationContext(configuration(current)).resources.also {
                madeFor = Configuration(current)
                resources = it
            }
        }
    }
}

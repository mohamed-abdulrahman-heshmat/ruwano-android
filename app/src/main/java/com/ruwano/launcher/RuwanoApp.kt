package com.ruwano.launcher

import android.app.Application
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.CheckpointWorker

class RuwanoApp : Application() {
    // Latin digits in every language (see LatinDigits): workers, receivers and notifications use this context.
    // Not a wrapped base context, unlike the activities: this context lives as long as the process, and Android
    // takes the default locale from its resources after a language change. A wrapped one keeps the configuration
    // it was made with, so the home clock stayed in the old language until the phone restarted (USB test of 0.6.11).
    private val latinDigits = com.ruwano.launcher.data.LatinDigitsContext.Cache()

    override fun getResources(): Resources = latinDigits.of(baseContext, super.getResources())

    /** The phone's languages the protection notice was last written in. */
    private var noticeLocales: LocaleList? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // A rotation or a font change leaves the notice as it is.
        if (newConfig.locales == noticeLocales) return
        noticeLocales = newConfig.locales
        com.ruwano.launcher.data.relabelProtectionNotice(this)
    }

    override fun onCreate() {
        super.onCreate()
        com.ruwano.launcher.data.AppLanguage.init(this)
        com.ruwano.launcher.data.LatinDigitsContext.applyToDefault(this)
        noticeLocales = baseContext.resources.configuration.locales
        registerActivityLifecycleCallbacks(com.ruwano.launcher.data.screen.OwnScreens)
        // For the whole process, not with a page: Android may drop Ruwano's page while its settings are in front.
        androidx.core.content.ContextCompat.registerReceiver(
            this, StepScreenReceiver,
            android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF).apply { addAction(android.content.Intent.ACTION_SCREEN_ON) },
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        AppPrefsStore.init(this)
        AppCatalog.init(this)
        com.ruwano.launcher.data.AppIconCache.start(this)
        // The guarded clock reads its saved mark from disk on first use: warm it here, not on the main thread's first event.
        Thread(
            {
                runCatching { com.ruwano.launcher.data.WaitClock.now(this) }
                runCatching { com.ruwano.launcher.data.CalendarTime.now(this) }
            },
            "ruwano-clock",
        ).start()
        // The process was started again (by the person, a restart of the phone, or the periodic check).
        com.ruwano.launcher.data.ProtectionStarter.ensureAsync(this)
        // Off the main thread: WorkManager opens its database on first use, and the first frame of Home waited
        // for it on a slow phone (cold start of the Nocturne build on Android 9, 35 frames skipped).
        Thread({
            runCatching { CheckpointWorker.schedule(this) }
                .onFailure { android.util.Log.w("RuwanoApp", "Could not schedule the periodic check", it) }
            runCatching { com.ruwano.launcher.data.QuietNotificationService.refresh(this) }
            runCatching { com.ruwano.launcher.data.screen.CoverReminder.check(this) }
                .onFailure { android.util.Log.w("RuwanoApp", "Could not check the cover reminder", it) }
            runCatching { com.ruwano.launcher.data.JournalStore.removeLeftovers(this) }
                .onFailure { android.util.Log.w("RuwanoApp", "Could not remove unfinished recordings", it) }
        }, "ruwano-start").start()
    }
}

/** Tells an Android permission step that the screen went off or on ([com.ruwano.launcher.data.SystemScreenPass]). */
private object StepScreenReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
        val pass = com.ruwano.launcher.data.SystemScreenPass
        if (intent.action == android.content.Intent.ACTION_SCREEN_OFF) pass.screenOff() else pass.screenOn()
    }
}

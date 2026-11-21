package com.ruwano.launcher

import android.app.Application
import android.content.Context
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.CheckpointWorker

class RuwanoApp : Application() {
    // Latin digits in every language (see LatinDigits): workers, receivers and notifications use this context.
    override fun attachBaseContext(base: Context) = super.attachBaseContext(com.ruwano.launcher.data.LatinDigitsContext.wrap(base))

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(com.ruwano.launcher.data.screen.OwnScreens)
        AppPrefsStore.init(this)
        com.ruwano.launcher.data.CustomBlocksStore.init(this)
        AppCatalog.init(this)
        com.ruwano.launcher.data.AppIconCache.start(this)
        CheckpointWorker.schedule(this)
        // The process was started again (by the person, a restart of the phone, or the periodic check).
        com.ruwano.launcher.data.ProtectionStarter.ensureAsync(this)
        com.ruwano.launcher.data.screen.CoverReminder.check(this)
    }
}

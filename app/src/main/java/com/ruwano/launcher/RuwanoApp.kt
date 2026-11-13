package com.ruwano.launcher

import android.app.Application
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.CheckpointWorker

class RuwanoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(com.ruwano.launcher.data.screen.OwnScreens)
        AppPrefsStore.init(this)
        com.ruwano.launcher.data.CustomBlocksStore.init(this)
        AppCatalog.init(this)
        CheckpointWorker.schedule(this)
        // The process was started again (by the person, a restart of the phone, or the periodic check).
        com.ruwano.launcher.data.VpnController.ensureQuietly(this)
        runCatching { com.ruwano.launcher.data.StrongLayer.ensure(this) }
        com.ruwano.launcher.data.screen.CoverReminder.check(this)
    }
}

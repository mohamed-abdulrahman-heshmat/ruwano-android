package com.ruwano.launcher

import android.app.Application
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.CheckpointWorker

class RuwanoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPrefsStore.init(this)
        CheckpointWorker.schedule(this)
    }
}

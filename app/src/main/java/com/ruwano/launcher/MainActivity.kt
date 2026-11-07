package com.ruwano.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.ruwano.launcher.data.LockEngineProvider
import com.ruwano.launcher.data.StrongLayer
import com.ruwano.launcher.data.VpnController
import com.ruwano.launcher.ui.RootRouter

class MainActivity : ComponentActivity() {
    /** Bumped each time the system delivers a Home intent to this already-running activity. */
    private var homeSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RootRouter(homeSignal) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homeSignal++
    }

    override fun onStart() {
        super.onStart()
        VpnController.ensure(this)
        StrongLayer.ensure(this)
    }

    override fun onStop() {
        super.onStop()
        // Off the main thread: the engine lock can be held during a PIN check.
        LockEngineProvider.checkpointAsync(this)
    }
}

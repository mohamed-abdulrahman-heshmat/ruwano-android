package com.ruwano.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ruwano.launcher.LauncherApp
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.ui.setup.SetupScreen

/**
 * Draws the route chosen by [ProtectionViewModel]. Setup replaces the launcher entirely (the launcher is not
 * composed while mode is unset), so Back and Home cannot reach it from inside Ruwano.
 *
 * @param homeSignal changes whenever the system sends a Home intent.
 */
@Composable
fun RootRouter(homeSignal: Int, vm: ProtectionViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(homeSignal) { vm.onHome() }

    RuwanoTheme {
        // Outside the launcher, Back is handled here: it steps back in setup and does nothing on Loading.
        BackHandler(enabled = ui.route != Route.Launcher) { vm.onBack() }

        when (ui.route) {
            Route.Loading -> Box(Modifier.fillMaxSize().background(Color.Black))
            Route.Setup -> SetupScreen(ui = ui, onEvent = vm::setupEvent)
            Route.Launcher -> LauncherApp(homeSignal = homeSignal, mode = ui.mode ?: Mode.Guardian)
        }
    }
}

package com.ruwano.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ruwano.launcher.LauncherApp
import com.ruwano.launcher.LauncherInputs
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.SetupEvent
import com.ruwano.launcher.data.DeviceProtection
import com.ruwano.launcher.ui.launcher.ApprovedAppsRoute
import com.ruwano.launcher.ui.protection.FinishRemovalScreen
import com.ruwano.launcher.ui.protection.ForgotPinScreen
import com.ruwano.launcher.ui.protection.PinPromptScreen
import com.ruwano.launcher.ui.protection.ProtectionActions
import com.ruwano.launcher.ui.protection.ProtectionScreen
import com.ruwano.launcher.ui.setup.SetupScreen
import kotlinx.coroutines.delay

/**
 * Draws the route chosen by [ProtectionViewModel]. Every screen except the launcher replaces it entirely
 * (the launcher is not composed), so Back and Home cannot reach it from inside Ruwano.
 *
 * @param homeSignal changes whenever the system sends a Home intent.
 */
@Composable
fun RootRouter(homeSignal: Int, vm: ProtectionViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(homeSignal) { vm.onHome() }
    // Leaving the app closes Protection and drops every PIN entry. The one exception is a short visit to an
    // Android settings screen that Ruwano itself opened for a permission step (see expectSystemScreen).
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onStop() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onStart() }

    // While the app is visible: the lock-free readers (PIN wait, removal countdown) every second; they only
    // change the state when a shown value changes. The system checks for the status ring (binder calls) every
    // 15 seconds. Coming back to the app restarts the loop, so a change made in Android settings shows at once.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var tick = 0
            while (true) {
                vm.refresh(full = tick % FULL_CHECK_TICKS == 0)
                tick++
                delay(1_000)
            }
        }
    }

    val context = LocalContext.current
    val enableGuard: () -> Unit = remember(context, vm) {
        {
            vm.expectSystemScreen()
            // Never crash the launcher if a phone has no device-admin screen (same class of bug as P1).
            if (!com.ruwano.launcher.data.SystemScreens.open(context, listOf(DeviceProtection.addAdminIntent(context)))) {
                android.widget.Toast.makeText(context, com.ruwano.launcher.R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    val openProtection: () -> Unit = remember(vm) { vm::openProtection }
    val openFinish: () -> Unit = remember(vm) { vm::openFinish }
    val recheck: () -> Unit = remember(vm) { { vm.refresh(full = true) } }

    val actions = ProtectionActions(
        onSwitchToGuardian = vm::startSwitchToGuardian,
        onSwitchToSelfLock = vm::switchToSelfLock,
        onChangePin = vm::startChangePin,
        onTurnOff = vm::startRemoval,
        onCancelTurnOff = vm::cancelRemoval,
        onFinish = vm::finishRemoval,
        onApproved = vm::openApprovedApps,
        onBack = vm::onBack,
        guard = ui.guard,
        onEnableGuard = enableGuard,
        onSystemScreen = vm::expectSystemScreen,
    )

    RuwanoTheme {
        // Outside the launcher, Back is handled here: one step back, never out of first-run setup.
        BackHandler(enabled = ui.route != Route.Launcher) { vm.onBack() }

        val setupEvents: (SetupEvent) -> Unit = { if (it == SetupEvent.Back) vm.onBack() else vm.setupEvent(it) }
        when (ui.route) {
            Route.Loading -> Box(Modifier.fillMaxSize().background(Color.Black))
            Route.Setup, Route.SwitchGuardian, Route.ChangePin -> SetupScreen(ui = ui, onEvent = setupEvents)
            Route.PinPrompt -> PinPromptScreen(
                ui = ui,
                onDigit = vm::pinPress,
                onDelete = vm::pinDelete,
                onSubmit = vm::pinSubmit,
                onForgot = vm::forgotPin,
                onBack = vm::onBack,
            )
            Route.ForgotPin -> ForgotPinScreen(ui = ui, onConfirm = vm::confirmForgotPin, onBack = vm::onBack)
            Route.Protection -> ProtectionScreen(ui = ui, actions = actions)
            Route.ApprovedApps -> ApprovedAppsRoute(onBack = vm::onBack)
            Route.FinishRemoval -> FinishRemovalScreen(ui = ui, onFinish = vm::finishRemoval, onBack = vm::onBack)
            Route.Launcher -> LauncherApp(
                homeSignal = homeSignal,
                input = LauncherInputs(
                    mode = ui.mode ?: Mode.Guardian,
                    removal = ui.removal,
                    health = ui.health,
                    gateHealthy = ui.gateHealthy,
                    guard = ui.guard,
                    guardOn = ui.guardOn,
                    guardStuck = ui.guardStuck,
                    onOpenProtection = openProtection,
                    onOpenFinish = openFinish,
                    onKeepProtection = vm::keepProtection,
                    onEnableGuard = enableGuard,
                    onDefaultsChanged = recheck,
                    unlockedApp = ui.unlockedApp,
                    onAppOptions = vm::openAppOptions,
                    onAppOptionsDone = vm::closeAppOptions,
                ),
            )
        }
    }
}

/** System checks run on every 15th one-second tick. */
private const val FULL_CHECK_TICKS = 15

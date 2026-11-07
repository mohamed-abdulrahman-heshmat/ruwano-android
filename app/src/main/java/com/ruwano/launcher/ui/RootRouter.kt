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
import com.ruwano.launcher.ui.protection.FinishRemovalScreen
import com.ruwano.launcher.ui.protection.ForgotPinScreen
import com.ruwano.launcher.ui.protection.PinPromptScreen
import com.ruwano.launcher.ui.protection.ProtectionActions
import com.ruwano.launcher.ui.protection.ProtectionScreen
import com.ruwano.launcher.ui.launcher.ApprovedAppsRoute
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
    // Leaving the app closes Protection and drops every PIN entry.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onHome() }

    // While the app is visible: the PIN wait ticks every second on the PIN screen; everything else (removal
    // countdown, shown to the minute, and the system checks for the status ring) every 15 seconds. Coming back
    // to the app restarts the loop, so a change made in Android settings shows at once.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var sinceFull = Long.MAX_VALUE
            while (true) {
                val full = sinceFull >= FULL_CHECK_MS
                vm.refresh(full)
                if (full) sinceFull = 0
                val step = if (vm.ui.value.route == Route.PinPrompt) 1_000L else FULL_CHECK_MS
                delay(step)
                sinceFull += step
            }
        }
    }

    val context = LocalContext.current
    val enableGuard: () -> Unit = remember(context) {
        { context.startActivity(DeviceProtection.addAdminIntent(context)) }
    }
    val openProtection: () -> Unit = remember(vm) { vm::openProtection }
    val openFinish: () -> Unit = remember(vm) { vm::openFinish }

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
                    onOpenProtection = openProtection,
                    onOpenFinish = openFinish,
                    onEnableGuard = enableGuard,
                ),
            )
        }
    }
}

private const val FULL_CHECK_MS = 15_000L

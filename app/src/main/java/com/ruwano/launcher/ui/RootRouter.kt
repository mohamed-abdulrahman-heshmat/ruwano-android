package com.ruwano.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ruwano.launcher.LauncherApp
import com.ruwano.launcher.LauncherInputs
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.PendingScreen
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
    // A rotation creates the activity again, and this effect runs again with the same signal (MainActivity keeps
    // it). Only a new Home press counts: before, turning the phone restarted setup and closed Protection.
    var homeHandled by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(homeSignal) {
        if (homeSignal == homeHandled) return@LaunchedEffect
        homeHandled = homeSignal
        vm.onHome()
    }
    // Leaving the app closes Protection and drops every PIN entry. The one exception is a short visit to an
    // Android settings screen that Ruwano itself opened for a permission step (see expectSystemScreen).
    // A rotation stops the activity too, but it does not leave the app.
    val activity = androidx.activity.compose.LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) vm.onStop()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onStart() }
    // Registered while Ruwano is stopped too: that is when an Android step is in front.
    val appContext = LocalContext.current.applicationContext
    androidx.compose.runtime.DisposableEffect(appContext, vm) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) = vm.onScreenOff()
        }
        androidx.core.content.ContextCompat.registerReceiver(
            appContext, receiver, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { appContext.unregisterReceiver(receiver) }
    }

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
    val protectionAsked by com.ruwano.launcher.data.ProtectionRequest.asked.collectAsStateWithLifecycle()
    // Taken only once the launcher shows: asked while the protection state was still loading, it was dropped (audit U11).
    LaunchedEffect(protectionAsked, ui.route) {
        if (protectionAsked && ui.route == Route.Launcher) {
            com.ruwano.launcher.data.ProtectionRequest.asked.value = false
            vm.openProtection()
        }
    }
    // The PIN was entered to reach an Android screen (Accessibility, usage access): open it now.
    LaunchedEffect(ui.pendingScreen) {
        val screen = ui.pendingScreen ?: return@LaunchedEffect
        vm.screenOpened()
        val intents = when (screen) {
            PendingScreen.Accessibility -> com.ruwano.launcher.data.SystemScreens.accessibility()
            PendingScreen.UsageAccess -> com.ruwano.launcher.data.SystemScreens.usageAccess(context)
            PendingScreen.Overlay -> com.ruwano.launcher.data.SystemScreens.overlay(context)
            PendingScreen.None, PendingScreen.ApprovedApps -> emptyList()
        }
        if (intents.isEmpty()) return@LaunchedEffect
        vm.expectSystemScreen()
        if (!com.ruwano.launcher.data.SystemScreens.open(context, intents)) {
            android.widget.Toast.makeText(context, com.ruwano.launcher.R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val recheck: () -> Unit = remember(vm) { { vm.refresh(full = true) } }

    val actions = ProtectionActions(
        onSwitchToGuardian = vm::startSwitchToGuardian,
        onChangePin = vm::startChangePin,
        onTurnOff = vm::startRemoval,
        onCancelTurnOff = vm::cancelRemoval,
        onFinish = vm::finishRemoval,
        onApproved = vm::openApprovedApps,
        onActivity = vm::openActivity,
        onBack = vm::onBack,
        guard = ui.guard,
        onEnableGuard = enableGuard,
        onSystemScreen = vm::expectSystemScreen,
    )

    RuwanoTheme {
        // Outside the launcher, Back is handled here: one step back, never out of first-run setup.
        BackHandler(enabled = ui.route != Route.Launcher) { vm.onBack() }

        val setupEvents: (SetupEvent) -> Unit = { if (it == SetupEvent.Back) vm.onBack() else vm.setupEvent(it) }
        // The launcher keeps its page while a PIN or Protection screen replaces it: Back from Protection opened
        // in Settings returns to Settings, not to the home page (phone test of 0.6.9).
        val launcherState = rememberSaveableStateHolder()
        // A new setup (after a full removal) starts the launcher fresh: its saved page and tutorial step belong to the
        // protection that was there before, and kept the tutorial away.
        androidx.compose.runtime.LaunchedEffect(ui.route) {
            if (ui.route == Route.Setup) launcherState.removeState("launcher")
        }
        when (ui.route) {
            // The first frames, while the lock state loads: the mark and a progress ring, not an empty screen.
            Route.Loading -> Column(
                Modifier.fillMaxSize().background(RuwanoBlack),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BrandMark(64.dp)
                Spacer(Modifier.height(28.dp))
                CircularProgressIndicator(modifier = Modifier.size(28.dp), color = RuwanoAccent, strokeWidth = 3.dp)
            }
            Route.Setup, Route.SwitchGuardian, Route.ChangePin -> SetupScreen(ui = ui, onEvent = setupEvents)
            Route.PinPrompt -> PinPromptScreen(
                ui = ui,
                onDigit = vm::pinPress,
                onDelete = vm::pinDelete,
                onSubmit = vm::pinSubmit,
                onForgot = vm::forgotPin,
                onBack = vm::onBack,
            )
            Route.ForgotPin -> ForgotPinScreen(ui = ui, onConfirm = vm::confirmForgotPin, onKeep = vm::keepProtection, onBack = vm::onBack)
            Route.Protection -> if (ui.mode == null && ui.off) {
                com.ruwano.launcher.ui.protection.ProtectionOffScreen(onTurnOn = vm::turnProtectionOn, onBack = vm::onBack)
            } else {
                ProtectionScreen(ui = ui, actions = actions)
            }
            Route.ApprovedApps -> ApprovedAppsRoute(onBack = vm::onBack, find = ui.approveApp, onSystemScreen = vm::expectSystemScreen)
            Route.Activity -> com.ruwano.launcher.ui.protection.ActivityPage(onBack = vm::onBack)
            Route.FinishRemoval -> FinishRemovalScreen(ui = ui, onFinish = vm::finishRemoval, onBack = vm::onBack)
            Route.Launcher -> launcherState.SaveableStateProvider("launcher") {
                LauncherApp(
                    homeSignal = homeSignal,
                    input = LauncherInputs(
                        // Protection turned off: nothing is closed, as in the trial; unreadable still means Guardian.
                        mode = ui.mode ?: if (ui.off) Mode.Test else Mode.Guardian,
                        protectionOff = ui.mode == null && ui.off,
                        removal = ui.removal,
                        health = ui.health,
                        gateHealthy = ui.gateHealthy,
                        guard = ui.guard,
                        guardOn = ui.guardOn,
                        onOpenProtection = openProtection,
                        onEnableGuard = enableGuard,
                        onDefaultsChanged = recheck,
                        unlockedApp = ui.unlockedApp,
                        onAppOptions = vm::openAppOptions,
                        onAppOptionsDone = vm::closeAppOptions,
                        onSystemScreen = vm::expectSystemScreen,
                    ),
                )
            }
        }
    }
}

/** System checks run on every 15th one-second tick. */
private const val FULL_CHECK_TICKS = 15

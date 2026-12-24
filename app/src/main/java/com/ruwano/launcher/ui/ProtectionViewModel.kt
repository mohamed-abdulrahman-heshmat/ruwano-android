package com.ruwano.launcher.ui

import android.app.Application
import android.net.VpnService
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.core.ActivityKind
import com.ruwano.launcher.core.CancelResult
import com.ruwano.launcher.core.ConfirmResult
import com.ruwano.launcher.core.HealthInputs
import com.ruwano.launcher.core.LockEngine
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.PendingScreen
import com.ruwano.launcher.core.PinHasher
import com.ruwano.launcher.core.PinResult
import com.ruwano.launcher.core.ProtectionHealth
import com.ruwano.launcher.core.ProtectionStatus
import com.ruwano.launcher.core.RemainingTime
import com.ruwano.launcher.core.RemovalResult
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.core.SetPinResult
import com.ruwano.launcher.core.SetupEffect
import com.ruwano.launcher.core.SetupEvent
import com.ruwano.launcher.core.SetupFlow
import com.ruwano.launcher.core.SetupResult
import com.ruwano.launcher.core.SetupState
import com.ruwano.launcher.core.SetupStep
import com.ruwano.launcher.core.SwitchResult
import com.ruwano.launcher.core.VpnState
import com.ruwano.launcher.data.DeviceProtection
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.LockEngineProvider
import com.ruwano.launcher.data.Onboarding
import com.ruwano.launcher.data.TAG
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.data.VpnController
import com.ruwano.launcher.data.VpnStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which screen the app shows. */
sealed interface Route {
    /** Loading saved state. A black screen; the launcher is not composed. */
    data object Loading : Route
    data object Setup : Route
    data object Launcher : Route

    /** Guardian mode: the PIN is asked before the Protection screen opens. */
    data object PinPrompt : Route
    data object Protection : Route

    /** Create a Guardian PIN from Self-lock mode (switch to Guardian). */
    data object SwitchGuardian : Route

    /** Create a new Guardian PIN (the current one was already entered). */
    data object ChangePin : Route
    data object ForgotPin : Route

    /** Guardian: choose which apps the child sees. Reached from Protection, so the PIN was already entered. */
    data object ApprovedApps : Route

    /** Guardian: the activity log. Reached from Protection, so the PIN was already entered. */
    data object Activity : Route
    data object FinishRemoval : Route
}

enum class PinError { Wrong, Locked }

/** How long Protection stays open while the guardian is on an Android screen Ruwano opened. */
private const val SYSTEM_SCREEN_MS = com.ruwano.launcher.core.GuardPass.STEP_MS

/** How long the check that lookups reach the filter may take before it says nothing (two lookups). */
private const val LOOKUPS_CHECK_MS = 12_000L

/** A little after the guard's connect time is over, so the next check reads it as connected or not. */
private const val GUARD_RECHECK_SLACK_MS = 300L

data class ProtectionUi(
    val route: Route = Route.Loading,
    val mode: Mode? = null,
    /** No mode because protection was turned off on purpose (see [com.ruwano.launcher.data.ProtectionOff]). */
    val off: Boolean = false,
    val setup: SetupState = SetupFlow.initial(),
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val pinEntry: String = "",
    val pinError: PinError? = null,
    val lockSeconds: Long = 0,
    val removal: RemovalStatus = RemovalStatus.NotStarted,
    /** How long turning protection off waits (Self-lock: chosen at setup), for the confirmation's wording. */
    val delayMs: Long = LockEngine.REMOVAL_MS,
    val guard: UninstallGuard = UninstallGuard.Off,
    val health: ProtectionStatus = ProtectionStatus.Checking,
    val vpn: VpnState = VpnState.Unknown,
    /** Guardian gate (brief D-09): non-essential apps open only while the DNS-VPN runs. */
    val gateHealthy: Boolean = false,
    /** Settings guard (accessibility) on; Guardian lock is partial without it (P2, P3). `null` until checked. */
    val guardOn: Boolean? = null,
    /** Android lists the Settings guard as switched on, but it is not running. */
    val guardStuck: Boolean = false,
    /** Guardian: the app whose options the PIN prompt opens instead of Protection (long-press menu). */
    val pinForApp: String? = null,
    /** Guardian: the PIN was entered for this app; its full options show on the launcher until closed. */
    val unlockedApp: String? = null,
    /** Guardian: an Android screen to open now, because the PIN was entered to reach it (see PendingScreen). */
    val pendingScreen: PendingScreen? = null,
    /** Guardian: the approved-apps list opens on this app's name, because the PIN was entered from its closed page. */
    val approveApp: String? = null,
)

/**
 * The one owner of screen state. Engine calls run on [Dispatchers.Default] (PBKDF2 can take a while);
 * after each call the state is republished from the engine, so the route cannot go stale.
 *
 * PIN material (setup entries, the prompt entry, and the PIN that opened the Protection screen) lives only
 * in memory here. It is dropped on Home, when the app stops, on commit and when this ViewModel is cleared,
 * and is never written to a Bundle.
 */
class ProtectionViewModel(application: Application) : AndroidViewModel(application) {
    private val hasher = PinHasher()
    private val _ui = MutableStateFlow(ProtectionUi())
    val ui: StateFlow<ProtectionUi> = _ui.asStateFlow()

    @Volatile private var engine: LockEngine? = null

    /** The Guardian PIN that was verified to open Protection; used for the actions on that screen. */
    @Volatile private var sessionPin: String? = null

    /** Guards [fullRefresh]. Declared before init: the collectors started there call [refresh] at once. */
    private val refreshLock = Any()
    private var fullRefresh: kotlinx.coroutines.Job? = null

    /** Counts Home presses: a PIN check that started before one belongs to a visit that has ended. */
    @Volatile private var visit = 0

    init {
        // The short Settings pass of a permission step needs the PIN in Guardian mode (SystemPass.grants).
        viewModelScope.launch {
            _ui.collect {
                SystemScreenPassOpen.set(it.route)
                val pass = com.ruwano.launcher.data.SystemScreenPass
                val optionsOpen = it.unlockedApp != null
                // An app's options closed: the Android app page it opened loses its pass now, not minutes later
                // (council review: a child handed the phone could open other Settings pages from Recents).
                if (pass.appOptionsOpen && !optionsOpen) pass.end()
                pass.appOptionsOpen = optionsOpen
            }
        }
        // Blocking reads, no hashing: the saved lock state and the "off" flag from disk, and device-owner calls.
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val e = LockEngineProvider.get(getApplication<Application>())
                engine = e
                // The gate and the ring follow the tunnel at once, not at the next periodic check.
                launch { VpnStatus.running.collect { refresh(full = true) } }
                // Switching the opt-in DNS filter on or off changes the gate and the ring at once.
                launch {
                    com.ruwano.launcher.data.AppPrefsStore.prefs
                        .map { it.dnsEnabled }
                        .distinctUntilChanged()
                        .collect { refresh(full = true) }
                }
                // The Settings guard connecting or dropping changes what the screens may claim (P13).
                launch { com.ruwano.launcher.data.GuardState.connected.collect { refresh(full = true) } }
                e.mode?.let { DeviceProtection.harden(getApplication<Application>(), guardian = it == Mode.Guardian) }
                val off = e.mode == null && com.ruwano.launcher.data.ProtectionOff.on(getApplication())
                _ui.update { it.copy(route = routeFor(e.mode, off), mode = e.mode, off = off, removal = removalOf(e), delayMs = e.state.delayMs) }
            } catch (t: Throwable) {
                // Protective default (design: unreadable means Guardian), even for an Error, so the
                // launcher keeps working and the essentials stay reachable.
                Log.e(TAG, "Could not load protection state; staying protective", t)
                _ui.update { it.copy(route = Route.Launcher, mode = Mode.Guardian) }
            }
        }
    }

    override fun onCleared() {
        sessionPin = null
        super.onCleared()
    }

    /**
     * The countdown rounded up to whole minutes (the screens show hours and minutes), so the state only
     * changes once a minute instead of on every read.
     */
    private fun removalOf(e: LockEngine): RemovalStatus = when (val r = e.removalStatus()) {
        is RemovalStatus.Counting -> RemovalStatus.Counting(RemainingTime.roundUpToMinute(r.remainingMs))
        else -> r
    }

    /** First-run setup only on a phone that never finished it; protection turned off keeps the launcher. */
    private fun routeFor(mode: Mode?, off: Boolean): Route = if (mode == null && !off) Route.Setup else Route.Launcher

    /**
     * Re-read the lock-free engine readers (PIN wait, removal countdown); cheap. With [full], also run the
     * system checks for the status ring (default Home, VPN consent, device admin), which are binder calls
     * and run off the main thread.
     */
    fun refresh(full: Boolean) {
        val e = engine ?: return
        _ui.update { it.copy(mode = e.mode, lockSeconds = e.lockSecondsLeft(), removal = removalOf(e), delayMs = e.state.delayMs) }
        if (!full) return
        val app = getApplication<Application>()
        // Called from several collectors on different threads: one lock, so an older check is always cancelled and
        // cannot publish its result after a newer one.
        synchronized(refreshLock) {
            fullRefresh?.cancel()
            fullRefresh = launchFullRefresh(e, app)
        }
    }

    private fun launchFullRefresh(e: LockEngine, app: Application): kotlinx.coroutines.Job =
        viewModelScope.launch(Dispatchers.Default) {
            val guard = DeviceProtection.status(app)
            val vpn = VpnStatus.state(VpnService.prepare(app) == null)
            val dnsWanted = com.ruwano.launcher.data.AppPrefsStore.prefs.value.dnsEnabled
            // Switched on and really running: a guard Android lists as on but has not connected blocks nothing. Unknown
            // (null) in the first seconds after a start: checked again once that time is over, never shown as on.
            val guardOn = com.ruwano.launcher.data.StrongLayer.guardWorking(app)
            if (guardOn == null) {
                val wait = com.ruwano.launcher.data.StrongLayer.guardGraceLeftMs() + GUARD_RECHECK_SLACK_MS
                viewModelScope.launch {
                    kotlinx.coroutines.delay(wait)
                    refresh(full = true)
                }
            }
            // The binder checks first, so a slow lookup never holds them back: published at once with the last known
            // lookups answer, then again with the new one.
            ensureActive()
            publish(e, app, guard, vpn, dnsWanted, guardOn, VpnStatus.lookupsReachFilter.value)
            if (vpn != VpnState.Running) return@launch
            // A blocking lookup on its own IO thread, bounded: a resolver that hangs must not leave every later check
            // cancelled before it publishes (a newer check cancels this one every 15 seconds).
            // Any error is kept in the result: thrown out of await, it would end the whole app (nothing handles it here).
            val asked = viewModelScope.async(Dispatchers.IO) { runCatching { com.ruwano.launcher.data.FilterCheck.lookupsReachFilter(app) } }
            // Out of time: nothing new is known, and the last answer stays as it was.
            val answered = kotlinx.coroutines.withTimeoutOrNull(LOOKUPS_CHECK_MS) { asked.await() } ?: return@launch
            // A check that failed tells nothing new either: the last answer stays.
            val lookups = answered.getOrElse {
                Log.w(TAG, "Filter check failed: ${it.javaClass.simpleName}")
                return@launch
            }
            // Published only after ensureActive: a check that was cancelled meanwhile (a newer one runs, or the filter
            // stopped) must not leave its answer behind. The Settings guard opens the Private DNS screen while it says "false".
            ensureActive()
            if (VpnStatus.running.value) VpnStatus.lookupsChecked(lookups)
            publish(e, app, guard, vpn, dnsWanted, guardOn, lookups)
        }

    private fun publish(
        e: LockEngine,
        app: Application,
        guard: com.ruwano.launcher.data.UninstallGuard,
        vpn: VpnState,
        dnsWanted: Boolean,
        guardOn: Boolean?,
        lookups: Boolean?,
    ) {
        val health = e.mode?.let { m ->
            ProtectionHealth.evaluate(
                HealthInputs(
                    mode = m,
                    isDefaultHome = AppRepository.isDefaultHome(app),
                    vpn = vpn,
                    resolverReachable = VpnStatus.resolverReachable.value,
                    pinSet = e.pinSet,
                    dnsWanted = dnsWanted,
                    guardOn = guardOn,
                    lookupsReachFilter = lookups,
                    uninstallGuardOn = guard != com.ruwano.launcher.data.UninstallGuard.Off,
                    watcherLost = com.ruwano.launcher.data.StrongLayer.watcherLost(app),
                ),
            )
        } ?: ProtectionStatus.Checking
        _ui.update {
            it.copy(
                mode = e.mode, lockSeconds = e.lockSecondsLeft(), removal = removalOf(e), guard = guard,
                health = health, vpn = vpn, guardOn = guardOn,
                guardStuck = guardOn == false && com.ruwano.launcher.data.StrongLayer.guardEnabled(app),
                gateHealthy = com.ruwano.launcher.core.Gate.healthy(dnsWanted, vpn == VpnState.Running, VpnStatus.lookupsReachFilter.value == false),
            )
        }
    }

    // ---- Setup, switch to Guardian, change PIN (all use the SetupFlow reducer) ----

    private fun usesSetupFlow(route: Route) =
        route == Route.Setup || route == Route.SwitchGuardian || route == Route.ChangePin

    /** Feed one event to the PIN-creation reducer. Ignored outside those routes and while a save is running. */
    fun setupEvent(event: SetupEvent) {
        var effect: SetupEffect? = null
        _ui.update { cur ->
            effect = null
            if (!usesSetupFlow(cur.route) || cur.saving) {
                cur
            } else {
                val (next, eff) = SetupFlow.reduce(cur.setup, event, hasher::isValid, hasher::normalize)
                effect = eff
                cur.copy(setup = next, saveFailed = false)
            }
        }
        (effect as? SetupEffect.Commit)?.let(::commit)
    }

    private fun commit(effect: SetupEffect.Commit) {
        val e = engine ?: return
        val route = _ui.value.route
        _ui.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch(Dispatchers.Default) {
            when (route) {
                Route.Setup -> when (e.completeSetup(effect.mode, effect.pin)) {
                    SetupResult.Ok, SetupResult.AlreadySetUp -> {
                        com.ruwano.launcher.data.ProtectionOff.set(getApplication(), false)
                        done(e, Route.Launcher)
                    }
                    SetupResult.InvalidPin, SetupResult.StoreFailed -> failed()
                }
                Route.SwitchGuardian -> when (e.switchMode(Mode.Guardian, newPin = effect.pin)) {
                    SwitchResult.Ok, SwitchResult.Same -> {
                        // Self-lock's waits do not carry over: in Guardian mode they would end protection unseen.
                        com.ruwano.launcher.data.LooseningWaits.drop(getApplication())
                        // Guardian mode needs uninstall protection: the Ready page asks for it on the way out.
                        val app = getApplication<android.app.Application>()
                        if (com.ruwano.launcher.data.DeviceProtection.status(app) == com.ruwano.launcher.data.UninstallGuard.Off) {
                            com.ruwano.launcher.data.Onboarding.setReadyAgain(app)
                        }
                        done(e, Route.Launcher)
                    }
                    else -> failed()
                }
                Route.ChangePin -> when (e.setPin(sessionPin, effect.pin ?: "")) {
                    SetPinResult.Ok -> {
                        sessionPin = effect.pin
                        done(e, Route.Protection)
                        // Back on Protection, nothing there changes: a short line says the new PIN took.
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            android.widget.Toast.makeText(
                                getApplication<Application>(),
                                com.ruwano.launcher.R.string.pin_changed,
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    is SetPinResult.PinRejected -> pinAgain(e)
                    SetPinResult.NotGuardian -> done(e, Route.Launcher)
                    else -> failed()
                }
                else -> _ui.update { it.copy(saving = false) }
            }
        }
    }

    /**
     * The session's PIN no longer opens the lock (a lockout started meanwhile): the PIN prompt with the reason and
     * the time left, instead of going Home without a word (audit U8).
     */
    private fun pinAgain(e: LockEngine) {
        // The person already left (Home, the screen off): the PIN prompt does not open by itself.
        val visitNow = visit
        val wentHome = _ui.value.route == Route.Launcher
        done(e, Route.Launcher)
        if (wentHome) return
        val left = e.lockSecondsLeft()
        _ui.update {
            // Home pressed after the check above: the person has left, and the prompt does not open behind them.
            if (visit != visitNow) return@update it
            it.copy(
                route = Route.PinPrompt, pinEntry = "", pinForApp = null, unlockedApp = null,
                pinError = if (left > 0) PinError.Locked else PinError.Wrong, lockSeconds = left,
            )
        }
    }

    /** Publish the engine's state and move to [route]. Drops the setup entries and the prompt entry. */
    private fun done(e: LockEngine, requested: Route) {
        // The person left (Home, the screen turned off, Back) while the save ran: Protection must not open again by
        // itself, still unlocked (council review of 0.6.12). The save itself stands.
        // The same for the Forgot PIN page (audit U12), and a wait that is already over goes to its last step.
        e.mode?.let { DeviceProtection.harden(getApplication<Application>(), guardian = it == Mode.Guardian) }
        val off = e.mode == null && com.ruwano.launcher.data.ProtectionOff.on(getApplication())
        var route = requested
        // Whether the person left is read in the same step that sets the route: read before the slow calls above, a
        // Home press in between was undone and Protection opened again, still unlocked.
        _ui.update {
            val left = (requested == Route.Protection || requested == Route.ForgotPin) && it.route == Route.Launcher
            route = when {
                left -> Route.Launcher
                requested == Route.ForgotPin && removalOf(e) == RemovalStatus.Eligible -> Route.FinishRemoval
                else -> requested
            }
            it.copy(
                saving = false,
                saveFailed = false,
                setup = SetupFlow.initial(),
                pinEntry = "",
                pinError = null,

                route = when {
                    e.mode != null -> route
                    // Turned off: the launcher, or the Protection page that says so. Never setup by itself.
                    off -> if (route == Route.Protection) Route.Protection else Route.Launcher
                    else -> Route.Setup
                },
                mode = e.mode,
                off = off,
                removal = removalOf(e),
                delayMs = e.state.delayMs,
                lockSeconds = e.lockSecondsLeft(),
            )
        }
        if (route == Route.Launcher || e.mode == null) sessionPin = null
    }

    private fun failed() {
        _ui.update { it.copy(saving = false, saveFailed = true) }
    }

    // ---- Opening Protection ----

    /** Long-press on the clock. Guardian asks for the PIN first; Self-lock opens directly. */
    fun openProtection() {
        val e = engine ?: return
        _ui.update { cur ->
            // A PIN check from an earlier visit still running: its answer must not open this one (council review).
            if (cur.route != Route.Launcher || cur.saving) {
                cur
            } else {
                when (e.mode) {
                    Mode.Guardian -> cur.copy(
                        route = Route.PinPrompt, pinEntry = "", pinError = null,
                        lockSeconds = e.lockSecondsLeft(), saveFailed = false, pinForApp = null, unlockedApp = null,
                    )
                    Mode.Test -> cur.copy(route = Route.Protection, saveFailed = false, removal = removalOf(e))
                    // Turned off: the page that says so and turns it on again; nothing to unlock.
                    null -> if (cur.off) cur.copy(route = Route.Protection, saveFailed = false) else cur
                }
            }
        }
    }

    /**
     * Guardian, long-press menu: the PIN is asked, then the launcher shows this app's full options (uninstall,
     * pause, daily limit, remove from the child's apps, Android's app page). Nothing else is unlocked.
     */
    fun openAppOptions(packageName: String) {
        val e = engine ?: return
        if (e.mode != Mode.Guardian) return
        _ui.update { cur ->
            if (cur.route != Route.Launcher || cur.saving) {
                cur
            } else {
                cur.copy(
                    route = Route.PinPrompt, pinEntry = "", pinError = null, lockSeconds = e.lockSecondsLeft(),
                    saveFailed = false, pinForApp = packageName, unlockedApp = null,
                )
            }
        }
    }

    /** The guardian closed the app's options, or used one of them. */
    fun closeAppOptions() {
        _ui.update { if (it.unlockedApp == null) it else it.copy(unlockedApp = null) }
    }

    fun pinPress(digit: Char) {
        _ui.update { cur ->
            if (cur.route != Route.PinPrompt || cur.saving || digit !in '0'..'9' || cur.pinEntry.length >= SetupFlow.MAX_DIGITS) {
                cur
            } else {
                cur.copy(pinEntry = cur.pinEntry + digit, pinError = null)
            }
        }
    }

    fun pinDelete() {
        _ui.update { cur ->
            if (cur.route != Route.PinPrompt || cur.saving) cur else cur.copy(pinEntry = cur.pinEntry.dropLast(1), pinError = null)
        }
    }

    fun pinSubmit() {
        val e = engine ?: return
        val cur = _ui.value
        if (cur.route != Route.PinPrompt || cur.saving || cur.pinEntry.isEmpty() || cur.lockSeconds > 0) return
        val pin = cur.pinEntry
        // Home while the PIN is checked ends this visit: a right PIN then opens nothing and grants no pass.
        val visitAtSubmit = visit
        _ui.update { it.copy(saving = true) }
        viewModelScope.launch(Dispatchers.Default) {
            val result = e.verifyPin(pin)
            if (result != PinResult.Ok) logActivity(ActivityKind.PinWrong)
            val sameVisit = visit == visitAtSubmit
            val fromPage = sameVisit && result == PinResult.Ok && _ui.value.route == Route.PinPrompt && _ui.value.pinForApp == null
            if (fromPage) sessionPin = pin
            // Where the person was heading when the "not available" page sent them here; used once.
            val heading = if (fromPage) GuardState.pending.take() else PendingScreen.None
            heading.passKind?.let { GuardState.pass.grant(it, heading.passMs) }
            // Home pressed while the PIN and pass were being set: onHome counts the visit before it drops them, so a
            // change seen here means it may have run before them. They are dropped again, never left behind.
            if (fromPage && visit != visitAtSubmit) {
                sessionPin = null
                heading.passKind?.let { GuardState.pass.revoke(it) }
            }
            _ui.update { s ->
                if (s.route != Route.PinPrompt || visit != visitAtSubmit) {
                    s.copy(saving = false)
                } else {
                    when (result) {
                        PinResult.Ok -> pinAccepted(s, heading, e)
                        PinResult.Wrong -> s.copy(saving = false, pinEntry = "", pinError = PinError.Wrong, lockSeconds = e.lockSecondsLeft())
                        is PinResult.Locked -> s.copy(
                            saving = false, pinEntry = "", pinError = PinError.Locked, lockSeconds = result.secondsLeft,
                        )
                    }
                }
            }
        }
    }

    /** A right PIN on the prompt: where it leads. */
    private fun pinAccepted(s: ProtectionUi, heading: PendingScreen, e: LockEngine): ProtectionUi =
        if (s.pinForApp != null) {
            // Asked from an app's menu: back to the launcher with that app's options, nothing else.
            s.copy(
                saving = false, pinEntry = "", pinError = null, route = Route.Launcher,
                lockSeconds = 0, unlockedApp = s.pinForApp, pinForApp = null,
            )
        } else {
            s.copy(
                saving = false, pinEntry = "", pinError = null,
                route = if (heading == PendingScreen.ApprovedApps && s.mode == Mode.Guardian) Route.ApprovedApps else Route.Protection,
                removal = removalOf(e), lockSeconds = 0,
                pendingScreen = heading.takeIf { it.passKind != null },
                approveApp = if (heading == PendingScreen.ApprovedApps) GuardState.pending.takenApp else null,
            )
        }

    /**
     * Forgot PIN, from the PIN prompt. Home shows no removal line any more, so this is also the way back to a wait
     * already running: an Eligible removal goes straight to finishing (no PIN: the wait was the gate), and a
     * running one shows its countdown with "Keep protection on" (no PIN: it only keeps protection on).
     */
    fun forgotPin() {
        val e = engine ?: return
        _ui.update {
            if (it.route != Route.PinPrompt || it.saving) {
                it
            } else {
                val removal = removalOf(e)
                val route = if (removal == RemovalStatus.Eligible) Route.FinishRemoval else Route.ForgotPin
                it.copy(route = route, removal = removal, pinEntry = "", pinError = null, pinForApp = null, saveFailed = false)
            }
        }
    }

    /** Forgot PIN: starts the 48-hour wait without a PIN. Anyone holding the phone can do this (an honest limit). */
    fun confirmForgotPin() {
        val e = engine ?: return
        if (_ui.value.route != Route.ForgotPin || _ui.value.saving) return
        // The wait ended while this page was open: its last step, not a new wait (audit U12).
        if (removalOf(e) == RemovalStatus.Eligible) {
            _ui.update { it.copy(route = Route.FinishRemoval, removal = RemovalStatus.Eligible, saveFailed = false) }
            return
        }
        _ui.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch(Dispatchers.Default) {
            when (e.startRemoval(forgotPin = true)) {
                // Stay on this page: it now shows the running wait, when it ends, and the way to keep protection on.
                RemovalResult.Started -> {
                    logActivity(ActivityKind.ForgotPin)
                    done(e, Route.ForgotPin)
                }
                RemovalResult.AlreadyRunning -> done(e, Route.ForgotPin)
                RemovalResult.NeedsSetup -> done(e, Route.Setup)
                else -> failed()
            }
        }
    }

    // ---- Actions on the Protection screen ----

    private fun onProtection(block: (LockEngine) -> Unit) {
        val e = engine ?: return
        val cur = _ui.value
        if (cur.route != Route.Protection || cur.saving) return
        _ui.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch(Dispatchers.Default) { block(e) }
    }

    /** To Guardian: straight to creating the PIN. Stricter, so no wait (owner's choice while testing). */
    fun startSwitchToGuardian() {
        val cur = _ui.value
        if (cur.route != Route.Protection || cur.saving) return
        if (cur.mode != Mode.Test) return
        _ui.update {
            it.copy(route = Route.SwitchGuardian, setup = SetupFlow.initial(SetupStep.CreatePin, Mode.Guardian), saveFailed = false)
        }
    }

    fun openApprovedApps() {
        _ui.update {
            if (it.route != Route.Protection || it.mode != Mode.Guardian || it.saving) return@update it
            it.copy(route = Route.ApprovedApps, approveApp = null)
        }
    }

    fun openActivity() {
        _ui.update {
            if (it.route == Route.Protection && it.mode == Mode.Guardian && !it.saving) it.copy(route = Route.Activity) else it
        }
    }

    fun startChangePin() {
        _ui.update {
            if (it.route == Route.Protection && it.mode == Mode.Guardian && !it.saving) {
                it.copy(route = Route.ChangePin, setup = SetupFlow.initial(SetupStep.CreatePin, Mode.Guardian), saveFailed = false)
            } else {
                it
            }
        }
    }

    fun startRemoval() = onProtection { e ->
        val result = e.startRemoval(pin = sessionPin)
        if (result == RemovalResult.Started) logActivity(ActivityKind.RemovalStarted)
        when (result) {
            RemovalResult.Started, RemovalResult.AlreadyRunning -> {
                // No PIN and no wait: the person has just confirmed, so it ends now, not on a second page.
                if (e.mode == Mode.Test && e.confirmRemoval() == ConfirmResult.Ok) {
                    releaseProtection()
                    done(e, Route.Launcher)
                } else {
                    done(e, Route.Protection)
                }
            }
            is RemovalResult.PinRejected -> pinAgain(e)
            else -> failed()
        }
    }

    /**
     * Forgot PIN, while the removal counts down: "Keep protection on". No PIN and no Protection page: stopping
     * the wait only keeps protection on.
     */
    fun keepProtection() {
        val e = engine ?: return
        if (_ui.value.saving) return
        _ui.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch(Dispatchers.Default) {
            val r = e.cancelRemoval()
            if (r == CancelResult.Ok) logActivity(ActivityKind.RemovalCancelled)
            _ui.update { it.copy(removal = removalOf(e), saving = false, saveFailed = r == CancelResult.StoreFailed) }
        }
    }

    fun cancelRemoval() = onProtection { e ->
        when (e.cancelRemoval(sessionPin)) {
            CancelResult.Ok -> {
                logActivity(ActivityKind.RemovalCancelled)
                done(e, Route.Protection)
            }
            CancelResult.NothingToCancel -> done(e, Route.Protection)
            CancelResult.PinRejected -> pinAgain(e)
            CancelResult.StoreFailed -> failed()
        }
    }

    /**
     * Protection off: its first step, the mode picker. The Ready page shows again once a mode is chosen, as after the
     * first setup.
     */
    fun turnProtectionOn() {
        val cur = _ui.value
        if (cur.mode != null || !cur.off || cur.saving) return
        com.ruwano.launcher.data.Onboarding.setReadyAgain(getApplication())
        _ui.update { it.copy(route = Route.Setup, setup = SetupFlow.initial(), saveFailed = false) }
    }

    /** Everything protection ran, stopped: the lock, the filter, the watcher and the cover. */
    private fun releaseProtection() {
        val app = getApplication<Application>()

        // Every step runs even when one before it fails (audit R6): a half-done run left the filter wanted in one
        // place and not in the other, so it never came back on and never said it was off.
        fun step(what: String, block: () -> Unit) {
            runCatching(block).onFailure { Log.w(TAG, "Turning off: $what failed", it) }
        }
        step("passes") { com.ruwano.launcher.data.GuardState.pass.revokeAll() }
        step("device admin") { DeviceProtection.release(app) }
        step("filter") { VpnController.stop(app) }
        // The app watcher and the screen cover are protection too: left running, the watcher kept closing
        // apps (as Delay lock, with no mode set) and the shared notice kept saying protection was on.
        step("watcher") { com.ruwano.launcher.data.StrongLayer.stopWatcher(app) }
        if (com.ruwano.launcher.data.screen.ScreenCoverService.running.value) {
            step("screen cover") { com.ruwano.launcher.data.screen.ScreenCoverService.stop(app) }
        }
        step("restrictions") { com.ruwano.launcher.data.AppPrefsStore.update { it.clearRestrictions() } }
        // Ruwano stays the Home app with protection off (owner's UX review): the tutorial is not shown again, and
        // the Ready page waits until protection is turned on again.
        step("setup") {
            Onboarding.setReadyDone(app)
            Onboarding.setTutorialDone(app)
        }
        step("off") { com.ruwano.launcher.data.ProtectionOff.set(app, true) }
        // After the filter's own line: the log was the guardian's, and goes with protection.
        step("activity log") { com.ruwano.launcher.data.ActivityStore.clear(app) }
    }

    /** A line in the guardian's activity log; written only in Guardian mode ([com.ruwano.launcher.data.ActivityStore]). */
    private fun logActivity(kind: ActivityKind) = com.ruwano.launcher.data.ActivityStore.record(getApplication(), kind)

    /** Ends protection after the wait: the app returns to first-run setup. */
    fun finishRemoval() {
        val e = engine ?: return
        val cur = _ui.value
        if ((cur.route != Route.Protection && cur.route != Route.FinishRemoval) || cur.saving) return
        _ui.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch(Dispatchers.Default) {
            when (e.confirmRemoval()) {
                ConfirmResult.Ok -> {
                    releaseProtection()
                    done(e, Route.Launcher)
                }
                ConfirmResult.NotEligible -> done(e, Route.Launcher)
                ConfirmResult.StoreFailed -> failed()
            }
        }
    }

    // ---- Home, stop and Back ----

    /** Monotonic time until which leaving the app does not close Protection; 0 when no system screen is open. */
    @Volatile private var systemScreenUntil = 0L

    /**
     * Ruwano is about to open an Android settings screen (a permission step). Protection stays open for a
     * short while, so the guardian comes back to the same screen and sees the step change to done
     * (user test 2, P2). Pressing Home still closes it at once.
     */
    fun expectSystemScreen() {
        val now = android.os.SystemClock.elapsedRealtime()
        systemScreenArmedAt = now
        systemScreenUntil = now + SYSTEM_SCREEN_MS
    }

    /** When [expectSystemScreen] was last called; the window counts only if a screen really opened after it. */
    @Volatile private var systemScreenArmedAt = 0L

    /** The RootRouter has opened [ProtectionUi.pendingScreen]. */
    fun screenOpened() {
        _ui.update { if (it.pendingScreen != null) it.copy(pendingScreen = null) else it }
    }

    /** The app is no longer visible. */
    fun onStop() {
        // No Android screen opened after all (the phone has none, or it refused): the screen went off or the person left,
        // and Protection must not stay open with the PIN.
        val kept = com.ruwano.launcher.core.StepVisit.keptUntil(
            nowMs = android.os.SystemClock.elapsedRealtime(),
            armedAt = systemScreenArmedAt,
            armedUntil = systemScreenUntil,
            openedAt = com.ruwano.launcher.data.SystemScreens.lastOpenedAt,
            passUntil = com.ruwano.launcher.data.SystemScreenPass.until,
        )
        if (kept == 0L) onHome() else systemScreenUntil = kept
    }

    /**
     * The screen went off, also while an Android step is in front and Ruwano is not visible: the phone may be picked up by
     * someone else, so the step's passes and Protection behind it close. The "not available" page leads back with the PIN.
     */
    fun onScreenOff() {
        if (systemScreenUntil != 0L || com.ruwano.launcher.data.SystemScreenPass.active()) onHome()
    }

    /** The app is visible again: a return after the allowed time closes Protection. */
    fun onStart() {
        val until = systemScreenUntil
        systemScreenUntil = 0L
        // Back from the step: what it was let through for is over. The next step gives its own.
        com.ruwano.launcher.data.SystemScreenPass.end()
        com.ruwano.launcher.data.GuardState.pass.revokeSteps()
        if (until != 0L && android.os.SystemClock.elapsedRealtime() >= until) onHome()
    }

    /**
     * Home pressed or the app stopped: every PIN entry is dropped and any Protection screen closes.
     * An unfinished first-run setup returns to the picker.
     */
    fun onHome() {
        visit++
        sessionPin = null
        systemScreenUntil = 0L
        // Every pass for a protective Android screen ends with Home: the phone may be handed back now.
        com.ruwano.launcher.data.GuardState.pass.revokeSteps()
        com.ruwano.launcher.data.SystemScreenPass.end()
        _ui.update { cur ->
            // Leaving the app also closes an app's guardian options: the next visit asks for the PIN again. An Android
            // screen the PIN was entered for and not opened yet is dropped too: its pass ended just above, and it must not
            // open by itself on the next visit.
            val c = if (cur.unlockedApp != null || cur.pinForApp != null || cur.pendingScreen != null) {
                cur.copy(unlockedApp = null, pinForApp = null, pendingScreen = null)
            } else {
                cur
            }
            when (c.route) {
                Route.Loading, Route.Launcher -> c
                Route.Setup -> if (c.saving) c else c.copy(setup = SetupFlow.initial(), saveFailed = false)
                else -> c.copy(
                    route = Route.Launcher, setup = SetupFlow.initial(), pinEntry = "", pinError = null,
                    saveFailed = false, saving = c.saving,
                )
            }
        }
    }

    /** Back pressed: one step back; never leaves first-run setup. */
    fun onBack() {
        val cur = _ui.value
        when (cur.route) {
            Route.Loading, Route.Launcher -> Unit
            Route.Setup -> if (cur.off && cur.setup.step == SetupStep.Picker && !cur.saving) {
                // Turning protection on again, from its first step: Back keeps it off.
                _ui.update { it.copy(route = Route.Protection, setup = SetupFlow.initial(), saveFailed = false) }
            } else {
                setupEvent(SetupEvent.Back)
            }
            Route.PinPrompt, Route.FinishRemoval -> {
                _ui.update { it.copy(route = Route.Launcher, pinEntry = "", pinError = null, saveFailed = false, pinForApp = null) }
            }
            Route.ForgotPin -> _ui.update { it.copy(route = Route.PinPrompt, saveFailed = false) }
            Route.ApprovedApps, Route.Activity -> _ui.update { it.copy(route = Route.Protection) }
            Route.Protection -> {
                sessionPin = null
                _ui.update { it.copy(route = Route.Launcher, saveFailed = false) }
            }
            Route.SwitchGuardian, Route.ChangePin -> {
                if (cur.setup.step == cur.setup.origin) {
                    if (!cur.saving) _ui.update { it.copy(route = Route.Protection, setup = SetupFlow.initial(), saveFailed = false) }
                } else {
                    setupEvent(SetupEvent.Back)
                }
            }
        }
    }
}

/** Tells [com.ruwano.launcher.data.SystemScreenPass] whether a PIN-checked Protection screen (or first-run setup) is open. */
private object SystemScreenPassOpen {
    fun set(route: Route) {
        val wasOpen = com.ruwano.launcher.data.SystemScreenPass.protectionOpen
        val open = when (route) {
            Route.Setup, Route.Protection, Route.SwitchGuardian, Route.ChangePin, Route.ApprovedApps, Route.Activity -> true
            else -> false
        }
        com.ruwano.launcher.data.SystemScreenPass.protectionOpen = open
        // Back to the launcher (Back, Home, the screen off): the passes the PIN gave end with it, as with Home. Left by
        // Back they stayed for minutes, and the phone may be handed over by then.
        if (wasOpen && (route == Route.Launcher || route == Route.Loading)) {
            com.ruwano.launcher.data.GuardState.pass.revokeSteps()
            com.ruwano.launcher.data.SystemScreenPass.end()
        }
    }
}

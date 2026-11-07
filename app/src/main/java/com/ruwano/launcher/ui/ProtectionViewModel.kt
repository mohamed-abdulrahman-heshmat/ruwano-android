package com.ruwano.launcher.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ruwano.launcher.core.LockEngine
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.PinHasher
import com.ruwano.launcher.core.SetupEffect
import com.ruwano.launcher.core.SetupEvent
import com.ruwano.launcher.core.SetupFlow
import com.ruwano.launcher.core.SetupResult
import com.ruwano.launcher.core.SetupState
import com.ruwano.launcher.data.LockEngineProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which screen the app shows. Later phases add the PIN prompt, Protection and Forgot PIN routes. */
sealed interface Route {
    /** Loading saved state. A black screen; the launcher is not composed. */
    data object Loading : Route
    data object Setup : Route
    data object Launcher : Route
}

data class ProtectionUi(
    val route: Route = Route.Loading,
    val mode: Mode? = null,
    val setup: SetupState = SetupFlow.initial(),
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
)

/**
 * The one owner of screen state. Engine calls run on [Dispatchers.Default] (PBKDF2 can take a while);
 * after each call the state is republished from the engine, so the route cannot go stale.
 * The first PIN entry lives only in [ProtectionUi.setup] and is dropped on Home, on commit and when this
 * ViewModel is cleared. It is never written to a Bundle.
 */
class ProtectionViewModel(application: Application) : AndroidViewModel(application) {
    private val hasher = PinHasher()
    private val _ui = MutableStateFlow(ProtectionUi())
    val ui: StateFlow<ProtectionUi> = _ui.asStateFlow()

    @Volatile private var engine: LockEngine? = null

    init {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val e = LockEngineProvider.get(getApplication<Application>())
                engine = e
                _ui.update { it.copy(route = routeFor(e.mode), mode = e.mode) }
            } catch (t: Throwable) {
                // Protective default: if state cannot be loaded at all, behave as Guardian (essentials only).
                _ui.update { it.copy(route = Route.Launcher, mode = Mode.Guardian) }
            }
        }
    }

    private fun routeFor(mode: Mode?): Route = if (mode == null) Route.Setup else Route.Launcher

    /** Feed one event to the setup reducer. Ignored outside setup and while a save is running. */
    fun setupEvent(event: SetupEvent) {
        var effect: SetupEffect? = null
        _ui.update { cur ->
            effect = null
            if (cur.route != Route.Setup || cur.saving) {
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
        _ui.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch(Dispatchers.Default) {
            when (e.completeSetup(effect.mode, effect.pin)) {
                SetupResult.Ok, SetupResult.AlreadySetUp ->
                    _ui.update {
                        it.copy(saving = false, setup = SetupFlow.initial(), route = routeFor(e.mode), mode = e.mode)
                    }
                SetupResult.InvalidPin, SetupResult.StoreFailed ->
                    _ui.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }

    /** Home pressed: setup returns to the picker and every PIN entry is dropped. */
    fun onHome() {
        _ui.update { cur ->
            if (cur.route == Route.Setup && !cur.saving) cur.copy(setup = SetupFlow.initial(), saveFailed = false) else cur
        }
    }

    /** Back pressed: steps back inside setup and never leaves it. */
    fun onBack() {
        setupEvent(SetupEvent.Back)
    }
}

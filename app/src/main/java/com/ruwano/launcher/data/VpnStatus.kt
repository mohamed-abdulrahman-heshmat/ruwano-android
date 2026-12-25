package com.ruwano.launcher.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the DNS-VPN service reports about itself. */
object VpnStatus {
    private val _running = MutableStateFlow(false)
    private val _resolverReachable = MutableStateFlow<Boolean?>(null)

    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _hasApps = MutableStateFlow(true)

    /** The running filter has an app to work in besides Ruwano. True as well when it works in every app. */
    val hasApps: StateFlow<Boolean> = _hasApps.asStateFlow()

    /** null until the first lookup has been tried. */
    val resolverReachable: StateFlow<Boolean?> = _resolverReachable.asStateFlow()

    private val _lookupsReachFilter = MutableStateFlow<Boolean?>(null)

    /** The last [FilterCheck]: false when the phone's lookups went around the filter; null when not checked. */
    val lookupsReachFilter: StateFlow<Boolean?> = _lookupsReachFilter.asStateFlow()

    /** Told when [lookupsReachFilter] changes: the shared notice says what is true now. Set by the filter service. */
    @Volatile var onLookupsChanged: (() -> Unit)? = null

    fun lookupsChecked(reach: Boolean?) {
        val before = _lookupsReachFilter.value
        _lookupsReachFilter.value = reach
        if (before != reach) runCatching { onLookupsChanged?.invoke() }
    }

    @Synchronized
    fun started(hasApps: Boolean = true) {
        // What a lookup of an earlier run left behind is not this run's.
        _resolverReachable.value = null
        _hasApps.value = hasApps
        _running.value = true
    }

    /** The running filter was given other apps. */
    fun appsChanged(hasApps: Boolean) {
        _hasApps.value = hasApps
    }

    @Synchronized
    fun stopped() {
        _running.value = false
        _resolverReachable.value = null
        _lookupsReachFilter.value = null
    }

    /** A lookup that ends after the filter stopped changes nothing. */
    @Synchronized
    fun resolver(reachable: Boolean) {
        if (_running.value) _resolverReachable.value = reachable
    }
}

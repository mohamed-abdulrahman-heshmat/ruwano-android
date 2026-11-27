package com.ruwano.launcher.data

/** A request, from the "not available" page, to open Protection (its PIN prompt in child mode), read once by the router. */
object ProtectionRequest {
    val asked = kotlinx.coroutines.flow.MutableStateFlow(false)
}

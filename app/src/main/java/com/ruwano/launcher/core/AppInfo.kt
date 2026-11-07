package com.ruwano.launcher.core

/** One launchable app, as the system reports it. [essential] apps are never hidden (brief D-19). */
data class AppInfo(val label: String, val packageName: String, val essential: Boolean = false)

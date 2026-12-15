package com.ruwano.launcher.core

/**
 * What the app starts from when its saved choices (approved, hidden and paused apps, limits, bedtime, the filter
 * switch) cannot be read. A damaged save must not turn the website filter off without a word: the filter comes back
 * as its own on/off record left it, and in Guardian mode the activity log tells the PIN holder to look at the lists.
 */
object PrefsRecovery {
    /**
     * The save is lost when reading it failed ([readFailed]), or when a save was written before ([savedBefore]) and
     * nothing is there now ([hasSave] false): Android reads a damaged preferences file as an empty one.
     */
    fun lost(readFailed: Boolean, hasSave: Boolean, savedBefore: Boolean): Boolean = readFailed || (!hasSave && savedBefore)

    /**
     * The choices to start again from: the defaults, with the website filter as its own record says. Phone, Camera and
     * Settings are not approved by themselves ([AppPrefs.essentialsKept] already true): they are apps like any other,
     * and the guardian, told by the activity log, chooses again.
     */
    fun fresh(filterWanted: Boolean): AppPrefs = AppPrefs(dnsEnabled = filterWanted, essentialsKept = true)
}

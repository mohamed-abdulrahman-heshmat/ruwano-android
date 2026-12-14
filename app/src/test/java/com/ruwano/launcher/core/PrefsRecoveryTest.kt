package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A damaged save of the app choices must not turn the website filter off without a word. */
class PrefsRecoveryTest {
    @Test fun aNewInstallIsNotALoss() {
        assertFalse(PrefsRecovery.lost(readFailed = false, hasSave = false, savedBefore = false))
    }

    @Test fun aSaveThatReadsIsNotALoss() {
        assertFalse(PrefsRecovery.lost(readFailed = false, hasSave = true, savedBefore = true))
        // Saved by a version from before the mark existed.
        assertFalse(PrefsRecovery.lost(readFailed = false, hasSave = true, savedBefore = false))
    }

    @Test fun aSaveThatFailsToReadIsALoss() {
        assertTrue(PrefsRecovery.lost(readFailed = true, hasSave = true, savedBefore = false))
        assertTrue(PrefsRecovery.lost(readFailed = true, hasSave = true, savedBefore = true))
    }

    @Test fun aSaveThatVanishedIsALoss() {
        // Android reads a damaged preferences file as an empty one.
        assertTrue(PrefsRecovery.lost(readFailed = false, hasSave = false, savedBefore = true))
    }

    @Test fun theFilterComesBackAsItsOwnRecordSays() {
        assertTrue(PrefsRecovery.fresh(filterWanted = true).dnsEnabled)
        assertFalse(PrefsRecovery.fresh(filterWanted = false).dnsEnabled)
        // Everything else starts from the defaults, and Phone, Camera and Settings are not approved by themselves.
        assertEquals(AppPrefs(dnsEnabled = true, essentialsKept = true), PrefsRecovery.fresh(filterWanted = true))
        assertTrue(PrefsRecovery.fresh(filterWanted = true).allowed.isEmpty())
    }
}

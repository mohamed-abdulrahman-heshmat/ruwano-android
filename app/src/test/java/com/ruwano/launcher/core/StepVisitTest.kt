package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StepVisitTest {
    private fun kept(armedAt: Long = 0, armedUntil: Long = 0, openedAt: Long = 0, passUntil: Long = 0) =
        StepVisit.keptUntil(nowMs = 1_000, armedAt = armedAt, armedUntil = armedUntil, openedAt = openedAt, passUntil = passUntil)

    @Test fun leavingWithNoStepClosesThePage() = assertEquals(0L, kept())

    @Test fun anAnnouncedStepThatOpenedKeepsThePage() = assertEquals(5_000L, kept(armedAt = 900, armedUntil = 5_000, openedAt = 950))

    @Test fun anAnnouncedStepThatNeverOpenedDoesNot() = assertEquals(0L, kept(armedAt = 900, armedUntil = 5_000, openedAt = 100))

    @Test fun aStepNobodyAnnouncedKeepsThePageByItsPass() = assertEquals(6_000L, kept(passUntil = 6_000))

    @Test fun timeThatIsOverKeepsNothing() = assertEquals(0L, kept(armedAt = 100, armedUntil = 1_000, openedAt = 200, passUntil = 999))

    @Test fun everyStepHasTimeToFindRuwanoInTheList() {
        for (s in listOf(PendingScreen.Accessibility, PendingScreen.UsageAccess, PendingScreen.Overlay)) {
            assertEquals("$s", 10 * 60_000L, s.passMs)
        }
    }

    @Test fun theEndOfAStepLeavesAnAllowedInstallAlone() {
        val pass = GuardPass { 0L }
        GuardPass.Kind.entries.forEach { pass.grant(it, 5_000) }
        pass.revokeSteps()
        assertTrue(pass.active(GuardPass.Kind.Install))
        (GuardPass.Kind.entries - GuardPass.Kind.Install).forEach { assertFalse("$it", pass.active(it)) }
    }

    private fun leaves(pkg: String, listed: Boolean = false, essential: Boolean = false, otherHome: Boolean = false, recents: Boolean = false) =
        SystemPass.leavesStep(pkg, listed, essential, otherHome, recents)

    @Test fun anotherAppLeavesTheStepAndThePhonesHelpersDoNot() {
        assertTrue(leaves("com.example.game", listed = true))
        assertTrue(leaves("com.example.home", otherHome = true))
        assertFalse(leaves("com.example.home", otherHome = true, recents = true))
        assertFalse(leaves("com.android.settings", listed = true, essential = true))
        assertFalse(leaves("com.samsung.accessibility"))
        assertFalse(leaves("com.google.android.permissioncontroller"))
    }

    @Test fun anAppsOptionsLeadOnlyToWhatTheyOffer() {
        assertTrue(SystemPass.optionStep("android.settings.APPLICATION_DETAILS_SETTINGS"))
        assertTrue(SystemPass.optionStep("android.settings.USAGE_ACCESS_SETTINGS"))
        assertTrue(SystemPass.optionStep("android.settings.APP_NOTIFICATION_SETTINGS"))
        assertTrue(SystemPass.optionStep("android.settings.CHANNEL_NOTIFICATION_SETTINGS"))
        assertFalse(SystemPass.optionStep("android.settings.ACCESSIBILITY_SETTINGS"))
        assertFalse(SystemPass.optionStep(null))
    }
}

package com.ruwano.launcher.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.SystemScreenPass
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** Protection must not close the Android page it sent the guardian to, and must close it for whoever comes after. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStepTest {
    private lateinit var vm: ProtectionViewModel

    @Suppress("UNCHECKED_CAST")
    private val state: MutableStateFlow<ProtectionUi>
        get() = ProtectionViewModel::class.java.getDeclaredField("_ui").apply { isAccessible = true }.get(vm) as MutableStateFlow<ProtectionUi>

    private fun settle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    @Before fun protectionIsOpenBehindThePin() {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        vm = ProtectionViewModel(ApplicationProvider.getApplicationContext<Application>())
        // The saved state is read on another thread; it sets the route once.
        val end = System.nanoTime() + 10_000_000_000L
        while (state.value.route == Route.Loading && System.nanoTime() < end) {
            Thread.sleep(20)
            settle()
        }
        state.value = state.value.copy(route = Route.Protection)
        settle()
        assertTrue(SystemScreenPass.protectionOpen)
    }

    @After fun passesEnd() {
        SystemScreenPass.end()
        SystemScreenPass.protectionOpen = false
        GuardState.pass.revokeAll()
    }

    @Test fun aButtonThatDidNotAnnounceItsStepKeepsThePageAndThePass() {
        SystemScreenPass.grant()
        vm.onStop()
        settle()
        assertEquals(Route.Protection, state.value.route)
        assertTrue(SystemScreenPass.active())
    }

    @Test fun aSlowStepIsNotClosedAfterThreeMinutes() {
        SystemScreenPass.grant()
        GuardState.pass.grant(GuardPass.Kind.Accessibility, GuardPass.ACCESSIBILITY_MS)
        vm.onStop()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(9))
        settle()
        assertTrue(SystemScreenPass.active())
        assertTrue(GuardState.pass.active(GuardPass.Kind.Accessibility))
        vm.onStart()
        assertEquals(Route.Protection, state.value.route)
    }

    @Test fun comingBackEndsThePassSoTheNextLeaveClosesProtection() {
        SystemScreenPass.grant()
        GuardState.pass.grant(GuardPass.Kind.Overlay, GuardPass.OVERLAY_MS)
        vm.onStop()
        vm.onStart()
        assertFalse(SystemScreenPass.active())
        assertFalse(GuardState.pass.active(GuardPass.Kind.Overlay))
        vm.onStop()
        assertEquals(Route.Launcher, state.value.route)
    }

    private fun away(screenOff: Duration) {
        SystemScreenPass.grant()
        GuardState.pass.grant(GuardPass.Kind.UsageAccess, GuardPass.USAGE_MS)
        vm.onStop()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
        SystemScreenPass.screenOff()
        ShadowSystemClock.advanceBy(screenOff)
        SystemScreenPass.screenOn()
    }

    @Test fun aShortScreenTimeOutDoesNotEndTheStep() {
        away(Duration.ofSeconds(20))
        assertTrue(SystemScreenPass.active())
        assertTrue(GuardState.pass.active(GuardPass.Kind.UsageAccess))
        vm.onStart()
        assertEquals(Route.Protection, state.value.route)
    }

    @Test fun aPhoneLeftAloneClosesEverything() {
        away(Duration.ofMinutes(2))
        assertFalse(SystemScreenPass.active())
        assertFalse(GuardState.pass.active(GuardPass.Kind.UsageAccess))
        vm.onStart()
        assertEquals(Route.Launcher, state.value.route)
    }

    @Test fun goingOnToAnotherAppEndsTheStep() {
        SystemScreenPass.grant()
        vm.onStop()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        // An app in front before Android's page came up is not the end of the step.
        SystemScreenPass.leftForAnotherApp()
        assertTrue(SystemScreenPass.active())
        SystemScreenPass.settingsInFront()
        SystemScreenPass.leftForAnotherApp()
        assertFalse(SystemScreenPass.active())
        vm.onStart()
        assertEquals(Route.Launcher, state.value.route)
    }

    @Test fun rightAfterTheReturnTheStepsPageIsNotJudged() {
        SystemScreenPass.grant()
        vm.onStop()
        vm.onStart()
        assertTrue(SystemScreenPass.justReturned())
        ShadowSystemClock.advanceBy(Duration.ofSeconds(4))
        assertFalse(SystemScreenPass.justReturned())
    }

    @Test fun anAppsOptionsKeepThePassOfThePageTheyOpened() {
        state.value = state.value.copy(route = Route.Launcher, unlockedApp = "com.example.app")
        settle()
        SystemScreenPass.grant()
        vm.closeAppOptions()
        settle()
        vm.onStop()
        settle()
        assertTrue(SystemScreenPass.active())
    }

    @Test fun afterTheLongestTimeThePinIsAskedAgain() {
        SystemScreenPass.grant()
        vm.onStop()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(11))
        vm.onStart()
        assertEquals(Route.Launcher, state.value.route)
    }
}

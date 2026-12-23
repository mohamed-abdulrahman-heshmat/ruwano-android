package com.ruwano.launcher

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.ProtectionStatus
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.data.VpnStatus
import com.ruwano.launcher.ui.RuwanoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The two lines of 2026-12-24: the website filter at the end of setup, and "Just for today" on Home. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class QuietLinesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var signal by mutableStateOf(0)
    private var opened = 0
    private var off by mutableStateOf(false)

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    @After fun clear() {
        VpnStatus.stopped(revoked = false)
        AppPrefsStore.update { it.setShowSupportOnHome(false) }
    }

    private fun show() {
        compose.setContent {
            RuwanoTheme {
                LauncherApp(
                    signal,
                    LauncherInputs(
                        mode = Mode.Test, protectionOff = off, removal = RemovalStatus.NotStarted, health = ProtectionStatus.Checking, gateHealthy = true,
                        guard = UninstallGuard.Admin, onOpenProtection = { opened++ }, onEnableGuard = {}, onDefaultsChanged = {},
                    ),
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun setupSaysThatTheFilterIsOffAndItsButtonOnlyOpensProtection() {
        show()
        val off = string(R.string.ready_item_filter_off)
        compose.onNodeWithText(off).assertExists()
        compose.onNodeWithText(string(R.string.ready_continue)).assertIsEnabled()
        compose.onNodeWithContentDescription(string(R.string.a11y_action_for, string(R.string.ready_open), off)).performClick()
        assertEquals(1, opened)
    }

    @Test fun turningProtectionOffFromThereLeavesTheSetupPage() {
        show()
        compose.onNodeWithText(string(R.string.ready_continue)).assertExists()
        off = true
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.ready_continue)).assertDoesNotExist()
    }

    @Test fun aFilterThatRunsIsOnOnlyOnceItsCheckAnswered() {
        show()
        VpnStatus.started()
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.ready_item_filter_unsure)).assertExists()
        VpnStatus.lookupsChecked(true)
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.ready_item_filter)).assertExists()
    }

    @Test fun homesLineStartsTheBreathingAndALaterVisitDoesNot() {
        AppPrefsStore.update { it.setShowSupportOnHome(true) }
        show()
        compose.onNodeWithText(string(R.string.ready_continue)).performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(string(R.string.settings_support)).performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(string(R.string.breathe_stop)).assertExists()
        signal++
        compose.mainClock.advanceTimeBy(1_000)
        com.ruwano.launcher.data.SupportRequest.asked.value = true
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText(string(R.string.breathe_intro)).assertExists()
        compose.onNodeWithText(string(R.string.breathe_stop)).assertDoesNotExist()
    }
}

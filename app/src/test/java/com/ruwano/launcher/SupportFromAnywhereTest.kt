package com.ruwano.launcher

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.ProtectionStatus
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.SupportRequest
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.RuwanoTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Just for today" asked from outside Home must not take the place of the step that a Guardian's setup still needs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class SupportFromAnywhereTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var guard by mutableStateOf(UninstallGuard.Off)
    private var signal by mutableStateOf(0)

    private fun string(id: Int) = compose.activity.getString(id)

    @After fun clear() { SupportRequest.asked.value = false }

    private fun show(mode: Mode) {
        compose.setContent {
            RuwanoTheme {
                LauncherApp(
                    signal,
                    LauncherInputs(
                        mode = mode, removal = RemovalStatus.NotStarted, health = ProtectionStatus.Checking, gateHealthy = true,
                        guard = guard, onOpenProtection = {}, onEnableGuard = {}, onDefaultsChanged = {},
                    ),
                )
            }
        }
        compose.waitForIdle()
    }

    /** As the tile and the "not available" page do: a Home press that carries the request. */
    private fun ask() {
        signal++
        SupportRequest.asked.value = true
        compose.waitForIdle()
    }

    private fun support() = compose.onNodeWithText(string(R.string.breathe_intro))

    private fun required() = compose.onNodeWithText(string(R.string.ready_uninstall_required))

    @Test fun aGuardiansRequiredStepStaysOpenAndTheRequestWaitsForIt() {
        show(Mode.Guardian)
        required().assertExists()
        ask()
        required().assertExists()
        support().assertDoesNotExist()
        guard = UninstallGuard.Admin
        compose.waitForIdle()
        support().assertDoesNotExist()
        compose.onNodeWithText(string(R.string.ready_continue)).performClick()
        compose.waitForIdle()
        support().assertExists()
    }

    @Test fun askedBeforeTheFirstDrawingItDoesNotSkipTheStepEither() {
        SupportRequest.asked.value = true
        show(Mode.Guardian)
        required().assertExists()
        support().assertDoesNotExist()
    }

    @Test fun inATrialItOpensAtOnce() {
        show(Mode.Test)
        ask()
        support().assertExists()
    }
}

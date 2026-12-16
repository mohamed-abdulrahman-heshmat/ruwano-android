package com.ruwano.launcher.ui

import android.app.Application
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.SetupError
import com.ruwano.launcher.core.SetupEvent
import com.ruwano.launcher.core.SetupFlow
import com.ruwano.launcher.core.SetupStep
import com.ruwano.launcher.ui.protection.PinPromptScreen
import com.ruwano.launcher.ui.setup.SetupScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The PIN screens, drawn from plain state with callbacks (no ViewModel, no lock engine): what each key sends, when
 * Continue and Next can be pressed, the messages, and that screenshots stay blocked while a PIN is on screen.
 * Run by Robolectric in the unit tests, so they run on every build (the emulator job never got to the device tests).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class PinScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = compose.activity.getString(id)

    private val secure: Boolean
        get() = (compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0

    private class Calls {
        val digits = mutableListOf<Char>()
        var deletes = 0
        var submits = 0
        var forgot = 0
        var backs = 0
    }

    private fun prompt(ui: ProtectionUi): Calls {
        val calls = Calls()
        compose.setContent {
            RuwanoTheme {
                PinPromptScreen(
                    ui = ui,
                    onDigit = { calls.digits += it },
                    onDelete = { calls.deletes++ },
                    onSubmit = { calls.submits++ },
                    onForgot = { calls.forgot++ },
                    onBack = { calls.backs++ },
                )
            }
        }
        return calls
    }

    @Test
    fun promptKeysSendPlainDigitsAndDelete() {
        val calls = prompt(ProtectionUi(mode = Mode.Guardian))
        compose.onNodeWithContentDescription("7").performClick()
        compose.onNodeWithContentDescription("0").performClick()
        compose.onNodeWithContentDescription(string(R.string.pin_delete)).performClick()
        assertEquals(listOf('7', '0'), calls.digits)
        assertEquals(1, calls.deletes)
    }

    @Test
    fun promptContinueWaitsForADigit() {
        val calls = prompt(ProtectionUi(mode = Mode.Guardian, pinEntry = ""))
        compose.onNodeWithText(string(R.string.prompt_ok)).assertIsNotEnabled().performClick()
        assertEquals(0, calls.submits)
    }

    @Test
    fun promptContinueSubmitsAnEntry() {
        val calls = prompt(ProtectionUi(mode = Mode.Guardian, pinEntry = "12345678"))
        compose.onNodeWithText(string(R.string.prompt_ok)).assertIsEnabled().performClick()
        assertEquals(1, calls.submits)
    }

    @Test
    fun promptSaysWrongPin() {
        prompt(ProtectionUi(mode = Mode.Guardian, pinError = PinError.Wrong))
        compose.onNodeWithContentDescription(string(R.string.prompt_wrong)).assertExists()
    }

    @Test
    fun promptLockedTakesNoDigitsAndNoSubmit() {
        val calls = prompt(ProtectionUi(mode = Mode.Guardian, pinEntry = "1", pinError = PinError.Locked, lockSeconds = 30L))
        compose.onNodeWithContentDescription("5").assertIsNotEnabled().performClick()
        compose.onNodeWithText(string(R.string.prompt_ok)).assertIsNotEnabled().performClick()
        assertTrue(calls.digits.isEmpty())
        assertEquals(0, calls.submits)
    }

    @Test
    fun promptOffersForgotPin() {
        val calls = prompt(ProtectionUi(mode = Mode.Guardian))
        compose.onNodeWithText(string(R.string.prompt_forgot)).performScrollTo().performClick()
        assertEquals(1, calls.forgot)
    }

    @Test
    fun promptBlocksScreenshots() {
        prompt(ProtectionUi(mode = Mode.Guardian))
        compose.waitForIdle()
        assertTrue(secure)
    }

    private fun setup(state: androidx.compose.runtime.MutableState<ProtectionUi>, events: MutableList<SetupEvent>) {
        compose.setContent { RuwanoTheme { SetupScreen(ui = state.value, onEvent = { events += it }) } }
    }

    @Test
    fun createPinSendsEachKeyAsAnEvent() {
        val events = mutableListOf<SetupEvent>()
        setup(mutableStateOf(ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.CreatePin, mode = Mode.Guardian))), events)
        compose.onNodeWithContentDescription("4").performClick()
        compose.onNodeWithContentDescription(string(R.string.pin_delete)).performClick()
        assertEquals(listOf(SetupEvent.Press('4'), SetupEvent.Delete), events)
    }

    @Test
    fun createPinNextWaitsForADigit() {
        val events = mutableListOf<SetupEvent>()
        setup(mutableStateOf(ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.CreatePin, mode = Mode.Guardian))), events)
        compose.onNodeWithText(string(R.string.setup_next)).assertIsNotEnabled().performClick()
        assertFalse(SetupEvent.Next in events)
    }

    @Test
    fun createPinNextGoesOnWithAnEntry() {
        val events = mutableListOf<SetupEvent>()
        val ui = ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.CreatePin, mode = Mode.Guardian, first = "123"))
        setup(mutableStateOf(ui), events)
        compose.onNodeWithText(string(R.string.setup_next)).assertIsEnabled().performClick()
        assertEquals(listOf<SetupEvent>(SetupEvent.Next), events)
    }

    @Test
    fun createPinSaysTooShortAndMismatch() {
        val state = mutableStateOf(
            ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.CreatePin, mode = Mode.Guardian, error = SetupError.TooShort)),
        )
        setup(state, mutableListOf())
        compose.onNodeWithText(string(R.string.pin_too_short)).assertExists()

        state.value = ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.ConfirmPin, mode = Mode.Guardian, error = SetupError.Mismatch))
        compose.onNodeWithText(string(R.string.pin_mismatch)).assertExists()
        compose.onNodeWithText(string(R.string.pin_confirm)).assertExists()
        compose.onNodeWithText(string(R.string.setup_finish)).assertExists()
    }

    @Test
    fun screenshotsAreBlockedOnlyWhileAPinStepShows() {
        val state = mutableStateOf(ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.CreatePin, mode = Mode.Guardian)))
        setup(state, mutableListOf())
        compose.waitForIdle()
        assertTrue(secure)

        state.value = ProtectionUi(setup = SetupFlow.initial())
        compose.waitForIdle()
        assertFalse(secure)
    }

    @Test
    fun protectionOffPageTurnsProtectionOnOrGoesBack() {
        var on = 0
        var back = 0
        compose.setContent {
            RuwanoTheme { com.ruwano.launcher.ui.protection.ProtectionOffScreen(onTurnOn = { on++ }, onBack = { back++ }) }
        }
        compose.onNodeWithText(string(R.string.protection_off_title)).assertExists()
        compose.onNodeWithText(string(R.string.protection_turn_on)).performClick()
        compose.onNodeWithText(string(R.string.setup_back)).performClick()
        assertEquals(1, on)
        assertEquals(1, back)
    }

    @Test
    fun pickerOffersBackOnlyWhenTurningProtectionOnAgain() {
        val state = mutableStateOf(ProtectionUi(setup = SetupFlow.initial()))
        setup(state, mutableListOf())
        compose.onNodeWithText(string(R.string.setup_back)).assertDoesNotExist()
        state.value = ProtectionUi(setup = SetupFlow.initial(), off = true)
        compose.onNodeWithText(string(R.string.setup_back)).assertIsEnabled()
    }
}

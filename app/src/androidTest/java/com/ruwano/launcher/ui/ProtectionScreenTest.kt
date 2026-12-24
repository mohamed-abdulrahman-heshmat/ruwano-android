package com.ruwano.launcher.ui.protection

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProtectionScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun string(id: Int, vararg args: Any): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun show(onTurnOff: () -> Unit = {}) {
        val ui = ProtectionUi(mode = Mode.Guardian, removal = RemovalStatus.NotStarted, guard = UninstallGuard.Off)
        val actions = ProtectionActions(
            onSwitchToGuardian = {},
            onChangePin = {},
            onTurnOff = onTurnOff,
            onCancelTurnOff = {},
            onFinish = {},
            onApproved = {},
            onBack = {},
            guard = ui.guard,
            onEnableGuard = {},
        )
        composeRule.setContent { RuwanoTheme { ProtectionScreen(ui = ui, actions = actions) } }
    }

    @Test
    fun protectionScreenShowsTitleAndMode() {
        show()
        composeRule.onNodeWithText(string(R.string.protection_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.mode_row_guardian_now)).assertExists()
    }

    /** User test 2, P4: the button answers with a visible question, and confirming it starts the wait. */
    @Test
    fun turnOffProtectionAsksInADialogThenStartsTheWait() {
        var started = 0
        show(onTurnOff = { started++ })
        composeRule.onNodeWithText(string(R.string.mode_row_guardian)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.protection_turn_off_after, "").trim(), substring = true).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.confirm_start_wait)).assertIsDisplayed()
        assertEquals(0, started)
        composeRule.onNodeWithText(string(R.string.confirm_start_wait)).performClick()
        assertEquals(1, started)
    }
}

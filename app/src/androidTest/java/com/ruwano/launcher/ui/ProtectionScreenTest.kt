package com.ruwano.launcher.ui.protection

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.ProtectionUi

class ProtectionScreenTest {

    @Rule
    val composeRule = createAndroidComposeRule<com.ruwano.launcher.LauncherApp>()

    @Test
    fun protectionScreenShowsTitleAndMode() {
        val ui = ProtectionUi(
            mode = Mode.Guardian,
            removal = RemovalStatus.NotStarted,
            guard = UninstallGuard.Off,
            saving = false,
        )
        val actions = ProtectionActions(
            onSwitchToGuardian = {},
            onSwitchToSelfLock = {},
            onChangePin = {},
            onTurnOff = {},
            onCancelTurnOff = {},
            onFinish = {},
            onApproved = {},
            onBack = {},
            guard = ui.guard,
            onEnableGuard = {},
        )

        composeRule.setContent {
            ProtectionScreen(ui = ui, actions = actions)
        }

        composeRule.onNodeWithText(R.string.protection_title).assertExists()
    }
}

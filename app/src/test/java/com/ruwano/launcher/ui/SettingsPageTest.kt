package com.ruwano.launcher.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.ui.launcher.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings, drawn with callbacks: each row leads where it says, Hidden apps is not offered in Guardian mode (it is the
 * guardian's, behind the PIN), and Quiet notifications shows its disclosure before Android's screen, changing nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsPageTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = compose.activity.getString(id)

    private val opened = mutableListOf<String>()
    private val iconChoices = mutableListOf<Boolean>()

    private fun show(mode: Mode, channel: String? = null) {
        compose.setContent {
            RuwanoTheme {
                SettingsPage(
                    mode = mode,
                    showIcons = false,
                    onShowIcons = { iconChoices += it },
                    onSupport = { opened += "support" },
                    onHidden = { opened += "hidden" },
                    onHelp = { opened += "help" },
                    onLanguage = { opened += "language" },
                    onPrivacy = { opened += "privacy" },
                    onProtection = { opened += "protection" },
                    onReplayTutorial = { opened += "tutorial" },
                    onBack = { opened += "back" },
                    channelAddress = channel,
                    onChannel = { opened += it.dataString.orEmpty() },
                )
            }
        }
    }

    private val channel = "https://whatsapp.com/channel/abc"

    @Test
    fun theChannelOpensOnlyAfterItsNotice() {
        show(Mode.Test, channel)
        compose.onNodeWithText(string(R.string.channel_title)).performScrollTo().performClick()
        assertEquals(emptyList<String>(), opened)
        compose.onNodeWithText(string(R.string.channel_open)).performClick()
        assertEquals(listOf(channel), opened)
    }

    @Test
    fun withoutALinkTheRowSaysTheChannelIsNotOpen() {
        show(Mode.Test)
        compose.onNodeWithText(string(R.string.channel_title)).performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.channel_none)).assertExists()
        compose.onNodeWithText(string(R.string.channel_open)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.menu_close)).performClick()
        compose.onNodeWithText(string(R.string.channel_none)).assertDoesNotExist()
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun aGuardiansPhoneHasNoChannelRow() {
        show(Mode.Guardian, channel)
        compose.onNodeWithText(string(R.string.channel_title)).assertDoesNotExist()
    }

    @Test
    fun guardianModeDoesNotOfferHiddenApps() {
        show(Mode.Guardian)
        compose.onNodeWithText(string(R.string.settings_hidden)).assertDoesNotExist()
        // Quiet notifications is on Protection only, behind the PIN: no switch here that asks for the PIN.
        compose.onNodeWithText(string(R.string.settings_quiet)).assertDoesNotExist()
        // The same for the notifications of other apps.
        compose.onNodeWithText(string(R.string.silenced_title)).assertDoesNotExist()
        // The Protection row names the mode in use.
        compose.onNodeWithText(string(R.string.protection_mode_guardian)).assertExists()
    }
}

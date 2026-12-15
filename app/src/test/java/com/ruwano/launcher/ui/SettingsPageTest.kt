package com.ruwano.launcher.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.ui.launcher.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun show(mode: Mode) {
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
                )
            }
        }
    }

    private fun tap(id: Int) = compose.onNodeWithText(string(id)).performScrollTo().performClick()

    @Test
    fun eachRowLeadsToItsPage() {
        show(Mode.SelfLock)
        tap(R.string.settings_support)
        tap(R.string.settings_protection)
        tap(R.string.settings_hidden)
        tap(R.string.settings_language)
        tap(R.string.settings_privacy)
        tap(R.string.settings_help)
        tap(R.string.settings_replay_tutorial)
        assertEquals(listOf("support", "protection", "hidden", "language", "privacy", "help", "tutorial"), opened)
    }

    @Test
    fun guardianModeDoesNotOfferHiddenApps() {
        show(Mode.Guardian)
        compose.onNodeWithText(string(R.string.settings_hidden)).assertDoesNotExist()
        // Quiet notifications is on Protection only, behind the PIN: no switch here that asks for the PIN.
        compose.onNodeWithText(string(R.string.settings_quiet)).assertDoesNotExist()
        // The Protection row names the mode in use.
        compose.onNodeWithText(string(R.string.protection_mode_guardian)).assertExists()
    }

    @Test
    fun showIconsSwitchReportsTheChoice() {
        show(Mode.SelfLock)
        compose.onNodeWithText(string(R.string.settings_show_icons)).performScrollTo().assertIsOff().performClick()
        assertEquals(listOf(true), iconChoices)
    }

    @Test
    fun quietNotificationsExplainsBeforeAndroidsScreen() {
        show(Mode.SelfLock)
        val before = AppPrefsStore.prefs.value.quietNotifications
        compose.onNodeWithText(string(R.string.settings_quiet)).performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.quiet_disclosure_title)).assertExists()
        // Nothing is switched on until the person goes on from the disclosure.
        assertEquals(before, AppPrefsStore.prefs.value.quietNotifications)
        assertFalse(AppPrefsStore.prefs.value.quietNotifications)
    }
}

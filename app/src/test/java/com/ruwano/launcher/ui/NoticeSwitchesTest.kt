package com.ruwano.launcher.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.ruwano.launcher.R
import com.ruwano.launcher.core.NoticeAccess
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.ui.launcher.OtherNoticesSwitch
import com.ruwano.launcher.ui.launcher.OwnNoticesSwitch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The two notification switches of Settings: what they ask first, and what they never claim. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class NoticeSwitchesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = compose.activity.getString(id)

    private val allowed = NoticeAccess(app = true, reminders = true, alerts = true)

    @Before
    fun reset() {
        AppPrefsStore.init(ApplicationProvider.getApplicationContext())
        AppPrefsStore.update { it.setOwnNotices(true).setOtherNotices(true) }
    }

    private fun own() = compose.onNodeWithText(string(R.string.notices_title))
    private fun others() = compose.onNodeWithText(string(R.string.silenced_title))

    @Test
    fun turningRuwanosOffAsksFirst() {
        compose.setContent { RuwanoTheme { OwnNoticesSwitch(onPin = null, access = allowed) } }
        own().assertIsOn().performClick()
        assertTrue(AppPrefsStore.prefs.value.ownNotices)
        compose.onNodeWithText(string(R.string.notices_alerts_off_confirm)).performClick()
        assertFalse(AppPrefsStore.prefs.value.ownNotices)
    }

    @Test
    fun withAGuardianThePinComesBeforeAnythingChanges() {
        var asked = 0
        compose.setContent { RuwanoTheme { OwnNoticesSwitch(onPin = { asked++ }, access = allowed) } }
        own().performClick()
        assertEquals(1, asked)
        assertTrue(AppPrefsStore.prefs.value.ownNotices)
        compose.onNodeWithText(string(R.string.notices_alerts_off_confirm)).assertDoesNotExist()
    }

    @Test
    fun itShowsOffWhileAndroidHasThemOff() {
        compose.setContent { RuwanoTheme { OwnNoticesSwitch(onPin = null, access = allowed.copy(alerts = false)) } }
        own().assertIsOff()
        compose.onNodeWithText(string(R.string.notices_off_in_android)).assertExists()
    }

    @Test
    fun offSaysTheProtectionNoticeStaysAndWithAGuardianAsksForThePinFirst() {
        AppPrefsStore.update { it.setOwnNotices(false) }
        var asked = 0
        compose.setContent {
            RuwanoTheme { OwnNoticesSwitch(onPin = {}, access = allowed.copy(protectionNotice = true), onPagePin = { asked++ }) }
        }
        compose.onNodeWithText(string(R.string.notices_protection_stays)).assertExists()
        compose.onNodeWithText(string(R.string.notices_protection_settings)).performClick()
        assertEquals(1, asked)
    }

    /** Back from Android's page, where the notice was turned off: the line goes at once. */
    @Test
    fun theLineGoesOnceAndroidHasTheProtectionNoticeOff() {
        AppPrefsStore.update { it.setOwnNotices(false) }
        val access = androidx.compose.runtime.mutableStateOf(allowed.copy(protectionNotice = true))
        compose.setContent { RuwanoTheme { OwnNoticesSwitch(onPin = null, access = access.value) } }
        compose.onNodeWithText(string(R.string.notices_protection_stays)).assertExists()
        access.value = allowed
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.notices_protection_stays)).assertDoesNotExist()
    }

    @Test
    fun noLineAboutTheProtectionNoticeWhileTheSwitchIsOn() {
        compose.setContent { RuwanoTheme { OwnNoticesSwitch(onPin = null, access = allowed.copy(protectionNotice = true)) } }
        compose.onNodeWithText(string(R.string.notices_protection_stays)).assertDoesNotExist()
    }

    @Test
    fun otherAppsOffShowsTheNoticeFirstAndNotNowKeepsThemOn() {
        compose.setContent { RuwanoTheme { OtherNoticesSwitch(access = false, mayBeGreyedOut = false) } }
        others().assertIsOn().performClick()
        compose.onNodeWithText(string(R.string.quiet_disclosure_title)).assertExists()
        compose.onNodeWithText(string(R.string.vpn_disclosure_cancel)).performClick()
        assertTrue(AppPrefsStore.prefs.value.otherNotices)
    }

    @Test
    fun withoutTheAccessTheSwitchStaysOnAndSaysSo() {
        AppPrefsStore.update { it.setOtherNotices(false) }
        compose.setContent { RuwanoTheme { OtherNoticesSwitch(access = false, mayBeGreyedOut = true) } }
        others().assertIsOn()
        compose.onNodeWithText(string(R.string.silenced_no_access)).assertExists()
        compose.onNodeWithText(string(R.string.silenced_app_info)).assertExists()
    }

    @Test
    fun withTheAccessOneTapTurnsThemOffAndOnAgain() {
        compose.setContent { RuwanoTheme { OtherNoticesSwitch(access = true, mayBeGreyedOut = false) } }
        others().performClick()
        assertFalse(AppPrefsStore.prefs.value.otherNotices)
        others().assertIsOff().performClick()
        assertTrue(AppPrefsStore.prefs.value.otherNotices)
    }
}

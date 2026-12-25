package com.ruwano.launcher.ui

import android.app.Application
import android.app.NotificationManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ruwano.launcher.R
import com.ruwano.launcher.core.NoticeAccess
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.FilterOffAlert
import com.ruwano.launcher.data.NoticeIds
import com.ruwano.launcher.data.OwnNotices
import com.ruwano.launcher.data.alertsAllowed
import com.ruwano.launcher.ui.launcher.NoticesBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** "Ruwano's notifications": the switches tell the truth, and turning the alerts off asks first (owner, 2026-12-25). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class NoticesPageTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val all = NoticeAccess(app = true, reminders = true, alerts = true, protectionNotice = true)
    private val calls = mutableListOf<String>()

    private fun string(id: Int) = compose.activity.getString(id)
    private fun row(id: Int) = compose.onNodeWithText(string(id))

    @After fun alertsBackOn() {
        AppPrefsStore.init(compose.activity)
        OwnNotices.setAlerts(compose.activity, true)
    }

    private fun show(access: NoticeAccess = all, showReminders: Boolean = true) = compose.setContent {
        RuwanoTheme {
            // In a column, as on the page: without one the cards lie on each other.
            Column {
                NoticesBody(
                    access, reminders = true, alerts = true, showReminders = showReminders,
                    onAllow = { calls += "allow" },
                    onReminders = { on, android -> calls += "reminders $on $android" },
                    onAlerts = { on, android -> calls += "alerts $on $android" },
                    onNotice = { calls += "notice" },
                )
            }
        }
    }

    @Test fun turningTheAlertsOffAsksFirst() {
        show()
        row(R.string.alert_channel).assertIsOn().performClick()
        assertEquals(emptyList<String>(), calls)
        row(R.string.notices_alerts_keep).performClick()
        assertEquals(emptyList<String>(), calls)
        row(R.string.alert_channel).performClick()
        // The way out leads: it stands above the button that turns the alerts off.
        val keep = row(R.string.notices_alerts_keep).fetchSemanticsNode().boundsInRoot
        val off = row(R.string.notices_alerts_off_confirm).fetchSemanticsNode().boundsInRoot
        assertTrue(keep.bottom <= off.top)
        row(R.string.notices_alerts_off_confirm).performClick()
        assertEquals(listOf("alerts false false"), calls)
    }

    @Test fun theRemindersTurnOffAtOnce() {
        show()
        row(R.string.settings_own_reminders).assertIsOn().performClick()
        assertEquals(listOf("reminders false false"), calls)
    }

    @Test fun oneKindOffInAndroidIsOffHereAndATapOpensAndroid() {
        show(all.copy(alerts = false))
        row(R.string.alert_channel).assertIsOff().assertIsEnabled().performClick()
        assertEquals(listOf("alerts true true"), calls)
    }

    @Test fun everythingOffInAndroidIsSaidAndTheSwitchesCannotBeChanged() {
        show(all.copy(app = false))
        row(R.string.settings_own_reminders).assertIsOff().assertIsNotEnabled()
        row(R.string.alert_channel).assertIsOff().assertIsNotEnabled()
        row(R.string.notices_off_android).assertExists()
        row(R.string.help_notice_button).performClick()
        assertEquals(listOf("allow"), calls)
    }

    @Test fun withAGuardianTheRemindersAreNotHere() {
        show(showReminders = false)
        row(R.string.settings_own_reminders).assertDoesNotExist()
        row(R.string.notices_protection).performClick()
        assertEquals(listOf("notice"), calls)
    }

    @Test fun turnedOffAlertsAreTakenAwayAndDoNotComeBack() {
        val context = compose.activity
        AppPrefsStore.init(context)
        val shown = shadowOf(context.getSystemService(NotificationManager::class.java))
        shown.setNotificationsEnabled(true)
        OwnNotices.setAlerts(context, true)
        assertTrue(alertsAllowed(context))
        FilterOffAlert.show(context)
        assertNotNull(shown.getNotification(NoticeIds.FILTER_OFF))
        OwnNotices.setAlerts(context, false)
        assertFalse(alertsAllowed(context))
        assertNull(shown.getNotification(NoticeIds.FILTER_OFF))
        FilterOffAlert.show(context)
        assertNull(shown.getNotification(NoticeIds.FILTER_OFF))
    }
}

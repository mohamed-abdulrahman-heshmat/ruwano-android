package com.ruwano.launcher

import android.app.Application
import android.content.Intent
import android.provider.AlarmClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.ruwano.launcher.ui.RuwanoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Home's clock and date are tapped through gesture handlers that are set up once. A tap must reach the callbacks of
 * the newest drawing: the shortcut carries the app rules of that moment (the mode, the Guardian gate).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class HomeScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()
    private var version by mutableStateOf(1)
    private var allApps = false
    private var support = false

    private fun show() {
        compose.setContent {
            val v = version
            RuwanoTheme {
                HomeScreen(
                    nowMs = 0L,
                    favorites = emptyList(),
                    onOpenApp = {},
                    onLongPressApp = {},
                    onOpenList = { calls += "list$v" },
                    onOpenSettings = { calls += "settings$v" },
                    onOpenShortcut = { intent: Intent, _: Int? ->
                        calls += (if (intent.action == AlarmClock.ACTION_SHOW_ALARMS) "alarms$v" else "calendar$v")
                    },
                    showAllApps = allApps,
                    onSupport = if (support) ({ calls += "support$v" }) else null,
                )
            }
        }
    }

    private fun hasClickLabel(label: String) =
        SemanticsMatcher("click label $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

    private fun clock() = compose.onNode(hasClickLabel(compose.activity.getString(R.string.a11y_open_alarms)))

    private fun date() = compose.onNode(hasClickLabel(compose.activity.getString(R.string.a11y_open_calendar)))

    @Test
    fun clockAndDateTapsUseTheNewestShortcut() {
        show()
        clock().performClick()
        version = 2
        compose.waitForIdle()
        clock().performClick()
        date().performClick()
        assertEquals(listOf("alarms1", "alarms2", "calendar2"), calls)
    }

    @Test
    fun longPressOnTheClockUsesTheNewestSettingsCallback() {
        show()
        version = 2
        compose.waitForIdle()
        clock().performTouchInput { longClick() }
        // The clock takes its own press; however many handlers answer it, each is the newest.
        assertTrue(calls.isNotEmpty() && calls.all { it == "settings2" })
    }

    @Test
    fun allAppsHandleFollowsTheSwitchEvenOnAnEmptyHome() {
        val handle = androidx.compose.ui.test.hasText(compose.activity.getString(R.string.home_all_apps))
        allApps = false
        show()
        compose.onNode(handle).assertDoesNotExist()
    }

    @Test
    fun supportLineIsShownOnlyWhenAskedFor() {
        show()
        compose.onNode(androidx.compose.ui.test.hasContentDescription(compose.activity.getString(R.string.settings_support))).assertDoesNotExist()
    }

    @Test
    fun supportLineAndAllAppsHandleEachDoTheirOwn() {
        allApps = true
        support = true
        show()
        compose.onNode(androidx.compose.ui.test.hasContentDescription(compose.activity.getString(R.string.settings_support))).performClick()
        compose.onNode(androidx.compose.ui.test.hasText(compose.activity.getString(R.string.home_all_apps))).performClick()
        assertEquals(listOf("support1", "list1"), calls)
    }

    @Test
    fun theSpaceBesideTheSupportLineStillOpensSettings() {
        support = true
        show()
        val line = compose.onNode(androidx.compose.ui.test.hasContentDescription(compose.activity.getString(R.string.settings_support)))
        val y = line.fetchSemanticsNode().boundsInRoot.center.y
        compose.onRoot().performTouchInput { longClick(androidx.compose.ui.geometry.Offset(60f, y)) }
        assertEquals(listOf("settings1"), calls)
    }

    @Test
    fun allAppsHandleOpensTheListWhenSwitchedOn() {
        allApps = true
        show()
        compose.onNode(androidx.compose.ui.test.hasText(compose.activity.getString(R.string.home_all_apps))).performClick()
        assertEquals(listOf("list1"), calls)
    }
}

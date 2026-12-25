package com.ruwano.launcher.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.ui.launcher.OtherNoticesPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Other apps' notifications": it says "Off" only while Android gives the access, and asks for it with a notice first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class OtherNoticesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val apps = listOf("Alpha", "Beta", "Gamma").map { AppInfo(it, "com.example." + it.lowercase()) }
    private var chosen by mutableStateOf(emptySet<String>())
    private val calls = mutableListOf<String>()

    private fun string(id: Int) = compose.activity.getString(id)
    private fun plural(id: Int, n: Int) = compose.activity.resources.getQuantityString(id, n, n)
    private fun row(name: String) = compose.onNode(hasText(name) and isToggleable())
    private fun said(text: String) = compose.onNodeWithText(text).assertExists()
    private fun notSaid(text: String) = compose.onNodeWithText(text).assertDoesNotExist()

    private fun show(access: Boolean, vararg start: String, greyed: Boolean = false) {
        chosen = start.map { "com.example.$it" }.toSet()
        compose.setContent {
            RuwanoTheme {
                OtherNoticesPage(
                    apps, chosen, access, greyed,
                    onToggle = { pkg, off -> chosen = if (off) chosen + pkg else chosen - pkg },
                    onAllow = { calls += "allow" },
                    onAppInfo = { calls += "info" },
                    onBack = {},
                )
            }
        }
    }

    @Test fun withTheAccessATickIsSavedAtOnce() {
        show(access = true)
        said(string(R.string.silenced_none))
        said(string(R.string.silenced_group_apps))
        row("Beta").performClick()
        row("Beta").assertIsOn()
        said(plural(R.plurals.silenced_summary, 1))
        said(string(R.string.silenced_app_off))
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun theFirstTickWithoutTheAccessAsksFirst() {
        show(access = false)
        row("Beta").performClick()
        said(string(R.string.silenced_disclosure_body))
        assertEquals(emptySet<String>(), chosen)
        compose.onNodeWithText(string(R.string.vpn_disclosure_cancel)).performClick()
        row("Beta").assertIsOff()
        assertEquals(emptyList<String>(), calls)
        row("Beta").performClick()
        compose.onNodeWithText(string(R.string.quiet_disclosure_continue)).performClick()
        assertEquals(setOf("com.example.beta"), chosen)
        assertEquals(listOf("allow"), calls)
    }

    @Test fun withoutTheAccessNothingSaysOff() {
        show(access = false, "alpha", "beta")
        said(string(R.string.silenced_no_access))
        said(plural(R.plurals.silenced_chosen, 2))
        said(string(R.string.cover_apps_chosen_group))
        notSaid(string(R.string.silenced_app_off))
        notSaid(string(R.string.silenced_group_off))
        notSaid(string(R.string.silenced_app_info))
        // Already agreed to: no second notice.
        row("Gamma").performClick()
        assertEquals(3, chosen.size)
        compose.onNodeWithText(string(R.string.silenced_allow)).performClick()
        assertEquals(listOf("allow"), calls)
    }

    @Test fun whereAndroidMayRefuseThePageLeadsToAppInfo() {
        show(access = false, "alpha", greyed = true)
        said(string(R.string.silenced_greyed_out))
        compose.onNodeWithText(string(R.string.silenced_app_info)).performClick()
        assertEquals(listOf("info"), calls)
    }
}

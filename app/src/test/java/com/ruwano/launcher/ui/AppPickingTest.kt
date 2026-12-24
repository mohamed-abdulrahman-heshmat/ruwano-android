package com.ruwano.launcher.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.launcher.ApprovedAppsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The one page to choose apps on, through the approved apps: the page that uses all of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class AppPickingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val apps = listOf("Alpha", "Beta", "Gamma", "Delta").map { AppInfo(it, "com.example." + it.lowercase()) }
    private var prefs by mutableStateOf(AppPrefs())
    private var retried = 0

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun pkg(name: String) = "com.example." + name.lowercase()
    private fun row(name: String) = compose.onNode(hasText(name) and isToggleable())
    private fun top(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot().top

    private fun show(list: List<AppInfo> = apps, loading: Boolean = false, error: Throwable? = null) = compose.setContent {
        RuwanoTheme {
            ApprovedAppsPage(
                apps = list,
                prefs = prefs,
                onToggle = { app, on -> prefs = prefs.setAllowed(app.packageName, on) },
                onSetAll = { _, _ -> },
                onResume = {},
                onBack = {},
                loading = loading,
                loadError = error,
                onRetry = { retried++ },
            )
        }
    }

    @Test fun chosenThenNewThenOthers() {
        prefs = AppPrefs(allowed = setOf(pkg("Gamma")), seen = setOf(pkg("Alpha"), pkg("Gamma"), pkg("Delta")))
        show()
        val order = listOf(
            string(R.string.cover_apps_chosen_group),
            "Gamma",
            string(R.string.approved_new),
            "Beta",
            string(R.string.cover_apps_others),
            "Alpha",
        )
        val tops = order.map(::top)
        assertEquals(tops.sorted(), tops)
    }

    @Test fun aTickedAppKeepsItsPlaceAndIsCounted() {
        prefs = AppPrefs(allowed = setOf(pkg("Gamma")), seen = apps.map { it.packageName }.toSet())
        show()
        val before = top("Alpha")
        row("Alpha").performClick()
        row("Alpha").assertIsOn()
        assertEquals(before, top("Alpha"))
        compose.onNodeWithText(string(R.string.approved_count, 2, 4)).assertIsDisplayed()
    }

    @Test fun onlyWhatChangesSomethingIsOffered() {
        prefs = AppPrefs(allowed = apps.map { it.packageName }.toSet(), seen = apps.map { it.packageName }.toSet())
        show()
        compose.onNodeWithText(string(R.string.approved_all)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.approved_none)).assertIsDisplayed()
        // One group only: its name would say nothing about the rest.
        compose.onNodeWithText(string(R.string.cover_apps_others)).assertDoesNotExist()
    }

    @Test fun aListStillBeingReadSaysSo() {
        show(emptyList(), loading = true)
        compose.onNodeWithText(string(R.string.loading_apps)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.no_apps_found)).assertDoesNotExist()
    }

    @Test fun aListThatCouldNotBeReadCanBeReadAgain() {
        show(emptyList(), error = IllegalStateException())
        compose.onNodeWithText(string(R.string.apps_load_failed)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.retry)).performClick()
        assertTrue(retried == 1)
    }
}

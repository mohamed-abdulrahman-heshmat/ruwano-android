package com.ruwano.launcher.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.core.SummaryFacts
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.ui.launcher.ApprovedAppsPage
import com.ruwano.launcher.ui.protection.ClosedRow
import com.ruwano.launcher.ui.protection.FilterAppsRow
import com.ruwano.launcher.ui.protection.LinksClosedRow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pages to choose the filter's apps and the apps whose links are closed on, and the row that leads to the links. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h800dp")
class PickersTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val before = AppPrefsStore.prefs.value

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    private fun install(name: String, vararg more: IntentFilter) {
        val pm = shadowOf(compose.activity.packageManager)
        val main = ComponentName("com.example." + name.lowercase(), "Main")
        pm.addActivityIfNotPresent(main).nonLocalizedLabel = name
        pm.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        more.forEach { pm.addIntentFilterForActivity(main, it) }
        val info = pm.getInternalMutablePackageInfo(main.packageName)
        info.requestedPermissions = arrayOf(android.Manifest.permission.INTERNET)
        info.applicationInfo!!.flags = ApplicationInfo.FLAG_INSTALLED
    }

    @Before fun apps() {
        install("Ledger")
        install(
            "Gezgin",
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
                addDataScheme("http")
            },
        )
        AppCatalog.refresh(compose.activity)
        waitFor { AppCatalog.apps.value.any { it.label == "Gezgin" } }
    }

    @After fun back() = AppPrefsStore.update { before }

    private fun waitFor(done: () -> Boolean) = compose.waitUntil(5_000) { done() }

    private fun waitForText(text: String) = waitFor { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun show(content: @Composable () -> Unit) = compose.setContent { RuwanoTheme { content() } }

    @Test fun aSearchForABrowserSaysWhyItCannotBeTakenOut() {
        show { FilterAppsRow() }
        compose.onNodeWithText(string(R.string.filter_apps_title)).performClick()
        waitForText("Gezgin")
        compose.onNode(hasSetTextAction()).performTextInput("Gezg")
        compose.onNode(hasText("Gezgin") and hasText(string(R.string.filter_apps_always))).assertIsDisplayed().assertIsNotEnabled()
    }

    @Test fun appsThatAreTheOnlyOnesDoNotWaitBehindARow() {
        show { LinksClosedRow() }
        compose.onNodeWithText(string(R.string.links_closed_title)).performClick()
        waitForText("Ledger")
        compose.onNodeWithText("Ledger").assertIsDisplayed()
        compose.onNodeWithText(string(R.string.links_closed_more_about)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.pick_more_apps, 1)).assertDoesNotExist()
    }

    @Test fun linksThatNothingClosesAreSaidOnTheFirstPage() {
        val facts = SummaryFacts(
            guardian = false, isHome = true, uninstallOn = true, filterWanted = false, filterRuns = false, filterHasApps = true,
            lookupsReach = null, resolverReach = null, guardEnabled = false, guardWorks = false, appGuardRuns = false,
            appGuardLost = false, appGuardStopped = false, coverRuns = false,
        )
        show { ClosedRow(facts) {} }
        compose.onNodeWithText(string(R.string.closed_group_hint)).assertIsDisplayed()
        AppPrefsStore.update { it.setLinksClosed("com.example.ledger", true) }
        waitForText(string(R.string.closed_group_links_open))
    }

    // Real letter widths: the default ones are too narrow to fill the line.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun largeTextKeepsTheCountOfApprovedApps() {
        val apps = listOf("Ledger", "Gezgin", "Notes").map { AppInfo(it, "com.example." + it.lowercase()) }
        show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                ApprovedAppsPage(apps, AppPrefs(allowed = setOf(apps[0].packageName)), { _, _ -> }, { _, _ -> }, {}, {})
            }
        }
        val count = compose.onNodeWithText(string(R.string.approved_count, 1, 3)).assertIsDisplayed().fetchSemanticsNode()
        val action = compose.onNodeWithText(string(R.string.approved_all)).assertIsDisplayed().fetchSemanticsNode()
        assert(action.boundsInRoot.top >= count.boundsInRoot.bottom) { "the actions go under the count" }
    }
}

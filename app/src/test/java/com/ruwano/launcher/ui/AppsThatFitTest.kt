package com.ruwano.launcher.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.ruwano.launcher.R
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.ui.launcher.CoverAppsDialog
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A page to choose apps on offers the apps its part of protection has something to do in, through the cover's page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class AppsThatFitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    private fun install(name: String, category: Int = ApplicationInfo.CATEGORY_UNDEFINED, settings: Boolean = false) {
        val pm = shadowOf(compose.activity.packageManager)
        val main = ComponentName("com.example." + name.lowercase(), "Main")
        pm.addActivityIfNotPresent(main).nonLocalizedLabel = name
        pm.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        val app = pm.getInternalMutablePackageInfo(main.packageName).applicationInfo!!
        app.category = category
        if (settings) {
            app.flags = ApplicationInfo.FLAG_INSTALLED or ApplicationInfo.FLAG_SYSTEM
            pm.addIntentFilterForActivity(main, IntentFilter(Settings.ACTION_SETTINGS).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        }
    }

    @Before fun open() {
        install("Amigos", category = ApplicationInfo.CATEGORY_SOCIAL)
        install("Ledger")
        install("Settings", settings = true)
        AppCatalog.refresh(compose.activity)
        compose.waitUntil(5_000) { AppCatalog.apps.value.any { it.label == "Settings" } }
        compose.setContent { RuwanoTheme { CoverAppsDialog(starting = false) {} } }
        compose.waitUntil(20_000) { compose.onAllNodes(hasText("Amigos")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun theOthersWaitUnderMoreAppsAndToolsAreNotThere() {
        compose.onNodeWithText("Ledger").assertDoesNotExist()
        compose.onNodeWithText(string(R.string.pick_more_apps, 1)).performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Ledger"))
        compose.onNodeWithText("Ledger").assertIsDisplayed()
        compose.onNodeWithText("Settings").assertDoesNotExist()
    }

    @Test fun searchFindsTheOthersToo() {
        compose.onNode(hasSetTextAction()).performTextInput("Ledg")
        compose.onNodeWithText("Ledger").assertIsDisplayed()
    }

    @Test fun searchingForAToolSaysWhyItIsNotThere() {
        compose.onNode(hasSetTextAction()).performTextInput("Setting")
        compose.onNodeWithText("Settings").assertDoesNotExist()
        compose.onNodeWithText(string(R.string.cover_apps_left)).assertIsDisplayed()
    }
}

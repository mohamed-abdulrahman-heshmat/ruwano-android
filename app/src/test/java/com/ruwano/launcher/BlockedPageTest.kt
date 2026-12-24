package com.ruwano.launcher

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The help on the "not available" page: there with a Guardian too, by its neutral name, and only at a closed app or link. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class BlockedPageTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun help() = compose.onNodeWithText(context.getString(R.string.settings_support))

    private fun breathe() = compose.onNodeWithText(context.getString(R.string.breathe_open))

    private fun open(kind: BlockKind, guardian: Boolean, then: (ActivityScenario<BlockedActivity>) -> Unit) =
        ActivityScenario.launch<BlockedActivity>(BlockedActivity.intent(context, kind, guardian)).use(then)

    @Test fun withAGuardianAClosedAppOffersHelpWithoutSpeakingOfAnUrge() {
        listOf(BlockKind.App, BlockKind.Closed, BlockKind.Paused, BlockKind.InAppLink).forEach { kind ->
            open(kind, guardian = true) {
                help().assertExists()
                breathe().assertDoesNotExist()
            }
        }
        open(BlockKind.App, guardian = true) { page ->
            help().performClick()
            page.onActivity { a ->
                val next = shadowOf(a).nextStartedActivity
                assertEquals(MainActivity.supportIntent(context).toUri(0), next.toUri(0))
                assertEquals(true, a.isFinishing)
            }
        }
    }

    @Test fun androidsScreensAndRulesDoNotOfferIt() {
        listOf(BlockKind.Settings, BlockKind.Install, BlockKind.Gate, BlockKind.OtherHome, BlockKind.TimeUp).forEach { kind ->
            open(kind, guardian = true) { help().assertDoesNotExist() }
        }
    }

    @Test fun aloneItOffersBreathingAsBefore() = open(BlockKind.App, guardian = false) {
        breathe().assertExists()
        compose.onNodeWithText(context.getString(R.string.hard_moment_step)).assertExists()
        help().assertDoesNotExist()
    }
}

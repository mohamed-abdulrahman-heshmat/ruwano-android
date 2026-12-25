package com.ruwano.launcher

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.edit
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.data.NoteStore
import com.ruwano.launcher.ui.RuwanoTheme
import com.ruwano.launcher.ui.launcher.SupportPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Just for today in a hard moment: the note, the one thing to do, and one or two people (owner, 2026-12-24). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class HardMomentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun saved() = compose.activity.getSharedPreferences("ruwano_trusted", Context.MODE_PRIVATE)

    @After fun clear() {
        NoteStore.save(compose.activity, "", byGuardian = false)
        saved().edit(commit = true) { clear() }
    }

    private fun show(asHome: Boolean = false, prefs: AppPrefs = AppPrefs()) = compose.setContent {
        RuwanoTheme {
            SupportPage(
                prefs = prefs, nowMs = 1_000L, onStepAway = {}, onStartCounter = {}, onBack = {},
                bedtime = if (asHome) ({ Text("countdown") }) else null,
            )
        }
    }

    /** The line about standing up stays off this page (owner, 2026-12-25): the note leads straight to what to do. */
    @Test fun thePageShowsTheNote() {
        NoteStore.save(compose.activity, "For my family", byGuardian = false)
        show()
        compose.onNodeWithText("For my family").assertExists()
        compose.onAllNodesWithText(string(R.string.hard_moment_step)).assertCountEquals(0)
    }

    /** Call and WhatsApp stood beside a short name and under a long one, in one card (owner, 2026-12-25). */
    @Test fun callKeepsItsPlaceWhateverTheName() {
        val long = "A neighbor with a very long name from the third floor"
        saved().edit(commit = true) { putString("name", "Sara").putString("number", "100").putString("name2", long).putString("number2", "200") }
        show()
        fun call(name: String) = compose.onNodeWithContentDescription(string(R.string.trusted_call) + ": " + name).fetchSemanticsNode().boundsInRoot
        fun name(name: String) = compose.onNodeWithText(name).fetchSemanticsNode().boundsInRoot
        assertEquals(call("Sara").left, call(long).left, 0.5f)
        assertEquals(call("Sara").right, call(long).right, 0.5f)
        assertTrue(call("Sara").top >= name("Sara").bottom)
        assertTrue(call(long).top >= name(long).bottom)
    }

    @Test fun aBreakKeepsTheNoteOffHome() {
        NoteStore.save(compose.activity, "For my family", byGuardian = false)
        show(asHome = true)
        compose.onAllNodesWithText("For my family").assertCountEquals(0)
        compose.onAllNodesWithText(string(R.string.hard_moment_step)).assertCountEquals(0)
    }

    @Test fun theCounterHasAPageOfItsOwnAndBackReturns() {
        show()
        compose.onAllNodesWithText(string(R.string.counter_start)).assertCountEquals(0)
        compose.onNodeWithText(string(R.string.counter_title)).performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.counter_start)).assertExists()
        compose.onAllNodesWithText(string(R.string.breathe_open)).assertCountEquals(0)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText(string(R.string.breathe_open)).assertExists()
    }

    @Test fun aBreakKeepsTheCountOnThePageToRead() {
        show(asHome = true, prefs = AppPrefs().startCounter(1_000L))
        compose.onAllNodesWithText(compose.activity.resources.getQuantityString(R.plurals.counter_days, 0, 0)).assertCountEquals(1)
        compose.onAllNodesWithText(string(R.string.setback_log)).assertCountEquals(0)
        compose.onNodeWithText(string(R.string.journal_title)).assertExists()
    }

    /** Someone chosen before there could be two is still there, and the second place is offered. */
    @Test fun thePersonFromAnOlderVersionStays() {
        saved().edit(commit = true) { putString("name", "Sara").putString("number", "0100") }
        show()
        compose.onNodeWithText("Sara").assertExists()
        compose.onNodeWithText(string(R.string.trusted_add)).assertExists()
    }

    @Test fun removingTheFirstOfTwoKeepsTheSecond() {
        saved().edit(commit = true) {
            putString("name", "Sara").putString("number", "0100").putString("name2", "Omar").putString("number2", "0111")
        }
        show()
        compose.onAllNodesWithText(string(R.string.trusted_add)).assertCountEquals(0)
        compose.onNodeWithContentDescription(string(R.string.trusted_more, "Sara")).performClick()
        compose.onNodeWithText(string(R.string.trusted_remove)).performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Sara").assertCountEquals(0)
        compose.onNodeWithText("Omar").assertExists()
        assertEquals("0111", saved().getString("number", null))
        assertEquals(null, saved().getString("number2", null))
    }
}

package com.ruwano.launcher.ui

import android.app.Application
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The way out leads only where the decision turns protection down. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class DecisionKindTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(kind: DecisionKind, confirmEnabled: Boolean = true) = compose.setContent {
        RuwanoTheme { DialogActions("Go", { calls += "go" }, "Stay", { calls += "stay" }, kind, confirmEnabled) }
    }

    private fun stayIsFirst(): Boolean {
        val stay = compose.onNodeWithText("Stay").fetchSemanticsNode().boundsInRoot
        val go = compose.onNodeWithText("Go").fetchSemanticsNode().boundsInRoot
        return stay.top < go.top
    }

    @Test fun turningProtectionDownLeadsWithTheWayOut() {
        show(DecisionKind.Protect)
        assertTrue(stayIsFirst())
        compose.onNodeWithText("Stay").performClick()
        compose.onNodeWithText("Go").performClick()
        assertEquals(listOf("stay", "go"), calls)
    }

    @Test fun removingSomethingKeepsTheWayOnFirst() {
        show(DecisionKind.Danger)
        assertTrue(!stayIsFirst())
    }

    @Test fun anyOtherDecisionKeepsTheWayOnFirst() {
        show(DecisionKind.Normal)
        assertTrue(!stayIsFirst())
    }

    @Test fun withNothingToSayNoToTheWayOnStandsAlone() {
        compose.setContent { RuwanoTheme { DialogActions("Done", { calls += "done" }, null, { calls += "stay" }) } }
        compose.onNodeWithText("Stay").assertDoesNotExist()
        compose.onNodeWithText("Done").performClick()
        assertEquals(listOf("done"), calls)
    }

    @Test fun whileSavingOnlyTurningOffWaits() {
        show(DecisionKind.Protect, confirmEnabled = false)
        compose.onNodeWithText("Go").assertIsNotEnabled()
        compose.onNodeWithText("Stay").assertIsEnabled()
    }
}

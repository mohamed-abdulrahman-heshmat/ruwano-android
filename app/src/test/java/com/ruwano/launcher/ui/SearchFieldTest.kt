package com.ruwano.launcher.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.ruwano.launcher.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The one search field: what every list of apps gets from it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SearchFieldTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var query by mutableStateOf("")
    private var went = 0

    private val clear get() = compose.activity.getString(R.string.clear_search)

    private fun show(opens: Boolean = false) = compose.setContent {
        RuwanoTheme {
            Column {
                // Without touch, as here, Android gives a cleared focus to the first thing on the page: the Back arrow, on a real one.
                PageHeader("Apps") {}
                SearchField(query, { query = it }, onGo = if (opens) ({ went++ }) else null)
                NoAppsFound(query) { query = "" }
            }
        }
    }

    @Test fun theCrossIsThereOnlyWithWordsAndEmptiesThem() {
        show()
        compose.onNodeWithContentDescription(clear).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("cam")
        assertEquals("cam", query)
        compose.onNodeWithContentDescription(clear).performClick()
        assertEquals("", query)
        // Ready for the next word: the field keeps the keyboard.
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithContentDescription(clear).assertDoesNotExist()
    }

    @Test fun aSearchThatFoundNothingOffersTheWholeList() {
        show()
        compose.onNodeWithText(clear).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("zz")
        compose.onNodeWithText(clear).performClick()
        assertEquals("", query)
    }

    @Test fun theKeyboardsKeyPutsItAway() {
        show()
        compose.onNode(hasSetTextAction()).performTextInput("cam")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
        assertEquals(0, went)
    }

    @Test fun inTheAppListTheKeyOpens() {
        show(opens = true)
        compose.onNode(hasSetTextAction()).performTextInput("cam")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(1, went)
    }
}

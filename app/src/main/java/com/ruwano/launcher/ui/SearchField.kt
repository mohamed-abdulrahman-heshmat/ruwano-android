package com.ruwano.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R

/**
 * The one search field of the app: every list of apps is searched with it, so it looks and works the same everywhere
 * (owner, 2026-12-24: each page had its own, and only two could be cleared).
 *
 * @param onGo the keyboard's action key opens the first app found. Null, on a page where apps are ticked and not
 *   opened: the key puts the keyboard away, so the list under it can be read.
 */
@Composable
internal fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier, onGo: (() -> Unit)? = null) {
    val focus = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onQuery,
        placeholder = { Text(stringResource(R.string.search_apps)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = RuwanoMuted) },
        // Only while there is something to clear: an icon inside the bar belongs to the search.
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.clear_search), tint = RuwanoLightGray)
                }
            }
        },
        // Each line takes its direction from its own first letters: Arabic with English words, or the other
        // way round, stays on its own side (owner's user test, 2026-12-15).
        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
        singleLine = true,
        // A name typed to find an app, not a word to correct.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = if (onGo != null) ImeAction.Go else ImeAction.Search),
        keyboardActions = KeyboardActions(onGo = { onGo?.invoke() }, onSearch = { focus.clearFocus() }),
        // 12dp on a 56dp field (the theme's small shape): a soft square, not a pill (owner's choice).
        shape = MaterialTheme.shapes.small,
        colors = ruwanoFieldColors(),
        modifier = modifier.fillMaxWidth(),
    )
}

/** On the list under a [SearchField]: a drag puts the keyboard away, so the rows it covers can be reached. */
@Composable
internal fun Modifier.dragHidesKeyboard(): Modifier {
    val focus = LocalFocusManager.current
    val drag = remember(focus) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) focus.clearFocus()
                return Offset.Zero
            }
        }
    }
    return nestedScroll(drag)
}

/**
 * A list with no app in it. A search that found nothing offers the way back to the whole list (Pencil and Paper,
 * empty states), not only the small cross at the end of the search field.
 */
@Composable
internal fun NoAppsFound(query: String, modifier: Modifier = Modifier.padding(top = 32.dp), onClear: () -> Unit) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.no_apps_found), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
        if (query.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            TextAction(stringResource(R.string.clear_search), onClick = onClear)
        }
    }
}

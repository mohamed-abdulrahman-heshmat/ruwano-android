package com.ruwano.launcher.ui.protection

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.PersonalNote
import com.ruwano.launcher.data.NoteStore
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.spokenWhenShown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The note on the "Not available" page, written here (owner's decision, 2026-12-04, from the Windows version). In
 * Guardian mode this page is behind the PIN, so only the guardian writes it and the page says "A note for you"; in
 * the other modes the person writes it to themselves. Saving is instant in every mode: a note closes nothing.
 */
@Composable
internal fun NoteSection(guardian: Boolean) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    NoteStore.init(context) // Reads the saved note once per process; later calls return at once.
    val saved by NoteStore.note.collectAsStateWithLifecycle()
    val savedText = saved?.text.orEmpty()
    // What is typed and not saved yet; it starts again from the saved note whenever that changes.
    var draft by rememberSaveable(savedText) { mutableStateOf(savedText) }
    // The result of the last Save or Remove: R.string.note_saved, R.string.note_removed or R.string.note_failed.
    var result by remember { mutableStateOf<Int?>(null) }
    val changed = PersonalNote.clean(draft) != savedText
    // Saving ends the editing: the cursor and the keyboard go away, so "Saved" is not contradicted by a blinking
    // cursor (owner's phone test, 2026-12-08).
    val focus = LocalFocusManager.current

    com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.note_section))
    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
        Text(
            stringResource(if (guardian) R.string.note_hint_guardian else R.string.note_hint_self),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoMuted,
        )
        Spacer(Modifier.height(12.dp))
        TextField(
            value = draft,
            onValueChange = {
                draft = PersonalNote.limit(it)
                result = null
            },
            placeholder = { Text(stringResource(R.string.note_placeholder)) },
            shape = MaterialTheme.shapes.small,
            colors = com.ruwano.launcher.ui.ruwanoFieldColors(onCard = true),
            // The note keeps its own direction: Arabic starts on the right even on an English page, like on the
            // "Not available" page.
            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
        )
        // Right under the field: the result of the last Save or Remove, and the count once there is something to
        // count. "Saved" sat under Remove before, far from the words it was about.
        if (result != null || draft.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    result?.let {
                        // Read out: after Save the button goes away, and TalkBack said nothing about the result.
                        com.ruwano.launcher.ui.StatusNote(
                            stringResource(it),
                            if (it == R.string.note_failed) RuwanoCoral else RuwanoLightGray,
                            Modifier.spokenWhenShown(),
                        )
                    }
                }
                // Latin digits in every language, like every number in Ruwano.
                if (draft.isNotEmpty()) {
                    Text(
                        "${draft.length} / ${PersonalNote.MAX_CHARS}",
                        style = MaterialTheme.typography.labelMedium,
                        color = RuwanoMuted,
                        textAlign = TextAlign.End,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        Column(Modifier.padding(top = 8.dp)) {
            // Save shows only when there is a change to save. A disabled tonal button inside a card is the card's
            // own color, so it read as stray gray words under the field (owner's review, 2026-12-04).
            if (changed) {
                com.ruwano.launcher.ui.TonalButton(
                    stringResource(R.string.note_save),
                    {
                        val text = draft
                        // Written to disk off the main thread (commit waits for the file).
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { NoteStore.save(context, text, byGuardian = guardian) }
                            if (ok) focus.clearFocus()
                            result = if (!ok) R.string.note_failed else if (PersonalNote.clean(text).isEmpty()) R.string.note_removed else R.string.note_saved
                        }
                    },
                )
            }
            if (saved != null) {
                // A removed note cannot be brought back, so it is asked first, as removing a journal voice note is.
                var confirmRemove by rememberSaveable(savedText) { mutableStateOf(false) }
                if (confirmRemove) {
                    Text(
                        stringResource(R.string.note_remove_confirm),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RuwanoLightGray,
                        modifier = Modifier.spokenWhenShown(),
                    )
                    com.ruwano.launcher.ui.DangerButton(stringResource(R.string.note_remove), {
                        confirmRemove = false
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { NoteStore.save(context, "", byGuardian = guardian) }
                            if (ok) {
                                draft = ""
                                focus.clearFocus()
                            }
                            result = if (ok) R.string.note_removed else R.string.note_failed
                        }
                    })
                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.journal_keep), RuwanoWhite) { confirmRemove = false }
                } else {
                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.note_remove), RuwanoCoral) { confirmRemove = true }
                }
            }
        }
    }
}

/**
 * The note as the "Not available" page shows it: who wrote it, then the words. Nothing when there is no note, or when
 * the other one wrote it ([byGuardian]): the page has a place for each. The person's own words are larger. The
 * words keep their own direction, so an Arabic note reads right on an English page.
 */
@Composable
fun NoteOnPage(byGuardian: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    NoteStore.init(context) // Reads the saved note once per process; later calls return at once.
    val note by NoteStore.note.collectAsStateWithLifecycle()
    val n = note?.takeIf { it.byGuardian == byGuardian } ?: return
    com.ruwano.launcher.ui.RuwanoCard(modifier, padded = true) {
        Text(
            stringResource(if (n.byGuardian) R.string.note_label_guardian else R.string.note_label_self),
            style = MaterialTheme.typography.labelMedium,
            color = RuwanoMuted,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            n.text,
            style = if (byGuardian) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            color = RuwanoWhite,
        )
    }
}

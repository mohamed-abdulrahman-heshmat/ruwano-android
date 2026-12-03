package com.ruwano.launcher.ui.launcher

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.JournalEntry
import com.ruwano.launcher.core.Mood
import com.ruwano.launcher.data.JournalStore
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoWhite
import java.util.Date

@Composable
fun moodText(m: Mood): String = stringResource(
    when (m) {
        Mood.Calm -> R.string.mood_calm
        Mood.Okay -> R.string.mood_okay
        Mood.Low -> R.string.mood_low
        Mood.Stressed -> R.string.mood_stressed
        Mood.Strong -> R.string.mood_strong
    },
)

/** Private journal: newest first, tap an entry to edit it. Encrypted on the phone (JournalStore). */
@Composable
fun JournalPage(onBack: () -> Unit) {
    val context = LocalContext.current
    // Keeps the journal out of screenshots, Recents and screen sharing.
    com.ruwano.launcher.ui.pin.SecureWindow()
    LaunchedEffect(Unit) { JournalStore.loadAsync(context) }
    val journal by JournalStore.journal.collectAsStateWithLifecycle()
    val readable by JournalStore.readable.collectAsStateWithLifecycle()
    // -1 = list, 0 = new entry, otherwise the id being edited.
    var editing by rememberSaveable { androidx.compose.runtime.mutableLongStateOf(-1L) }
    if (editing >= 0) {
        val existing = journal.entries.firstOrNull { it.id == editing }
        // The id is chosen against the journal as it is when the save runs (after it was read), not the one shown:
        // a save made before the journal was read took id 1 and replaced the oldest entry.
        JournalEditor(existing, onDone = { editing = -1L }, onSave = { e ->
            val id = editing
            JournalStore.updateAsync(context) { j ->
                // A new entry keeps the id it was given, so a second save (a draft kept on leaving) updates it.
                val old = j.entries.firstOrNull { it.id == (if (id > 0) id else e.id) }
                j.save(e.copy(id = old?.id ?: j.nextId(), atMs = old?.atMs ?: e.atMs))
            }
        }, onDelete = { id ->
            JournalStore.updateAsync(context) { it.delete(id) }
        }, nextId = journal.nextId())
        return
    }
    // The journal has no size limit (one entry a day is 365 a year), so entries are a lazy list: only the rows
    // on screen are composed.
    val dateFormat = remember(context) { DateFormat.getMediumDateFormat(context) }
    val editLabel = stringResource(R.string.journal_edit)
    PageFrameWithoutScroll(stringResource(R.string.journal_title), onBack) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (!readable) {
                item {
                    com.ruwano.launcher.ui.StatusNote(stringResource(R.string.journal_unreadable), RuwanoAmber)
                }
                return@LazyColumn
            }
            item {
                com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.journal_new), { editing = 0L }, Modifier.padding(bottom = 4.dp))
            }
            if (journal.entries.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.journal_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = RuwanoLightGray,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
            items(journal.entries, key = { it.id }, contentType = { "entry" }) { e ->
                androidx.compose.foundation.layout.Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = androidx.compose.ui.semantics.Role.Button,
                            onClickLabel = editLabel,
                        ) { editing = e.id }
                        .padding(vertical = 12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                Column(Modifier.weight(1f)) {
                    val date = dateFormat.format(Date(e.atMs))
                    Text(
                        date + (e.mood?.let { "  ·  " + moodText(it) } ?: ""),
                        style = MaterialTheme.typography.labelLarge,
                        color = RuwanoAccent,
                    )
                    Text(
                        e.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = RuwanoWhite,
                        maxLines = 3,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                com.ruwano.launcher.ui.RowChevron()
                }
                com.ruwano.launcher.ui.RuwanoDivider()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalEditor(
    existing: JournalEntry?,
    nextId: Long,
    onSave: (JournalEntry) -> Unit,
    onDelete: (Long) -> Unit,
    onDone: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(existing?.text.orEmpty()) }
    var mood by rememberSaveable { mutableStateOf(existing?.mood) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Back saves what was typed instead of throwing it away (council review of 0.6.12). An emptied entry is left as it was.
    // What was last saved: Home, Recents or the screen going off keep the typed text too (audit G20).
    var savedText by rememberSaveable { mutableStateOf(existing?.text) }
    var savedMood by rememberSaveable { mutableStateOf(existing?.mood) }
    val startedAt = rememberSaveable { existing?.atMs ?: System.currentTimeMillis() }
    // One id for the whole edit: a draft saved on ON_STOP moves nextId on, and a second save under the new id would
    // leave two entries for one piece of writing.
    val id = rememberSaveable { existing?.id ?: nextId }
    var deleted by remember { mutableStateOf(false) }
    val keep by androidx.compose.runtime.rememberUpdatedState {
        if (!deleted && text.isNotBlank() && (text != savedText || mood != savedMood)) {
            onSave(JournalEntry(id, startedAt, mood, text))
            savedText = text
            savedMood = mood
        }
    }
    val leave = {
        keep()
        onDone()
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { keep() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { keep() } }
    BackHandler(onBack = leave)
    PageFrame(stringResource(if (existing == null) R.string.journal_new else R.string.journal_edit), leave) {
        Text(stringResource(R.string.journal_mood), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
        FlowRow {
            Mood.entries.forEach { m ->
                FilterChip(
                    selected = mood == m,
                    onClick = { mood = if (mood == m) null else m },
                    label = { Text(moodText(m)) },
                    shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                    modifier = Modifier.padding(end = 8.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = com.ruwano.launcher.ui.RuwanoBrand, selectedLabelColor = RuwanoWhite),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        TextField(
            value = text,
            onValueChange = { text = it.take(com.ruwano.launcher.core.Journal.MAX_TEXT) },
            placeholder = { Text(stringResource(R.string.journal_placeholder)) },
            shape = androidx.compose.material3.MaterialTheme.shapes.small,
            colors = com.ruwano.launcher.ui.ruwanoFieldColors(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
        )
        Spacer(Modifier.height(12.dp))
        com.ruwano.launcher.ui.PrimaryButton(
            stringResource(R.string.journal_save),
            leave,
            enabled = text.isNotBlank(),
        )
        if (existing != null) {
            if (!confirmDelete) {
                com.ruwano.launcher.ui.TextAction(stringResource(R.string.journal_delete), RuwanoCoral) { confirmDelete = true }
            } else {
                Text(stringResource(R.string.journal_delete_confirm), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                // As in every decision dialog: the way on as a button (coral, it removes something), the way out as
                // text under it. Two text actions side by side read as equal choices.
                Spacer(Modifier.height(8.dp))
                com.ruwano.launcher.ui.DangerButton(stringResource(R.string.journal_delete), {
                    deleted = true
                    onDelete(existing.id)
                    onDone()
                })
                com.ruwano.launcher.ui.TextAction(stringResource(R.string.journal_keep), RuwanoWhite) { confirmDelete = false }
            }
        }
    }
}

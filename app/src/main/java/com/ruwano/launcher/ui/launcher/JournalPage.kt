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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.JournalEntry
import com.ruwano.launcher.core.Mood
import com.ruwano.launcher.data.JournalStore
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurface
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.ruwanoAccentButtonColors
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
                val old = if (id > 0) j.entries.firstOrNull { it.id == id } else null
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
    PageFrameWithoutScroll(stringResource(R.string.journal_title), onBack) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (!readable) {
                item {
                    Text(stringResource(R.string.journal_unreadable), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoAmber)
                }
                return@LazyColumn
            }
            item {
                Button(
                    shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                    onClick = { editing = 0L },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ruwanoAccentButtonColors(),
                ) { Text(stringResource(R.string.journal_new)) }
            }
            if (journal.entries.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.journal_empty),
                        fontSize = 16.sp,
                        color = RuwanoLightGray,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
            items(journal.entries, key = { it.id }, contentType = { "entry" }) { e ->
                Column(
                    Modifier.fillMaxWidth().clickable { editing = e.id }.padding(vertical = 12.dp),
                ) {
                    val date = dateFormat.format(Date(e.atMs))
                    Text(date + (e.mood?.let { "  ·  " + moodText(it) } ?: ""), fontSize = 14.sp, color = RuwanoAccent)
                    Text(
                        e.text,
                        fontSize = 17.sp,
                        lineHeight = 24.sp,
                        color = RuwanoWhite,
                        maxLines = 3,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                androidx.compose.material3.HorizontalDivider(color = com.ruwano.launcher.ui.RuwanoHairline)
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
    val leave = {
        val changed = existing == null || text != existing.text || mood != existing.mood
        if (text.isNotBlank() && changed) {
            onSave(JournalEntry(existing?.id ?: nextId, existing?.atMs ?: System.currentTimeMillis(), mood, text))
        }
        onDone()
    }
    BackHandler(onBack = leave)
    PageFrame(stringResource(if (existing == null) R.string.journal_new else R.string.journal_edit), leave) {
        Text(stringResource(R.string.journal_mood), fontSize = 15.sp, color = RuwanoLightGray)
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
        Button(
            shape = com.ruwano.launcher.ui.RuwanoButtonShape,
            onClick = {
                onSave(JournalEntry(existing?.id ?: nextId, existing?.atMs ?: System.currentTimeMillis(), mood, text))
                onDone()
            },
            enabled = text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ruwanoAccentButtonColors(),
        ) { Text(stringResource(R.string.journal_save)) }
        if (existing != null) {
            if (!confirmDelete) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.journal_delete), color = RuwanoCoral)
                }
            } else {
                Text(stringResource(R.string.journal_delete_confirm), fontSize = 15.sp, color = RuwanoLightGray)
                Row {
                    TextButton(onClick = { confirmDelete = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.journal_keep), color = RuwanoWhite)
                    }
                    TextButton(onClick = { onDelete(existing.id); onDone() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.journal_delete), color = RuwanoCoral)
                    }
                }
            }
        }
    }
}

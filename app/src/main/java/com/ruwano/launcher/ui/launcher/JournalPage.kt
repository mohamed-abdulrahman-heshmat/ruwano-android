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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.ruwano.launcher.ui.RuwanoMuted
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


/**
 * When an entry was written, as the list and the entry's title show it: "Today · 7:40 PM", "Yesterday · 9:02 AM",
 * then the date. The time tells apart several entries of one day (owner's review: three rows all read "Dec 3, 2026").
 */
@Composable
fun journalWhen(atMs: Long): String {
    val context = LocalContext.current
    val dateFormat = remember(context) { DateFormat.getMediumDateFormat(context) }
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
    val today = stringResource(R.string.journal_today)
    val yesterday = stringResource(R.string.journal_yesterday)
    val day = when (daysAgo(atMs, System.currentTimeMillis())) {
        0 -> today
        1 -> yesterday
        else -> dateFormat.format(Date(atMs))
    }
    return day + "  ·  " + timeFormat.format(Date(atMs))
}

/** Calendar days between [atMs] and [nowMs] in the phone's time zone, counted up to 2: 0 is today, 1 is yesterday. */
private fun daysAgo(atMs: Long, nowMs: Long): Int {
    fun dayStart(ms: Long) = java.util.Calendar.getInstance().apply {
        timeInMillis = ms
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }
    val at = dayStart(atMs)
    val now = dayStart(nowMs)
    var days = 0
    while (at.before(now) && days < 2) {
        at.add(java.util.Calendar.DAY_OF_YEAR, 1)
        days++
    }
    return days
}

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
    val editLabel = stringResource(R.string.journal_edit)
    PageFrameWithoutScroll(stringResource(R.string.journal_title), onBack) {
        if (!readable) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.journal_unreadable), RuwanoAmber)
            return@PageFrameWithoutScroll
        }
        // The page's one main action stays above the list: inside it, it scrolled away once the journal grew.
        com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.journal_new), { editing = 0L }, Modifier.padding(bottom = 8.dp))
        // The journal has no size limit (one entry a day is 365 a year), so entries are a lazy list: only the rows
        // on screen are composed.
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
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
            itemsIndexed(journal.entries, key = { _, e -> e.id }, contentType = { _, _ -> "entry" }) { index, e ->
                // A line between rows only: none under the last one.
                if (index > 0) com.ruwano.launcher.ui.RuwanoDivider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = androidx.compose.ui.semantics.Role.Button,
                            onClickLabel = editLabel,
                        ) { editing = e.id }
                        .padding(vertical = 14.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        // The words lead; when and how it felt follow in muted type. Violet is kept for what is
                        // tapped: the date in violet read as a link of its own.
                        Text(
                            e.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = RuwanoWhite,
                            maxLines = 3,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            journalWhen(e.atMs) + (e.mood?.let { "  ·  " + moodText(it) } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                            color = RuwanoMuted,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    com.ruwano.launcher.ui.RowChevron()
                }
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
    // Something new to save. Save is filled only then: an entry opened to read offers nothing to save.
    val changed = text.isNotBlank() && (text != savedText || mood != savedMood)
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
    // A new entry opens on the writing, keyboard up: writing is what the page is for. An entry opened again is read
    // first, so the keyboard stays down.
    val focus = remember { FocusRequester() }
    if (existing == null) LaunchedEffect(Unit) { focus.requestFocus() }
    // An entry opened again is titled by when it was written: the list showed it, the editor lost it.
    val title = if (existing == null) stringResource(R.string.journal_new) else journalWhen(existing.atMs)
    PageFrame(
        title,
        leave,
        bottomBar = {
            // Pinned under the page, above the keyboard: inside the scroll, the 180dp field pushed Save off screen
            // while typing. While a delete is being confirmed, that decision takes the place of Save.
            if (existing != null && confirmDelete) {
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
            } else {
                com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.journal_save), leave, enabled = changed)
            }
        },
    ) {
        Text(stringResource(R.string.journal_mood), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
        FlowRow(Modifier.padding(top = 4.dp)) {
            Mood.entries.forEach { m ->
                val selected = mood == m
                // The chosen mood is marked by a check, not by colour alone, and by a tint rather than the brand fill:
                // a filled violet chip competed with Save, the page's one filled action.
                FilterChip(
                    selected = selected,
                    onClick = { mood = if (selected) null else m },
                    label = { Text(moodText(m)) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                    shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                    modifier = Modifier.padding(end = 8.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = RuwanoLightGray,
                        selectedContainerColor = com.ruwano.launcher.ui.RuwanoBrand.copy(alpha = 0.16f),
                        selectedLabelColor = RuwanoWhite,
                        selectedLeadingIconColor = RuwanoAccent,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = com.ruwano.launcher.ui.RuwanoOutline,
                        selectedBorderColor = RuwanoAccent,
                        selectedBorderWidth = 1.5.dp,
                    ),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        TextField(
            value = text,
            onValueChange = { text = it.take(com.ruwano.launcher.core.Journal.MAX_TEXT) },
            placeholder = { Text(stringResource(R.string.journal_placeholder)) },
            shape = androidx.compose.material3.MaterialTheme.shapes.small,
            colors = com.ruwano.launcher.ui.ruwanoFieldColors(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp).focusRequester(focus),
        )
        // Speaking instead of typing needs no microphone permission in Ruwano: the keyboard's own dictation writes
        // into the field (owner, 2026-12-03). The same line says leaving keeps the words, so Save is not a must.
        Text(
            stringResource(R.string.journal_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (existing != null && !confirmDelete) {
            // At the end of the entry, far from Save: a step that removes something is never next to the main action.
            Spacer(Modifier.height(32.dp))
            com.ruwano.launcher.ui.TextAction(stringResource(R.string.journal_delete), RuwanoCoral) { confirmDelete = true }
        }
    }
}

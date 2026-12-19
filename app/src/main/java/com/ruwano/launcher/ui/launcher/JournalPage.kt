package com.ruwano.launcher.ui.launcher

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.JournalEntry
import com.ruwano.launcher.core.JournalTime
import com.ruwano.launcher.core.JournalVoiceName
import com.ruwano.launcher.core.Mood
import com.ruwano.launcher.data.JournalStore
import com.ruwano.launcher.data.JournalVoice
import com.ruwano.launcher.data.VoiceFocus
import com.ruwano.launcher.data.VoiceRecorder
import com.ruwano.launcher.data.voicePlayer
import com.ruwano.launcher.ui.MicIcon
import com.ruwano.launcher.ui.PauseIcon
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.StopIcon
import com.ruwano.launcher.ui.spokenWhenShown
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
    val day = when (JournalTime.daysAgo(atMs, System.currentTimeMillis())) {
        0 -> today
        1 -> yesterday
        else -> dateFormat.format(Date(atMs))
    }
    return stringResource(R.string.journal_meta_pair, day, timeFormat.format(Date(atMs)))
}

/** Private journal: newest first, tap an entry to edit it. Encrypted on the phone (JournalStore). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalPage(onBack: () -> Unit) {
    val context = LocalContext.current
    // Keeps the journal out of screenshots, Recents and screen sharing.
    com.ruwano.launcher.ui.pin.SecureWindow()
    LaunchedEffect(Unit) { JournalStore.loadAsync(context) }
    val journal by JournalStore.journal.collectAsStateWithLifecycle()
    val readable by JournalStore.readable.collectAsStateWithLifecycle()
    val loaded by JournalStore.loadedState.collectAsStateWithLifecycle()
    val damaged by JournalStore.damaged.collectAsStateWithLifecycle()
    val unsaved by JournalStore.unsaved.collectAsStateWithLifecycle()
    // -1 = list, 0 = new entry, otherwise the id being edited.
    var editing by rememberSaveable { androidx.compose.runtime.mutableLongStateOf(-1L) }
    // An editor brought back after Android closed Ruwano waits for the journal to be read: a journal that cannot be read
    // takes no new words or notes (they could only wait in memory), and a recording never races the leftover clean-up.
    if (editing >= 0 && loaded && readable) {
        val existing = journal.entries.firstOrNull { it.id == editing }
        // The id is chosen against the journal as it is when the save runs (after it was read), not the one shown:
        // a save made before the journal was read took id 1 and replaced the oldest entry.
        JournalEditor(existing, onDone = { editing = -1L }, onSave = { e ->
            val id = editing
            JournalStore.updateAsync(context) { j ->
                // An entry opened from the list is found by its id. A new one is found by the moment it was started,
                // never by the id it was given: that id was picked when the editor opened and could belong to an entry
                // not read yet, which a save then replaced. A second save of a new entry (a draft kept on leaving)
                // finds the first by the same moment and updates it.
                val old = if (id > 0) j.entries.firstOrNull { it.id == id } else j.entries.firstOrNull { it.atMs == e.atMs }
                // Nothing left (the only voice note removed, no words): the entry goes, as the confirm said.
                if (e.text.isBlank() && e.voice == null) {
                    if (old != null) j.delete(old.id) else j
                } else {
                    j.save(e.copy(id = old?.id ?: j.nextId(), atMs = old?.atMs ?: e.atMs))
                }
            }
        }, onDelete = { id ->
            JournalStore.updateAsync(context) { it.delete(id) }
        }, nextId = journal.nextId())
        return
    }
    val editLabel = stringResource(R.string.journal_edit)
    // Resolved once for the list, not in every row.
    val voiceNoteLabel = stringResource(R.string.journal_voice_note)
    // Shown on the side it was written on, as in the editor.
    val entryStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content)
    // System Back goes where the arrow goes; it fell through to the launcher's own Back and skipped this page's way out.
    BackHandler(onBack = onBack)
    PageFrameWithoutScroll(stringResource(R.string.journal_title), onBack) {
        // Read out when it appears: the save went wrong after the person had already left the editor.
        if (unsaved) com.ruwano.launcher.ui.StatusNote(stringResource(R.string.journal_not_saved_yet), RuwanoAmber, Modifier.spokenWhenShown())
        if (!readable) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.journal_unreadable), RuwanoAmber)
            // Only when reading again cannot help: the old journal is moved aside, never deleted.
            if (damaged) {
                var confirmNew by rememberSaveable { mutableStateOf(false) }
                if (confirmNew) {
                    Text(
                        stringResource(R.string.journal_start_new_confirm),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RuwanoLightGray,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.journal_start_new), {
                        JournalStore.startNewAsync(context)
                        confirmNew = false
                    }, Modifier.padding(top = 8.dp))
                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.journal_keep), RuwanoWhite) { confirmNew = false }
                } else {
                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.journal_start_new)) { confirmNew = true }
                }
            }
            return@PageFrameWithoutScroll
        }
        // Until the journal is read, an empty list is not "no entries yet", and a new entry could not know its place.
        if (!loaded) {
            // A read that takes more than a moment (the phone's key store waking up) shows that something is happening,
            // instead of a page with only its title. A quick one shows nothing, so the list does not flicker.
            var slow by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(LOADING_SHOWN_AFTER_MS)
                slow = true
            }
            if (slow) {
                val opening = stringResource(R.string.journal_loading)
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier
                        .padding(top = 32.dp)
                        .size(24.dp)
                        .align(androidx.compose.ui.Alignment.CenterHorizontally)
                        // TalkBack says what is loading, not only "in progress".
                        .semantics { contentDescription = opening },
                    color = RuwanoAccent,
                    strokeWidth = 2.dp,
                )
            }
            return@PageFrameWithoutScroll
        }
        // The page's one main action stays above the list: inside it, it scrolled away once the journal grew.
        com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.journal_new), { editing = 0L }, Modifier.padding(bottom = 8.dp))
        // The journal has no size limit (one entry a day is 365 a year), so entries are a lazy list: only the rows
        // on screen are composed.
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (journal.entries.isEmpty()) {
                item(contentType = "empty") {
                    androidx.compose.foundation.layout.Column {
                        Text(
                            stringResource(R.string.journal_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = RuwanoLightGray,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                        // What the journal is for and where it is kept, before the first entry (Pencil and Paper, empty states).
                        Text(
                            stringResource(R.string.journal_empty_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = RuwanoMuted,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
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
                            e.text.ifBlank { voiceNoteLabel },
                            style = entryStyle,
                            color = RuwanoWhite,
                            maxLines = 3,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        // Wraps at large text sizes instead of squeezing the date into a narrow column.
                        FlowRow(Modifier.padding(top = 4.dp)) {
                            // An entry with a voice note says so, and how long it is, before it is opened.
                            if (e.voice != null) {
                                Icon(
                                    MicIcon,
                                    // A note with no words already reads "Voice note" as its text: said once, not twice.
                                    contentDescription = if (e.text.isBlank()) null else voiceNoteLabel,
                                    tint = RuwanoMuted,
                                    modifier = Modifier.size(16.dp).align(androidx.compose.ui.Alignment.CenterVertically),
                                )
                                Text(
                                    " " + JournalTime.voiceLength(e.voiceMs) + "  ·  ",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RuwanoMuted,
                                )
                            }
                            val whenText = journalWhen(e.atMs)
                            Text(
                                e.mood?.let { stringResource(R.string.journal_meta_pair, whenText, moodText(it)) } ?: whenText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = RuwanoMuted,
                            )
                        }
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
    // The entry's voice note: its file name and length, and what was last saved, as for the words.
    var voice by rememberSaveable { mutableStateOf(existing?.voice) }
    var voiceMs by rememberSaveable { androidx.compose.runtime.mutableLongStateOf(existing?.voiceMs ?: 0L) }
    var savedVoice by rememberSaveable { mutableStateOf(existing?.voice) }
    // The note the entry had when it was opened: a missing one is old news, not a note lost now.
    val openedWith: String? = rememberSaveable { mutableStateOf(existing?.voice) }.value
    val context = LocalContext.current
    val recorder = remember { VoiceRecorder(context.applicationContext) }
    // When the recording running now started, on the clock that never jumps (elapsedRealtime); 0 when none is.
    var recordingSince by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    // True when the last recording could not be kept (the phone could not encrypt or write it): said, never silent.
    var notStored by remember { mutableStateOf(false) }
    // True when a call, another app taking the sound or the recorder itself ended the last recording: said under the
    // note, so a recording that stopped by itself is not a mystery when the person comes back.
    var stoppedEarly by rememberSaveable { mutableStateOf(false) }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    // Said by a toast when the editor is closing, closed or behind another app, where the words under Record cannot be
    // seen: a note is never lost in silence.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val unseen = { !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
    val sayLost = {
        android.widget.Toast.makeText(context.applicationContext, R.string.journal_voice_not_saved, android.widget.Toast.LENGTH_LONG).show()
    }
    // False once this editor is gone: a note that fails to store after that is said by a toast instead.
    val editorOpen = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    // A note whose storing failed after this editor was rebuilt (the phone turned): taken off the entry here too.
    val lost by JournalVoice.lost.collectAsStateWithLifecycle()
    LaunchedEffect(lost, voice) {
        val v = voice
        // Only a note recorded in this edit is taken off and said; the one the entry was opened with is left alone,
        // and its player says so if it is gone.
        if (v != null && (v in lost || JournalVoice.missing(context, v)) &&
            com.ruwano.launcher.core.JournalVoiceRules.missingIsNews(v, openedWith, lost)
        ) {
            voice = null
            voiceMs = 0L
            notStored = true
        }
    }
    // Stops a recording that is running and makes it the entry's note: stored encrypted on the journal's thread,
    // before any save that comes after it. A note that could not be stored is taken off the entry again, and the save
    // drops it too (JournalVoiceRules), so an entry never points to a sound that is not there. [closing] is true when
    // the editor is leaving the screen.
    val finishRecording: (Boolean) -> Unit = { closing ->
        if (recordingSince > 0L) {
            val length = (android.os.SystemClock.elapsedRealtime() - recordingSince).coerceIn(0L, JournalVoice.MAX_MS.toLong())
            recordingSince = 0L
            val name = JournalVoiceName.new()
            val app = context.applicationContext
            val kept = recorder.stop()
            when {
                kept && JournalVoice.take(app, name) -> {
                    notStored = false
                    voice = name
                    voiceMs = length
                    JournalStore.runInOrder {
                        if (!JournalVoice.store(app, name)) {
                            main.post {
                                // Only about the note the entry still has: one already replaced or deleted is no news.
                                if (voice == name && !deleted) {
                                    voice = null
                                    voiceMs = 0L
                                    notStored = true
                                    if (!editorOpen.get() || unseen()) sayLost()
                                }
                            }
                        }
                    }
                }
                // A real recording that could not be finished or moved: said, never lost in silence. A stray tap is not
                // news. The plain sound is never left behind.
                kept || length >= com.ruwano.launcher.core.JournalVoiceRules.STRAY_TAP_MS -> {
                    JournalVoice.recording(app).delete()
                    notStored = true
                    if (closing || unseen()) sayLost()
                }
            }
        }
    }
    // The screen stays on while recording: the screen going off would end the note, as leaving the page does.
    if (recordingSince > 0L) {
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.DisposableEffect(view) {
            val before = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = before }
        }
    }
    // Something new to save. Save is filled only then: an entry opened to read offers nothing to save.
    val hasContent = text.isNotBlank() || voice != null || recordingSince > 0L
    val changed = hasContent && (text != savedText || mood != savedMood || voice != savedVoice || recordingSince > 0L)
    // [closing] is true when the editor leaves for good (Back, Save, the page closing), false when Ruwano only goes to
    // the background: the words under Record still say a lost note when the person comes back.
    val keep by androidx.compose.runtime.rememberUpdatedState { closing: Boolean ->
        finishRecording(closing)
        val something = text.isNotBlank() || voice != null
        val unsaved = text != savedText || mood != savedMood || voice != savedVoice
        // A saved entry emptied on purpose (its only voice note removed, no words) is removed when the editor closes;
        // before, nothing was saved and the note the person removed was still there.
        val emptied = closing && !something && savedVoice != null
        if (!deleted && (something || emptied) && unsaved) {
            onSave(JournalEntry(id, startedAt, mood, text, voice, if (voice != null) voiceMs else 0L))
            savedText = text
            savedMood = mood
            savedVoice = voice
        }
    }
    val leave = {
        keep(true)
        onDone()
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { keep(false) }
    val activity = androidx.activity.compose.LocalActivity.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            // A rotation is not the editor closing: an entry emptied of its only voice note is not removed then.
            keep(activity?.isChangingConfigurations != true)
            editorOpen.set(false)
            recorder.release()
        }
    }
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
                    // A recording still running goes with the entry: never stored as a note nothing points to.
                    recorder.release()
                    recordingSince = 0L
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
            // Arabic and English in one entry: each paragraph follows its own first letters (owner's user test).
            textStyle = androidx.compose.material3.LocalTextStyle.current.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content),
            shape = androidx.compose.material3.MaterialTheme.shapes.small,
            colors = com.ruwano.launcher.ui.ruwanoFieldColors(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp).focusRequester(focus),
        )
        if (JournalStore.unsaved.collectAsStateWithLifecycle().value) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.journal_not_saved_yet), RuwanoAmber, Modifier.spokenWhenShown())
        }
        VoiceNote(
            voice = voice,
            voiceMs = voiceMs,
            recordingSince = recordingSince,
            notStored = notStored,
            stoppedEarly = stoppedEarly,
            onRecord = {
                // A call or another app taking the sound stops it as Stop does: what was said so far is kept.
                val interrupted: () -> Unit = {
                    val running = recordingSince > 0L
                    finishRecording(false)
                    if (running) stoppedEarly = true
                }
                if (recorder.start(onLimit = { finishRecording(false) }, onInterrupt = interrupted)) {
                    stoppedEarly = false
                    recordingSince = android.os.SystemClock.elapsedRealtime()
                    true
                } else {
                    false
                }
            },
            onStop = { finishRecording(false) },
            onRemove = {
                voice = null
                voiceMs = 0L
                stoppedEarly = false
            },
        )
        // Leaving keeps the words and the voice note, so Save is not a must; the note's privacy is said where it is made.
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

/**
 * The entry's voice note, under the words: a tonal "Record your voice" (Save stays the one filled button), then while
 * recording the time and Stop, then a player row with the note's length and a way to remove it. The microphone is
 * asked for only on the first tap of Record, never before.
 */
@Composable
private fun VoiceNote(
    voice: String?,
    voiceMs: Long,
    recordingSince: Long,
    notStored: Boolean,
    stoppedEarly: Boolean,
    onRecord: () -> Boolean,
    onStop: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var micOff by rememberSaveable { mutableStateOf(false) }
    // The message is shown only while the mic is still off: checked again each time Ruwano comes back (from App info).
    var micGranted by remember { mutableStateOf(true) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        micGranted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    // One ask at a time: a second launch while the dialog is up is answered "no" at once by Android, never a real no.
    var asking by remember { mutableStateOf(false) }
    // Whether Android offered an explanation before the last ask, and how many asks were refused on this page: a
    // dialog closed by a tap outside also reports "no explanation", so one such refusal alone never sends to App info.
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }
    // An answer that comes back at once means Android showed no dialog: it stopped asking long ago.
    var askedAt by rememberSaveable { androidx.compose.runtime.mutableLongStateOf(0L) }
    var refusals by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var failed by remember { mutableStateOf<Int?>(null) }
    val start = {
        failed = if (onRecord()) null else R.string.journal_record_failed
    }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        asking = false
        micGranted = granted
        if (granted) {
            micOff = false
            start()
        } else {
            // Android stops asking after the second refusal: from then on only App info can turn it on.
            refusals++
            val activity = context as? android.app.Activity
            micOff = activity != null &&
                com.ruwano.launcher.core.JournalVoiceRules.micStoppedAsking(
                    rationaleNow = androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        android.Manifest.permission.RECORD_AUDIO,
                    ),
                    rationaleBefore = rationaleBefore,
                    refusals = refusals,
                    answerMs = android.os.SystemClock.elapsedRealtime() - askedAt,
                )
        }
    }
    val record: () -> Unit = {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            start()
        } else if (!asking) {
            asking = true
            val activity = context as? android.app.Activity
            rationaleBefore = activity != null &&
                androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, android.Manifest.permission.RECORD_AUDIO)
            askedAt = android.os.SystemClock.elapsedRealtime()
            runCatching { ask.launch(android.Manifest.permission.RECORD_AUDIO) }.onFailure { asking = false }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        when {
            recordingSince > 0L -> {
                var now by remember { androidx.compose.runtime.mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
                LaunchedEffect(recordingSince) {
                    while (true) {
                        now = android.os.SystemClock.elapsedRealtime()
                        kotlinx.coroutines.delay(TICK_MS)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    com.ruwano.launcher.ui.StatusDot(RuwanoCoral, 10.dp)
                    Spacer(Modifier.size(10.dp))
                    Text(
                        stringResource(
                            R.string.journal_recording,
                            JournalTime.voiceLength(now - recordingSince),
                            JournalTime.voiceLength(JournalVoice.MAX_MS.toLong()),
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = RuwanoWhite,
                    )
                }
                com.ruwano.launcher.ui.TonalButton(stringResource(R.string.journal_stop), onStop, icon = StopIcon)
            }
            voice != null -> {
                VoicePlayerRow(voice, voiceMs)
                // Removing a note cannot be undone once the entry is saved, so it is asked first, as deleting an entry is.
                var confirmRemove by rememberSaveable(voice) { mutableStateOf(false) }
                if (confirmRemove) {
                    Text(
                        stringResource(R.string.journal_voice_remove_confirm),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RuwanoLightGray,
                    )
                    com.ruwano.launcher.ui.DangerButton(stringResource(R.string.journal_voice_remove), {
                        confirmRemove = false
                        onRemove()
                    })
                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.journal_keep), RuwanoWhite) { confirmRemove = false }
                } else {
                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.journal_voice_remove), RuwanoCoral) { confirmRemove = true }
                }
            }
            else -> com.ruwano.launcher.ui.TonalButton(stringResource(R.string.journal_record), record, icon = MicIcon)
        }
        if (stoppedEarly && voice != null && recordingSince == 0L) {
            Text(
                stringResource(R.string.journal_voice_stopped_early),
                style = MaterialTheme.typography.bodyMedium,
                color = RuwanoLightGray,
                modifier = Modifier.padding(top = 8.dp).spokenWhenShown(),
            )
        }
        if (micOff && !micGranted) {
            Text(
                stringResource(R.string.journal_mic_off),
                style = MaterialTheme.typography.bodyMedium,
                color = RuwanoLightGray,
                modifier = Modifier.padding(top = 8.dp).spokenWhenShown(),
            )
            com.ruwano.launcher.ui.TextAction(stringResource(R.string.help_battery_button)) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                }
            }
        }
        if (notStored && voice == null && recordingSince == 0L) {
            Text(
                stringResource(R.string.journal_voice_not_saved),
                style = MaterialTheme.typography.bodyMedium,
                color = RuwanoAmber,
                modifier = Modifier.padding(top = 8.dp).spokenWhenShown(),
            )
        }
        failed?.let {
            // These lines answer a tap (Record, Play): TalkBack reads them out when they appear.
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodyMedium,
                color = RuwanoAmber,
                modifier = Modifier.padding(top = 8.dp).spokenWhenShown(),
            )
        }
    }
}

/** Play and pause one note, with where it is: "0:12 / 1:05". The sound is decrypted on the journal's thread. */
@Composable
private fun VoicePlayerRow(voice: String, voiceMs: Long) {
    val context = LocalContext.current
    var player by remember(voice) { mutableStateOf<android.media.MediaPlayer?>(null) }
    var playing by remember(voice) { mutableStateOf(false) }
    var position by remember(voice) { androidx.compose.runtime.mutableLongStateOf(0L) }
    var failed by remember(voice) { mutableStateOf(false) }
    // A note is decrypted on the journal's thread: while that runs, more taps wait, and a player made after the row
    // left the screen is released, never started.
    var loading by remember(voice) { mutableStateOf(false) }
    val alive = remember(voice) { java.util.concurrent.atomic.AtomicBoolean(true) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // Other sound pauses while the note plays; a call or another player pauses the note.
    val sound = remember(voice) {
        VoiceFocus(context.applicationContext) {
            player?.takeIf { it.isPlaying }?.pause()
            playing = false
        }
    }
    androidx.compose.runtime.DisposableEffect(voice) {
        onDispose {
            alive.set(false)
            player?.release()
            player = null
            sound.give()
        }
    }
    // Leaving the app pauses the note instead of playing on behind another app.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        player?.takeIf { it.isPlaying }?.pause()
        playing = false
        sound.give()
    }
    LaunchedEffect(playing) {
        while (playing) {
            position = player?.currentPosition?.toLong() ?: 0L
            kotlinx.coroutines.delay(TICK_MS)
        }
    }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val toggle = {
        val p = player
        when {
            p != null && playing -> {
                p.pause()
                playing = false
                sound.give()
            }
            p != null -> {
                sound.take()
                p.start()
                playing = true
            }
            loading -> Unit
            else -> {
                loading = true
                val app = context.applicationContext
                JournalStore.runInOrder {
                    val bytes = JournalVoice.read(app, voice)
                    main.post {
                        if (!alive.get()) return@post
                        loading = false
                        val made = bytes?.let {
                            voicePlayer(
                                it,
                                onEnd = {
                                    playing = false
                                    position = 0L
                                    sound.give()
                                },
                                onError = {
                                    // A player that failed cannot start again: let go of it and say so. A next tap
                                    // reads the note afresh.
                                    main.post {
                                        if (!alive.get()) return@post
                                        player?.release()
                                        player = null
                                        playing = false
                                        position = 0L
                                        failed = true
                                        sound.give()
                                    }
                                },
                            )
                        }
                        failed = made == null
                        player = made
                        // Ruwano left the screen while the note was read: ready to play, not playing behind another app.
                        if (made != null && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                            sound.take()
                            made.start()
                            playing = true
                        }
                    }
                }
            }
        }
    }
    val playLabel = stringResource(if (playing) R.string.journal_pause else R.string.journal_play)
    val total = JournalTime.voiceLength(voiceMs)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(com.ruwano.launcher.ui.RuwanoButtonShape)
            .background(com.ruwano.launcher.ui.RuwanoSurface)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = playLabel, onClick = toggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        // A round play mark in a violet tint: reads as "press to hear" without a second full violet fill beside Save.
        Box(
            Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(com.ruwano.launcher.ui.RuwanoBrand.copy(alpha = 0.24f)),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Icon(
                if (playing) PauseIcon else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = RuwanoAccent,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.journal_voice_note), style = MaterialTheme.typography.bodyLarge, color = RuwanoWhite)
            Text(
                if (playing || position > 0L) JournalTime.voiceLength(position) + " / " + total else total,
                style = MaterialTheme.typography.bodyMedium,
                color = RuwanoMuted,
            )
        }
    }
    if (failed) {
        Text(
            stringResource(R.string.journal_voice_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoAmber,
            modifier = Modifier.padding(top = 8.dp).spokenWhenShown(),
        )
    }
}

private const val TICK_MS = 250L

/** The journal page shows its loading mark only when reading the journal takes longer than this. */
private const val LOADING_SHOWN_AFTER_MS = 300L

package com.ruwano.launcher.ui.protection

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.DurationParts
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.ProtectionSummary
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.core.SummaryFacts
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoSpace24
import com.ruwano.launcher.ui.RuwanoSpace8
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.StatusKind

/**
 * A row in a card that opens a page: its name, and under it how it is now or what it holds (P-07). [ok]: the words are a
 * state that was checked, and get its mark. [summary] null: nothing to say yet, the name stands alone.
 */
@Composable
internal fun PageRow(title: String, summary: String?, ok: Boolean? = null, state: Boolean = false, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpen)
            // The card's row inset, like every MenuRow and SwitchRow: at 20dp its words stood 2dp off theirs.
            .padding(horizontal = com.ruwano.launcher.ui.LocalRowInset.current, vertical = RuwanoSpace12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RuwanoTextPrimary)
            // A state is drawn as everywhere else, its mark on the first line of the words.
            if (summary != null && state) {
                com.ruwano.launcher.ui.StatusNote(summary, com.ruwano.launcher.ui.statusOf(ok), style = MaterialTheme.typography.bodySmall)
            } else if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = RuwanoTextSecondary)
            }
        }
        com.ruwano.launcher.ui.RowChevron()
    }
}

/** The guardian's two pages: which apps show, and what happened to protection while they were away. */
@Composable
internal fun GuardianRows(actions: ProtectionActions) {
    // Since the guardian last opened it: how many new lines, and how many need a look (benchmark, 2026-12-14).
    val context = LocalContext.current
    LaunchedEffect(Unit) { com.ruwano.launcher.data.ActivityStore.load(context) }
    val events by com.ruwano.launcher.data.ActivityStore.events.collectAsStateWithLifecycle()
    val unseen by com.ruwano.launcher.data.ActivityStore.unseen.collectAsStateWithLifecycle()
    val since = com.ruwano.launcher.core.ActivityLog.sinceLastLook(events.orEmpty(), unseen)
    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = RuwanoSpace12)) {
        PageRow(stringResource(R.string.protection_approved), stringResource(R.string.protection_approved_hint), onOpen = actions.onApproved)
        com.ruwano.launcher.ui.CardDivider()
        PageRow(
            stringResource(R.string.activity_title),
            activitySinceText(since) ?: stringResource(R.string.activity_row_hint),
            ok = false,
            state = since.needsLook > 0,
            onOpen = actions.onActivity,
        )
    }
}

@Composable
internal fun FilterRow(hasApps: Boolean, onOpen: () -> Unit) {
    val state = filterState()
    // Running with no app to work in filters nothing: never green.
    val empty = state.ok == true && !hasApps
    PageRow(
        stringResource(R.string.dns_filter_title),
        if (empty) stringResource(R.string.filter_apps_none) else state.words,
        ok = if (empty) false else state.ok,
        state = true,
        onOpen = onOpen,
    )
}

/** Closed apps and links. Links chosen to be closed are closed by Settings guard: without it, this says that they are open. */
@Composable
internal fun ClosedRow(facts: SummaryFacts, onOpen: () -> Unit) {
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val apps by com.ruwano.launcher.data.AppCatalog.apps.collectAsStateWithLifecycle()
    // False only after a check: right after a start the guard may still be connecting.
    val open = (!facts.guardEnabled || facts.guardWorks == false) && apps.any { it.packageName in prefs.linksClosedIn }
    PageRow(
        stringResource(R.string.closed_group),
        stringResource(if (open) R.string.closed_group_links_open else R.string.closed_group_hint),
        ok = false,
        state = open,
        onOpen = onOpen,
    )
}

/** Settings guard and App guard together: a fault first, then what works. */
@Composable
internal fun StrongRow(facts: SummaryFacts, onOpen: () -> Unit) {
    val works = ProtectionSummary.strongParts(facts)
    val fault = ProtectionSummary.strongFault(facts)
    // Right after a start the guard may still be connecting: neither working nor off.
    val asking = ProtectionSummary.Part.SettingsGuard in ProtectionSummary.unchecked(facts)
    PageRow(
        stringResource(R.string.strong_title),
        when {
            fault -> stringResource(R.string.summary_look)
            works.isEmpty() && asking -> stringResource(R.string.dns_filter_unchecked)
            works.isEmpty() -> stringResource(R.string.strong_off)
            else -> stringResource(R.string.summary_on, partNames(works))
        },
        ok = if (fault) false else if (works.isEmpty()) null else true,
        state = true,
        onOpen = onOpen,
    )
}

@Composable
internal fun BedtimeRow(onOpen: () -> Unit) {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val plan = prefs.bedtime
    PageRow(
        stringResource(R.string.bedtime_title),
        if (plan.on) {
            stringResource(R.string.bedtime_row_on, timeText(context, plan.startMin), timeText(context, plan.endMin))
        } else {
            stringResource(R.string.strong_off)
        },
        onOpen = onOpen,
    )
}

@Composable
internal fun NoteRow(onOpen: () -> Unit) {
    com.ruwano.launcher.data.NoteStore.init(LocalContext.current)
    val note by com.ruwano.launcher.data.NoteStore.note.collectAsStateWithLifecycle()
    val written = !note?.text.isNullOrEmpty()
    PageRow(stringResource(R.string.note_section), stringResource(if (written) R.string.note_row_on else R.string.note_row_off), onOpen = onOpen)
}

@Composable
internal fun LocksRow(onOpen: () -> Unit) {
    val context = LocalContext.current
    val count = listOf(com.ruwano.launcher.ui.launcher.JournalLock.on(context), com.ruwano.launcher.ui.launcher.CounterLock.on(context)).count { it }
    val words = when (count) {
        0 -> R.string.locks_none
        1 -> R.string.locks_one
        else -> R.string.locks_both
    }
    PageRow(stringResource(R.string.protection_group_journal), stringResource(words), onOpen = onOpen)
}

@Composable
internal fun ChecksRow(guard: UninstallGuard, onOpen: () -> Unit) {
    val look = rememberPhoneChecks(guard).needLook
    PageRow(
        stringResource(R.string.status_title),
        if (look == 0) {
            stringResource(R.string.status_all_ok)
        } else {
            androidx.compose.ui.res.pluralStringResource(R.plurals.activity_needs_look, look, look)
        },
        ok = look == 0,
        state = true,
        onOpen = onOpen,
    )
}

/** Its name says what is behind it: turning protection off is found from the first page. */
internal fun modeRowTitle(mode: Mode?): Int = if (mode == Mode.Test) R.string.mode_row_test else R.string.mode_row_guardian

@Composable
internal fun ModeRow(mode: Mode?, onOpen: () -> Unit) = PageRow(
    stringResource(modeRowTitle(mode)),
    stringResource(if (mode == Mode.Test) R.string.mode_row_test_now else R.string.mode_row_guardian_now),
    onOpen = onOpen,
)

/** Who can loosen protection, how to make that someone else, and turning it all off. */
@Composable
internal fun ModePage(ui: ProtectionUi, actions: ProtectionActions, onTurnOff: () -> Unit) {
    ModeCard(ui, actions)
    if (ui.mode == Mode.Test) MakeItReal(ui, actions)
    if (ui.removal == RemovalStatus.NotStarted) {
        Spacer(Modifier.height(RuwanoSpace24))
        // The button says what it does in this mode: at once in the trial, otherwise after the wait set at setup.
        val label = if (ui.mode == Mode.Test) {
            stringResource(R.string.protection_turn_off)
        } else {
            stringResource(R.string.protection_turn_off_after, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(ui.delayMs)))
        }
        ActionButton(label, enabled = !ui.saving, danger = true, onClick = onTurnOff)
    }
    if (ui.saveFailed) {
        Spacer(Modifier.height(RuwanoSpace12))
        SaveFailedNote()
    }
}

/**
 * The mode and what it means, at the top of its page: its name, then who can turn protection down and how. A PIN
 * exists only when protecting a child, so the PIN's button lives here too (owner's review: "where is the PIN?").
 */
@Composable
private fun ModeCard(ui: ProtectionUi, actions: ProtectionActions) {
    val (name, meaning) = when (ui.mode) {
        Mode.Guardian -> R.string.protection_mode_guardian to R.string.limits_short
        else -> R.string.protection_mode_test to R.string.test_mode_note
    }
    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
        com.ruwano.launcher.ui.CardTitle(stringResource(name))
        if (ui.mode == Mode.Test) {
            com.ruwano.launcher.ui.StatusNote(stringResource(meaning), StatusKind.Warning)
        } else {
            Text(stringResource(meaning), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
        }
        if (ui.mode == Mode.Guardian) {
            Spacer(Modifier.height(RuwanoSpace8))
            ActionButton(stringResource(R.string.protection_change_pin), enabled = !ui.saving, onClick = actions.onChangePin)
        }
    }
}

/**
 * MD-02: the way out of Test mode: a PIN that someone else holds. Stricter, so instant.
 */
@Composable
private fun MakeItReal(ui: ProtectionUi, actions: ProtectionActions) {
    com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.test_make_real))
    Text(stringResource(R.string.test_make_real_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
    Spacer(Modifier.height(RuwanoSpace8))
    ActionButton(stringResource(R.string.test_make_real_pin), enabled = !ui.saving, primary = true, onClick = actions.onSwitchToGuardian)
}

/** The journal's own lock lives with the other protections, so the person decides there who can open it. */
@Composable
internal fun LocksSection() {
    val context = LocalContext.current
    var locked by remember { mutableStateOf(com.ruwano.launcher.ui.launcher.JournalLock.on(context)) }
    // Turning the lock off asks for the phone's lock, like the counter's: otherwise anyone holding the phone could.
    val guarded = com.ruwano.launcher.ui.launcher.rememberPhoneLockGate(stringResource(R.string.journal_lock_off_title)) {
        com.ruwano.launcher.ui.launcher.JournalLock.on(it)
    }
    com.ruwano.launcher.ui.RuwanoCard {
        com.ruwano.launcher.ui.SwitchRow(
            label = stringResource(R.string.journal_lock),
            checked = locked,
            onCheckedChange = { on ->
                val apply = {
                    com.ruwano.launcher.ui.launcher.JournalLock.set(context, on)
                    locked = on
                }
                if (on) apply() else guarded(apply)
            },
            hint = stringResource(if (locked) R.string.journal_lock_hint_on else R.string.journal_lock_hint_off),
        )
        com.ruwano.launcher.ui.CardDivider()
        CounterLockRow()
    }
}

/** The day counter's lock. Turning it off asks for the phone's lock too, or anyone could turn it off first. */
@Composable
private fun CounterLockRow() {
    val context = LocalContext.current
    var locked by remember { mutableStateOf(com.ruwano.launcher.ui.launcher.CounterLock.on(context)) }
    val guarded = com.ruwano.launcher.ui.launcher.rememberPhoneLockGate(stringResource(R.string.counter_lock_title)) {
        com.ruwano.launcher.ui.launcher.CounterLock.on(it)
    }
    com.ruwano.launcher.ui.SwitchRow(
        label = stringResource(R.string.counter_lock),
        checked = locked,
        onCheckedChange = { on ->
            val apply = {
                com.ruwano.launcher.ui.launcher.CounterLock.set(context, on)
                locked = on
            }
            if (on) apply() else guarded(apply)
        },
        hint = stringResource(if (locked) R.string.counter_lock_hint_on else R.string.counter_lock_hint_off),
    )
}

/** "3 new since you last looked. 1 needs a look", or null when nothing is new. */
@Composable
internal fun activitySinceText(since: com.ruwano.launcher.core.SinceLastLook): String? {
    if (since.total == 0) return null
    val new = androidx.compose.ui.res.pluralStringResource(R.plurals.activity_new, since.total, since.total)
    if (since.needsLook == 0) return new
    return new + ". " + androidx.compose.ui.res.pluralStringResource(R.plurals.activity_needs_look, since.needsLook, since.needsLook)
}

package com.ruwano.launcher.ui.protection

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.CustomBlocks
import com.ruwano.launcher.core.DurationParts
import com.ruwano.launcher.core.RemainingTime
import com.ruwano.launcher.core.SitePack
import com.ruwano.launcher.data.CustomBlocksStore
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurface
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.SwitchRow
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.quantityString
import com.ruwano.launcher.ui.spokenWhenShown

/**
 * "Your list": site groups, in-app browser tabs, and the person's own sites and words. Reached from the
 * Protection page, which is behind the PIN in Guardian mode. In Self-lock mode a removal waits a day.
 */
@Composable
fun ClosedListPage(guardian: Boolean, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val blocks by CustomBlocksStore.blocks.collectAsStateWithLifecycle()
    // Ticks, so a waiting removal counts down and disappears while the page is open.
    val now by androidx.compose.runtime.produceState(com.ruwano.launcher.data.WaitClock.now(context), blocks) {
        while (true) {
            value = com.ruwano.launcher.data.WaitClock.now(context)
            kotlinx.coroutines.delay(30_000)
        }
    }
    Column(
        Modifier.fillMaxSize().background(RuwanoBlack).safeDrawingPadding().imePadding().pageBody(top = false),
    ) {
        // The arrow stays, the title scrolls away with the list (PageFrame): a fixed title cut rows off in mid-line.
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        val scrolled by remember {
            androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
        }
        com.ruwano.launcher.ui.PageBackBar(onBack, scrolled)
        // Own sites and words can reach CustomBlocks.MAX_ENTRIES (500), so the page is a lazy list: only the
        // rows on screen are composed. Sorted once per change of the list, not on every recomposition.
        val sites = remember(blocks) { blocks.siteKeys() }
        val words = remember(blocks) { blocks.wordKeys() }
        // One composable per item: an item lays its children on top of each other, not in a column.
        LazyColumn(Modifier.weight(1f), state = listState) {
            item { com.ruwano.launcher.ui.PageTitle(stringResource(R.string.list_title)) }
            item {
                Text(
                    stringResource(if (guardian) R.string.list_hint_guardian else R.string.list_hint_self),
                    fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoLightGray,
                )
            }
            item { Text(stringResource(R.string.list_needs_filter), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted) }

            item { Group(stringResource(R.string.list_group_packs)) }
            item { Text(stringResource(R.string.list_packs_hint), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted) }
            items(SitePack.entries, key = { it.name }, contentType = { "pack" }) { p ->
                val (label, hint) = when (p) {
                    SitePack.Ai -> R.string.pack_ai to R.plurals.pack_ai_hint
                    SitePack.Social -> R.string.pack_social to R.plurals.pack_social_hint
                }
                // The line says what the list holds, with the number of names taken from the list itself (a
                // plural: Arabic says the noun differently for 3-10, 11-99 and 100 names).
                ToggleRow(stringResource(label), blocks, CustomBlocks.packKey(p), now, context, quantityString(hint, p.domains.size.toLong()))
            }

            item { Group(stringResource(R.string.list_group_check)) }
            item {
                ToggleRow(
                    stringResource(R.string.list_check), blocks, CustomBlocks.ONLINE_CHECK, now, context,
                    stringResource(R.string.list_check_hint),
                )
            }

            item { Group(stringResource(R.string.list_group_tabs)) }
            item {
                ToggleRow(stringResource(R.string.list_tabs), blocks, CustomBlocks.TABS, now, context, stringResource(R.string.list_tabs_hint))
            }

            item { Group(stringResource(R.string.list_group_sites)) }
            item {
                AddField(stringResource(R.string.list_site_hint), CustomBlocks::cleanSite, KeyboardType.Uri) {
                    CustomBlocksStore.add(CustomBlocks.siteKey(it))
                }
            }
            items(sites, key = { it }, contentType = { "entry" }) { key ->
                EntryRow(CustomBlocks.entryOf(key), blocks.removingAt(key), now, onKeep = { CustomBlocksStore.add(key) }) {
                    CustomBlocksStore.remove(context, key)
                }
            }

            item { Group(stringResource(R.string.list_group_words)) }
            item { Text(stringResource(R.string.list_words_hint), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted) }
            item {
                AddField(stringResource(R.string.list_word_hint), CustomBlocks::cleanWord, KeyboardType.Ascii) {
                    CustomBlocksStore.add(CustomBlocks.wordKey(it))
                }
            }
            items(words, key = { it }, contentType = { "entry" }) { key ->
                EntryRow(CustomBlocks.entryOf(key), blocks.removingAt(key), now, onKeep = { CustomBlocksStore.add(key) }) {
                    CustomBlocksStore.remove(context, key)
                }
            }
            // Room under the last row, so it is never cut by the edge of the screen (user test 3, item 6).
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun Group(text: String) {
    // Section heading: the same small label as Settings' sections, and a heading for TalkBack's heading navigation.
    // The 22sp Title role was nearly the size of the switch names under it, so the page had no clear levels
    // (phone test of the Nocturne build).
    com.ruwano.launcher.ui.SectionHeader(text)
}

@Composable
private fun RemovingText(at: Long, now: Long) {
    val t = RemainingTime.of((at - now).coerceAtLeast(0))
    Text(
        stringResource(R.string.list_removing, com.ruwano.launcher.ui.durationText(DurationParts.hoursMinutes(t))),
        fontSize = 13.sp,
        color = RuwanoAmber,
    )
}

@Composable
private fun ToggleRow(
    label: String,
    blocks: CustomBlocks,
    key: String,
    now: Long,
    context: android.content.Context,
    hint: String? = null,
) {
    val on = blocks.active(key, now)
    val removing = blocks.removingAt(key)
    SwitchRow(
        label = label,
        // A pending removal still closes: the switch shows it as on, and turning it on again cancels the wait.
        checked = on && removing == null,
        onCheckedChange = { want -> if (want) CustomBlocksStore.add(key) else CustomBlocksStore.remove(context, key) },
        hint = hint,
    ) {
        if (removing != null) RemovingText(removing, now)
    }
}

@Composable
private fun AddField(placeholder: String, clean: (String) -> String?, keyboard: KeyboardType, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    fun add() {
        val v = clean(text)
        if (v == null) bad = true else { onAdd(v); text = "" }
    }
    // One root, so the error line sits under the field inside a lazy list item.
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = text,
                onValueChange = { text = it; bad = false },
                placeholder = { Text(placeholder) },
                singleLine = true,
                isError = bad,
                // A site name or a Latin word: no autocorrect, and the keyboard's action key adds it, as the button does.
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                // The input shape of DESIGN.md, without the underline: the same field as the app list's search.
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = com.ruwano.launcher.ui.RuwanoSurfaceHigh,
                    unfocusedContainerColor = RuwanoSurface,
                    errorContainerColor = RuwanoSurface,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    errorIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    cursorColor = RuwanoAccent,
                ),
                modifier = Modifier.weight(1f),
            )
            com.ruwano.launcher.ui.TonalButton(
                stringResource(R.string.list_add),
                onClick = { add() },
                modifier = Modifier
                    .padding(start = 8.dp)
                    .widthIn(min = 88.dp)
                    .width(IntrinsicSize.Max),
                compact = true,
            )
        }
        if (bad) {
            // An Arabic word typed on an Arabic keyboard gets the reason, not only "cannot use".
            val why = if (CustomBlocks.hasNonLatinLetters(text)) R.string.list_bad_entry_latin else R.string.list_bad_entry
            Text(stringResource(why), fontSize = 14.sp, color = RuwanoAmber, modifier = Modifier.spokenWhenShown())
        }
    }
}

@Composable
private fun EntryRow(text: String, removingAt: Long?, now: Long, onKeep: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, fontSize = 17.sp, color = RuwanoWhite)
            if (removingAt != null) RemovingText(removingAt, now)
        }
        if (removingAt == null) {
            // TalkBack names the entry: a list read as "Remove, Remove, Remove" did not say which one goes.
            val label = stringResource(R.string.a11y_action_for, stringResource(R.string.list_remove), text)
            TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label }) {
                Text(stringResource(R.string.list_remove), color = RuwanoLightGray)
            }
        } else {
            // X-01, X-02: a waiting removal can always be called off, at once and without the PIN; it keeps the entry.
            val label = stringResource(R.string.a11y_action_for, stringResource(R.string.cancel), text)
            TextButton(onClick = onKeep, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label }) {
                Text(stringResource(R.string.cancel), color = com.ruwano.launcher.ui.RuwanoAccent)
            }
        }
    }
}

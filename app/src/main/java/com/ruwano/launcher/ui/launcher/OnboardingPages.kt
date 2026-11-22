package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.ruwanoAccentButtonColors

/** Finding P6: the title follows the real state, every line says on or off, and Continue ends the page. */
@Composable
fun ReadyPage(items: List<ReadyItem>, extra: (@Composable () -> Unit)? = null, onDone: () -> Unit) {
    val allOk = items.all { it.ok || it.optional }
    Column(Modifier.fillMaxSize().pageBody()) {
        com.ruwano.launcher.ui.PageHeader(stringResource(if (allOk) R.string.ready_title else R.string.ready_title_todo), onDone)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.ready_hint), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoMuted)
            Spacer(Modifier.height(16.dp))
            items.forEach { item ->
                val color = when {
                    item.ok -> RuwanoAccent
                    item.optional -> RuwanoLightGray
                    else -> RuwanoAmber
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The mark is visual only; the label already says on or off for TalkBack.
                    // One fixed-width status column, so every label starts at the same x (P11).
                    Text(
                        if (item.ok) "✓" else "!",
                        fontSize = 18.sp,
                        color = color,
                        modifier = Modifier.width(28.dp).clearAndSetSemantics {},
                    )
                    Text(
                        if (item.ok) item.okText else item.offText,
                        fontSize = 17.sp,
                        lineHeight = 23.sp,
                        color = if (item.ok) RuwanoWhite else color,
                        modifier = Modifier.weight(1f),
                    )
                    if (!item.ok && item.fix != null) {
                        Spacer(Modifier.width(8.dp))
                        val fixLabel = stringResource(R.string.a11y_action_for, stringResource(item.fixLabel), item.offText)
                        OutlinedButton(
                            onClick = item.fix,
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = fixLabel },
                        ) {
                            Text(stringResource(item.fixLabel), color = RuwanoWhite)
                        }
                    }
                }
            }
            extra?.invoke()
        }
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp),
            colors = ruwanoAccentButtonColors(),
        ) { Text(stringResource(R.string.ready_continue)) }
    }
}

/** Brief 7.5 step 10: coach marks, one at a time, over the real home screen. */
@Composable
fun TutorialDialog(step: Int, onNext: () -> Unit, onSkip: () -> Unit, guardian: Boolean = false) {
    // The child's menu has favorites only: the third tip must not promise pause, hide and info.
    val texts = listOf(R.string.tutorial_1, R.string.tutorial_2, if (guardian) R.string.tutorial_3_guardian else R.string.tutorial_3)
    val shown = step.coerceIn(0, texts.lastIndex)
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(stringResource(R.string.tutorial_title, shown + 1, texts.size)) },
        text = { Text(stringResource(texts[shown])) },
        confirmButton = {
            TextButton(onClick = onNext) {
                Text(stringResource(if (step == texts.lastIndex) R.string.ready_done else R.string.setup_next))
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text(stringResource(R.string.tutorial_skip)) }
        },
    )
}

/**
 * One line of the Ready screen. [ok] is the observed state (never assumed). [optional] lines do not hold the
 * screen back from "All set" and use a neutral color when off.
 */
class ReadyItem(
    val okText: String,
    val offText: String,
    val ok: Boolean,
    val fix: (() -> Unit)?,
    val optional: Boolean = false,
    val fixLabel: Int = R.string.ready_fix,
)

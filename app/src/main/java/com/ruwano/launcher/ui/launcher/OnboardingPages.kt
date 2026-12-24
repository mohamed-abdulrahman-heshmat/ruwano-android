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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R
import com.ruwano.launcher.ui.CardDivider
import com.ruwano.launcher.ui.LocalRowInset
import com.ruwano.launcher.ui.PrimaryButton
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoGood
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.ruwanoAccentButtonColors

/** Finding P6: the title follows the real state, every line says on or off, and Continue ends the page. */
@Composable
fun ReadyPage(
    items: List<ReadyItem>,
    extra: (@Composable () -> Unit)? = null,
    /** True while the page is on screen, false once it is gone. */
    onShown: (Boolean) -> Unit = {},
    /** The page was left for good (Continue, Back or Home), not only turned with the phone. */
    onLeft: () -> Unit = {},
    /** False while a required step is not done: Continue waits for it. */
    canContinue: Boolean = true,
    onDone: () -> Unit,
) {
    val activity = androidx.activity.compose.LocalActivity.current
    val canLeave by androidx.compose.runtime.rememberUpdatedState(canContinue)
    // The effect lives as long as the page: it calls the callbacks of the latest composition, not of the first one.
    val shown by androidx.compose.runtime.rememberUpdatedState(onShown)
    val left by androidx.compose.runtime.rememberUpdatedState(onLeft)
    androidx.compose.runtime.DisposableEffect(Unit) {
        shown(true)
        onDispose {
            shown(false)
            // It shows once: left by Home it came back after every restart, with its steps still trusted. A required
            // step not done yet keeps it: it comes back until the step is done.
            if (activity?.isChangingConfigurations != true && canLeave) left()
        }
    }
    // A required step not done: Back does not leave the page either (the global Back moved to Home).
    androidx.activity.compose.BackHandler(enabled = !canContinue) {}
    // Any stopped line, an optional one too, makes it "Almost ready": "All set" must not sit above a stopped line.
    val allOk = items.all { it.ok }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().pageBody(top = false)) {
        val title = stringResource(if (allOk) R.string.ready_title else R.string.ready_title_todo)
        // A required step not done: the arrow is drawn disabled, as Back does nothing either (DESIGN.md, Affordance:
        // what cannot be tapped must not look tappable). The amber line under the steps says why.
        com.ruwano.launcher.ui.PageBackBar(
            { if (canContinue) onDone() },
            title,
            com.ruwano.launcher.ui.titleScrolledAway(scroll),
            enabled = canContinue,
        )
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            com.ruwano.launcher.ui.PageTitle(title)
            // Body text, not a faded footnote: it says where the rest of protection is (owner's UX review).
            Text(stringResource(R.string.ready_hint), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
            Spacer(Modifier.height(20.dp))
            RuwanoCard {
                items.forEachIndexed { index, item ->
                    if (index > 0) CardDivider()
                    ReadyRow(item)
                }
            }
            extra?.invoke()
        }
        PrimaryButton(stringResource(R.string.ready_continue), onDone, Modifier.padding(top = 12.dp), enabled = canContinue)
    }
}

@Composable
private fun ReadyRow(item: ReadyItem) {
    val color = when {
        item.ok -> RuwanoGood
        item.optional -> RuwanoMuted
        else -> RuwanoAmber
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = LocalRowInset.current, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The mark is visual only; the label already says on or off for TalkBack.
        com.ruwano.launcher.ui.StatusMark(item.ok, color)
        Spacer(Modifier.width(14.dp))
        Text(
            if (item.ok) item.okText else item.offText,
            style = MaterialTheme.typography.bodyLarge,
            color = if (item.ok) RuwanoWhite else RuwanoLightGray,
            modifier = Modifier.weight(1f),
        )
        if (!item.ok && item.fix != null) {
            Spacer(Modifier.width(10.dp))
            val fixLabel = stringResource(R.string.a11y_action_for, stringResource(item.fixLabel), item.offText)
            Button(
                shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                onClick = item.fix,
                // "Continue" is the screen's one violet button: an optional line's fix is secondary.
                colors = if (item.optional) com.ruwano.launcher.ui.ruwanoTonalButtonColors() else ruwanoAccentButtonColors(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                modifier = Modifier.heightIn(min = 40.dp).semantics { contentDescription = fixLabel },
            ) {
                Text(stringResource(item.fixLabel), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Brief 7.5 step 10: coach marks, one at a time, over the real home screen. */
@Composable
fun TutorialDialog(step: Int, onNext: () -> Unit, onSkip: () -> Unit, guardian: Boolean = false) {
    // The child's menu has favorites only: the third tip must not promise pause, hide and info.
    val texts = listOf(R.string.tutorial_1, R.string.tutorial_2, if (guardian) R.string.tutorial_3_guardian else R.string.tutorial_3)
    val names = listOf(R.string.tutorial_name_1, R.string.tutorial_name_2, R.string.tutorial_name_3)
    val shown = step.coerceIn(0, texts.lastIndex)
    // Next is the way on, Skip the way out: they no longer look the same (phone test of the Nocturne build).
    com.ruwano.launcher.ui.DecisionDialog(
        // The tip's subject as the title, the count after it: "Step 2 of 3" alone said nothing (owner's UX review).
        title = stringResource(R.string.tutorial_title, shown + 1, texts.size, stringResource(names[shown])),
        confirmLabel = stringResource(if (step == texts.lastIndex) R.string.ready_done else R.string.setup_next),
        onConfirm = onNext,
        dismissLabel = stringResource(R.string.tutorial_skip),
        onDismiss = onSkip,
    ) { com.ruwano.launcher.ui.DialogText(stringResource(texts[shown])) }
}

/**
 * One line of the Ready screen. [ok] is the observed state (never assumed). An [optional] line uses a neutral color when
 * off; like every stopped line it makes the title "Almost ready".
 */
class ReadyItem(
    val okText: String,
    val offText: String,
    val ok: Boolean,
    val fix: (() -> Unit)?,
    val optional: Boolean = false,
    val fixLabel: Int = R.string.ready_fix,
)

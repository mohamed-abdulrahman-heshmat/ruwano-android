package com.ruwano.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Breathing
import kotlinx.coroutines.delay

/** One minute of slow breathing, in words only (DESIGN.md: text, no art). Stop any time. */
@Composable
fun BreathingDialog(onDismiss: () -> Unit) {
    // Saved, so turning the phone mid-breath carries on instead of starting over (council review).
    var second by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (second < Breathing.TOTAL_SECONDS) {
            delay(1000)
            second++
        }
    }
    val step = Breathing.at(second)
    // A minute with no touch: without this, a phone set to turn off after 30 seconds goes dark mid-breath.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val before = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = before }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        // Only Stop ends it: a stray touch beside the card must not cut the minute short. Back still closes it.
        properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false),
        containerColor = RuwanoSurface,
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (step == null) R.string.breathe_done else R.string.breathe_stop), color = RuwanoAccent)
            }
        },
        // The title is a quiet label; the changing instruction below is what the eye follows.
        title = { Text(stringResource(R.string.breathe_title), style = MaterialTheme.typography.titleMedium, color = RuwanoLightGray) },
        text = {
            // Scrolls at a large font or in landscape, like every other dialog: there the 150dp circle and the words
            // can be taller than the dialog, and the hint under them would be cut off.
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // A circle that grows while breathing in, stays while holding and shrinks while breathing out, over
                // each phase's own length. Visual only: the words below say the same.
                val phase = step?.phase
                val scale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (phase == Breathing.Phase.In || phase == Breathing.Phase.Hold) 1f else 0.55f,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = (phase?.seconds ?: 1) * 1000,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                    label = "breath",
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.Box(
                    Modifier.size(150.dp).clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .size(150.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(CircleShape)
                            .background(RuwanoBrandGradient)
                            .graphicsLayer { alpha = 0.85f },
                    )
                    if (step != null) {
                        Text(step.secondsLeft.toString(), style = MaterialTheme.typography.displaySmall, color = RuwanoWhite)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(
                        when (step?.phase) {
                            Breathing.Phase.In -> R.string.breathe_in
                            Breathing.Phase.Hold -> R.string.breathe_hold
                            Breathing.Phase.Out -> R.string.breathe_out
                            null -> R.string.breathe_finished
                        },
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    color = RuwanoWhite,
                    textAlign = TextAlign.Center,
                    // TalkBack says each new instruction, so the minute can be followed with the eyes closed.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (step != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        // Digits 0-9 in every language, like the rest of the app.
                        stringResource(R.string.breathe_round, step.round.toString(), Breathing.ROUNDS.toString()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RuwanoLightGray,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.breathe_hint), style = MaterialTheme.typography.bodyMedium, color = RuwanoMuted, textAlign = TextAlign.Center)
            }
        },
    )
}

/** The calm lines, for the "not available" page and the daily reminder: never shaming. */
val calmLineIds = listOf(
    R.string.calm_1, R.string.calm_2, R.string.calm_3, R.string.calm_4, R.string.calm_5, R.string.calm_6,
)

/**
 * The calm lines that fit the person in front of the phone. "You set this up on a calm day" is said to someone
 * who protects themselves; in Guardian mode the child did not set anything up, so it is left out.
 */
fun calmLinesFor(guardian: Boolean): List<Int> = if (guardian) calmLineIds - R.string.calm_5 else calmLineIds

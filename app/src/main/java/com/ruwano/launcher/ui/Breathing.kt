package com.ruwano.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Breathing
import kotlinx.coroutines.delay

/** One minute of slow breathing, in words only (DESIGN.md: text, no art). Stop any time. */
@Composable
fun BreathingDialog(onDismiss: () -> Unit) {
    var second by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (second < Breathing.TOTAL_SECONDS) {
            delay(1000)
            second++
        }
    }
    val step = Breathing.at(second)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RuwanoSurface,
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (step == null) R.string.breathe_done else R.string.breathe_stop), color = RuwanoAccent)
            }
        },
        title = { Text(stringResource(R.string.breathe_title), color = Color.White) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(
                        when (step?.phase) {
                            Breathing.Phase.In -> R.string.breathe_in
                            Breathing.Phase.Hold -> R.string.breathe_hold
                            Breathing.Phase.Out -> R.string.breathe_out
                            null -> R.string.breathe_finished
                        },
                    ),
                    fontSize = 30.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                if (step != null) {
                    Text(step.secondsLeft.toString(), fontSize = 22.sp, color = RuwanoAccent)
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.breathe_hint), fontSize = 14.sp, color = RuwanoMuted, textAlign = TextAlign.Center)
            }
        },
    )
}

/** The calm lines, in [com.ruwano.launcher.core.CalmLines] order. */
val calmLineIds = listOf(
    R.string.calm_1, R.string.calm_2, R.string.calm_3, R.string.calm_4, R.string.calm_5, R.string.calm_6,
)

/**
 * The calm lines that fit the person in front of the phone. "You set this up on a calm day" is said to someone
 * who protects themselves; in Guardian mode the child did not set anything up, so it is left out.
 */
fun calmLinesFor(guardian: Boolean): List<Int> = if (guardian) calmLineIds - R.string.calm_5 else calmLineIds

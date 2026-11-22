package com.ruwano.launcher.ui

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.ruwano.launcher.R
import com.ruwano.launcher.core.DurationParts

/**
 * Writes [DurationParts] with each unit's plural and joins two parts with `duration_pair`: "2 hours 5 minutes" in English,
 * "ساعتين و5 دقائق" in Arabic. Before, Arabic put every count before one fixed word ("3 ساعة و5 دقيقة").
 */
fun durationText(res: Resources, parts: List<DurationParts.Part>, standalone: Boolean = false): String =
    parts.map { res.getQuantityString(it.kind.plural(standalone), it.count, it.count) }
        .reduce { large, small -> res.getString(R.string.duration_pair, large, small) }

/**
 * @param standalone the length stands alone or is the subject ("2 hours left", a limit, the step-away countdown).
 * Arabic then uses the nominative dual «ساعتان»; after «بعد» it is «ساعتين» (council review of 0.6.12).
 */
@Composable
fun durationText(parts: List<DurationParts.Part>, standalone: Boolean = false): String =
    durationText(LocalContext.current.resources, parts, standalone)

private fun DurationParts.Kind.plural(standalone: Boolean): Int = when (this) {
    DurationParts.Kind.Days -> if (standalone) R.plurals.duration_days_alone else R.plurals.duration_days
    DurationParts.Kind.Hours -> if (standalone) R.plurals.duration_hours_alone else R.plurals.duration_hours
    DurationParts.Kind.Minutes -> if (standalone) R.plurals.duration_minutes_alone else R.plurals.duration_minutes
}

package com.ruwano.launcher.ui

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.ruwano.launcher.R
import com.ruwano.launcher.core.DurationParts

/**
 * Writes [DurationParts] with each unit's plural and joins two parts with `duration_pair`: "2 h 5 min" in English,
 * "ساعتين و5 دقائق" in Arabic. Before, Arabic put every count before one fixed word ("3 ساعة و5 دقيقة").
 */
fun durationText(res: Resources, parts: List<DurationParts.Part>): String =
    parts.map { res.getQuantityString(it.kind.plural, it.count, it.count) }
        .reduce { large, small -> res.getString(R.string.duration_pair, large, small) }

@Composable
fun durationText(parts: List<DurationParts.Part>): String = durationText(LocalContext.current.resources, parts)

private val DurationParts.Kind.plural: Int
    get() = when (this) {
        DurationParts.Kind.Days -> R.plurals.duration_days
        DurationParts.Kind.Hours -> R.plurals.duration_hours
        DurationParts.Kind.Minutes -> R.plurals.duration_minutes
    }

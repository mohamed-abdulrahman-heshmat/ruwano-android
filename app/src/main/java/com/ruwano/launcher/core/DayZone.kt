package com.ruwano.launcher.core

import java.time.Instant
import java.time.ZoneId

/**
 * The time zone the daily limits start their day in.
 *
 * Moving the phone's time zone ahead would start a new day at once and hand every app its time back (audit G12).
 * So a new zone is not used at once: the day running when the zone changed goes on until the first midnight of the
 * new zone that is no earlier than that day's own end. A day can then last longer than 24 hours, never shorter, so a
 * change of zone (by hand or by travel) never gives time back.
 *
 * @property zoneId the zone in use.
 * @property pendingZoneId the phone's new zone, used from [untilMs] on; null when there is none.
 * @property heldDayStartMs the start of the day that is held while a new zone waits.
 */
data class DayZoneState(
    val zoneId: String,
    val pendingZoneId: String? = null,
    val heldDayStartMs: Long = 0L,
    val untilMs: Long = 0L,
)

object DayZone {
    private fun zone(id: String): ZoneId = runCatching { ZoneId.of(id) }.getOrDefault(ZoneId.systemDefault())

    /** Local midnight in [zoneId] of the day that holds [nowMs]. */
    fun midnight(zoneId: String, nowMs: Long): Long {
        val z = zone(zoneId)
        return Instant.ofEpochMilli(nowMs).atZone(z).toLocalDate().atStartOfDay(z).toInstant().toEpochMilli()
    }

    /** The first local midnight in [zoneId] that is at or after [fromMs]. */
    fun midnightAtOrAfter(zoneId: String, fromMs: Long): Long {
        val z = zone(zoneId)
        val day = Instant.ofEpochMilli(fromMs).atZone(z).toLocalDate()
        val start = day.atStartOfDay(z).toInstant().toEpochMilli()
        return if (start >= fromMs) start else day.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
    }

    private fun nextMidnightAfter(zoneId: String, dayStartMs: Long): Long {
        val z = zone(zoneId)
        return Instant.ofEpochMilli(dayStartMs).atZone(z).toLocalDate().plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
    }

    /** The state after the phone's zone was read as [systemZoneId] at [nowMs]. */
    fun next(state: DayZoneState?, systemZoneId: String, nowMs: Long): DayZoneState {
        if (state == null) return DayZoneState(systemZoneId)
        var s = state
        if (s.pendingZoneId != null && nowMs >= s.untilMs) s = DayZoneState(s.pendingZoneId)
        return when {
            systemZoneId == s.zoneId -> if (s.pendingZoneId == null) s else DayZoneState(s.zoneId)
            systemZoneId == s.pendingZoneId -> s
            else -> {
                val held = if (s.pendingZoneId == null) midnight(s.zoneId, nowMs) else s.heldDayStartMs
                val until = midnightAtOrAfter(systemZoneId, nextMidnightAfter(s.zoneId, held))
                DayZoneState(s.zoneId, systemZoneId, held, until)
            }
        }
    }

    /** The start of the day that holds [nowMs]. */
    fun startOfToday(state: DayZoneState, nowMs: Long): Long = when {
        state.pendingZoneId == null -> midnight(state.zoneId, nowMs)
        nowMs < state.untilMs -> state.heldDayStartMs
        else -> midnight(state.pendingZoneId, nowMs)
    }

    /** The end of the day that holds [nowMs]: when a looser limit starts. */
    fun nextMidnight(state: DayZoneState, nowMs: Long): Long = when {
        state.pendingZoneId != null && nowMs < state.untilMs -> state.untilMs
        else -> nextMidnightAfter(state.pendingZoneId ?: state.zoneId, startOfToday(state, nowMs))
    }

    fun encode(s: DayZoneState): String = listOf(s.zoneId, s.pendingZoneId.orEmpty(), s.heldDayStartMs, s.untilMs).joinToString("|")

    fun decode(text: String?): DayZoneState? {
        val p = text?.split('|') ?: return null
        if (p.size != 4 || p[0].isEmpty()) return null
        val held = p[2].toLongOrNull() ?: return null
        val until = p[3].toLongOrNull() ?: return null
        return DayZoneState(p[0], p[1].ifEmpty { null }, held, until)
    }
}

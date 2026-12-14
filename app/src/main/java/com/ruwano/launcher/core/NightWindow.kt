package com.ruwano.launcher.core

/**
 * The late-night hours when urges are most common: 11 PM to 1 AM. The UX board (FigJam "UX", page Research,
 * 2026-12-14) shows use peaking between 11 PM and 1 AM in Egypt; the benchmark of protection apps turns that into a
 * protected night: bedtime is offered after setup, and the pause before chosen apps is longer in these hours.
 *
 * The board warns that its figures come from the platform itself and describe all visitors, so this window only makes
 * help stronger; it never loosens anything outside it.
 */
object NightWindow {
    const val START_MIN = 23 * 60
    const val END_MIN = 1 * 60

    /** The window as a bedtime plan, so the bedtime rules can compare it. */
    private val asPlan = Bedtime(on = true, startMin = START_MIN, endMin = END_MIN)

    /** True when [minuteOfDay] (minutes after local midnight) lies inside 11 PM to 1 AM, 11 PM included. */
    fun contains(minuteOfDay: Int): Boolean = BedtimeRules.inHours(asPlan, Math.floorMod(minuteOfDay, Bedtime.DAY_MIN))

    /** True when [bedtime] is on and holds the phone through the whole window, every night. */
    fun coveredBy(bedtime: Bedtime): Boolean = bedtime.on && BedtimeRules.valid(bedtime) && BedtimeRules.covers(bedtime, asPlan)
}

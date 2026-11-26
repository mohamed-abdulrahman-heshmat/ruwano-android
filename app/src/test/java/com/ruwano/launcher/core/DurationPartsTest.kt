package com.ruwano.launcher.core

import com.ruwano.launcher.core.DurationParts.Kind.Days
import com.ruwano.launcher.core.DurationParts.Kind.Hours
import com.ruwano.launcher.core.DurationParts.Kind.Minutes
import com.ruwano.launcher.core.DurationParts.Part
import org.junit.Assert.assertEquals
import org.junit.Test

class DurationPartsTest {
    private val minute = 60_000L
    private val hour = 60 * minute

    @Test fun aWaitShowsHoursAndMinutes() {
        assertEquals(listOf(Part(Hours, 47), Part(Minutes, 59)), DurationParts.hoursMinutes(Remaining(47, 59)))
    }

    @Test fun aWaitLeavesOutAZeroPart() {
        // The full removal wait reads "48 h", not "48 h 0 min"; the last hour reads "5 min", not "0 h 5 min".
        assertEquals(listOf(Part(Hours, 48)), DurationParts.hoursMinutes(RemainingTime.of(LockEngine.REMOVAL_MS)))
        assertEquals(listOf(Part(Minutes, 5)), DurationParts.hoursMinutes(Remaining(0, 5)))
    }

    @Test fun nothingLeftReadsZeroMinutes() {
        assertEquals(listOf(Part(Minutes, 0)), DurationParts.hoursMinutes(Remaining(0, 0)))
    }

    @Test fun timeLeftUsesDaysFromOneDay() {
        assertEquals(listOf(Part(Days, 3), Part(Hours, 4)), DurationParts.timeLeft(3 * 24 * hour + 4 * hour))
        assertEquals(listOf(Part(Days, 1)), DurationParts.timeLeft(24 * hour))
    }

    @Test fun timeLeftUsesHoursAndMinutesBelowOneDay() {
        assertEquals(listOf(Part(Hours, 2), Part(Minutes, 5)), DurationParts.timeLeft(2 * hour + 5 * minute))
        assertEquals(listOf(Part(Hours, 23), Part(Minutes, 59)), DurationParts.timeLeft(24 * hour - minute))
    }

    @Test fun timeLeftNeverReadsZero() {
        assertEquals(listOf(Part(Minutes, 1)), DurationParts.timeLeft(1))
        assertEquals(listOf(Part(Minutes, 1)), DurationParts.timeLeft(0))
        assertEquals(listOf(Part(Minutes, 12)), DurationParts.timeLeft(12 * minute))
    }

    @Test fun aWaitShowsTheLengthsTheDialogOffers() {
        assertEquals(listOf(Part(Days, 1)), DurationParts.waitLeft(24 * hour))
        assertEquals(listOf(Part(Days, 2)), DurationParts.waitLeft(48 * hour))
        assertEquals(listOf(Part(Days, 7)), DurationParts.waitLeft(168 * hour))
    }

    @Test fun aWaitCountsDownInDaysAndHours() {
        assertEquals(listOf(Part(Days, 1), Part(Hours, 23)), DurationParts.waitLeft(47 * hour + 30 * minute))
        assertEquals(listOf(Part(Days, 6), Part(Hours, 23)), DurationParts.waitLeft(167 * hour + 1))
    }

    @Test fun aShortWaitReadsInMinutes() {
        assertEquals(listOf(Part(Minutes, 90)), DurationParts.waitLeft(90 * minute))
        assertEquals(listOf(Part(Minutes, 90)), DurationParts.waitLeft(90 * minute - 1))
        assertEquals(listOf(Part(Minutes, 119)), DurationParts.waitLeft(119 * minute))
        assertEquals(listOf(Part(Minutes, 1)), DurationParts.waitLeft(0))
    }

    @Test fun aLongerWaitBelowADayReadsInHoursAndMinutes() {
        assertEquals(listOf(Part(Hours, 2)), DurationParts.waitLeft(2 * hour))
        assertEquals(listOf(Part(Hours, 23), Part(Minutes, 59)), DurationParts.waitLeft(24 * hour - minute))
    }

    @Test fun limitsInWholeHoursShowHours() {
        assertEquals(listOf(Part(Hours, 2)), DurationParts.limit(120))
        assertEquals(listOf(Part(Hours, 1)), DurationParts.limit(60))
    }

    @Test fun otherLimitsShowMinutes() {
        assertEquals(listOf(Part(Minutes, 90)), DurationParts.limit(90))
        assertEquals(listOf(Part(Minutes, 30)), DurationParts.limit(30))
    }
}

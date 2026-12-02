package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayZoneTest {
    private val hour = 3_600_000L

    // 2026-12-02 10:00 in Cairo (UTC+2) = 08:00 UTC.
    private val cairoMidnight = DayZone.midnight("Africa/Cairo", 1_796_198_400_000L)
    private val now = cairoMidnight + 10 * hour

    @Test fun firstReadUsesThePhonesZone() {
        val s = DayZone.next(null, "Africa/Cairo", now)
        assertEquals(cairoMidnight, DayZone.startOfToday(s, now))
        assertEquals(cairoMidnight + 24 * hour, DayZone.nextMidnight(s, now))
    }

    @Test fun movingTheZoneAheadDoesNotStartANewDay() {
        val s = DayZone.next(DayZoneState("Africa/Cairo"), "Pacific/Kiritimati", now) // UTC+14: already tomorrow there
        assertEquals(cairoMidnight, DayZone.startOfToday(s, now))
        assertEquals(cairoMidnight, DayZone.startOfToday(s, now + 13 * hour))
        // The held day ends at the first Kiritimati midnight at or after Cairo's own end of day.
        assertTrue(s.untilMs >= cairoMidnight + 24 * hour)
        assertEquals(s.untilMs, DayZone.nextMidnight(s, now))
        val after = DayZone.next(s, "Pacific/Kiritimati", s.untilMs + 1)
        assertEquals("Pacific/Kiritimati", after.zoneId)
        assertNull(after.pendingZoneId)
        assertEquals(s.untilMs, DayZone.startOfToday(after, s.untilMs + 1))
    }

    @Test fun movingTheZoneBackNeverMakesADayShorter() {
        val s = DayZone.next(DayZoneState("Africa/Cairo"), "Pacific/Honolulu", now)
        assertEquals(cairoMidnight, DayZone.startOfToday(s, now + 20 * hour))
        assertTrue(s.untilMs - cairoMidnight >= 24 * hour)
    }

    @Test fun switchingBackEndsTheWait() {
        val held = DayZone.next(DayZoneState("Africa/Cairo"), "Asia/Tokyo", now)
        val back = DayZone.next(held, "Africa/Cairo", now + hour)
        assertEquals(DayZoneState("Africa/Cairo"), back)
    }

    @Test fun aSecondChangeKeepsTheSameHeldDay() {
        val first = DayZone.next(DayZoneState("Africa/Cairo"), "Asia/Tokyo", now)
        val second = DayZone.next(first, "Pacific/Kiritimati", now + hour)
        assertEquals(cairoMidnight, second.heldDayStartMs)
        assertEquals("Pacific/Kiritimati", second.pendingZoneId)
    }

    @Test fun codecRoundTrips() {
        val s = DayZone.next(DayZoneState("Africa/Cairo"), "Asia/Tokyo", now)
        assertEquals(s, DayZone.decode(DayZone.encode(s)))
        assertEquals(DayZoneState("UTC"), DayZone.decode(DayZone.encode(DayZoneState("UTC"))))
        assertNull(DayZone.decode("junk"))
    }
}

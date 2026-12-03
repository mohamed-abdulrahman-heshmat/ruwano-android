package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class JournalTimeTest {
    private val cairo = TimeZone.getTimeZone("Africa/Cairo")
    private val ny = TimeZone.getTimeZone("America/New_York")

    private fun at(zone: TimeZone, y: Int, m: Int, d: Int, h: Int, min: Int = 0) = Calendar.getInstance(zone).apply {
        clear()
        set(y, m - 1, d, h, min)
    }.timeInMillis

    @Test fun sameDayIsToday() {
        assertEquals(0, JournalTime.daysAgo(at(cairo, 2026, 12, 3, 0, 1), at(cairo, 2026, 12, 3, 23, 59), cairo))
    }

    @Test fun justBeforeMidnightIsYesterday() {
        assertEquals(1, JournalTime.daysAgo(at(cairo, 2026, 12, 2, 23, 59), at(cairo, 2026, 12, 3, 0, 1), cairo))
    }

    @Test fun twoOrMoreDaysStopAtTwo() {
        assertEquals(2, JournalTime.daysAgo(at(cairo, 2026, 12, 1, 12), at(cairo, 2026, 12, 3, 12), cairo))
        assertEquals(2, JournalTime.daysAgo(at(cairo, 2025, 1, 1, 12), at(cairo, 2026, 12, 3, 12), cairo))
    }

    @Test fun clockSetBackReadsAsToday() {
        assertEquals(0, JournalTime.daysAgo(at(cairo, 2026, 12, 5, 12), at(cairo, 2026, 12, 3, 12), cairo))
    }

    @Test fun daylightSavingDayCountsByCalendar() {
        // 8 March 2026 is 23 hours long in New York: 23:30 the day before is still yesterday.
        assertEquals(1, JournalTime.daysAgo(at(ny, 2026, 3, 7, 23, 30), at(ny, 2026, 3, 8, 23, 0), ny))
        // 1 November 2026 is 25 hours long: early and late on the same day stay today.
        assertEquals(0, JournalTime.daysAgo(at(ny, 2026, 11, 1, 0, 30), at(ny, 2026, 11, 1, 23, 30), ny))
    }

    @Test fun voiceLengthReadsMinutesAndSeconds() {
        assertEquals("0:00", JournalTime.voiceLength(0))
        assertEquals("0:00", JournalTime.voiceLength(-5000))
        assertEquals("0:09", JournalTime.voiceLength(9_999))
        assertEquals("1:05", JournalTime.voiceLength(65_000))
        assertEquals("3:00", JournalTime.voiceLength(180_000))
    }
}

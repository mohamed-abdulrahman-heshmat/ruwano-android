package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CounterKindsTest {
    private val day = 86_400_000L
    private val t0 = 1_700_000_000_000L
    private val at60 = AppPrefs().startCounter(t0)

    @Test
    fun slipKeepsTheCount() {
        assertEquals(60L, at60.slip().counterDays(t0 + 60 * day))
    }

    @Test
    fun reversalStartsFromZeroAndKeepsBest() {
        val p = at60.reversal(t0 + 60 * day)
        assertEquals(0L, p.counterDays(t0 + 60 * day))
        assertEquals(5L, p.counterDays(t0 + 65 * day))
        assertEquals(60L, p.bestDays)
    }

    @Test
    fun relapseWinsTheDaysBackInTenDaysThenCountsOne() {
        val r = t0 + 60 * day
        val p = at60.relapse(r)
        assertEquals(0L, p.counterDays(r))
        assertEquals(6L, p.counterDays(r + day))
        assertEquals(54L, p.counterDays(r + 9 * day))
        assertTrue(p.recovering(r + 9 * day))
        assertEquals(60L, p.counterDays(r + 10 * day))
        assertFalse(p.recovering(r + 10 * day))
        assertEquals(63L, p.counterDays(r + 13 * day))
    }

    @Test
    fun aSmallRelapseNeverFallsBehindTheRealDays() {
        val at3 = AppPrefs().startCounter(t0)
        val r = t0 + 3 * day
        val p = at3.relapse(r)
        for (d in 0L..20L) assertTrue(p.counterDays(r + d * day)!! >= d)
        assertFalse(p.recovering(r + day))
    }

    @Test
    fun notRecoveringBeforeTheStart() {
        val r = t0 + 60 * day
        assertFalse(at60.relapse(r).recovering(r - day))
    }

    @Test
    fun secondRelapseAimsAtTheSameHeight() {
        val r = t0 + 60 * day
        val p = at60.relapse(r).relapse(r + 3 * day)
        assertEquals(60L, p.recoverTo)
    }

    @Test
    fun startFromThePastOnly() {
        val now = t0 + 100 * day
        assertEquals(30L, AppPrefs().counterFrom(now - 30 * day, now)!!.counterDays(now))
        assertNull(AppPrefs().counterFrom(now + day, now))
    }

    @Test
    fun correctingTheStartDayNeverWritesBest() {
        val now = t0 + 100 * day
        // A wrong year picked by mistake, then corrected: Best never keeps the mistake.
        val wrong = AppPrefs().counterFrom(now - 400 * day, now)!!
        val fixed = wrong.counterFrom(now - 35 * day, now)!!
        assertEquals(35L, fixed.bestDays(now))
    }

    @Test
    fun aPauseCanOnlyBeMadeLonger() {
        val p = AppPrefs().pause("a.b", 30 * day, t0)
        assertEquals(t0 + 30 * day, p.pause("a.b", 3_600_000L, t0 + 1_000).pausedUntil("a.b", t0 + 1_000))
        assertEquals(t0 + day + 40 * day, p.pause("a.b", 30 * day, t0 + day + 10 * day).pausedUntil("a.b", t0))
        // An ended pause is not kept alive: a new pause starts from now.
        val ended = p.endPause("a.b").pause("a.b", 3_600_000L, t0)
        assertEquals(t0 + 3_600_000L, ended.pausedUntil("a.b", t0))
    }

    @Test
    fun recoverySurvivesStorage() {
        val p = at60.relapse(t0 + 60 * day)
        val back = AppPrefsCodec.decode(AppPrefsCodec.encode(p))
        assertEquals(60L, back.recoverTo)
    }
}

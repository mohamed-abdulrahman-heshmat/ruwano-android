package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The limits, pauses and saved text of [AppPrefs] at their edges: a loosening never comes by damage. */
class AppPrefsEdgesTest {
    private val day = 86_400_000L

    // ---- Daily limits ----

    @Test fun limitsAreNotGivenToAppsWithoutOne() {
        val p = AppPrefs().setDailyLimit("g", 30)
        assertNull(p.dailyLimitMin["other"])
        assertNull(TimeLimits.applies(null, "com.ruwano.launcher", p))
    }

    // ---- Pauses and breaks ----

    @Test fun aPauseOfZeroOrLessStillLastsAMoment() {
        val p = AppPrefs().pause("a", 0, 1_000).pause("b", -5_000, 1_000)
        assertEquals(1_001L, p.pausedUntil("a", 1_000))
        assertEquals(1_001L, p.pausedUntil("b", 1_000))
        assertNull(p.pausedUntil("a", 1_001))
    }

    @Test fun aPauseEndsExactlyAtItsTime() {
        val p = AppPrefs().pause("a", 60_000, 0)
        val rule = AppVisibility.rule(AppInfo("A", "a"), p)
        assertEquals(Decision.ShowPause, AccessPolicy.decide(Mode.Test, rule, true, 59_999))
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Test, rule, true, 60_000))
    }

    @Test fun aBreakEndsExactlyAtItsTimeAndThenSaysItsLength() {
        val p = AppPrefs().startStepAway(15, 0)
        assertTrue(p.stepAwayActive(15 * 60_000L - 1))
        assertNull(p.stepAwayDone(15 * 60_000L - 1))
        assertFalse(p.stepAwayActive(15 * 60_000L))
        assertEquals(15, p.stepAwayDone(15 * 60_000L))
    }

    @Test fun aLongerBreakDuringAShorterOneMovesTheEnd() {
        val p = AppPrefs().startStepAway(15, 0).startStepAway(60, 60_000)
        assertEquals(61 * 60_000L, p.stepAwayUntil)
        assertEquals(60, p.stepAwayMinutes)
    }

    // ---- Hiding ----

    @Test fun hidingAFavoriteTakesItOffHomeAndShowingItAgainDoesNotPutItBack() {
        val p = AppPrefs().toggleFavorite("a").hide("a")
        assertFalse("a" in p.favorites)
        val shown = p.unhide("a")
        assertFalse("a" in shown.hidden)
        assertFalse("a" in shown.favorites)
    }

    // ---- The day counter ----

    @Test fun aCounterStartedInTheFutureCountsZeroNotLess() {
        val p = AppPrefs().startCounter(10 * day)
        assertEquals(0L, p.counterDays(day))
        assertFalse(p.recovering(day))
    }

    @Test fun aRelapseWinsTheCountBackOverTenDays() {
        val p = AppPrefs().startCounter(0).relapse(50 * day)
        assertEquals(50L, p.recoverTo)
        assertEquals(50L, p.bestDays)
        assertEquals(0L, p.counterDays(50 * day))
        assertEquals(5L, p.counterDays(51 * day))
        assertEquals(45L, p.counterDays(59 * day))
        assertTrue(p.recovering(59 * day))
        assertEquals(50L, p.counterDays(60 * day))
        assertFalse(p.recovering(60 * day))
        assertEquals(51L, p.counterDays(61 * day))
    }

    @Test fun aSmallCountToWinBackNeverRunsSlowerThanOneADay() {
        val p = AppPrefs().startCounter(0).relapse(7 * day)
        assertEquals(7L, p.recoverTo)
        assertEquals(3L, p.counterDays(10 * day))
        assertFalse(p.recovering(8 * day))
    }

    @Test fun aSecondRelapseAimsAtTheSameHeight() {
        val first = AppPrefs().startCounter(0).relapse(40 * day)
        val second = first.relapse(42 * day) // two days in, the count shows 8
        assertEquals(40L, second.recoverTo)
        assertEquals(40L, second.bestDays)
    }

    @Test fun aStartDayInTheFutureIsRefused() {
        assertNull(AppPrefs().counterFrom(day + 1, day))
        assertEquals(day, AppPrefs().counterFrom(day, day)!!.counterStart)
    }

    // ---- The saved text ----

    @Test fun everyFieldSurvivesSaving() {
        val p = AppPrefs(
            favorites = listOf("b.b", "a.a"),
            hidden = setOf("h.h"),
            allowed = setOf("g.g"),
            seen = setOf("a.a", "b.b"),
            pausedUntil = mapOf("p.p" to 5_000L),
            stepAwayUntil = 7_000,
            stepAwayMinutes = 30,
            counterStart = 3_000,
            dnsEnabled = true,
            dailyLimitMin = mapOf("l.l" to 60),
            bestDays = 12,
            recoverTo = 40,
            earlierDays = 52,
            firstStart = 1_000,
            dailyReminder = true,
            showIcons = true,
            showAllAppsButton = true,
            showSupportOnHome = true,
            ownNotices = false,
            otherNotices = false,
            closeSharing = false,
            closeAi = true,
            essentialsKept = true,
            bedtime = Bedtime(true, 21 * 60, 7 * 60),
            breatheFirst = setOf("x.x"),
        )
        assertEquals(p, AppPrefsCodec.decode(AppPrefsCodec.encode(p)))
    }

    @Test fun waitsSavedByAnOlderVersionAreIgnoredAndEverythingStaysOn() {
        val old = "dns=true\ndnsoff=1\nshare=true\nshareoff=1\nai=true\naioff=1\n" +
            "bed=true:1320:360\nbedwait=false:1320:360:1\nlimit=a.a:30\nplimit=a.a:0:1"
        val p = AppPrefsCodec.decode(old)
        val expected = AppPrefs(
            dnsEnabled = true, closeSharing = true, closeAi = true,
            bedtime = Bedtime(true, 22 * 60, 6 * 60), dailyLimitMin = mapOf("a.a" to 30),
        )
        assertEquals(expected, p)
        // Saved again, the old lines are gone for good.
        assertEquals(p, AppPrefsCodec.decode(AppPrefsCodec.encode(p)))
        assertFalse(AppPrefsCodec.encode(p).contains("off="))
    }

    @Test fun aDamagedSwitchFallsBackToItsProtectiveDefault() {
        val p = AppPrefsCodec.decode("share=yes\nreminders=1\nalerts=off\nai=TRUE")
        assertTrue(p.closeSharing)
        assertTrue(p.ownNotices)
        assertFalse(p.closeAi)
    }

    @Test fun nobodyLosesTheAlertsByUpdating() {
        assertTrue(AppPrefs().ownNotices)
        assertTrue(AppPrefsCodec.decode("dns=true\nreminders=false").ownNotices)
        assertTrue(AppPrefsCodec.decode("reminders=true\nalerts=false").ownNotices)
        // Both were off: the one switch stays off.
        assertFalse(AppPrefsCodec.decode("reminders=false\nalerts=false").ownNotices)
    }

    @Test fun negativeCountsReadBackAsZero() {
        val p = AppPrefsCodec.decode("best=-4\nrecover=-9\nearlier=-3")
        assertEquals(0L, p.earlierDays)
        assertEquals(0L, p.bestDays)
        assertEquals(0L, p.recoverTo)
    }

    @Test fun aDamagedBedtimeIsOff() {
        assertEquals(Bedtime(), AppPrefsCodec.decode("bed=true:1440:60").bedtime)
        assertEquals(Bedtime(), AppPrefsCodec.decode("bed=true:600:620").bedtime) // 20 minutes is too short
        assertEquals(Bedtime(), AppPrefsCodec.decode("bed=yes:600:900").bedtime)
        assertEquals(Bedtime(), AppPrefsCodec.decode("bed=true:600").bedtime)
    }

    @Test fun anOffBedtimeKeepsItsHoursEvenWhenTheyWouldNotBeValid() {
        // An off plan never runs, so its hours are only what the page shows next time it is turned on.
        assertEquals(Bedtime(false, 600, 620), AppPrefsCodec.decode("bed=false:600:620").bedtime)
    }

    @Test fun damagedPausesAndLimitsAreDroppedOneByOne() {
        val p = AppPrefsCodec.decode("pause=a.a:100,b.b,:200,c.c:x,d.d:300\nlimit=a.a:30,:60,b.b:")
        assertEquals(mapOf("a.a" to 100L, "d.d" to 300L), p.pausedUntil)
        assertEquals(mapOf("a.a" to 30), p.dailyLimitMin)
    }

    @Test fun aValueWithAnEqualsSignIsReadWhole() {
        val p = AppPrefsCodec.decode("fav=a.a,b=b\ncounter=12")
        assertEquals(listOf("a.a", "b=b"), p.favorites)
        assertEquals(12L, p.counterStart)
    }

    @Test fun repeatedFavoritesReadBackOnce() {
        assertEquals(listOf("a.a", "b.b"), AppPrefsCodec.decode("fav=a.a,b.b,a.a,,").favorites)
    }

    @Test fun windowsLineEndsDoNotBreakTheFlags() {
        // A value read with a stray carriage return must not lose a protective switch.
        val p = AppPrefsCodec.decode("dns=true\r\nshare=true\r\n")
        assertTrue(p.closeSharing)
    }

    @Test fun takesLegacyOnlyForASaveWithoutAReadableValue() {
        assertFalse(AppPrefsCodec.takesLegacy(null, "dns"))
        assertFalse(AppPrefsCodec.takesLegacy("", "dns"))
        assertTrue(AppPrefsCodec.takesLegacy("fav=a.a", "dns"))
        assertTrue(AppPrefsCodec.takesLegacy("dns=maybe", "dns"))
        assertFalse(AppPrefsCodec.takesLegacy("dns=false", "dns"))
    }
}

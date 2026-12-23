package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The waits, limits and saved text of [AppPrefs] at their edges: a loosening never comes early or by damage. */
class AppPrefsEdgesTest {
    private val day = 86_400_000L

    // ---- Closing the sharing apps and the AI sites ----

    @Test fun stoppingTheSharingAppsWaitsAndASecondAskKeepsTheFirstTime() {
        val p = AppPrefs().requestCloseSharingOff(1_000).requestCloseSharingOff(500).requestCloseSharingOff(9_000)
        assertTrue(p.closeSharing)
        assertEquals(1_000L, p.closeSharingOffAtMs)
    }

    @Test fun nothingWaitsWhenTheAppsAreNotClosed() {
        assertNull(AppPrefs(closeSharing = false).requestCloseSharingOff(1_000).closeSharingOffAtMs)
        assertNull(AppPrefs().requestCloseAiOff(1_000).closeAiOffAtMs) // the AI sites are off by default
        assertEquals(1_000L, AppPrefs(closeAi = true).requestCloseAiOff(1_000).requestCloseAiOff(10).closeAiOffAtMs)
    }

    @Test fun aConfirmedWaitReopensAndAMissedOneStaysClosed() {
        val waiting = AppPrefs(closeAi = true).requestCloseSharingOff(1_000).requestCloseAiOff(2_000)
        val applied = waiting.resolveCloseOffs(applySharing = true, dropSharing = false, applyAi = false, dropAi = true)
        assertFalse(applied.closeSharing)
        assertNull(applied.closeSharingOffAtMs)
        assertTrue(applied.closeAi)
        assertNull(applied.closeAiOffAtMs)
        assertEquals(waiting, waiting.resolveCloseOffs(applySharing = false, dropSharing = false, applyAi = false, dropAi = false))
    }

    @Test fun applyingAWaitNeverTurnsClosingBackOn() {
        val off = AppPrefs(closeSharing = false, closeAi = false)
        val r = off.resolveCloseOffs(applySharing = true, dropSharing = false, applyAi = true, dropAi = false)
        assertFalse(r.closeSharing)
        assertFalse(r.closeAi)
    }

    @Test fun switchingOrCancellingClearsTheWaits() {
        val waiting = AppPrefs(closeAi = true).requestCloseSharingOff(1_000).requestCloseAiOff(2_000)
        val cancelled = waiting.cancelCloseOffs()
        assertTrue(cancelled.closeSharing && cancelled.closeAi)
        assertNull(cancelled.closeSharingOffAtMs)
        assertNull(cancelled.closeAiOffAtMs)
        assertNull(waiting.setCloseSharing(true).closeSharingOffAtMs)
        assertNull(waiting.setCloseAi(true).closeAiOffAtMs)
    }

    @Test fun endingProtectionDropsTheWaitsButKeepsTheChoice() {
        val waiting = AppPrefs(closeAi = true).requestCloseSharingOff(1_000).requestCloseAiOff(2_000)
        val cleared = waiting.clearRestrictions()
        assertNull(cleared.closeSharingOffAtMs)
        assertNull(cleared.closeAiOffAtMs)
        assertTrue(cleared.closeSharing)
        assertTrue(cleared.closeAi)
    }

    // ---- Daily limits ----

    @Test fun aLooserLimitStartsExactlyAtItsTimeNotBefore() {
        val p = AppPrefs().setDailyLimit("g", 30).setDailyLimit("g", 120, immediate = false, nowMs = 10, effectiveAtMs = day)
        assertEquals(30, p.limitFor("g", day - 1))
        assertEquals(PendingLimit(120, day), p.waitingLimit("g", day - 1))
        assertEquals(120, p.limitFor("g", day))
        assertNull(p.waitingLimit("g", day))
    }

    @Test fun removingALimitWaitsTooAndThenLeavesNoLimit() {
        val p = AppPrefs().setDailyLimit("g", 30).setDailyLimit("g", null, immediate = false, nowMs = 10, effectiveAtMs = day)
        assertEquals(30, p.limitFor("g", day - 1))
        assertEquals(PendingLimit(0, day), p.waitingLimit("g", 5))
        assertNull(p.limitFor("g", day))
        val settled = p.settleLimits(day)
        assertEquals(emptyMap<String, Int>(), settled.dailyLimitMin)
        assertEquals(emptyMap<String, PendingLimit>(), settled.pendingLimit)
    }

    @Test fun settlingMovesOnlyTheLimitsWhoseDayHasCome() {
        val p = AppPrefs(
            dailyLimitMin = mapOf("a" to 15, "b" to 15),
            pendingLimit = mapOf("a" to PendingLimit(60, 100), "b" to PendingLimit(60, 200)),
        )
        val s = p.settleLimits(150)
        assertEquals(mapOf("a" to 60, "b" to 15), s.dailyLimitMin)
        assertEquals(mapOf("b" to PendingLimit(60, 200)), s.pendingLimit)
        assertTrue(p.settleLimits(50) === p)
    }

    @Test fun aSecondLooserAskStartsItsOwnWaitAndAStricterOneWins() {
        val first = AppPrefs().setDailyLimit("g", 15).setDailyLimit("g", 60, immediate = false, nowMs = 1, effectiveAtMs = day)
        val again = first.setDailyLimit("g", 180, immediate = false, nowMs = 2, effectiveAtMs = 2 * day)
        assertEquals(PendingLimit(180, 2 * day), again.waitingLimit("g", 3))
        assertEquals(15, again.limitFor("g", day + 1))
        val stricter = again.setDailyLimit("g", 15, immediate = false, nowMs = 3, effectiveAtMs = 3 * day)
        assertNull(stricter.waitingLimit("g", 4))
        assertEquals(15, stricter.limitFor("g", 5 * day))
    }

    @Test fun theSameLimitAgainIsNoLoosening() {
        val p = AppPrefs().setDailyLimit("g", 60).setDailyLimit("g", 60, immediate = false, nowMs = 1, effectiveAtMs = day)
        assertEquals(60, p.limitFor("g", 2))
        assertNull(p.waitingLimit("g", 2))
    }

    @Test fun clearingAnAppWithNoLimitDropsAnyWait() {
        val p = AppPrefs(pendingLimit = mapOf("g" to PendingLimit(60, day)))
        assertEquals(emptyMap<String, PendingLimit>(), p.setDailyLimit("g", null, immediate = false, nowMs = 1, effectiveAtMs = day).pendingLimit)
    }

    @Test fun limitsAreNotGivenToAppsWithoutOne() {
        val p = AppPrefs().setDailyLimit("g", 30)
        assertNull(p.limitFor("other", 0))
        assertNull(TimeLimits.applies(null, "com.ruwano.launcher", p, 0))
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
            dnsOffAtMs = 9_000,
            dailyLimitMin = mapOf("l.l" to 60),
            pendingLimit = mapOf("l.l" to PendingLimit(0, 11_000), "m.m" to PendingLimit(180, 12_000)),
            bestDays = 12,
            recoverTo = 40,
            earlierDays = 52,
            firstStart = 1_000,
            dailyReminder = true,
            showIcons = true,
            showAllAppsButton = true,
            showSupportOnHome = true,
            ownReminders = false,
            quietNotifications = true,
            closeSharing = false,
            closeAi = true,
            closeSharingOffAtMs = 13_000,
            closeAiOffAtMs = 14_000,
            essentialsKept = true,
            bedtime = Bedtime(true, 21 * 60, 7 * 60),
            bedtimePending = Bedtime(true, 23 * 60, 6 * 60),
            bedtimePendingAtMs = 15_000,
            breatheFirst = setOf("x.x"),
        )
        assertEquals(p, AppPrefsCodec.decode(AppPrefsCodec.encode(p)))
    }

    @Test fun aDamagedSwitchFallsBackToItsProtectiveDefault() {
        val p = AppPrefsCodec.decode("share=yes\nreminders=1\nai=TRUE")
        assertTrue(p.closeSharing)
        assertTrue(p.ownReminders)
        assertFalse(p.closeAi)
    }

    @Test fun negativeCountsReadBackAsZero() {
        val p = AppPrefsCodec.decode("best=-4\nrecover=-9\nearlier=-3")
        assertEquals(0L, p.earlierDays)
        assertEquals(0L, p.bestDays)
        assertEquals(0L, p.recoverTo)
    }

    @Test fun aDamagedBedtimeIsOffAndADamagedWaitingPlanIsDropped() {
        assertEquals(Bedtime(), AppPrefsCodec.decode("bed=true:1440:60").bedtime)
        assertEquals(Bedtime(), AppPrefsCodec.decode("bed=true:600:620").bedtime) // 20 minutes is too short
        assertEquals(Bedtime(), AppPrefsCodec.decode("bed=yes:600:900").bedtime)
        assertEquals(Bedtime(), AppPrefsCodec.decode("bed=true:600").bedtime)
        val wait = AppPrefsCodec.decode("bedwait=true:1320:360:abc")
        assertNull(wait.bedtimePending)
        assertNull(wait.bedtimePendingAtMs)
        assertNull(AppPrefsCodec.decode("bedwait=true:1320:360").bedtimePending)
    }

    @Test fun anOffBedtimeKeepsItsHoursEvenWhenTheyWouldNotBeValid() {
        // An off plan never runs, so its hours are only what the page shows next time it is turned on.
        assertEquals(Bedtime(false, 600, 620), AppPrefsCodec.decode("bed=false:600:620").bedtime)
    }

    @Test fun damagedPausesAndLimitsAreDroppedOneByOne() {
        val p = AppPrefsCodec.decode("pause=a.a:100,b.b,:200,c.c:x,d.d:300\nlimit=a.a:30,:60,b.b:\nplimit=a.a:60,b.b:15:x,c.c:0:5,d.d:45:9")
        assertEquals(mapOf("a.a" to 100L, "d.d" to 300L), p.pausedUntil)
        assertEquals(mapOf("a.a" to 30), p.dailyLimitMin)
        assertEquals(mapOf("c.c" to PendingLimit(0, 5)), p.pendingLimit)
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

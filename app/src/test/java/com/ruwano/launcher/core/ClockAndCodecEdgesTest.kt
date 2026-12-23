package com.ruwano.launcher.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Days, clocks, waits and saved lock text at their edges: summer time, damaged lines, exact boundaries. */
class ClockAndCodecEdgesTest {
    private val hour = 3_600_000L
    private val cairo = "Africa/Cairo"

    // ---- The day of the daily limits ----

    @Test fun theDayHoldsNowAndLastsBetween23And25HoursAcrossClockChanges() {
        val rules = ZoneId.of(cairo).rules
        var from = Instant.parse("2023-01-01T00:00:00Z")
        repeat(4) {
            val change = rules.nextTransition(from) ?: return
            val at = change.instant.toEpochMilli()
            val s = DayZoneState(cairo)
            var t = at - 3 * hour
            while (t <= at + 3 * hour) {
                val start = DayZone.startOfToday(s, t)
                val end = DayZone.nextMidnight(s, t)
                assertTrue(start <= t && t < end)
                assertTrue(end - start in 23 * hour..25 * hour)
                assertEquals(start, DayZone.midnightAtOrAfter(cairo, start))
                t += hour / 2
            }
            from = change.instant
        }
    }

    @Test fun theFirstMidnightAtOrAfterIsExact() {
        val midnight = ZonedDateTime.of(2026, 12, 2, 0, 0, 0, 0, ZoneId.of(cairo)).toInstant().toEpochMilli()
        assertEquals(midnight, DayZone.midnightAtOrAfter(cairo, midnight))
        assertEquals(midnight + 24 * hour, DayZone.midnightAtOrAfter(cairo, midnight + 1))
        assertEquals(midnight, DayZone.midnightAtOrAfter(cairo, midnight - 1))
        assertEquals(midnight, DayZone.midnight(cairo, midnight + 24 * hour - 1))
    }

    @Test fun anUnknownZoneFallsBackToThePhonesZoneAndDoesNotThrow() {
        val t = 1_796_198_400_000L
        assertEquals(DayZone.midnight(ZoneId.systemDefault().id, t), DayZone.midnight("Not/AZone", t))
    }

    @Test fun aDamagedZoneLineIsNotRead() {
        assertNull(DayZone.decode(null))
        assertNull(DayZone.decode(""))
        assertNull(DayZone.decode("|Asia/Tokyo|1|2"))
        assertNull(DayZone.decode("Africa/Cairo||abc|0"))
        assertNull(DayZone.decode("Africa/Cairo||0|x"))
        assertNull(DayZone.decode("Africa/Cairo||0"))
        assertNull(DayZone.decode("Africa/Cairo||0|0|extra"))
        val s = DayZoneState(cairo, "Asia/Tokyo", 5, 9)
        assertEquals(s, DayZone.decode(DayZone.encode(s)))
        assertEquals(DayZoneState(cairo), DayZone.decode(DayZone.encode(DayZoneState(cairo))))
    }

    @Test fun readingTheSameZoneAgainChangesNothing() {
        val s = DayZone.next(null, cairo, 0)
        assertEquals(s, DayZone.next(s, cairo, 5 * hour))
    }

    // ---- Bedtime and the late-night window ----

    private fun cairoAt(h: Int, m: Int = 0): Long =
        ZonedDateTime.of(2026, 12, 2, h, m, 0, 0, ZoneId.of(cairo)).toInstant().toEpochMilli()

    @Test fun bedtimeStartsOnItsMinuteAndEndsOnItsMinute() {
        val b = Bedtime(true, 22 * 60, 6 * 60)
        val z = ZoneId.of(cairo)
        assertFalse(BedtimeRules.active(b, cairoAt(21, 59), z))
        assertTrue(BedtimeRules.active(b, cairoAt(22, 0), z))
        assertTrue(BedtimeRules.active(b, cairoAt(5, 59), z))
        assertFalse(BedtimeRules.active(b, cairoAt(6, 0), z))
        assertEquals(cairoAt(6, 0), BedtimeRules.endsAt(b, cairoAt(5, 59), z))
        assertNull(BedtimeRules.endsAt(b, cairoAt(6, 0), z))
        assertEquals(cairoAt(6, 0) + 24 * hour, BedtimeRules.endsAt(b, cairoAt(23, 0), z))
    }

    @Test fun theLongestAndShortestNightsAreAllowedAndNothingPast() {
        assertTrue(BedtimeRules.valid(Bedtime(true, 20 * 60, 8 * 60)))
        assertFalse(BedtimeRules.valid(Bedtime(true, 20 * 60, 8 * 60 + 1)))
        assertTrue(BedtimeRules.valid(Bedtime(true, 23 * 60 + 45, 15)))
        assertFalse(BedtimeRules.valid(Bedtime(true, 23 * 60 + 45, 14)))
        assertFalse(BedtimeRules.valid(Bedtime(true, 600, 600))) // the same start and end is no night
        assertFalse(BedtimeRules.valid(Bedtime(true, -1, 360)))
    }

    @Test fun theLateNightWindowWrapsAroundMidnight() {
        assertTrue(NightWindow.contains(23 * 60))
        assertTrue(NightWindow.contains(0))
        assertTrue(NightWindow.contains(59))
        assertFalse(NightWindow.contains(60))
        assertFalse(NightWindow.contains(22 * 60 + 59))
        assertTrue(NightWindow.contains(-30)) // 23:30 the day before
        assertTrue(NightWindow.contains(24 * 60 + 30))
        assertTrue(NightWindow.coveredBy(Bedtime(true, 22 * 60, 6 * 60)))
        assertFalse(NightWindow.coveredBy(Bedtime(true, 23 * 60 + 30, 6 * 60)))
        assertFalse(NightWindow.coveredBy(Bedtime(false, 22 * 60, 6 * 60)))
    }

    // ---- The guarded clock ----

    @Test fun aRunningClockThatGoesBackOnTheSameBootAddsNothingAndNeverPassesTheDate() {
        val m = ClockMark(10_000, 5_000, "b")
        assertEquals(10_000L, GuardedClock.now(m, 50_000, 4_000, "b"))
        assertEquals(9_000L, GuardedClock.now(m, 9_000, 6_000, "b"))
        assertFalse(GuardedClock.lowered(m, 1, 4_000, "b"))
        assertFalse(GuardedClock.lowered(m, 1, 6_000, "other"))
    }

    @Test fun aDamagedClockMarkIsNotRead() {
        assertNull(GuardedClock.decode(null))
        assertNull(GuardedClock.decode(""))
        assertNull(GuardedClock.decode("1|2"))
        assertNull(GuardedClock.decode("x|2|b"))
        assertNull(GuardedClock.decode("1|y|b"))
        assertEquals(ClockMark(1, 2, "b|c"), GuardedClock.decode("1|2|b|c"))
        assertNull(GuardedClock.decode("1~x|2|b"))
        assertEquals(ClockMark(1, 2, "b", behindMs = 3), GuardedClock.decode("1~3|2|b"))
        val m = ClockMark(-5, 7, "")
        assertEquals(m, GuardedClock.decode(GuardedClock.encode(m)))
    }

    // ---- The lock's saved text ----

    @Test fun aPinHashWithEqualsSignsIsReadWhole() {
        val s = LockState(pinHash = "v2:600000:c2FsdA==:aGFzaA==", mode = Mode.Guardian, bootId = "a=b")
        val back = LockStateCodec.decode(LockStateCodec.encode(s))
        assertEquals(s.pinHash, back.pinHash)
        assertEquals("a=b", back.bootId)
    }

    @Test fun damagedLockNumbersReadBackOnTheSafeSide() {
        val longest = LockEngine.LOCK_BASE_MS shl 10
        val s = LockStateCodec.decode("mode=test\nfails=-3\nlockRemainingMs=-9\nremovalCredited=-50\nremovalTotal=1000")
        assertEquals(0, s.fails)
        assertEquals(0L, s.lockRemainingMs)
        assertEquals(RemovalState(0, 1000), s.removal)
        assertEquals(longest, LockStateCodec.decode("mode=guardian\nlockRemainingMs=${Long.MAX_VALUE}").lockRemainingMs)
    }

    @Test fun aDamagedGuardianWaitNeverReadsBackShorterThanFortyEightHours() {
        val day = 24L * 3600 * 1000
        assertEquals(LockEngine.REMOVAL_MS, LockStateCodec.decode("mode=guardian\ndelayMs=$day").delayMs)
        // The trial keeps what it saved: only Guardian has the 48-hour floor.
        assertEquals(day, LockStateCodec.decode("mode=test\ndelayMs=$day").delayMs)
        val cut = LockStateCodec.decode("mode=guardian\nremovalCredited=900\nremovalTotal=1000").removal
        assertEquals(RemovalState(900, LockEngine.REMOVAL_MS), cut)
        val week = 7 * day
        assertEquals(RemovalState(5, week), LockStateCodec.decode("mode=guardian\nremovalCredited=5\nremovalTotal=$week").removal)
        assertEquals(RemovalState(0, 1), LockStateCodec.decode("mode=test\nremovalCredited=0\nremovalTotal=1").removal)
    }

    @Test fun aRemovalWithoutALengthIsNoRemoval() {
        assertNull(LockStateCodec.decode("mode=guardian\nremovalCredited=5\nremovalTotal=0").removal)
        assertNull(LockStateCodec.decode("mode=guardian\nremovalCredited=5").removal)
        assertNull(LockStateCodec.decode("mode=guardian\nremovalTotal=5").removal)
    }

    @Test fun aWaitLengthTheAppDoesNotOfferReadsAsFortyEightHours() {
        assertEquals(LockEngine.REMOVAL_MS, LockStateCodec.decode("mode=guardian\ndelayMs=1").delayMs)
        assertEquals(LockEngine.REMOVAL_MS, LockStateCodec.decode("mode=guardian\ndelayMs=").delayMs)
        val week = 7L * 24 * 3600 * 1000
        assertEquals(week, LockStateCodec.decode("mode=guardian\ndelayMs=$week").delayMs)
        assertEquals(RemovalWait.Week, RemovalWait.of(week))
        assertEquals(RemovalWait.TwoDays, RemovalWait.of(1))
    }

    @Test fun aLineWithoutAKeyIsIgnored() {
        val s = LockStateCodec.decode("=guardian\nmode=test")
        assertEquals(Mode.Test, s.mode)
    }

    @Test fun anEmptyPinHashIsNoPin() {
        assertNull(LockStateCodec.decode("mode=unset\npinHash=").pinHash)
        assertNull(LockStateCodec.decode("mode=unset\npinHash=").mode)
    }

    @Test fun aNewLineInsideAValueCannotWriteAnotherLine() {
        val s = LockState(mode = Mode.Test, bootId = "x\nmode=guardian")
        assertEquals(Mode.Test, LockStateCodec.decode(LockStateCodec.encode(s)).mode)
    }

    // ---- Daily limits ----

    @Test fun theWarningStartsExactlyFiveMinutesBeforeTheEnd() {
        val warn = AppPrefs.LIMIT_WARN_MINUTES * 60_000L
        assertEquals(TimeLimits.State.Warn(warn), TimeLimits.state(15, 15 * 60_000L - warn))
        assertEquals(TimeLimits.State.Ok(warn + 1), TimeLimits.state(15, 15 * 60_000L - warn - 1))
        assertEquals(TimeLimits.State.Warn(1), TimeLimits.state(15, 15 * 60_000L - 1))
        assertEquals(TimeLimits.State.Ok(15 * 60_000L), TimeLimits.state(15, -5_000))
    }

    private fun ev(pkg: String, resumed: Boolean, at: Long, screen: String = "S") = TimeLimits.Event(pkg, screen, resumed, at)

    @Test fun eventsAfterNowAreNotCounted() {
        val used = TimeLimits.usedMs(listOf(ev("a", true, 1_000), ev("a", false, 9_000)), startMs = 0, nowMs = 5_000)
        assertEquals(4_000L, used["a"])
    }

    @Test fun aLongStayCountsOnlyTheCap() {
        val used = TimeLimits.usedMs(listOf(ev("a", true, 0), ev("a", false, 10 * hour)), 0, 11 * hour, maxSessionMs = 6 * hour)
        assertEquals(6 * hour, used["a"])
    }

    @Test fun aShutdownBeforeMidnightLeavesNothingInFront() {
        val e = listOf(ev("a", true, 100), TimeLimits.Event(TimeLimits.SHUTDOWN, null, false, 500))
        assertEquals(emptyMap<String, Long>(), TimeLimits.usedMs(e, startMs = 1_000, nowMs = 5_000))
    }

    // ---- Who decides, at the edges ----

    @Test fun theGateClosesAPausedApprovedAppAsGateClosed() {
        val rule = AppRule("a", allowed = true, pausedUntilMs = 10_000)
        assertEquals(Decision.GateClosed, AccessPolicy.decide(Mode.Guardian, rule, gateHealthy = false, nowMs = 0))
        assertEquals(Decision.ShowPause, AccessPolicy.decide(Mode.Guardian, rule, gateHealthy = true, nowMs = 0))
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.Test, rule.copy(hidden = true), gateHealthy = true, nowMs = 0))
    }

    @Test fun theGateCountsOnlyWhenTheFilterIsWanted() {
        assertTrue(Gate.healthy(dnsWanted = false, vpnRunning = false, lookupsBypass = true))
        assertFalse(Gate.healthy(dnsWanted = true, vpnRunning = true, lookupsBypass = true))
        assertFalse(Gate.healthy(dnsWanted = true, vpnRunning = false))
        assertTrue(Gate.healthy(dnsWanted = true, vpnRunning = true))
    }

    @Test fun aLooseningCostsThePinOnlyInGuardianModeAndATighteningNeverDoes() {
        for (c in Change.entries) {
            assertEquals(Friction.Instant, FrictionPolicy.of(c, null))
            assertEquals(Friction.Instant, FrictionPolicy.of(c, Mode.Test))
        }
        val loosen = setOf(Change.Loosen, Change.OpenSystemSettings, Change.ShowHidden)
        for (c in Change.entries) {
            assertEquals(if (c in loosen) Friction.Pin else Friction.Instant, FrictionPolicy.of(c, Mode.Guardian))
        }
        assertTrue(Mode.Guardian.rank > Mode.Test.rank)
    }

    @Test fun withTheFilterOffAGuardianGapStillNeedsAttention() {
        val i = HealthInputs(
            mode = Mode.Guardian,
            isDefaultHome = true,
            vpn = VpnState.Revoked,
            resolverReachable = false,
            pinSet = true,
            dnsWanted = false,
            guardOn = null,
        )
        assertEquals(ProtectionStatus.Checking, ProtectionHealth.evaluate(i))
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(i.copy(guardOn = true)))
        assertEquals(
            ProtectionStatus.NeedsAttention(listOf(Reason.UninstallUnprotected)),
            ProtectionHealth.evaluate(i.copy(guardOn = true, uninstallGuardOn = false)),
        )
    }

    @Test fun anUncheckedHomeIsNeverActive() {
        val i = HealthInputs(Mode.Test, isDefaultHome = null, vpn = VpnState.Running, resolverReachable = true, pinSet = false, lookupsReachFilter = true)
        assertEquals(ProtectionStatus.Checking, ProtectionHealth.evaluate(i))
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(i.copy(isDefaultHome = true)))
    }

    @Test fun aStoppedFilterIsNotCheckedForGoingAround() {
        // Only a running filter can be gone around; a stopped one says it stopped, not both.
        val i = HealthInputs(Mode.Test, true, VpnState.Stopped, resolverReachable = true, pinSet = false, lookupsReachFilter = false)
        assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.VpnStopped)), ProtectionHealth.evaluate(i))
    }
}

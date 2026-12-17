package com.ruwano.launcher.core

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BedtimeTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val night = Bedtime(on = true, startMin = 22 * 60, endMin = 6 * 60)

    private fun at(hour: Int, minute: Int = 0, day: Int = 4): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test fun aPlanAcrossMidnightRunsFromStartToEnd() {
        assertFalse(BedtimeRules.active(night, at(21, 59), utc))
        assertTrue(BedtimeRules.active(night, at(22, 0), utc))
        assertTrue(BedtimeRules.active(night, at(0, 30), utc))
        assertTrue(BedtimeRules.active(night, at(5, 59), utc))
        assertFalse(BedtimeRules.active(night, at(6, 0), utc))
        assertFalse(BedtimeRules.active(night, at(14, 0), utc))
    }

    @Test fun aPlanThatIsOffNeverRuns() {
        assertFalse(BedtimeRules.active(night.copy(on = false), at(23, 0), utc))
        assertNull(BedtimeRules.endsAt(night.copy(on = false), at(23, 0), utc))
    }

    @Test fun aNightIsHalfAnHourToTwelveHours() {
        assertTrue(BedtimeRules.valid(night))
        assertFalse(BedtimeRules.valid(night.copy(endMin = 22 * 60)))
        assertFalse(BedtimeRules.valid(night.copy(endMin = 22 * 60 + 20)))
        assertTrue(BedtimeRules.valid(night.copy(endMin = 10 * 60)))
        assertFalse(BedtimeRules.valid(night.copy(endMin = 10 * 60 + 1)))
    }

    @Test fun theEndIsTheNextMorning() {
        assertEquals(at(6, 0, day = 5), BedtimeRules.endsAt(night, at(23, 0), utc))
        assertEquals(at(6, 0, day = 5), BedtimeRules.endsAt(night, at(1, 0, day = 5), utc))
    }

    @Test fun aPlanInsideOneDayRunsFromStartToEnd() {
        val nap = Bedtime(on = true, startMin = 13 * 60, endMin = 15 * 60)
        assertFalse(BedtimeRules.active(nap, at(12, 59), utc))
        assertTrue(BedtimeRules.active(nap, at(13, 0), utc))
        assertTrue(BedtimeRules.active(nap, at(14, 59), utc))
        assertFalse(BedtimeRules.active(nap, at(15, 0), utc))
        assertEquals(at(15, 0), BedtimeRules.endsAt(nap, at(13, 30), utc))
        assertNull(BedtimeRules.endsAt(night, at(14, 0), utc))
    }

    @Test fun bedtimeFollowsThePhonesLocalTime() {
        val cairo: ZoneId = ZoneOffset.ofHours(2)
        // 20:00 UTC is 22:00 at +2, 04:00 UTC is 06:00 at +2.
        assertEquals(22 * 60, BedtimeRules.minuteOfDay(at(20, 0), cairo))
        assertTrue(BedtimeRules.active(night, at(20, 0), cairo))
        assertFalse(BedtimeRules.active(night, at(20, 0), utc))
        assertFalse(BedtimeRules.active(night, at(4, 0), cairo))
        assertTrue(BedtimeRules.active(night, at(4, 0), utc))
        // 23:00 local on the 4th ends at 06:00 local on the 5th, which is 04:00 UTC.
        assertEquals(at(4, 0, day = 5), BedtimeRules.endsAt(night, at(21, 0), cairo))
    }

    @Test fun anInvalidPlanNeverRunsEvenWhenOn() {
        val tooShort = Bedtime(on = true, startMin = 22 * 60, endMin = 22 * 60 + 10)
        assertFalse(BedtimeRules.active(tooShort, at(22, 5), utc))
        assertNull(BedtimeRules.endsAt(tooShort, at(22, 5), utc))
        assertFalse(BedtimeRules.valid(night.copy(startMin = Bedtime.DAY_MIN)))
        assertFalse(BedtimeRules.valid(night.copy(startMin = -60)))
        assertFalse(BedtimeRules.valid(night.copy(endMin = Bedtime.DAY_MIN)))
    }

    @Test fun anInvalidPlanCoversNothingAndAnInvalidCurrentOneIsCoveredByAnything() {
        val tooShort = Bedtime(on = true, startMin = 22 * 60, endMin = 22 * 60 + 10)
        assertFalse(BedtimeRules.covers(tooShort, night))
        assertTrue(BedtimeRules.covers(night, tooShort))
        assertTrue(BedtimeRules.covers(night.copy(on = false), tooShort))
    }

    @Test fun coveringMoreOfTheNightIsATightening() {
        assertTrue(BedtimeRules.covers(night, night.copy(on = false)))
        assertTrue(BedtimeRules.covers(night.copy(startMin = 21 * 60), night))
        assertTrue(BedtimeRules.covers(night.copy(endMin = 7 * 60), night))
        assertFalse(BedtimeRules.covers(night.copy(on = false), night))
        assertFalse(BedtimeRules.covers(night.copy(startMin = 23 * 60), night))
        // Moved later by an hour: as long, but it frees the first hour, so it is a loosening.
        assertFalse(BedtimeRules.covers(Bedtime(true, 23 * 60, 7 * 60), night))
    }

    @Test fun aLooserPlanWaitsUnlessImmediate() {
        val p = AppPrefs(bedtime = night)
        val shorter = night.copy(startMin = 23 * 60)
        val waiting = p.setBedtime(shorter, immediate = false, effectiveAtMs = 500)
        assertEquals(night, waiting.bedtime)
        assertEquals(shorter, waiting.bedtimePending)
        assertEquals(500L, waiting.bedtimePendingAtMs)
        assertEquals(shorter, waiting.resolveBedtimePending(apply = true, drop = false).bedtime)
        assertEquals(night, waiting.resolveBedtimePending(apply = false, drop = true).bedtime)
        assertNull(waiting.resolveBedtimePending(apply = false, drop = true).bedtimePending)
        assertEquals(shorter, p.setBedtime(shorter, immediate = true).bedtime)
    }

    @Test fun aTighterPlanAppliesAtOnceAndDropsAWaitingOne() {
        val p = AppPrefs(bedtime = night).setBedtime(night.copy(on = false), immediate = false, effectiveAtMs = 500)
        val longer = night.copy(startMin = 21 * 60)
        val next = p.setBedtime(longer, immediate = false, effectiveAtMs = 900)
        assertEquals(longer, next.bedtime)
        assertNull(next.bedtimePending)
        assertNull(next.bedtimePendingAtMs)
    }

    @Test fun anInvalidPlanIsRefused() {
        val p = AppPrefs(bedtime = night)
        assertEquals(p, p.setBedtime(night.copy(endMin = 22 * 60 + 10), immediate = true))
    }

    @Test fun thePlanAndItsWaitAreSaved() {
        val p = AppPrefs(bedtime = night, bedtimePending = night.copy(on = false), bedtimePendingAtMs = 1234L)
        val back = AppPrefsCodec.decode(AppPrefsCodec.encode(p))
        assertEquals(night, back.bedtime)
        assertEquals(night.copy(on = false), back.bedtimePending)
        assertEquals(1234L, back.bedtimePendingAtMs)
        // Older saves have no bedtime: it is off.
        assertEquals(Bedtime(), AppPrefsCodec.decode("fav=\n").bedtime)
        assertFalse(AppPrefsCodec.decode("bed=true:1320:1319\n").bedtime.on)
    }

    @Test fun endingProtectionTurnsBedtimeOff() {
        val cleared = AppPrefs(bedtime = night, bedtimePending = night, bedtimePendingAtMs = 1).clearRestrictions()
        assertFalse(cleared.bedtime.on)
        assertNull(cleared.bedtimePending)
    }

    private val apps = mapOf(
        "game" to AppInfo("Game", "game"),
        "com.android.dialer" to AppInfo("Phone", "com.android.dialer", essential = true),
        "com.android.camera" to AppInfo("Camera", "com.android.camera", essential = true),
        "com.android.settings" to AppInfo("Settings", "com.android.settings", essential = true),
    )

    private fun check(pkg: String, prefs: AppPrefs, bedtime: Boolean, pass: Boolean = false) =
        ForegroundPolicy.check(pkg, "com.ruwano.launcher", apps, prefs, Mode.Test, true, 5, bedtimeNow = bedtime, heldPass = pass)

    @Test fun bedtimeClosesEveryAppPhoneCameraAndSettingsToo() {
        for (pkg in apps.keys) assertEquals(pkg, ForegroundVerdict.Paused, check(pkg, AppPrefs(), bedtime = true))
        assertEquals(ForegroundVerdict.Ignore, check("com.android.dialer", AppPrefs(), bedtime = false))
        assertEquals(ForegroundVerdict.Ignore, check("com.ruwano.launcher", AppPrefs(), bedtime = true))
    }

    @Test fun aBreakClosesEveryAppLikeBedtimeButLetsTheTrustedCallAndAlarmPass() {
        val away = AppPrefs().startStepAway(15, 0)
        for (pkg in apps.keys) assertEquals(pkg, ForegroundVerdict.Paused, check(pkg, away, bedtime = false))
        // The phone app just after the trusted person's Call, or the clock app's alarm.
        assertEquals(ForegroundVerdict.Ignore, check("com.android.dialer", away, bedtime = false, pass = true))
        // Break and bedtime at once: the same pass still opens it.
        assertEquals(ForegroundVerdict.Ignore, check("com.android.dialer", away, bedtime = true, pass = true))
        assertEquals(ForegroundVerdict.Ignore, check("com.android.dialer", AppPrefs(), bedtime = true, pass = true))
    }

    @Test fun aBreakThatRanToItsEndSaysSoOnceWithItsLength() {
        val away = AppPrefs().startStepAway(30, 0)
        assertNull(away.stepAwayDone(1))
        assertEquals(30, away.stepAwayDone(30 * 60_000L))
        // Closed by the person, or ended early by the guardian or the trial: nothing more to say.
        assertNull(away.endStepAway().stepAwayDone(30 * 60_000L))
        // Kept across a restart.
        assertEquals(30, AppPrefsCodec.decode(AppPrefsCodec.encode(away)).stepAwayDone(30 * 60_000L))
    }

    @Test fun endingABreakOpensTheAppsAgain() {
        val ended = AppPrefs().startStepAway(15, 0).endStepAway()
        assertFalse(ended.stepAwayActive(1))
        assertEquals(ForegroundVerdict.Ignore, check("game", ended, bedtime = false))
    }
}

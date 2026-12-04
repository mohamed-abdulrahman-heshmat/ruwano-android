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

    private fun check(pkg: String, prefs: AppPrefs, bedtime: Boolean) =
        ForegroundPolicy.check(pkg, "com.ruwano.launcher", apps, prefs, Mode.SelfLock, true, 5, bedtimeNow = bedtime)

    @Test fun bedtimeClosesEveryAppPhoneCameraAndSettingsToo() {
        for (pkg in apps.keys) assertEquals(pkg, ForegroundVerdict.Paused, check(pkg, AppPrefs(), bedtime = true))
        assertEquals(ForegroundVerdict.Ignore, check("com.android.dialer", AppPrefs(), bedtime = false))
        assertEquals(ForegroundVerdict.Ignore, check("com.ruwano.launcher", AppPrefs(), bedtime = true))
    }

    @Test fun aBreakKeepsPhoneAndCameraButNotSettings() {
        val away = AppPrefs().startStepAway(15, 0)
        assertEquals(ForegroundVerdict.Ignore, check("com.android.dialer", away, bedtime = false))
        assertEquals(ForegroundVerdict.Ignore, check("com.android.camera", away, bedtime = false))
        assertEquals(ForegroundVerdict.Paused, check("com.android.settings", away, bedtime = false))
        assertEquals(ForegroundVerdict.Paused, check("game", away, bedtime = false))
    }

    @Test fun bedtimeQuietsNotificationsButNeverACall() {
        val on = AppPrefs(quietNotifications = true)
        val phone = apps.getValue("com.android.dialer")
        fun silence(call: Boolean) =
            NotificationQuiet.silence(phone.packageName, call, "com.ruwano.launcher", phone, on, Mode.SelfLock, true, 5, bedtimeNow = true)
        assertTrue(silence(call = false))
        assertFalse(silence(call = true))
    }
}

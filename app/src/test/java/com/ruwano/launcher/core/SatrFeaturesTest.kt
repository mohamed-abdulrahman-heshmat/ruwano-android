package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteListTest {
    private val list = SiteList.parse(sequenceOf("# comment", "Example-Adult.com", "", "bad.org"))

    /** A closed site is saved as a code: the saved list must not show the sites a child looked up. */
    @Test fun closedSitesAreSavedAsCodesNotNames() {
        val key = SiteList.storedKey("example-adult.com")
        assertEquals(64, key.length)
        assertTrue(SiteList.isStoredKey(key))
        assertFalse(key.contains("example"))
        assertEquals(key, SiteList.storedKey("example-adult.com"))
        assertFalse(key == SiteList.storedKey("example-adult.org"))
        // A name saved by an earlier version is not mistaken for a code.
        assertFalse(SiteList.isStoredKey("example-adult.com"))
        // SHA-256 of "abc", so the code stays the same across versions.
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", SiteList.storedKey("abc"))
    }

    @Test fun listedCoversSubdomains() {
        assertTrue(SiteList.listed("www.example-adult.com.", list))
        assertTrue(SiteList.listed("cdn.x.bad.org", list))
        assertFalse(SiteList.listed("notbad.org", list))
        assertFalse(SiteList.listed("org", list))
    }

    @Test fun commonServicesAndLocalNamesAreNotAsked() {
        assertFalse(SiteList.worthAsking("www.google.com"))
        assertFalse(SiteList.worthAsking("r3---sn.googlevideo.com"))
        assertFalse(SiteList.worthAsking("1.2.3.4"))
        assertFalse(SiteList.worthAsking("printer.local"))
        assertFalse(SiteList.worthAsking("4.3.2.1.in-addr.arpa"))
        assertFalse(SiteList.worthAsking("localhost"))
        assertTrue(SiteList.worthAsking("some-new-site.net"))
    }

    @Test fun checkNameIsTheRegistrablePart() {
        assertEquals("site.com", SiteList.checkName("a.b.site.com"))
        assertEquals("site.com", SiteList.checkName("www.site.com"))
        assertEquals("site.co.uk", SiteList.checkName("img.site.co.uk"))
        assertEquals("site.com", SiteList.checkName("site.com"))
    }

    @Test fun verdictRoundTripAndFreshness() {
        val v = SiteList.Verdict(true, 1000)
        assertEquals(v, SiteList.Verdict.decode(v.encode()))
        assertNull(SiteList.Verdict.decode("x:1"))
        assertNull(SiteList.Verdict.decode("1:abc"))
        assertTrue(v.fresh(1000 + SiteList.CACHE_MS - 1))
        assertFalse(v.fresh(1000 + SiteList.CACHE_MS))
        assertFalse(v.fresh(999)) // clock moved back: ask again
    }

    @Test fun answerParsing() {
        assertEquals(true, SiteList.parseAnswer("bad.com", true, mapOf("www.bad.com" to true)))
        assertEquals(false, SiteList.parseAnswer("ok.com", true, mapOf("ok.com" to false)))
        assertEquals(false, SiteList.parseAnswer("ok.com", true, mapOf("other.com" to true)))
        assertNull(SiteList.parseAnswer("x.com", false, mapOf("x.com" to true)))
        assertNull(SiteList.parseAnswer("x.com", true, null))
    }
}

class TimeLimitsTest {
    private val app = AppInfo(label = "Game", packageName = "com.game")
    private val phone = AppInfo(label = "Phone", packageName = "com.phone", essential = true)
    private val apps = mapOf(app.packageName to app, phone.packageName to phone)

    @Test fun onlyOfferedLengthsAreSaved() {
        val p = AppPrefs().setDailyLimit("com.game", 30).setDailyLimit("com.other", 7)
        assertEquals(mapOf("com.game" to 30), p.dailyLimitMin)
        assertEquals(emptyMap<String, Int>(), p.setDailyLimit("com.game", null).dailyLimitMin)
    }

    @Test fun codecKeepsLimitsAndDropsBadOnes() {
        val p = AppPrefs().setDailyLimit("com.game", 60)
        val back = AppPrefsCodec.decode(AppPrefsCodec.encode(p))
        assertEquals(p.dailyLimitMin, back.dailyLimitMin)
        assertEquals(emptyMap<String, Int>(), AppPrefsCodec.decode("limit=com.x:7,com.y:abc").dailyLimitMin)
        assertEquals(emptyMap<String, Int>(), AppPrefsCodec.decode("fav=a").dailyLimitMin)
    }

    @Test fun pruneDropsLimitsOfRemovedApps() {
        val p = AppPrefs().setDailyLimit("com.game", 60).setDailyLimit("com.gone", 15)
        assertEquals(setOf("com.game"), p.prune(setOf("com.game"), 0).dailyLimitMin.keys)
    }

    @Test fun states() {
        assertEquals(TimeLimits.State.NoLimit, TimeLimits.state(null, 999_999))
        assertTrue(TimeLimits.state(15, 0) is TimeLimits.State.Ok)
        assertTrue(TimeLimits.state(15, 11 * 60_000L) is TimeLimits.State.Warn)
        assertEquals(TimeLimits.State.Used, TimeLimits.state(15, 15 * 60_000L))
        assertEquals(TimeLimits.State.Used, TimeLimits.state(15, 16 * 60_000L))
    }

    @Test fun essentialsAndRuwanoNeverLimited() {
        val p = AppPrefs(dailyLimitMin = mapOf("com.game" to 15, "com.phone" to 15, "own" to 15))
        assertEquals(15, TimeLimits.applies("com.game", "own", apps, p, 0))
        assertNull(TimeLimits.applies("com.phone", "own", apps, p, 0))
        assertNull(TimeLimits.applies("own", "own", apps, p, 0))
        assertNull(TimeLimits.applies(null, "own", apps, p, 0))
    }
}

class LimitLooseningTest {
    private val pkg = "com.game"
    private val midnight = 1_000_000L

    @Test fun firstAndShorterLimitsApplyAtOnce() {
        val p = AppPrefs().setDailyLimit(pkg, 60, immediate = false, nowMs = 10, effectiveAtMs = midnight)
        assertEquals(60, p.limitFor(pkg, 10))
        val shorter = p.setDailyLimit(pkg, 30, immediate = false, nowMs = 20, effectiveAtMs = midnight)
        assertEquals(30, shorter.limitFor(pkg, 20))
        assertNull(shorter.waitingLimit(pkg, 20))
    }

    @Test fun longerOrNoLimitWaitsForTomorrowInSelfLock() {
        val p = AppPrefs().setDailyLimit(pkg, 30)
        val longer = p.setDailyLimit(pkg, 120, immediate = false, nowMs = 10, effectiveAtMs = midnight)
        assertEquals(30, longer.limitFor(pkg, midnight - 1))
        assertEquals(PendingLimit(120, midnight), longer.waitingLimit(pkg, 10))
        assertEquals(120, longer.limitFor(pkg, midnight))
        val none = p.setDailyLimit(pkg, null, immediate = false, nowMs = 10, effectiveAtMs = midnight)
        assertEquals(30, none.limitFor(pkg, midnight - 1))
        assertNull(none.limitFor(pkg, midnight))
        // Once the day has come, the change is settled for good.
        assertEquals(emptyMap<String, Int>(), none.settleLimits(midnight).dailyLimitMin)
    }

    @Test fun makingItStricterCancelsAWaitingLooserLimit() {
        val p = AppPrefs().setDailyLimit(pkg, 60)
            .setDailyLimit(pkg, null, immediate = false, nowMs = 10, effectiveAtMs = midnight)
            .setDailyLimit(pkg, 15, immediate = false, nowMs = 20, effectiveAtMs = midnight)
        assertEquals(15, p.limitFor(pkg, midnight + 5))
    }

    @Test fun guardianChangeIsImmediate() {
        val p = AppPrefs().setDailyLimit(pkg, 30).setDailyLimit(pkg, null, immediate = true, nowMs = 10)
        assertNull(p.limitFor(pkg, 10))
    }

    @Test fun waitingLimitSurvivesSaving() {
        val p = AppPrefs().setDailyLimit(pkg, 30).setDailyLimit(pkg, 180, immediate = false, nowMs = 1, effectiveAtMs = midnight)
        assertEquals(p, AppPrefsCodec.decode(AppPrefsCodec.encode(p)))
        assertEquals(emptyMap<String, PendingLimit>(), AppPrefsCodec.decode("plimit=x:7:5,y:abc").pendingLimit)
    }
}

class UsedTimeTest {
    private fun ev(pkg: String, screen: String, resumed: Boolean, at: Long) = TimeLimits.Event(pkg, screen, resumed, at)

    @Test fun sumsSessionsAndCountsAnOpenApp() {
        val used = TimeLimits.usedMs(
            listOf(ev("a", "A1", true, 100), ev("a", "A1", false, 300), ev("b", "B1", true, 400)),
            startMs = 0, nowMs = 1000,
        )
        assertEquals(200L, used["a"])
        assertEquals(600L, used["b"])
    }

    @Test fun movingBetweenScreensOfOneAppDoesNotStopItsTime() {
        val used = TimeLimits.usedMs(
            listOf(ev("a", "A1", true, 100), ev("a", "A2", true, 200), ev("a", "A1", false, 210), ev("a", "A2", false, 500)),
            startMs = 0, nowMs = 1000,
        )
        assertEquals(400L, used["a"])
    }

    @Test fun appOpenSinceBeforeMidnightCountsFromMidnight() {
        val used = TimeLimits.usedMs(listOf(ev("a", "A1", false, 250)), startMs = 100, nowMs = 1000)
        assertEquals(150L, used["a"])
    }

    @Test fun pauseThenStopOfTheSameScreenCountsOnce() {
        val used = TimeLimits.usedMs(
            listOf(ev("a", "A1", true, 100), ev("a", "A1", false, 300), ev("a", "A1", false, 320)),
            startMs = 0, nowMs = 1000,
        )
        assertEquals(200L, used["a"])
    }
}

class CoverRulesTest {
    private fun a(l: Float, t: Float, r: Float, b: Float, s: Float, k: CoverKind = CoverKind.Face) = CoverArea(l, t, r, b, s, k)

    @Test fun keepsOnlyStrongAndRemovesOverlaps() {
        val kept = CoverRules.keep(
            listOf(a(0f, 0f, .5f, .5f, .9f), a(.01f, .01f, .5f, .5f, .8f), a(.6f, .6f, .9f, .9f, .3f), a(.6f, .6f, .9f, .9f, .5f, CoverKind.Person)),
        )
        assertEquals(2, kept.size)
        assertEquals(.9f, kept[0].score)
        assertEquals(CoverKind.Person, kept[1].kind)
    }

    @Test fun growStaysInsideThePicture() {
        val g = CoverRules.grow(a(0f, 0f, 1f, 1f, 1f))
        assertEquals(0f, g.left); assertEquals(0f, g.top); assertEquals(1f, g.right); assertEquals(1f, g.bottom)
    }

    @Test fun trackerKeepsCoversWhileScreenIsStillAndClearsWhenItMoves() {
        val t = CoverTracker()
        val still = IntArray(256) { 100 }
        val face = a(.4f, .4f, .6f, .6f, .9f)
        assertEquals(1, t.update(still, listOf(face), 0).size)
        // Our own cover hides the face on the next frame: nothing moved, so it stays.
        assertEquals(1, t.update(still, emptyList(), 100).size)
        val moved = IntArray(256) { 200 }
        t.update(moved, emptyList(), 200)
        assertEquals(0, t.update(IntArray(256) { 10 }, emptyList(), 300).size)
    }
}

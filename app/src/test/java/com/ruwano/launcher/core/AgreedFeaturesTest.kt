package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The three features agreed from the Windows comparison (owner, 2026-12-04): the note, the activity log, the report. */
class AgreedFeaturesTest {
    // ---- The note on the "Not available" page ----

    @Test fun noteKeepsItsAuthorAndText() {
        val note = PersonalNote("You chose this.\nOne day at a time.", byGuardian = false)
        assertEquals(note, PersonalNote.decode(PersonalNote.encode(note)))
        val guardian = PersonalNote("نحن فخورون بك", byGuardian = true)
        assertEquals(guardian, PersonalNote.decode(PersonalNote.encode(guardian)))
    }

    @Test fun blankNoteIsNoNote() {
        assertNull(PersonalNote.encode(PersonalNote("  \n ", byGuardian = true)))
        assertNull(PersonalNote.encode(null))
        assertNull(PersonalNote.decode(null))
        assertNull(PersonalNote.decode(""))
        assertNull(PersonalNote.decode("g\n   "))
    }

    @Test fun noteIsCutAtTheLimitAndLosesLongGaps() {
        assertEquals(PersonalNote.MAX_CHARS, PersonalNote.limit("a".repeat(1000)).length)
        assertEquals("a\n\nb", PersonalNote.limit("a\n\n\n\n\nb"))
        assertEquals("hello", PersonalNote.clean("\n  hello  \n"))
    }

    @Test fun noteNeverEndsInHalfAnEmoji() {
        // 279 letters and an emoji (two chars): the emoji does not fit, and none of it is kept.
        val cut = PersonalNote.limit("a".repeat(PersonalNote.MAX_CHARS - 1) + "😀")
        assertEquals("a".repeat(PersonalNote.MAX_CHARS - 1), cut)
        // One that fits whole stays whole.
        assertEquals("ab😀", PersonalNote.limit("ab😀"))
    }

    @Test fun damagedNoteReadsAsNone() {
        assertNull(PersonalNote.decode("x\nhello"))
        assertNull(PersonalNote.decode("hello"))
    }

    // ---- The activity log ----

    @Test fun logRoundTripsEveryKind() {
        val events = ActivityKind.entries.mapIndexed { i, k ->
            ActivityEvent(1_000L * i, k, if (k == ActivityKind.FilterBack) 500L else null)
        }
        assertEquals(events, ActivityLog.decode(ActivityLog.encode(events)))
    }

    @Test fun logCodesAreUnique() {
        assertEquals(ActivityKind.entries.size, ActivityKind.entries.map { it.code }.toSet().size)
    }

    @Test fun logSkipsLinesItDoesNotKnow() {
        val text = "10\tfilter-off\nbroken\n20\tsomething-new\n30\tfilter-back\t10\n40\tpin-wrong\tnot-a-time\n50\tguard-off"
        assertEquals(
            listOf(
                ActivityEvent(10, ActivityKind.FilterOff),
                ActivityEvent(30, ActivityKind.FilterBack, 10),
                ActivityEvent(50, ActivityKind.GuardOff),
            ),
            ActivityLog.decode(text),
        )
        assertTrue(ActivityLog.decode(null).isEmpty())
        assertTrue(ActivityLog.decode("").isEmpty())
    }

    @Test fun logKeepsTheNewest() {
        var log = emptyList<ActivityEvent>()
        for (i in 1..ActivityLog.KEEP + 20) log = ActivityLog.append(log, ActivityEvent(i.toLong(), ActivityKind.PinWrong))
        assertEquals(ActivityLog.KEEP, log.size)
        assertEquals(21L, log.first().atMs)
        assertEquals((ActivityLog.KEEP + 20).toLong(), log.last().atMs)
    }

    @Test fun logShowsTheOrderItWasWrittenIn() {
        // The date was set back between the two: written order wins over time.
        val log = listOf(ActivityEvent(5_000, ActivityKind.DateChanged), ActivityEvent(1_000, ActivityKind.PinWrong))
        assertEquals(ActivityKind.PinWrong, ActivityLog.newestFirst(log).first().kind)
    }

    @Test fun onlyRealDateChangesAreNoted() {
        assertFalse(ActivityLog.dateJumpWorthNoting(0))
        assertFalse(ActivityLog.dateJumpWorthNoting(5 * 60_000L))
        assertFalse(ActivityLog.dateJumpWorthNoting(-5 * 60_000L))
        assertTrue(ActivityLog.dateJumpWorthNoting(ActivityLog.DATE_JUMP_MS))
        assertTrue(ActivityLog.dateJumpWorthNoting(-3 * 3_600_000L))
    }

    // ---- The support report ----

    private val facts = ReportFacts(
        appVersion = "0.6.14", androidVersion = "9", sdk = 28, maker = "INFINIX", model = "X650C", mode = Mode.Guardian,
        removal = "not started", isHome = true, uninstallGuard = "admin", batteryUnrestricted = null,
        filterWanted = true, filterRunning = true, lookupsReachFilter = false, settingsGuard = true,
        watcherWanted = true, watcherRunning = false, coverRunning = false, quietNotifications = true,
        closeSharing = true, closeAi = false, bedtimeOn = true, approvedApps = 12, hiddenApps = 0, pausedApps = 1, silencedApps = 2,
        dailyLimits = 2, language = "ar",
    )

    @Test fun reportSaysTheStatesInPlainLines() {
        val text = SupportReport.text(facts)
        assertTrue(text.startsWith("Ruwano 0.6.14 for Android\n"))
        assertTrue(text, text.contains("mode: guardian"))
        assertTrue(text, text.contains("website filter: running, lookups go around it"))
        assertTrue(text, text.contains("app watcher: wanted, permission missing"))
        assertTrue(text, text.contains("battery unrestricted: unknown"))
        assertTrue(text, text.contains("apps: 12 approved, 0 hidden, 1 paused, 2 with a daily limit"))
    }

    @Test fun reportNeverClaimsAFilterThatDoesNotRun() {
        val down = SupportReport.text(facts.copy(filterRunning = false, lookupsReachFilter = null))
        assertTrue(down, down.contains("website filter: wanted, not running"))
        val off = SupportReport.text(facts.copy(filterWanted = false, filterRunning = false))
        assertTrue(off, off.contains("website filter: off"))
    }

    @Test fun reportUsesNoBlockingWords() {
        val text = SupportReport.text(facts).lowercase()
        for (word in listOf("blocked", "banned", "forbidden")) assertFalse(word, text.contains(word))
    }
}

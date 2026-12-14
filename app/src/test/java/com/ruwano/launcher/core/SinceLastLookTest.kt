package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SinceLastLookTest {
    private val log = listOf(
        ActivityEvent(1, ActivityKind.PinWrong),
        ActivityEvent(2, ActivityKind.FilterOff),
        ActivityEvent(3, ActivityKind.FilterBack, 2),
        ActivityEvent(4, ActivityKind.GuardOff),
    )

    @Test
    fun countsOnlyTheNewestAndThoseThatNeedALook() {
        assertEquals(SinceLastLook(2, 1), ActivityLog.sinceLastLook(log, 2))
        assertEquals(SinceLastLook(4, 3), ActivityLog.sinceLastLook(log, 4))
    }

    @Test
    fun nothingNewIsZero() {
        assertEquals(SinceLastLook(0, 0), ActivityLog.sinceLastLook(log, 0))
        assertEquals(SinceLastLook(0, 0), ActivityLog.sinceLastLook(emptyList(), 5))
    }

    @Test
    fun moreThanTheLogKeepsIsTheWholeLog() {
        assertEquals(SinceLastLook(4, 3), ActivityLog.sinceLastLook(log, 900))
    }
}

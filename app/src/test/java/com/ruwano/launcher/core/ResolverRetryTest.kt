package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The filter's service is asked again soon at first, then less often, and never less than once a minute. */
class ResolverRetryTest {
    private var now = 0L
    private val retry = ResolverRetry { now }

    /** Seconds until the next try is due, which is then made. */
    private fun waited(): Long {
        val from = now
        while (!retry.due()) now += 1_000
        return (now - from) / 1_000
    }

    @Test fun theWaitGrowsToAMinuteAndStaysThere() {
        assertEquals(listOf(0L, 10L, 20L, 40L, 60L, 60L), List(6) { waited() })
    }

    @Test fun anAnswerOrANewNetworkStartsOver() {
        repeat(4) { waited() }
        assertFalse(retry.due())
        retry.reset()
        assertTrue(retry.due())
        assertEquals(10L, waited())
    }
}

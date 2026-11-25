package com.ruwano.launcher.core

import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Self-lock's pending removals are called off when the phone moves to Guardian mode (LooseningWaits). */
class KeepAllTest {
    @Test
    fun keepAllCallsOffEveryPendingRemoval() {
        val list = CustomBlocks()
            .add(CustomBlocks.siteKey("a.com")).add(CustomBlocks.wordKey("abc")).add(CustomBlocks.ONLINE_CHECK)
            .remove(CustomBlocks.siteKey("a.com"), immediate = false, nowMs = 0)
            .remove(CustomBlocks.ONLINE_CHECK, immediate = false, nowMs = 0)
        val kept = list.keepAll()
        val later = CustomBlocks.REMOVE_DELAY_MS + 1
        assertTrue(kept.closes("a.com", later))
        assertTrue(kept.closes("abcd.net", later))
        assertTrue(kept.onlineCheck(later))
        assertNull(kept.removingAt(CustomBlocks.siteKey("a.com")))
        assertSame(kept, kept.keepAll())
    }
}

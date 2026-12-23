package com.ruwano.launcher.data

import com.ruwano.launcher.data.screen.ScrollFeed
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which copy of the cover helper the scroll reports come from. */
class ScrollFeedTest {
    private val old = Any()
    private val new = Any()

    @After fun over() {
        ScrollFeed.up(this)
        ScrollFeed.down(this)
    }

    @Test fun aLateGoodbyeOfAnOlderCopyLeavesTheNewOneConnected() {
        ScrollFeed.up(old)
        ScrollFeed.up(new)
        ScrollFeed.report(1_000_000_000L, "com.example", 40)
        ScrollFeed.down(old)
        assertTrue(ScrollFeed.isConnected)
        assertNotNull(ScrollFeed.moved(900_000_000L, 1_000_000_000L))
    }

    @Test fun theOneThatIsConnectedEndsIt() {
        ScrollFeed.up(old)
        ScrollFeed.down(old)
        assertFalse(ScrollFeed.isConnected)
        assertNull(ScrollFeed.moved(900_000_000L, 1_000_000_000L))
        // Android ends a service twice: unbound, then destroyed.
        ScrollFeed.down(old)
        assertFalse(ScrollFeed.isConnected)
    }
}

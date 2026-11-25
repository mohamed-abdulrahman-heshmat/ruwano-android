package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomBlocksLimitTest {
    private fun full(): CustomBlocks =
        (1..CustomBlocks.MAX_ENTRIES).fold(CustomBlocks()) { b, i -> b.add(CustomBlocks.siteKey("site$i.com")) }

    @Test fun aFullListTakesNoMoreOwnSitesOrWords() {
        val b = full()
        assertEquals(CustomBlocks.MAX_ENTRIES, b.entries.size)
        assertFalse(CustomBlocks.siteKey("one-more.com") in b.add(CustomBlocks.siteKey("one-more.com")).entries)
        assertFalse(CustomBlocks.wordKey("extra") in b.add(CustomBlocks.wordKey("extra")).entries)
    }

    @Test fun aFullListStillTakesTheSiteGroupAndTheCheckSwitch() {
        val b = full().add(CustomBlocks.packKey(SitePack.Ai)).add(CustomBlocks.ONLINE_CHECK)
        assertTrue(CustomBlocks.packKey(SitePack.Ai) in b.entries)
        assertTrue(CustomBlocks.ONLINE_CHECK in b.entries)
    }

    @Test fun switchesDoNotUseUpRoomForOwnSites() {
        val b = CustomBlocks().add(CustomBlocks.ONLINE_CHECK).add(CustomBlocks.packKey(SitePack.Ai))
        val filled = (1..CustomBlocks.MAX_ENTRIES).fold(b) { x, i -> x.add(CustomBlocks.siteKey("site$i.com")) }
        assertEquals(CustomBlocks.MAX_ENTRIES + 2, filled.entries.size)
    }

    @Test fun anEntryAlreadyThereCanBeAddedAgainWhenFull() {
        val b = full()
        assertEquals(b, b.add(CustomBlocks.siteKey("site1.com")))
    }
}

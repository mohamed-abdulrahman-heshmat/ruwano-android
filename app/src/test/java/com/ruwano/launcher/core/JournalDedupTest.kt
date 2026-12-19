package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** A damaged journal file with one id on two lines reads back as one entry: the journal list is keyed by id. */
class JournalDedupTest {
    @Test
    fun twoLinesWithOneIdReadBackAsOneEntry() {
        val text = "1\t1000\t\tfirst\n1\t2000\t\tagain\n2\t3000\tCalm\tother"
        val j = JournalCodec.decode(text)
        assertEquals(listOf(2L, 1L), j.entries.map { it.id })
        assertEquals("first", j.entries.single { it.id == 1L }.text)
    }

    @Test
    fun aNewEntryAfterADuplicateGetsAFreshId() {
        val j = JournalCodec.decode("5\t1000\t\ta\n5\t2000\t\tb")
        assertEquals(6L, j.nextId())
    }
}

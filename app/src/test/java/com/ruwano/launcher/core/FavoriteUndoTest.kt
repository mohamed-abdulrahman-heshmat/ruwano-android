package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Undo of a favorite taken off Home puts it back where it was. */
class FavoriteUndoTest {
    @Test
    fun undoPutsTheFavoriteBackAtItsPlace() {
        val p = AppPrefs(favorites = listOf("a.a", "b.b", "c.c"))
        val removed = p.toggleFavorite("b.b")
        assertEquals(listOf("a.a", "b.b", "c.c"), removed.restoreFavorite("b.b", 1).favorites)
    }

    @Test
    fun undoAfterTheListChangedStillFitsIt() {
        val p = AppPrefs(favorites = listOf("a.a", "c.c"))
        assertEquals(listOf("a.a", "c.c", "z.z"), p.restoreFavorite("z.z", 9).favorites)
    }

    @Test
    fun undoOfAFavoriteAlreadyBackChangesNothing() {
        val p = AppPrefs(favorites = listOf("a.a", "b.b"))
        assertEquals(p, p.restoreFavorite("b.b", 0))
    }

    @Test
    fun undoOnAFullHomeChangesNothing() {
        val full = AppPrefs(favorites = (1..AppPrefs.MAX_FAVORITES).map { "p$it.x" })
        assertEquals(full, full.restoreFavorite("new.app", 0))
    }
}

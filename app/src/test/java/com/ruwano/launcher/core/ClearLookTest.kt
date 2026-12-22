package com.ruwano.launcher.core

import com.ruwano.launcher.core.ClearWindows.Kind
import com.ruwano.launcher.core.ClearWindows.Window
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A look at the app without the covers in the picture (Android 14 and later), and what it changes for the covers. */
class ClearLookTest {
    private val w = 1000
    private val h = 2000

    private fun app(id: Int = 1, layer: Int = 1, l: Int = 0, t: Int = 0, r: Int = w, b: Int = h) = Window(id, Kind.App, layer, l, t, r, b)

    private fun face(l: Float, t: Float, r: Float, b: Float) = CoverArea(l, t, r, b, 0.9f, CoverKind.Face)

    private fun grid(base: Int) = IntArray(256) { base }

    @Test fun theAppThatFillsTheScreenIsLookedAt() {
        val bar = Window(2, Kind.System, 5, 0, 0, w, 80)
        val target = ClearWindows.pick(listOf(app(), bar), w, h)
        assertEquals(1, target?.id)
        assertEquals(0.04f, target!!.over.single().bottom, 1e-4f)
    }

    @Test fun theCoversThemselvesDoNotCount() {
        val cover = Window(9, Kind.Other, 9, 0, 0, w, h)
        val target = ClearWindows.pick(listOf(cover, app()), w, h)
        assertEquals(1, target?.id)
        assertTrue(target!!.over.isEmpty())
    }

    @Test fun aDialogSplitScreenOrTheShadeGoesTheOrdinaryWay() {
        assertNull("dialog", ClearWindows.pick(listOf(app(), app(id = 2, layer = 2, l = 100, t = 700, r = 900, b = 1300)), w, h))
        assertNull("split", ClearWindows.pick(listOf(app(b = 1000), app(id = 2, layer = 2, t = 1000)), w, h))
        assertNull("shade", ClearWindows.pick(listOf(app(), Window(3, Kind.System, 5, 0, 0, w, 1800)), w, h))
        assertNull("nothing", ClearWindows.pick(emptyList(), w, h))
    }

    @Test fun theKeyboardIsLeftOutOfTheLook() {
        val target = ClearWindows.pick(listOf(app(), Window(4, Kind.Keyboard, 5, 0, 1200, w, h)), w, h)
        assertNotNull(target)
        assertTrue(CoverRules.hidden(face(0.4f, 0.7f, 0.6f, 0.8f), target!!.over))
        assertFalse(CoverRules.hidden(face(0.4f, 0.2f, 0.6f, 0.3f), target.over))
    }

    @Test fun aPictureGoesWhereItsWindowIs() {
        assertEquals(ClearWindows.Place(0, 0, w, h), ClearWindows.place(w, h, app(t = 80), w, h))
        assertEquals(ClearWindows.Place(0, 80, w, h), ClearWindows.place(w, 1920, app(t = 80), w, h))
        assertNull("scaled by Android", ClearWindows.place(500, 1000, app(), w, h))
    }

    @Test fun aSeeThroughWindowIsNotTheWholeStory() {
        val solid = IntArray(10_000) { 0xff102030.toInt() }
        assertFalse(ClearWindows.seeThrough(solid))
        assertTrue(ClearWindows.seeThrough(solid.copyOf().also { it.fill(0, 0, 5_000) }))
        assertTrue(ClearWindows.seeThrough(IntArray(0)))
    }

    @Test fun withNoCoverTheSharedScreenIsClearEnough() {
        assertEquals(LookHow.Plain, ClearPacing().how(ready = true, coversUp = false, moving = true, now = 10_000))
        assertEquals(LookHow.Plain, ClearPacing().how(ready = false, coversUp = true, moving = true, now = 10_000))
    }

    @Test fun betweenTwoClearPicturesAMovingPageIsStillLookedAt() {
        val p = ClearPacing()
        assertEquals(LookHow.Clear, p.how(true, true, true, 10_000))
        p.asked(10_000)
        p.done(true, 10_050)
        assertEquals(LookHow.Plain, p.how(true, true, true, 10_100))
        assertEquals(LookHow.Wait, p.how(true, true, false, 10_100))
        assertEquals(LookHow.Clear, p.how(true, true, false, 10_000 + ClearPacing.GAP_MS))
    }

    @Test fun afterAFailureTheOrdinaryLooksGoOnAlone() {
        val p = ClearPacing()
        p.asked(10_000)
        p.done(false, 10_000)
        assertFalse(p.trusted(true, 10_100))
        assertEquals(LookHow.Plain, p.how(true, true, false, 10_400))
        assertEquals(LookHow.Clear, p.how(true, true, false, 10_000 + ClearPacing.RETRY_MS))
        p.asked(10_600)
        p.done(false, 10_600)
        assertFalse("the pause grows", p.usable(true, 10_600 + ClearPacing.RETRY_MS))
        p.asked(12_000)
        p.done(true, 12_000)
        assertTrue(p.trusted(true, 12_100))
        assertFalse("too long ago", p.trusted(true, 12_001 + ClearPacing.TRUST_MS))
        assertFalse("helper off", p.trusted(false, 12_100))
    }

    @Test fun aFilmThatNeverStopsMovingIsStillCovered() {
        val late = LateLooks()
        assertFalse("one move: let go", late.usable(changed = true, left = false))
        late.done(changed = true, left = false)
        assertTrue("again: taken as it is", late.usable(changed = true, left = false))
        assertFalse("another screen: never", late.usable(changed = true, left = true))
        late.done(changed = false, left = false)
        assertFalse("a still page starts anew", late.usable(changed = true, left = false))
    }

    @Test fun aCoverStaysWhileItsFaceIsSeenUnderIt() {
        val t = CoverTracker()
        val woman = face(0.1f, 0.1f, 0.3f, 0.3f)
        t.update(grid(100), listOf(woman), 0)
        repeat(5) { assertFalse(t.clearLook(listOf(face(0.12f, 0.1f, 0.3f, 0.28f)), limit = 2)) }
        assertEquals(1, t.current.size)
    }

    @Test fun aCoverWithNobodyUnderItGoesAfterTheLooksThatSearchTheWholeScreen() {
        val t = CoverTracker()
        t.update(grid(100), listOf(face(0.1f, 0.1f, 0.3f, 0.3f)), 0)
        assertTrue("one more look to be sure", t.clearLook(emptyList(), limit = 2))
        assertEquals(1, t.current.size)
        assertFalse(t.clearLook(emptyList(), limit = 2))
        assertTrue(t.current.isEmpty())
    }

    @Test fun aQuickLookSaysNothingAboutSmallFacesAndPeople() {
        val t = CoverTracker()
        val small = face(0.1f, 0.1f, 0.14f, 0.13f)
        val body = CoverArea(0.5f, 0.3f, 0.8f, 0.9f, 0.9f, CoverKind.Person)
        val large = face(0.1f, 0.5f, 0.3f, 0.6f)
        t.update(grid(100), listOf(small, body, large), 0)
        assertFalse("a quick look asks for no other", t.clearLook(emptyList(), limit = 1, full = false))
        assertEquals(listOf(small, body), t.current)
    }

    @Test fun theWholeScreenCoverIsNotTakenDownByALook() {
        val t = CoverTracker()
        t.update(grid(100), listOf(CoverArea(0f, 0f, 1f, 1f, 1f, CoverKind.Person)), 0)
        assertFalse(t.clearLook(emptyList(), limit = 1))
        assertEquals(1, t.current.size)
    }

    @Test fun aCoverDoesNotTrembleOverAStillFace() {
        val up = face(0.1f, 0.1f, 0.3f, 0.3f)
        val almost = face(0.102f, 0.1f, 0.301f, 0.302f)
        assertEquals(0.1f, CoverRules.steady(listOf(almost), listOf(up)).single().left, 0f)
        val moved = face(0.2f, 0.1f, 0.4f, 0.3f)
        assertEquals(moved, CoverRules.steady(listOf(moved), listOf(up)).single())
    }

    @Test fun aLookPutOffIsStillDone() {
        val p = CoverPacing()
        assertEquals(CoverPass.Detect, p.next(changed = true, waiting = false, turns = 1))
        p.postponed()
        assertEquals(CoverPass.Detect, p.next(changed = false, waiting = false, turns = 1))
        assertEquals(CoverPass.Rest, p.next(changed = false, waiting = false, turns = 1))
    }
}

package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverSettleTest {
    private val cells = IntArray(256) { 200 }

    private fun face(x: Float, top: Float, bottom: Float, guessed: Boolean = true) = CoverArea(
        x + 0.15f, top + 0.02f, x + 0.27f, top + 0.06f, 0.9f, CoverKind.Face,
        photo = Extent(x, top, x + 0.4f, bottom, 255, 255), guessed = guessed,
    )

    private fun tracker(vararg areas: CoverArea) = CoverTracker().apply { update(cells, areas.toList(), 0L) }

    private val right = CoverTracker.Place(0f, seen = true)
    private val unknown = CoverTracker.Place(0f, seen = false)

    @Test fun `a cover moves to its photo, and is no guess once the next check saw it there`() {
        val t = tracker(face(0.06f, 0.30f, 0.42f), face(0.54f, 0.30f, 0.42f))
        val wrong = t.settle { if (it.left < 0.5f) CoverTracker.Place(0.05f, seen = true) else right }
        assertEquals(1, wrong.size)
        assertEquals(0.37f, wrong[0].second!!.top, 0.001f)
        assertEquals(listOf(0.37f, 0.32f), t.current.map { (it.top * 100).toInt() / 100f })
        // It could have been moved wrongly: a look that finds the photo elsewhere takes its place until it was seen there.
        assertEquals(listOf(true, false), t.current.map { it.guessed })
        assertTrue(t.settle { right }.isEmpty())
        assertTrue(t.current.none { it.guessed })
    }

    @Test fun `one that nobody can tell stays, still a guess`() {
        val t = tracker(face(0.06f, 0.30f, 0.42f))
        assertTrue(t.settle { unknown }.isEmpty())
        assertTrue(t.current.single().guessed)
    }

    @Test fun `a cover takes the photo as it is seen now`() {
        val a = face(0.06f, 0.30f, 0.42f)
        val t = tracker(a)
        val photo = a.photo!!.copy(top = 0.28f)
        val wrong = t.settle { CoverTracker.Place(0f, seen = true, photo = photo) }
        assertEquals(a.copy(photo = photo, guessed = false), wrong.single().second)
        assertEquals(photo, t.current.single().photo)
        assertTrue(t.settle { CoverTracker.Place(0f, seen = true, photo = photo) }.isEmpty())
    }

    @Test fun `a cover takes in the rest of its photo, the others stay as they are`() {
        val (a, b) = face(0.06f, 0.30f, 0.42f) to face(0.54f, 0.30f, 0.42f)
        val t = tracker(a, b)
        val longer = a.photo!!.copy(bottom = 0.5f)
        val grown = t.extend { longer.takeIf { _ -> it == a } }
        assertEquals(listOf(a to a.copy(photo = longer)), grown)
        assertEquals(listOf(a.copy(photo = longer), b), t.current)
        assertTrue(t.extend { null }.isEmpty())
    }

    @Test fun `one whose way is not known goes on the next look`() {
        val t = tracker(face(0.06f, 0.30f, 0.42f, guessed = false))
        assertEquals(null, t.settle { CoverTracker.Place(null, seen = true) }.single().second)
        assertTrue(t.update(cells, emptyList(), 100L).isEmpty())
    }

    @Test fun `of two guesses over one photo the one the page confirms stays`() {
        // The owner's phone, 2026-12-22: one face found on two frames of a scroll, 44 pixels apart, kept two covers.
        val good = face(0.54f, 0.313f, 0.384f)
        val off = face(0.54f, 0.368f, 0.452f)
        for (order in listOf(listOf(good, off), listOf(off, good))) {
            val t = tracker(*order.toTypedArray())
            val wrong = t.settle { if (it.top < 0.36f) right else unknown }
            assertEquals(off to null, wrong.single())
            assertEquals(listOf(good.copy(guessed = false)), t.update(cells, emptyList(), 100L))
        }
    }

    @Test fun `a guess goes as soon as a look at the still page finds the photo it is on`() {
        // The owner's phone, 2026-12-23: the guess lay 55 pixels low, over the name and the button, for as long as the page stood.
        val t = tracker(face(0.06f, 0.381f, 0.498f), face(0.54f, 0.381f, 0.498f))
        val now = face(0.06f, 0.312f, 0.43f, guessed = false)
        assertEquals(listOf(now, face(0.54f, 0.381f, 0.498f)), t.update(cells, listOf(now), 100L))
        // Another guess, or one that only touches it, does not.
        assertEquals(2, tracker(face(0.06f, 0.381f, 0.498f)).update(cells, listOf(now.copy(guessed = true)), 100L).size)
        assertEquals(2, tracker(face(0.06f, 0.42f, 0.54f)).update(cells, listOf(now), 100L).size)
    }

    @Test fun `a look that saw the covers before they were put right keeps the other faces it found`() {
        val from = face(0.06f, 0.66f, 0.78f)
        val to = face(0.06f, 0.63f, 0.74f)
        val strip = face(0.06f, 0.63f, 0.66f)
        val other = face(0.54f, 0.35f, 0.47f)
        assertEquals(listOf(other), CoverRules.besideMoved(listOf(strip, other), listOf(from, to)))
        val all = listOf(strip, other)
        assertTrue(CoverRules.besideMoved(all, emptyList()) === all)
    }

    @Test fun `of two covers part of a photo apart none is sure, and the next look decides`() {
        // The owner's phone, 2026-12-23: each hid the side of the other that would have told which one was wrong.
        val old = face(0.06f, 0.374f, 0.491f, guessed = false)
        val new = face(0.06f, 0.313f, 0.430f)
        val t = tracker(old, new)
        assertEquals(new to null, t.settle { right }.single())
        assertTrue(t.current.first { it.photo == old.photo }.guessed)
        val now = new.copy(guessed = false)
        assertEquals(listOf(now), t.update(cells, listOf(now), 100L))
    }

    @Test fun `of two guesses that the page both shows the one found last stays`() {
        val new = face(0.06f, 0.313f, 0.430f)
        val old = face(0.06f, 0.374f, 0.491f)
        val t = tracker(old)
        t.update(cells, listOf(new), 100L)
        assertEquals(old to null, t.settle { right }.single())
        assertEquals(listOf(new), t.update(cells, emptyList(), 200L))
    }

    @Test fun `two people in one picture both keep a cover`() {
        // No edge of the picture was seen: each face has a part of it, and the parts overlap.
        fun part(top: Float, guessed: Boolean) =
            CoverArea(0.4f, top, 0.5f, top + 0.08f, 0.9f, CoverKind.Face, photo = Extent(0.2f, top - 0.16f, 0.7f, top + 0.24f), guessed = guessed)
        val first = part(0.3f, guessed = false)
        val second = part(0.5f, guessed = true)
        assertTrue(CoverRules.sharesPhoto(first, second))
        assertEquals(2, tracker(second).update(cells, listOf(first), 100L).size)
        assertTrue(tracker(first, second).settle { unknown }.isEmpty())
        assertTrue(tracker(first, second.copy()).settle { right }.isEmpty())
        // Side by side in one that was cut short at an old cover: its edges above and below say nothing about the other.
        val left = face(0.06f, 0.3f, 0.42f, guessed = false)
        val beside = left.copy(left = 0.50f, right = 0.62f, photo = left.photo!!.copy(left = 0.3f, right = 0.9f), guessed = true)
        assertTrue(CoverRules.sharesPhoto(left, beside))
        assertEquals(2, tracker(beside).update(cells, listOf(left), 100L).size)
    }

    @Test fun `two faces in one photo stay sure of their place`() {
        val a = face(0.06f, 0.30f, 0.42f)
        val b = a.copy(left = 0.30f, right = 0.40f)
        val t = tracker(a, b)
        t.settle { right }
        assertTrue(t.current.none { it.guessed })
    }

    @Test fun `a whole person keeps the cover when a small photo of the face is found`() {
        val person = CoverArea(0.30f, 0.20f, 0.70f, 0.80f, 0.8f, CoverKind.Person, carried = true, guessed = true)
        val now = face(0.30f, 0.22f, 0.30f, guessed = false)
        assertEquals(listOf(now, person), tracker(person).update(cells, listOf(now), 100L))
        assertTrue(tracker(person, now).settle { if (it == now) right else unknown }.isEmpty())
    }

    @Test fun `a person whose photo's cover is cut back beside an open face keeps a cover`() {
        val woman = CoverArea(0.30f, 0.32f, 0.40f, 0.38f, 0.9f, CoverKind.Face, photo = Extent(0.1f, 0.3f, 0.9f, 0.6f))
        val man = CoverArea(0.55f, 0.32f, 0.65f, 0.38f, 0.9f, CoverKind.Face)
        val body = CoverArea(0.22f, 0.31f, 0.58f, 0.6f, 0.8f, CoverKind.Person)
        assertEquals(listOf(woman), CoverRules.drawn(listOf(woman, body)))
        assertEquals(listOf(woman, body), CoverRules.drawn(listOf(woman, body), uncovered = listOf(man)))
    }

    @Test fun `a person in the photo of a covered face gets no cover of its own`() {
        val f = face(0.54f, 0.74f, 0.86f)
        val person = CoverArea(0.60f, 0.74f, 0.86f, 0.86f, 0.61f, CoverKind.Person)
        assertEquals(listOf(f), CoverRules.drawn(listOf(f, person)))
        val taller = person.copy(bottom = 0.95f)
        assertEquals(listOf(f, taller), CoverRules.drawn(listOf(f, taller)))
        val bare = f.copy(photo = null)
        assertEquals(listOf(bare, person), CoverRules.drawn(listOf(bare, person)))
    }

    @Test fun `a guess over a photo known to be there goes, two that nobody can tell both stay`() {
        val known = face(0.54f, 0.313f, 0.43f, guessed = false)
        val guess = face(0.54f, 0.368f, 0.452f)
        assertEquals(guess to null, tracker(known, guess).settle { unknown }.single())
        assertTrue(tracker(face(0.54f, 0.313f, 0.43f), guess).settle { unknown }.isEmpty())
        // The page confirms the guess and not the other.
        assertTrue(tracker(known, guess).settle { if (it.guessed) right else unknown }.isEmpty())
        // The one it would give way to is wrong itself: the face keeps a cover.
        val left = tracker(known, guess).settle { if (it.guessed) unknown else CoverTracker.Place(null, seen = true) }
        assertFalse(left.any { it.first == guess })
    }
}

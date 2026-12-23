package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The judges' answers are kept by place. They must follow the page, must never pass to another face that came to
 * the same place (the next profile picture in a list must be judged itself), and must not come and go because
 * the detector draws a slightly different box for the same face each time.
 */
class JudgeMemoryPlaceTest {
    private val w = 100
    private val h = 200

    private fun face(top: Float, left: Float = 0.1f) = CoverArea(left, top, left + 0.4f, top + 0.2f, 0.9f, CoverKind.Face)

    /** A frame whose pixels inside [area] follow [pattern] (0..1 across the area), grey elsewhere. */
    private fun frame(area: CoverArea, pattern: (Float, Float) -> Int): IntArray = IntArray(w * h) { i ->
        val x = (i % w + 0.5f) / w
        val y = (i / w + 0.5f) / h
        val v = if (x in area.left..area.right && y in area.top..area.bottom) {
            pattern((x - area.left) / area.width, (y - area.top) / area.height).coerceIn(0, 255)
        } else {
            128
        }
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    /** A "face": a light oval, two dark eyes, a dark mouth. [dx] moves the features a little. */
    private fun faceA(dx: Float = 0f): (Float, Float) -> Int = { x, y ->
        val fx = x - dx
        when {
            (fx - 0.3f) * (fx - 0.3f) + (y - 0.35f) * (y - 0.35f) < 0.01f -> 30
            (fx - 0.7f) * (fx - 0.7f) + (y - 0.35f) * (y - 0.35f) < 0.01f -> 30
            y in 0.7f..0.78f && fx in 0.35f..0.65f -> 40
            (fx - 0.5f) * (fx - 0.5f) + (y - 0.5f) * (y - 0.5f) < 0.2f -> 200
            else -> 90
        }
    }

    /** Another "face": dark hair over the top half, a light chin. */
    private val faceB: (Float, Float) -> Int = { x, y -> if (y < 0.45f) 25 + (x * 40).toInt() else 220 - (y * 60).toInt() }

    private fun lookOn(px: IntArray): (CoverArea) -> FloatArray? = { a -> FaceLook.of(px, w, h, a) }

    private val open: (CoverArea) -> Boolean = { false }

    @Test
    fun anotherFaceAtTheSamePlaceDoesNotTakeTheAnswer() {
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        memory.store(place, female = 0.05f, child = 0f, now = 0, look = lookOn(frame(place, faceA()))(place))
        // The page jumped (a scroll too fast to measure): a woman now sits where the man was.
        memory.verify(1, open, lookAt = lookOn(frame(place, faceB)))
        assertNull("she must be judged herself", memory.annotate(listOf(place), now = 1).single().female)
    }

    @Test
    fun theSameFaceKeepsItsAnswerWhileItMovesALittle() {
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        memory.store(place, female = 0.05f, child = 0f, now = 0, look = lookOn(frame(place, faceA()))(place))
        var dx = 0f
        repeat(5) { t ->
            dx += 0.02f
            val px = frame(place, faceA(dx))
            memory.verify(1, open, lookAt = lookOn(px))
            assertNotNull("frame $t", memory.annotate(listOf(place), now = t + 1L, lookAt = lookOn(px)).single().female)
        }
    }

    @Test
    fun aSecondBoxForTheSameFaceTakesItsAnswer() {
        // Owner's phone: the quick look and the full look found one face with two different boxes. The second
        // box must take the answer of the first, or the face stays covered under a cover nobody can lift.
        val memory = JudgeMemory()
        val box1 = CoverArea(0.09f, 0.32f, 0.89f, 0.68f, 0.94f, CoverKind.Face)
        val box2 = CoverArea(0.11f, 0.32f, 0.83f, 0.64f, 0.69f, CoverKind.Face)
        val px = frame(box1, faceA())
        memory.store(box1, female = 0.08f, child = 0f, now = 0, look = lookOn(px)(box1))
        repeat(4) { t ->
            val box = if (t % 2 == 0) box2 else box1
            memory.verify(1, open, lookAt = lookOn(px))
            assertEquals("pass $t", 0.08f, memory.annotate(listOf(box), now = t + 1L, lookAt = lookOn(px)).single().female!!, 1e-6f)
        }
    }

    @Test
    fun aPlaceUnderACoverIsNotCheckedAndKeepsItsAnswer() {
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        memory.store(place, female = 0.05f, child = 0f, now = 0, look = lookOn(frame(place, faceA()))(place))
        // The frame shows Ruwano's cover there (a blur): it says nothing about the face.
        memory.verify(1, { true }, lookAt = lookOn(frame(place, faceB)))
        assertNotNull(memory.peek(place, now = 1).female)
    }

    @Test
    fun aBlankPlaceKeepsTheAnswerUntilTheNextLookDecides() {
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        memory.store(place, female = 0.05f, child = 0f, now = 0, look = lookOn(frame(place, faceA()))(place))
        memory.verify(1, open, lookAt = lookOn(frame(place) { _, _ -> 200 }))
        assertNotNull(memory.peek(place, now = 1).female)
        memory.verify(1, open, lookAt = lookOn(frame(place, faceB)))
        assertNull(memory.peek(place, now = 2).female)
    }

    @Test
    fun peekingAtACoverReadsTheAnswerWithoutKeepingItAlive() {
        val memory = JudgeMemory(keepMs = 100)
        val place = face(top = 0.3f)
        memory.store(place, female = 0.05f, child = 0f, now = 0)
        assertEquals(0.05f, memory.peek(place, now = 90).female!!, 1e-6f)
        assertNull(memory.peek(place, now = 150).female)
        assertNull(memory.annotate(listOf(place), now = 150).single().female)
    }

    @Test
    fun anAnswerForAPictureCutBeforeAScrollLandsWhereTheFaceIsNow() {
        val memory = JudgeMemory()
        val cut = face(top = 0.5f)
        val now = face(top = 0.4f)
        val since = memory.mark()
        memory.shift(0.1f)
        memory.store(cut, female = 0.1f, child = 0f, now = 0, since = since, look = listLook)
        // Checked at the place the scroll took it to, where the face is.
        memory.verify(1, open) { a -> if (a.top == now.top) listLook else null }
        assertEquals(0.1f, memory.annotate(listOf(now), now = 1).single().female!!, 1e-6f)
        assertNull("the place the face left keeps no answer", memory.annotate(listOf(cut), now = 1).single().female)
    }

    @Test
    fun anAnswerThatLandsWhereTheFaceIsNoLongerIsDroppedByTheCheck() {
        // The judge worked while the page jumped by an amount nobody measured: the answer lands at the old place,
        // where another face is now, and the first check of that place drops it.
        val memory = JudgeMemory()
        val cut = face(top = 0.3f)
        val lookAtCut = lookOn(frame(cut, faceA()))(cut)
        val since = memory.mark()
        memory.store(cut, female = 0.05f, child = 0f, now = 0, since = since, look = lookAtCut)
        memory.verify(1, open, lookAt = lookOn(frame(cut, faceB)))
        assertNull(memory.annotate(listOf(cut), now = 1).single().female)
    }

    @Test
    fun aResetDropsAnswersBeingWorkedOut() {
        val memory = JudgeMemory()
        val cut = face(top = 0.5f)
        val since = memory.mark()
        memory.reset()
        memory.store(cut, female = 0.1f, child = 0f, now = 0, since = since)
        assertNull(memory.annotate(listOf(cut), now = 1).single().female)
    }

    @Test
    fun whenTooMuchHappenedSinceTheCutTheAnswerIsDropped() {
        val memory = JudgeMemory()
        val cut = face(top = 0.5f)
        val since = memory.mark()
        repeat(500) { memory.shift(0f) }
        assertNull(memory.place(cut, since))
    }

    @Test
    fun aFaceThatScrolledOffTheScreenIsNotPlaced() {
        val memory = JudgeMemory()
        val cut = face(top = 0.05f)
        val since = memory.mark()
        memory.shift(0.3f)
        assertNull(memory.place(cut, since))
    }

    @Test
    fun aLookIsTheSameInOtherLightAndDifferentForAnotherFace() {
        val place = face(top = 0.3f)
        val a = lookOn(frame(place, faceA()))(place)!!
        val brighter = lookOn(frame(place) { x, y -> faceA()(x, y) / 2 + 100 })(place)!!
        assertTrue(FaceLook.compare(a, brighter)!! >= FaceLook.SAME)
        assertTrue(FaceLook.compare(a, lookOn(frame(place, faceB))(place)!!)!! < FaceLook.SAME)
    }

    @Test
    fun aFlatPlaceCannotBeToldFromAFaceAndATinyOneHasNoLook() {
        val place = face(top = 0.3f)
        val flat = lookOn(frame(place) { _, _ -> 77 })(place)!!
        val a = lookOn(frame(place, faceA()))(place)!!
        assertNull("blank now: the next look decides", FaceLook.compare(a, flat))
        assertEquals("blank before, a picture now: changed", 0f, FaceLook.compare(flat, a)!!, 1e-6f)
        assertEquals(1f, FaceLook.compare(flat, flat)!!, 1e-6f)
        assertNull(FaceLook.of(IntArray(w * h), w, h, CoverArea(0.1f, 0.1f, 0.12f, 0.12f, 1f, CoverKind.Face)))
    }

    @Test
    fun aPlacePartlyUnderACoverIsComparedOnWhatShows() {
        // A neighbour's cover over the right third of the place: the look leaves those blocks out.
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        memory.store(place, female = 0.05f, child = 0f, now = 0, look = lookOn(frame(place, faceA()))(place))
        val cover = listOf(CoverArea(place.left + place.width * 0.66f, 0f, 1f, 1f, 1f, CoverKind.Face))
        // The same face, its right third under a cover drawn as flat grey: kept.
        val sameUnder = frame(place) { x, y -> if (x > 0.66f) 128 else faceA()(x, y) }
        memory.verify(1, open) { a -> FaceLook.of(sameUnder, w, h, a, cover) }
        assertNotNull(memory.peek(place, now = 1).female)
        // Another face there, the same cover: the parts that show differ, the answer goes.
        val otherUnder = frame(place) { x, y -> if (x > 0.66f) 128 else faceB(x, y) }
        memory.verify(2, open) { a -> FaceLook.of(otherUnder, w, h, a, cover) }
        assertNull(memory.peek(place, now = 2).female)
    }

    @Test
    fun aCoveredFacesAnswerStaysAliveUnderItsCover() {
        val memory = JudgeMemory(keepMs = 100)
        val place = face(top = 0.3f)
        memory.store(place, female = 0.9f, child = 0f, now = 0, look = lookOn(frame(place, faceA()))(place))
        // Covered for longer than answers are kept: still known when the cover comes down.
        for (t in 50L..500L step 50L) memory.verify(t, { true }, lookAt = lookOn(frame(place, faceB)))
        assertEquals(0.9f, memory.annotate(listOf(place), now = 520, lookAt = lookOn(frame(place, faceA()))).single().female!!, 1e-6f)
    }

    /** Two looks that are alike, but not closely: like two profile pictures in the same frame of a list (0.78). */
    private val listLook = FloatArray(FaceLook.N * FaceLook.N) { i -> 120f + 60f * kotlin.math.sin(i * 0.7f) }
    private val neighbourLook = FloatArray(listLook.size) { i -> listLook[i] + 38f * kotlin.math.cos(i * 2.3f) }

    @Test
    fun theFixtureLooksAreAlikeButNotClose() {
        val alike = FaceLook.compare(listLook, neighbourLook)!!
        assertTrue("alike $alike", alike >= FaceLook.SAME && alike < FaceLook.SURE)
    }

    @Test
    fun afterAnUnmeasuredMoveAnAnswerWaitsUntilItsFaceShowsAgain() {
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        memory.store(place, female = 0.05f, child = 0f, now = 0, look = listLook)
        memory.unsure()
        // Not given to a face, and no cover comes down on its word.
        assertNull(memory.annotate(listOf(place), now = 1).single().female)
        assertNull(memory.peek(place, now = 1).female)
        // The place shows the same picture: the answer is used again.
        memory.verify(2, open) { listLook }
        assertNotNull(memory.annotate(listOf(place), now = 2).single().female)
    }

    @Test
    fun afterAnUnmeasuredMoveAPlaceThatOnlyLooksAlikeLosesItsAnswer() {
        // Before the move the same check lets the answer stay: the look is alike enough for a face that moved.
        val still = JudgeMemory()
        val place = face(top = 0.3f)
        still.store(place, female = 0.05f, child = 0f, now = 0, look = listLook)
        still.verify(1, open) { neighbourLook }
        assertNotNull(still.peek(place, now = 1).female)
        // After a move nobody measured, the woman who came to the man's place must be judged herself.
        val moved = JudgeMemory()
        moved.store(place, female = 0.05f, child = 0f, now = 0, look = listLook)
        moved.unsure()
        assertEquals(1, moved.verify(1, open) { neighbourLook })
        assertNull(moved.annotate(listOf(place), now = 1).single().female)
    }

    @Test
    fun aPictureCutBeforeAnUnmeasuredMoveIsCheckedBeforeItsAnswerIsUsed() {
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        val since = memory.mark()
        memory.unsure()
        memory.store(place, female = 0.05f, child = 0f, now = 1, since = since, look = listLook)
        assertNull(memory.peek(place, now = 1).female)
        memory.verify(2, open) { listLook }
        assertNotNull(memory.peek(place, now = 2).female)
    }

    @Test
    fun afterAMeasuredScrollTheAnswerIsCheckedAtItsNewPlace() {
        val place = face(top = 0.5f)
        val moved = face(top = 0.4f)
        // Measured right: the face is at the new place, and keeps its answer on that frame.
        val right = JudgeMemory()
        right.store(place, female = 0.05f, child = 0f, now = 0, look = listLook)
        right.shift(0.1f)
        right.verify(1, open) { a -> if (a.top == moved.top) listLook else null }
        assertNotNull(right.annotate(listOf(moved), now = 1).single().female)
        // Measured one repeat off on a page that repeats: a picture that is only alike is there, judged itself.
        val off = JudgeMemory()
        off.store(place, female = 0.05f, child = 0f, now = 0, look = listLook)
        off.shift(0.1f)
        off.verify(1, open) { neighbourLook }
        assertNull(off.annotate(listOf(moved), now = 1).single().female)
    }

    @Test
    fun theAnswerForAPictureReachesTheCoverThatWaitsForItWhereverThePageWent() {
        val memory = JudgeMemory()
        val found = face(top = 0.5f)
        val tracker = CoverTracker()
        val still = IntArray(256) { 100 }
        tracker.update(still, listOf(found.copy(picture = 1L)), 0)
        val since = memory.mark()
        // The page scrolls on, then moves by something nobody measured, before the face is judged.
        tracker.shift(0.1f)
        memory.shift(0.1f)
        memory.unsure()
        memory.store(found, female = 0.02f, child = 0f, now = 1, since = since, look = listLook, picture = 1L)
        // By place there is nothing to say: the face is under its cover, so its look cannot be checked.
        val cover = tracker.current.single()
        memory.verify(2, { true }) { null }
        assertNull(memory.peek(cover, now = 2).female)
        // By picture there is.
        assertEquals(1L, cover.picture)
        assertEquals(0.02f, memory.answered(1L, cover)!!.female!!, 1e-6f)
        memory.bring(1L, cover, now = 2)
        tracker.drop { it.picture == 1L }
        assertTrue(tracker.current.isEmpty())
        // The same face shows under it: it keeps the answer and gets no cover again.
        memory.verify(3, open) { listLook }
        val again = memory.annotate(listOf(cover.copy(picture = null)), now = 3).single()
        assertEquals(0.02f, again.female!!, 1e-6f)
        // And its picture, so it is still known after the next scroll.
        assertEquals(1L, again.picture)
    }

    @Test
    fun aScrollMeasuredAFewPixelsOffKeepsTheAnswerAtTheFacesRealPlace() {
        // The page went 0.1 up; the face shows 0.005 lower than that says.
        val real = face(top = 0.405f)
        fun after(shown: FloatArray, off: Float = real.top): JudgeMemory = JudgeMemory().also { m ->
            m.store(face(top = 0.5f), female = 0.05f, child = 0f, now = 0, look = listLook)
            m.shift(0.1f)
            m.verify(1, open) { a -> if (kotlin.math.abs(a.top - off) < 0.001f) shown else neighbourLook }
        }
        val kept = after(listLook)
        assertEquals(0.05f, kept.annotate(listOf(real), now = 1).single().female!!, 1e-6f)
        // At its real place from now on.
        assertEquals(0, kept.verify(2, open) { a -> if (kotlin.math.abs(a.top - real.top) < 0.001f) listLook else neighbourLook })
        // Nobody who looks like it close by, or only further away: judged itself.
        assertNull(after(neighbourLook).annotate(listOf(real), now = 1).single().female)
        assertNull(after(listLook, off = 0.44f).annotate(listOf(real), now = 1).single().female)
    }

    @Test
    fun anAnswerWaitsUnusedWhileThePageMovesAndCountsOnceItStands() {
        val m = JudgeMemory()
        m.store(face(top = 0.5f), female = 0.05f, child = 0f, now = 0, look = listLook)
        // Told 0.1, but the frame shows the page only half way.
        m.shift(0.1f)
        assertEquals(0, m.verify(1, open, moving = true) { neighbourLook })
        assertNull(m.annotate(listOf(face(top = 0.4f)), now = 1).single().female)
        assertEquals(0, m.verify(2, open) { listLook })
        assertEquals(0.05f, m.annotate(listOf(face(top = 0.4f)), now = 2).single().female!!, 1e-6f)
        // Standing still, one that does not match goes.
        m.shift(0.1f)
        assertEquals(1, m.verify(3, open) { neighbourLook })
    }

    @Test
    fun aFaceFoundOnAMovingPageIsRecognisedByItsLookNearWhereItWasThoughtToBe() {
        fun memory() = JudgeMemory().also {
            it.store(face(top = 0.5f), female = 0.05f, child = 0f, now = 0, look = listLook, picture = 7L)
            it.shift(0.1f)
        }
        val m = memory()
        // Thought to be at 0.4, found on its frame at 0.52 and by now at 0.46.
        val here = face(top = 0.46f)
        assertEquals(7L, m.recognise(face(top = 0.52f), here, now = 1) { listLook })
        assertEquals(0.05f, m.answered(7L, here)!!.female!!, 1e-6f)
        // Its place is checked like any other before it counts without the picture.
        assertNull(m.annotate(listOf(here), now = 1).single().female)
        m.verify(2, open) { listLook }
        assertEquals(0.05f, m.annotate(listOf(here), now = 2).single().female!!, 1e-6f)
        // Somebody else there, or the same look far away: not recognised.
        assertNull(memory().recognise(face(top = 0.52f), here, now = 1) { neighbourLook })
        assertNull(memory().recognise(face(top = 0.8f), face(top = 0.8f), now = 1) { listLook })
    }

    @Test
    fun aPersonHasTheAnswerOfItsFacesWhenTheyAreClearAndAgree() {
        val m = JudgeMemory()
        val body = CoverArea(0.05f, 0.3f, 0.45f, 0.6f, 0.9f, CoverKind.Person)
        m.holds(1L, listOf(2L, 3L))
        fun say(picture: Long, female: Float, child: Float = 0f) = m.store(face(top = 0.4f), female, child, now = 0, picture = picture)
        assertNull(m.answered(1L, body))
        say(2L, 0.02f)
        assertNull("one face is still waited for", m.answered(1L, body))
        say(3L, 0.04f)
        assertTrue(m.answered(1L, body)!!.female!! < 0.05f)
        say(3L, 0.97f)
        assertNull("a man and a woman in one box", m.answered(1L, body))
        say(3L, 0.4f)
        assertNull("one is not clear", m.answered(1L, body))
        // The person's own answer counts before those of its faces.
        say(1L, 0.9f)
        assertEquals(0.9f, m.answered(1L, body)!!.female!!, 1e-6f)
    }

    @Test
    fun anotherFaceUnderTheCoverThatCameDownIsJudgedItself() {
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        memory.unsure()
        memory.store(place, female = 0.02f, child = 0f, now = 0, since = 0, look = listLook, picture = 7L)
        assertNull(memory.answered(8L, place))
        memory.bring(7L, place, now = 1)
        // Not before the place was looked at, and not when a woman shows there who is only alike.
        assertNull(memory.annotate(listOf(place), now = 1).single().female)
        memory.verify(2, open) { neighbourLook }
        assertNull(memory.annotate(listOf(place), now = 2).single().female)
    }

    @Test
    fun onlyTheLastAnswersAreKeptByPicture() {
        val memory = JudgeMemory()
        val place = face(top = 0.3f)
        for (i in 1L..100L) memory.store(place, female = 0.02f, child = 0f, now = i, picture = i)
        assertNull(memory.answered(1L, place))
        assertNotNull(memory.answered(100L, place))
    }
}

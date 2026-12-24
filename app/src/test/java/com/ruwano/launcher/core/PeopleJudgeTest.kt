package com.ruwano.launcher.core

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.FloatBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleJudgeTest {
    private val w = 500

    private fun face(l: Float, t: Float, r: Float, b: Float, female: Float?, child: Float? = 0.01f) =
        CoverArea(l, t, r, b, 0.9f, CoverKind.Face, female, child)

    private fun person(l: Float, t: Float, r: Float, b: Float, female: Float?, child: Float? = 0.01f) =
        CoverArea(l, t, r, b, 0.9f, CoverKind.Person, female, child)

    @Test fun clearWomenAndMenAtBalanced() {
        val woman = face(0.1f, 0.1f, 0.2f, 0.2f, 0.9f)
        val man = face(0.5f, 0.1f, 0.6f, 0.2f, 0.1f)
        val unsure = face(0.7f, 0.1f, 0.8f, 0.2f, 0.45f)
        val all = listOf(woman, man, unsure)
        assertEquals(listOf(woman), PeopleJudge.select(all, CoverGender.Women, JudgeLevel.Balanced, w))
        // Balanced splits at one half: 0.45 leans to a man.
        assertEquals(listOf(man, unsure), PeopleJudge.select(all, CoverGender.Men, JudgeLevel.Balanced, w))
        assertEquals(listOf(man), PeopleJudge.select(all, CoverGender.Men, JudgeLevel.Relaxed, w))
        // Strict also covers the face that is neither.
        assertEquals(listOf(woman, unsure), PeopleJudge.select(all, CoverGender.Women, JudgeLevel.Strict, w))
        assertEquals(all, PeopleJudge.select(all, CoverGender.All, JudgeLevel.Relaxed, w))
    }

    @Test fun notJudgedYetIsCovered() {
        val waiting = face(0.1f, 0.1f, 0.2f, 0.2f, null)
        assertEquals(listOf(waiting), PeopleJudge.select(listOf(waiting), CoverGender.Men, JudgeLevel.Relaxed, w))
    }

    @Test fun childrenAreNotCoveredForWomenOrMen() {
        val girl = face(0.1f, 0.1f, 0.2f, 0.2f, 0.95f, child = 0.8f)
        assertTrue(PeopleJudge.select(listOf(girl), CoverGender.Women, JudgeLevel.Strict, w).isEmpty())
    }

    @Test fun personWithoutAFaceIsJudgedOnTheBody() {
        val veiled = person(0.1f, 0.1f, 0.4f, 0.9f, 0.75f)
        val man = person(0.5f, 0.1f, 0.8f, 0.9f, 0.2f)
        assertEquals(listOf(veiled), PeopleJudge.select(listOf(veiled, man), CoverGender.Women, JudgeLevel.Balanced, w))
        // At Relaxed a body needs a clearer answer (0.7) than a face (0.6): the model is wrong about bodies more often.
        assertTrue(PeopleJudge.select(listOf(person(0.1f, 0.1f, 0.4f, 0.9f, 0.65f)), CoverGender.Women, JudgeLevel.Relaxed, w).isEmpty())
        assertEquals(1, PeopleJudge.select(listOf(face(0.1f, 0.1f, 0.2f, 0.2f, 0.65f)), CoverGender.Women, JudgeLevel.Relaxed, w).size)
        // At Balanced the likelier answer decides, for both.
        assertEquals(1, PeopleJudge.select(listOf(person(0.1f, 0.1f, 0.4f, 0.9f, 0.55f)), CoverGender.Women, JudgeLevel.Balanced, w).size)
        assertTrue(PeopleJudge.select(listOf(person(0.1f, 0.1f, 0.4f, 0.9f, 0.45f)), CoverGender.Women, JudgeLevel.Balanced, w).isEmpty())
    }

    @Test fun aPersonWithAFaceIsDecidedByTheFace() {
        val f = face(0.2f, 0.15f, 0.3f, 0.25f, 0.1f)
        val body = person(0.1f, 0.1f, 0.4f, 0.9f, 0.9f)
        // A man's face: he is covered with his body when men are chosen, and not at all when women are,
        // whatever the body alone would have said.
        assertEquals(listOf(f, body), PeopleJudge.select(listOf(f, body), CoverGender.Men, JudgeLevel.Balanced, w))
        assertTrue(PeopleJudge.select(listOf(f, body), CoverGender.Women, JudgeLevel.Balanced, w).isEmpty())
    }

    @Test fun aBoxWithAWomanAndAManIsLeftToTheirFaces() {
        val woman = face(0.15f, 0.15f, 0.25f, 0.25f, 0.95f)
        val man = face(0.15f, 0.55f, 0.25f, 0.65f, 0.03f)
        val both = person(0.1f, 0.1f, 0.4f, 0.9f, 0.7f)
        assertEquals(listOf(woman), PeopleJudge.select(listOf(woman, man, both), CoverGender.Women, JudgeLevel.Balanced, w))
    }

    @Test fun aDoubtfulBodyAroundFourPhotosIsNotCoveredForOneOfThem() {
        // The owner's phone, 2026-12-23: a "body" of 0.43 around a grid of photos, one of which had a cover.
        val grid = person(0.02f, 0.29f, 0.98f, 0.72f, null).copy(score = 0.43f)
        val men = listOf(face(0.07f, 0.32f, 0.46f, 0.52f, 0.01f), face(0.59f, 0.58f, 0.92f, 0.72f, 0.05f))
        val up = listOf(face(0.52f, 0.30f, 0.97f, 0.50f, 0.95f))
        for (level in JudgeLevel.entries) {
            assertTrue(PeopleJudge.select(men + grid, CoverGender.Women, level, w, held = true).isEmpty())
        }
        // Nor when no face in it is found, all of them being under covers: it does not have one itself.
        assertFalse(PeopleJudge.coveredNow(grid, up, w))
        assertTrue(PeopleJudge.coveredNow(grid, listOf(grid), w))
        // A face, and a body that counts, are held by the cover of that face.
        assertTrue(PeopleJudge.coveredNow(face(0.55f, 0.32f, 0.9f, 0.5f, 0.45f), up, w))
        assertTrue(PeopleJudge.coveredNow(person(0.5f, 0.28f, 1f, 0.9f, null), up, w))
    }

    @Test fun aDoubtfulBodyWaitsWithItsFace() {
        val body = person(0.1f, 0.1f, 0.4f, 0.9f, null).copy(score = 0.43f)
        fun covered(female: Float?) =
            body in PeopleJudge.select(listOf(face(0.2f, 0.15f, 0.3f, 0.25f, female), body), CoverGender.Women, JudgeLevel.Balanced, w)
        assertTrue(covered(null))
        assertTrue(covered(0.95f))
        assertFalse(covered(0.05f))
    }

    @Test fun anUnsureFaceLeansOnItsBody() {
        // The face alone (0.47) is under the bar; with a clearly female body it is a woman.
        val f = face(0.2f, 0.15f, 0.3f, 0.25f, 0.47f)
        val body = person(0.1f, 0.1f, 0.4f, 0.9f, 0.97f)
        assertEquals(listOf(f, body), PeopleJudge.select(listOf(f, body), CoverGender.Women, JudgeLevel.Balanced, w))
        assertTrue(PeopleJudge.select(listOf(f), CoverGender.Women, JudgeLevel.Balanced, w).isEmpty())
    }

    @Test fun highestCoversMoreThanHighAndHighMoreThanLow() {
        val leansToMan = face(0.1f, 0.1f, 0.2f, 0.2f, 0.3f)
        val leansToWoman = face(0.5f, 0.1f, 0.6f, 0.2f, 0.55f)
        val both = listOf(leansToMan, leansToWoman)
        assertEquals(both, PeopleJudge.select(both, CoverGender.Women, JudgeLevel.Strict, w))
        assertEquals(listOf(leansToWoman), PeopleJudge.select(both, CoverGender.Women, JudgeLevel.Balanced, w))
        assertTrue(PeopleJudge.select(both, CoverGender.Women, JudgeLevel.Relaxed, w).isEmpty())
        // A face that is neither is covered at Strict for both choices; a clear man never is for "Women".
        assertEquals(both, PeopleJudge.select(both, CoverGender.Men, JudgeLevel.Strict, w))
        assertTrue(PeopleJudge.select(listOf(face(0.1f, 0.1f, 0.2f, 0.2f, 0.1f)), CoverGender.Women, JudgeLevel.Strict, w).isEmpty())
    }

    @Test fun aCoverThatIsUpStaysALittlePastTheBar() {
        for (choice in listOf(CoverGender.Women, CoverGender.Men)) {
            fun at(female: Float) = face(0.1f, 0.1f, 0.2f, 0.2f, if (choice == CoverGender.Women) female else 1 - female)
            fun covered(female: Float, held: Boolean) = PeopleJudge.select(listOf(at(female)), choice, JudgeLevel.Balanced, w, held).isNotEmpty()
            assertFalse(covered(0.45f, held = false))
            assertTrue(covered(0.45f, held = true))
            assertFalse(covered(0.38f, held = true))
        }
        val body = person(0.1f, 0.1f, 0.4f, 0.9f, 0.45f)
        assertTrue(PeopleJudge.select(listOf(body), CoverGender.Women, JudgeLevel.Balanced, w, held = true).isNotEmpty())
    }

    @Test fun onlyAnUnsureFaceIsAskedAgain() {
        assertTrue(PeopleJudge.unsure(0.5f, 0.01f))
        assertTrue(PeopleJudge.unsure(0.8f, null))
        assertTrue(PeopleJudge.unsure(0.2f, 0.01f))
        assertTrue(PeopleJudge.unsure(0.91f, 0.01f))
        assertFalse(PeopleJudge.unsure(0.93f, 0.01f))
        assertFalse(PeopleJudge.unsure(0.07f, 0.01f))
        // A child is covered for neither choice: a second answer would change nothing.
        assertFalse(PeopleJudge.unsure(0.5f, 0.6f))
    }

    @Test fun theSecondLookIsTheMeanOfBothAnswers() {
        // The larger model is sure where the face model was not: it decides.
        assertTrue(PeopleJudge.secondLook(0.4f, 0.95f) > 0.7f)
        assertTrue(PeopleJudge.secondLook(0.6f, 0.05f) < 0.3f)
        assertEquals(0.5f, PeopleJudge.secondLook(0.5f, 0.5f), 0.001f)
        // Equally sure of opposite answers: neither wins.
        assertEquals(0.5f, PeopleJudge.secondLook(0.2f, 0.8f), 0.001f)
        // An answer at the very end stays a number.
        assertTrue(PeopleJudge.secondLook(0.5f, 0f) in 0f..0.1f)
        assertTrue(PeopleJudge.secondLook(0.5f, 1f) in 0.9f..1f)
    }

    @Test fun facesAreTakenBeforeFacesAskedAgainAndBodies() {
        val waiting = listOf(JudgeTurn.Body, JudgeTurn.FaceAgain, JudgeTurn.Face, JudgeTurn.Face, JudgeTurn.Body)
        assertEquals(2, PeopleJudge.nextUp(waiting))
        assertEquals(1, PeopleJudge.nextUp(waiting.filter { it != JudgeTurn.Face }))
        // The oldest of its kind.
        assertEquals(0, PeopleJudge.nextUp(listOf(JudgeTurn.Body, JudgeTurn.Body)))
        // Too many wait: a body goes before any face, the oldest of its kind first.
        assertEquals(1, PeopleJudge.letGo(listOf(JudgeTurn.Face, JudgeTurn.Body, JudgeTurn.Body, JudgeTurn.FaceAgain)))
        assertEquals(0, PeopleJudge.letGo(listOf(JudgeTurn.Face, JudgeTurn.Face)))
    }

    @Test fun tinyFacesFollowTheLevel() {
        val tiny = face(0.1f, 0.1f, 0.12f, 0.12f, 0.9f) // 10 px wide
        assertFalse(PeopleJudge.faceCounts(tiny, w))
        assertTrue(PeopleJudge.select(listOf(tiny), CoverGender.Women, JudgeLevel.Balanced, w).isEmpty())
        assertEquals(1, PeopleJudge.select(listOf(tiny), CoverGender.Women, JudgeLevel.Strict, w).size)
    }

    @Test fun memoryKeepsAnswersWhileTheAreaStays() {
        val m = JudgeMemory(keepMs = 1000)
        val a = face(0.1f, 0.1f, 0.3f, 0.3f, null)
        m.store(a, 0.9f, 0.1f, 0)
        assertEquals(0.9f, m.annotate(listOf(a), 500).single().female)
        // Seen at 500, so still known at 1400.
        assertEquals(0.9f, m.annotate(listOf(a.copy(left = 0.11f)), 1400).single().female)
        assertNull(m.annotate(listOf(a), 5000).single().female)
        assertNull(m.annotate(listOf(face(0.6f, 0.6f, 0.8f, 0.8f, null)), 5000).single().female)
    }

    @Test fun adultBars() {
        val porn = floatArrayOf(0f, 0f, 0.5f, 0.45f, 0.05f)
        assertTrue(AdultRule.adult(porn, JudgeLevel.Balanced))
        assertFalse(AdultRule.adult(porn, JudgeLevel.Relaxed))
        assertFalse(AdultRule.adult(floatArrayOf(0.1f, 0f, 0.9f, 0f, 0f), JudgeLevel.Strict))
        assertFalse(AdultRule.adult(floatArrayOf(1f), JudgeLevel.Strict))
    }

    /** Both shipped judges take the picture the app sends and answer as it reads them, on the JVM build of the same ONNX Runtime. */
    @Test fun theShippedJudgesAnswerAsTheAppReadsThem() {
        val env = OrtEnvironment.getEnvironment()
        for (name in listOf("face_judge", "people_judge")) {
            val model = File("src/main/assets/models/$name.onnx")
            assertTrue(name, model.exists())
            env.createSession(model.readBytes()).use { s ->
                // The app reads the side from the file too, and cuts at 224: a net that takes more would see an enlarged picture.
                val side = (s.inputInfo.values.first().info as TensorInfo).shape.last().toInt()
                assertTrue(name, side in 96..224)
                val data = FloatArray(3 * side * side) { i -> if ((i / 7) % 2 == 0) 0.75f else 0.2f }
                OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, side.toLong(), side.toLong())).use { input ->
                    s.run(mapOf(s.inputNames.first() to input)).use { r ->
                        val b = (r.get(0) as OnnxTensor).floatBuffer
                        val out = FloatArray(b.remaining()) { b.get(it) }
                        assertEquals(name, 10, out.size)
                        assertTrue(name, out.all { it in 0f..1f })
                        assertEquals(name, 1f, out.drop(1).sum(), 1e-3f)
                    }
                }
            }
        }
    }
}

class CoverTrackerTest {
    private fun face(l: Float, t: Float, r: Float, b: Float) = CoverArea(l, t, r, b, 0.9f, CoverKind.Face)

    /** A 16x16 grid, all [base], with the cells whose centre lies in the box set to [value]. */
    private fun grid(base: Int, l: Float = 0f, t: Float = 0f, r: Float = 0f, b: Float = 0f, value: Int = base) = IntArray(256) { i ->
        val cx = (i % 16 + 0.5f) / 16
        val cy = (i / 16 + 0.5f) / 16
        if (cx in l..r && cy in t..b) value else base
    }

    @Test fun aMeasuredScrollMovesTheCoversWithTheirFaces() {
        val t = CoverTracker()
        val woman = face(0.1f, 0.5f, 0.3f, 0.6f)
        val nearTop = face(0.6f, 0.02f, 0.8f, 0.08f)
        t.update(grid(100), listOf(woman, nearTop), 0)
        // Scrolled down by a tenth of the screen: the woman is 0.1 higher, the face at the top left the screen.
        t.shift(0.1f)
        val moved = t.update(grid(100), emptyList(), 100)
        assertEquals(1, moved.size)
        assertEquals(0.4f, moved.single().top, 1e-6f)
        assertEquals(0.5f, moved.single().bottom, 1e-6f)
        // At its new place it is held as before: a still screen keeps it.
        repeat(3) { i -> assertEquals(1, t.update(grid(100), emptyList(), 200L + i * 100).size) }
    }

    @Test fun anotherCoverComingDownDoesNotUncoverThisOne() {
        val t = CoverTracker()
        val woman = face(0.1f, 0.1f, 0.3f, 0.3f)
        val man = face(0.6f, 0.6f, 0.8f, 0.8f)
        t.update(grid(100), listOf(woman, man), 0)
        t.update(grid(100), emptyList(), 100)
        // The judge clears the man: his cover comes down and the pixels under it change.
        t.drop { it == man }
        repeat(5) { i ->
            val cells = grid(100, 0.55f, 0.5f, 0.85f, 0.85f, value = 200 - i * 20)
            assertEquals(listOf(woman), t.update(cells, emptyList(), 200L + i * 100))
        }
    }

    @Test fun aBodyIsNotJudgedWhenItsFacesAreClear() {
        val body = CoverArea(0.05f, 0.3f, 0.45f, 0.7f, 0.9f, CoverKind.Person)
        val man = face(0.15f, 0.35f, 0.35f, 0.45f).copy(female = 0.03f, child = 0f)
        assertTrue(PeopleJudge.toldByFace(body, listOf(body, man)))
        assertTrue(PeopleJudge.toldByFace(body, listOf(man.copy(female = 0.4f, child = 0.8f))))
        assertFalse("not clear: the body has a say", PeopleJudge.toldByFace(body, listOf(man.copy(female = 0.3f))))
        assertFalse("not judged yet", PeopleJudge.toldByFace(body, listOf(man, man.copy(female = null, child = null))))
        assertFalse("somebody else's face", PeopleJudge.toldByFace(body, listOf(face(0.6f, 0.35f, 0.8f, 0.45f).copy(female = 0.03f))))
        assertFalse(PeopleJudge.toldByFace(man, listOf(man)))
        // Clear means the same for a face and a body at every level and choice.
        for (level in JudgeLevel.entries) for (choice in listOf(CoverGender.Women, CoverGender.Men)) for (female in listOf(0.11f, 0.89f)) {
            assertNotNull(PeopleJudge.verdict(female, 0f))
            val byFace = PeopleJudge.select(listOf(body, man.copy(female = female)), choice, level, 720).any { it.kind == CoverKind.Person }
            val byBody = PeopleJudge.select(listOf(body.copy(female = female, child = 0f)), choice, level, 720).isNotEmpty()
            assertEquals(byBody, byFace)
        }
    }

    @Test fun aCoverKeepsThePictureOfItsFaceWhereverItMoves() {
        val t = CoverTracker()
        val man = face(0.1f, 0.5f, 0.3f, 0.6f).copy(picture = 4L)
        t.update(grid(100), listOf(man), 0)
        t.shift(0.1f)
        t.followSteps { CoverRules.Step(0f, 0.02f) }
        t.settle { CoverTracker.Place(0.01f, seen = true) }
        assertEquals(4L, t.current.single().picture)
        assertTrue(t.current.single().top < 0.45f)
    }

    @Test fun coversOfAnotherChoiceWaitForAnAnswerAgain() {
        val t = CoverTracker()
        val fromEveryone = face(0.1f, 0.5f, 0.3f, 0.6f)
        val woman = face(0.6f, 0.5f, 0.8f, 0.6f).copy(female = 0.9f, child = 0f, picture = 4L)
        val whole = CoverArea(0f, 0f, 1f, 1f, 1f, CoverKind.Person)
        t.update(grid(100), listOf(fromEveryone, woman, whole), 0)
        t.askAgain()
        assertEquals(listOf(fromEveryone.copy(picture = PeopleJudge.NO_PICTURE), woman.copy(female = null, child = null), whole), t.current)
    }

    @Test fun aFindingGivenAgainCountsOnceAndKeepsItsNewestPicture() {
        val a = face(0.1f, 0.5f, 0.3f, 0.6f)
        val b = face(0.6f, 0.5f, 0.8f, 0.6f)
        val joined = CoverRules.join(listOf(a.copy(picture = 9L)), listOf(a.copy(picture = 4L), b), 10)
        assertEquals(listOf(a.copy(picture = 9L), b), joined)
        assertEquals(1, CoverRules.join(listOf(a), listOf(b), 1).size)
    }

    @Test fun movementFarAwayKeepsTheCoverMovementAroundItClearsIt() {
        val t = CoverTracker()
        val woman = face(0.1f, 0.1f, 0.3f, 0.3f)
        t.update(grid(100), listOf(woman), 0)
        // A video playing in the bottom half: not this cover's business.
        repeat(4) { i -> assertEquals(1, t.update(grid(100, 0f, 0.6f, 1f, 1f, value = 150 + i * 30), emptyList(), 100L + i * 100).size) }
        // The page scrolls: everything around the cover changes, twice in a row.
        t.update(grid(30), emptyList(), 600)
        assertEquals(0, t.update(grid(220), emptyList(), 700).size)
    }

    @Test fun aSwitchToAnotherScreenSeenAsOneChangeClearsTheCover() {
        val t = CoverTracker()
        t.update(grid(100), listOf(face(0.1f, 0.1f, 0.3f, 0.3f)), 0)
        assertEquals(1, t.update(grid(100), emptyList(), 1000).size)
        // A slow phone: the other app is there from one look to the next, and then the screen is still.
        t.update(grid(20), emptyList(), 2000)
        assertEquals(0, t.update(grid(20), emptyList(), 3000).size)
    }

    @Test fun aCoverComingDownRightNextToThisOneDoesNotUncoverIt() {
        val t = CoverTracker()
        val woman = face(0.1f, 0.1f, 0.3f, 0.3f)
        val man = face(0.36f, 0.1f, 0.56f, 0.3f)
        // Both found on the open screen; from the next frame on, the capture shows their covers (value 180).
        t.update(grid(100), listOf(woman, man), 0)
        t.update(grid(100, 0.33f, 0.05f, 0.6f, 0.33f, value = 180), emptyList(), 100)
        t.drop { it == man }
        t.update(grid(100, 0.33f, 0.05f, 0.6f, 0.33f, value = 180), emptyList(), 200)
        // A second later the man's cover is long gone and the screen under it shows (value 40).
        repeat(4) { i ->
            assertEquals(listOf(woman), t.update(grid(100, 0.33f, 0.05f, 0.6f, 0.33f, value = 40), emptyList(), 1200L + i * 100))
        }
    }

    @Test fun aNewScreenTakesTheOldCoversDownOnTheNextLookEvenWhenTheirRingLooksTheSame() {
        val t = CoverTracker()
        val old = face(0.1f, 0.1f, 0.3f, 0.3f)
        val fresh = face(0.6f, 0.6f, 0.8f, 0.8f)
        t.update(grid(100), listOf(old), 0)
        // Another app, as bright as the last one around the cover. Something is found on it.
        t.newScreen()
        assertEquals(listOf(fresh, old), t.update(grid(100), listOf(fresh), 1000))
        // One look later the old cover is gone; the one found on the new screen stays.
        assertEquals(listOf(fresh), t.update(grid(100), emptyList(), 2000))
        assertEquals(listOf(fresh), t.update(grid(100), emptyList(), 3000))
    }

    @Test fun theCoversOfAPageThatMovedStayUntilTheNewPageWasLookedAt() {
        val t = CoverTracker()
        val old = face(0.1f, 0.1f, 0.3f, 0.3f)
        val moved = face(0.1f, 0.35f, 0.3f, 0.55f)
        t.update(grid(100), listOf(old), 0)
        assertFalse(t.leaving)
        // A swipe that could not be measured: ticks that only wait for a clean frame do not take the cover down.
        t.newScreen()
        assertTrue(t.leaving)
        repeat(3) { i -> assertEquals(listOf(old), t.update(grid(40), emptyList(), 100L + i * 100, looked = false)) }
        // The first look at the moved page finds the face at its new place: it is covered before the old one goes.
        assertEquals(listOf(moved, old), t.update(grid(40), listOf(moved), 500))
        assertTrue(t.leaving)
        assertEquals(listOf(moved), t.update(grid(40), emptyList(), 600))
        // Only covers of this page are up: the looks need not be quick any more.
        assertFalse(t.leaving)
    }

    @Test fun aRingThatChangedTakesTheCoverDownOnlyOnLooks() {
        val t = CoverTracker()
        t.update(grid(100), listOf(face(0.1f, 0.1f, 0.3f, 0.3f)), 0)
        t.update(grid(30), emptyList(), 100, looked = false)
        assertEquals(1, t.update(grid(220), emptyList(), 200, looked = false).size)
        t.update(grid(220), emptyList(), 300)
        assertEquals(0, t.update(grid(220), emptyList(), 400).size)
    }

    @Test fun aShiftedAreaMovesIsCutAtTheEdgeOrLeaves() {
        val a = face(0.1f, 0.5f, 0.3f, 0.6f)
        val up = CoverRules.shift(a, 0.1f)!!
        assertEquals(0.4f, up.top, 1e-6f)
        assertEquals(0.5f, up.bottom, 1e-6f)
        val cut = CoverRules.shift(a, 0.55f)!!
        assertEquals(0f, cut.top, 1e-6f)
        assertEquals(0.05f, cut.bottom, 1e-6f)
        assertNull(CoverRules.shift(a, 0.7f))
        assertNull(CoverRules.shift(a, -0.5f))
        val whole = CoverArea(0f, 0f, 1f, 1f, 1f, CoverKind.Person)
        assertEquals(whole, CoverRules.shift(whole, 0.3f))
    }

    @Test fun aCoverFoundAgainOnTheNewScreenStays() {
        val t = CoverTracker()
        val a = face(0.1f, 0.1f, 0.3f, 0.3f)
        t.update(grid(100), listOf(a), 0)
        t.newScreen()
        t.update(grid(100), listOf(a), 1000)
        repeat(3) { i -> assertEquals(listOf(a), t.update(grid(100), emptyList(), 2000L + i * 1000)) }
    }

    @Test fun wholeScreenCoverIsNotHeldByTheTracker() {
        val t = CoverTracker()
        val whole = CoverArea(0f, 0f, 1f, 1f, 1f, CoverKind.Person)
        assertEquals(1, t.update(grid(100), listOf(whole), 0).size)
        assertEquals(0, t.update(grid(100), emptyList(), 100).size)
    }

    @Test fun aCoverOverAStillPageStaysPastHalfAMinute() {
        // The face under it is hidden, so it is never found again: on a page that did not change, it stays.
        val t = CoverTracker()
        t.update(grid(100), listOf(face(0.1f, 0.1f, 0.3f, 0.3f)), 0)
        assertEquals(1, t.update(grid(100), emptyList(), 29_000).size)
        assertEquals(1, t.update(grid(100), emptyList(), 31_000).size)
        assertEquals(1, t.update(grid(100), emptyList(), 62_000).size)
    }

    @Test fun aHeldCoverGoesAfterHalfAMinuteOnceThePageAroundItChanged() {
        val t = CoverTracker()
        t.update(grid(100), listOf(face(0.1f, 0.1f, 0.3f, 0.3f)), 0)
        assertEquals(0, t.update(grid(200), emptyList(), 31_000).size)
    }

    @Test fun aTickWithoutALookNeverTakesAHeldCoverDown() {
        // Looks run on their own thread, so most ticks have none: those must leave a held cover where it is.
        val t = CoverTracker()
        t.update(grid(100), listOf(face(0.1f, 0.1f, 0.3f, 0.3f)), 0)
        assertEquals(1, t.update(grid(100), emptyList(), 31_000, looked = false).size)
        assertEquals(1, t.update(grid(100), emptyList(), 31_100).size)
    }

    @Test fun ticksWithoutLooksStopHoldingCoversOnceLooksStopComing() {
        // A hot phone stops looking for a while: a cover over a page that changed comes down without waiting for one.
        val t = CoverTracker()
        t.update(grid(100), listOf(face(0.1f, 0.1f, 0.3f, 0.3f)), 0)
        assertEquals(1, t.update(grid(220), emptyList(), 1_000, looked = false).size)
        repeat(CoverRules.CLEAR_AFTER_EMPTY_FRAMES + 1) { i -> t.update(grid(220), emptyList(), 5_000L + i * 100, looked = false) }
        assertEquals(0, t.current.size)
    }

    @Test fun coversPastTheSearchBudgetStayWhileTheOthersFollow() {
        val t = CoverTracker()
        val faces = List(6) { i -> face(0.05f + i * 0.15f, 0.1f, 0.15f + i * 0.15f, 0.2f) }
        t.update(grid(100), faces, 0)
        var asked = 0
        val unknown = t.followSteps(4) { asked++; CoverRules.Step(0f, 0.1f) }
        assertEquals(4, asked)
        assertEquals(2, unknown)
        assertEquals(4, t.current.count { it.top > 0.15f })
    }
}

class CoverTilesTest {
    @Test fun oneFaceFoundInTwoPiecesIsOneFace() {
        val whole = CoverArea(0.19f, 0.18f, 0.41f, 0.28f, 0.8f, CoverKind.Face)
        val piece = CoverArea(0.19f, 0.14f, 0.39f, 0.24f, 0.6f, CoverKind.Face)
        val wide = CoverArea(0.10f, 0.16f, 0.46f, 0.32f, 0.5f, CoverKind.Face)
        assertEquals(listOf(whole), CoverRules.nonMax(listOf(whole, piece, wide)))
        // Two faces side by side stay two.
        val other = CoverArea(0.60f, 0.18f, 0.82f, 0.28f, 0.7f, CoverKind.Face)
        assertEquals(2, CoverRules.nonMax(listOf(whole, other)).size)
        // A person inside a group's box is still their own person.
        val group = CoverArea(0f, 0.1f, 1f, 0.9f, 0.9f, CoverKind.Person)
        val one = CoverArea(0.1f, 0.2f, 0.3f, 0.8f, 0.8f, CoverKind.Person)
        assertEquals(2, CoverRules.nonMax(listOf(group, one)).size)
    }

    @Test fun memoryFollowsAFaceWhoseBoxChangesSize() {
        val m = JudgeMemory()
        m.store(CoverArea(0.19f, 0.18f, 0.41f, 0.28f, 0.8f, CoverKind.Face), 0.9f, 0.1f, 0)
        assertEquals(0.9f, m.annotate(listOf(CoverArea(0.17f, 0.16f, 0.43f, 0.31f, 0.5f, CoverKind.Face)), 100).single().female)
    }

    @Test fun largeSquaresCoverATallScreenWithOverlap() {
        val t = CoverTiles.large(540, 1200)
        assertTrue(t.all { it.size == 540 && it.x == 0 })
        assertEquals(0, t.first().y)
        assertEquals(1200, t.last().y + t.last().size)
        // Each next square starts before the previous one ends, by a quarter at least.
        t.zipWithNext().forEach { (a, b) -> assertTrue(b.y <= a.y + a.size * 0.75f + 1) }
    }

    @Test fun smallSquaresCoverEveryPixelAndStayInside() {
        val w = 540
        val h = 1200
        val t = CoverTiles.small(w, h)
        assertTrue(t.all { it.size == 270 && it.x >= 0 && it.y >= 0 && it.x + it.size <= w && it.y + it.size <= h })
        for (y in 0 until h step 7) for (x in 0 until w step 7) {
            assertTrue(t.any { x >= it.x && x < it.x + it.size && y >= it.y && y < it.y + it.size })
        }
    }

    @Test fun aNearlySquarePictureNeedsNoLargeSquares() {
        assertTrue(CoverTiles.large(500, 520).isEmpty())
        assertEquals(1200, CoverTiles.large(1200, 540).last().let { it.x + it.size })
    }

    @Test
    fun wholePeopleOnlyCoversAFaceThatNoPersonHolds() {
        val avatar = CoverArea(0.04f, 0.24f, 0.13f, 0.28f, 0.92f, CoverKind.Face, female = 0.71f)
        val face = CoverArea(0.4f, 0.3f, 0.6f, 0.4f, 0.9f, CoverKind.Face, female = 0.8f)
        val body = CoverArea(0.3f, 0.25f, 0.7f, 0.9f, 0.8f, CoverKind.Person, female = 0.8f)
        val covers = PeopleJudge.byWho(listOf(avatar, face, body), CoverWho.People)
        // The body is covered whole, its face goes with it; the profile picture with no body is covered alone.
        assertEquals(setOf(body, avatar), covers.toSet())
    }

    @Test
    fun facesOnlyAndBothAreUnchanged() {
        val face = CoverArea(0.4f, 0.3f, 0.6f, 0.4f, 0.9f, CoverKind.Face)
        val body = CoverArea(0.3f, 0.25f, 0.7f, 0.9f, 0.8f, CoverKind.Person)
        assertEquals(listOf(face), PeopleJudge.byWho(listOf(face, body), CoverWho.Faces))
        assertEquals(listOf(face, body), PeopleJudge.byWho(listOf(face, body), CoverWho.Both))
    }

    @Test
    fun facesAreJudgedBeforeBodies() {
        val bigBody = CoverArea(0.0f, 0.1f, 1.0f, 0.9f, 0.9f, CoverKind.Person)
        val face = CoverArea(0.4f, 0.15f, 0.6f, 0.3f, 0.9f, CoverKind.Face)
        val lonelyBody = CoverArea(0.0f, 0.85f, 0.3f, 1.0f, 0.8f, CoverKind.Person)
        val tinyFace = CoverArea(0.0f, 0.0f, 0.01f, 0.01f, 0.9f, CoverKind.Face)
        val order = PeopleJudge.judgeOrder(listOf(bigBody, tinyFace, lonelyBody, face), 360)
        // The face first, the body with no face next, the body that holds the face last; too small: not judged.
        assertEquals(listOf(face, lonelyBody, bigBody), order)
    }
}

package com.ruwano.launcher.core

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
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
        // Body bar is higher than the face bar: 0.55 is not enough at Balanced (0.6).
        assertTrue(PeopleJudge.select(listOf(person(0.1f, 0.1f, 0.4f, 0.9f, 0.55f)), CoverGender.Women, JudgeLevel.Balanced, w).isEmpty())
    }

    @Test fun aPersonWithAFaceIsDecidedByTheFace() {
        val f = face(0.2f, 0.15f, 0.3f, 0.25f, 0.1f)
        val body = person(0.1f, 0.1f, 0.4f, 0.9f, 0.9f)
        assertEquals(listOf(f), PeopleJudge.select(listOf(f, body), CoverGender.Men, JudgeLevel.Balanced, w))
        assertTrue(PeopleJudge.select(listOf(f, body), CoverGender.Women, JudgeLevel.Balanced, w).isEmpty())
    }

    @Test fun anUnsureFaceLeansOnItsBody() {
        // The face alone (0.47) is under the bar; with a clearly female body it is a woman.
        val f = face(0.2f, 0.15f, 0.3f, 0.25f, 0.47f)
        val body = person(0.1f, 0.1f, 0.4f, 0.9f, 0.97f)
        assertEquals(listOf(f), PeopleJudge.select(listOf(f, body), CoverGender.Women, JudgeLevel.Balanced, w))
        assertTrue(PeopleJudge.select(listOf(f), CoverGender.Women, JudgeLevel.Balanced, w).isEmpty())
    }

    @Test fun tinyFacesFollowTheLevel() {
        val tiny = face(0.1f, 0.1f, 0.12f, 0.12f, 0.9f) // 10 px wide
        assertFalse(PeopleJudge.faceCounts(tiny, w))
        assertTrue(PeopleJudge.select(listOf(tiny), CoverGender.Women, JudgeLevel.Balanced, w).isEmpty())
        assertEquals(1, PeopleJudge.select(listOf(tiny), CoverGender.Women, JudgeLevel.Strict, w).size)
    }

    @Test fun faceRegionIsWidenedByHalf() {
        val r = PeopleJudge.region(face(0.4f, 0.4f, 0.6f, 0.6f, null))
        assertEquals(0.3f, r.left, 1e-5f)
        assertEquals(0.7f, r.bottom, 1e-5f)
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

    @Test fun clipTextParsesAndScores() {
        val n = 64
        fun v(x: Float) = FloatArray(n) { x }
        val text = buildString {
            for ((k, a) in listOf("female" to v(1f), "male" to v(-1f), "bodyFemale" to v(1f), "bodyMale" to v(-1f), "faceW" to v(1f), "childW" to v(0f))) {
                append(k).append(' ').append(a.joinToString(" ")).append('\n')
            }
            append("faceB 0\nchildB 0\n")
        }
        val t = ClipText.parse(text)!!
        assertTrue(t.femaleFrom(v(1f), body = false) > 0.99f)
        assertTrue(t.femaleFrom(v(-1f), body = true) < 0.01f)
        assertEquals(0.5f, t.childFrom(v(1f))!!, 1e-6f)
        assertNull(ClipText.parse("female 1 2"))
    }

    /** The shipped CLIP file and text file work together on the JVM build of the same ONNX Runtime. */
    @Test fun shippedClipRunsAndGivesAnAnswer() {
        val model = File("src/main/assets/models/clip_vision_q4.onnx")
        val textFile = File("src/main/assets/models/clip_text.txt")
        if (!model.exists()) return
        val text = assertNotNull(ClipText.parse(textFile.readText())).let { ClipText.parse(textFile.readText())!! }
        val env = OrtEnvironment.getEnvironment()
        env.createSession(model.readBytes()).use { s ->
            val px = IntArray(ClipInput.SIZE * ClipInput.SIZE) { i -> if ((i / 7) % 2 == 0) 0xFFC08060.toInt() else 0xFF203040.toInt() }
            val data = FloatArray(3 * px.size)
            ClipInput.normalize(px, data, 0)
            OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, 224, 224)).use { input ->
                s.run(mapOf("pixel_values" to input)).use { r ->
                    val out = (r.get("image_embeds").get() as OnnxTensor).floatBuffer
                    val emb = FloatArray(out.remaining()) { out.get(it) }
                    assertEquals(text.size, emb.size)
                    assertTrue(emb.all { it.isFinite() })
                    val p = text.femaleFrom(emb, body = false)
                    assertTrue(p in 0f..1f)
                }
            }
        }
    }
}

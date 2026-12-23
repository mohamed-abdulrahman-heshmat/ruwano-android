package com.ruwano.launcher.core

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * How strictly women and men are told apart. Measured with the phone's own models on 1,288 labelled faces of people
 * over ten (FairFace, sharp and shrunk to 32 pixels, 2026-12-23), as "of the chosen ones covered / of the others
 * covered by mistake", the mean of the "Women" and the "Men" choice: Relaxed 92 % / 4 %, Balanced 94 % / 4 %, Strict
 * 96 % / 10 %. On whole test pages looked at by the phone, where a face is also missed or taken for a child: 88 / 3,
 * 90 / 4 and 93 / 11 (900 faces, see tools/face-judge). The bars for a person without a face are those of Ruwano for Windows.
 */
enum class JudgeLevel { Relaxed, Balanced, Strict }

/**
 * The text side of CLIP ViT-B/32 as Ruwano for Windows ships it (blur/clip-text.json), for the same image model
 * (Windows' 4-bit file, run here in 8-bit math: see tools/clip-int8): unit vectors for "a photo of a woman" /
 * "a photo of a man", the body vectors (means of woman, female, lady / man, male, gentleman), and two linear
 * layers fitted on FairFace faces: woman or man, and child or adult.
 */
class ClipText(
    val female: FloatArray,
    val male: FloatArray,
    val bodyFemale: FloatArray,
    val bodyMale: FloatArray,
    val faceW: FloatArray,
    val faceB: Float,
    val childW: FloatArray,
    val childB: Float,
) {
    init {
        val n = female.size
        require(n >= 64 && listOf(male, bodyFemale, bodyMale, faceW, childW).all { it.size == n }) { "vectors differ in size" }
    }

    val size: Int get() = female.size

    /** Probability (0..1) that [emb] shows a woman; 0.5 when it says nothing. [body] uses the body vectors. */
    fun femaleFrom(emb: FloatArray, body: Boolean): Float {
        if (emb.size != size) return 0.5f
        val tf = if (body) bodyFemale else female
        val tm = if (body) bodyMale else male
        var n = 0.0
        var f = 0.0
        var m = 0.0
        var w = 0.0
        for (i in emb.indices) {
            val e = emb[i].toDouble()
            n += e * e
            f += e * tf[i]
            m += e * tm[i]
            w += e * faceW[i]
        }
        if (!(n > 0)) return 0.5f
        // A face: the fitted layer on the unit embedding. A body: CLIP's own scaled text comparison.
        val z = if (body) CLIP_SCALE * (f - m) / sqrt(n) else w / sqrt(n) + faceB
        return sigmoid(z) ?: 0.5f
    }

    /** Probability (0..1) that [emb] shows a child; null when it cannot be told. */
    fun childFrom(emb: FloatArray): Float? {
        if (emb.size != size) return null
        var n = 0.0
        var z = 0.0
        for (i in emb.indices) {
            n += emb[i].toDouble() * emb[i]
            z += emb[i].toDouble() * childW[i]
        }
        if (!(n > 0)) return null
        return sigmoid(z / sqrt(n) + childB)
    }

    companion object {
        const val CLIP_SCALE = 100.0

        private fun sigmoid(z: Double): Float? = (1 / (1 + exp(-z))).toFloat().takeIf { it.isFinite() }

        /** Reads the asset format: one `name v1 v2 ...` line per vector, `#` lines are notes. Null when unusable. */
        fun parse(text: String): ClipText? = try {
            val rows = text.lines().filter { it.isNotBlank() && !it.startsWith("#") }.associate { line ->
                val parts = line.trim().split(' ')
                parts[0] to FloatArray(parts.size - 1) { parts[it + 1].toFloat() }
            }
            fun v(k: String) = rows.getValue(k).also { a -> require(a.all { it.isFinite() }) }
            ClipText(
                v("female"), v("male"), v("bodyFemale"), v("bodyMale"),
                v("faceW"), v("faceB").single(), v("childW"), v("childB").single(),
            )
        } catch (expected: RuntimeException) {
            // A missing name, a number that is not one, or vectors of different sizes: the file is unusable.
            null
        }
    }
}

/** The kinds of picture that wait for a judge, in the order they are taken: see [PeopleJudge.nextUp]. */
enum class JudgeTurn { Face, FaceAgain, Body }

/**
 * Who gets a cover when only women or only men are chosen. A port of Ruwano for Windows' rules (logic.js
 * faceReason and personReason), with the same numbers:
 *  - a face counts when it is at least [FACE_MIN_PX] wide; it is judged by the small face model;
 *  - a child's face or body is never covered for being a woman or a man (CHILD_AT);
 *  - a face CLIP is unsure of is judged together with the body it belongs to;
 *  - a person whose face does not count is judged on the whole body;
 *  - at Strict, a face that is neither clearly a woman nor clearly a man is covered;
 *  - a face the small face model is unsure of is asked again of CLIP before anything is decided ([secondLook]).
 * On the phone, a face or person that counts but has not been judged yet is covered until it is.
 */
object PeopleJudge {
    const val CHILD_AT = 0.5f
    const val FACE_CROP_MARGIN = 0.5f
    const val FACE_MIN_PX = 20
    const val PERSON_MIN_SCORE = 0.5f

    /** A person counts from this share of the screen's height. */
    const val PERSON_MIN_REL = 0.1f
    const val HOLD_FACE_SHARE = 0.3f

    /** [CoverArea.picture] of a face or person that waits to be judged and was not cut out: it lay under a cover, or the page moved. */
    const val NO_PICTURE = 0L

    /**
     * The face model's answer is taken alone from these log-odds on (0.82 sure). Six in ten of its mistakes are among
     * the one face in ten below it.
     */
    private const val SURE_ALONE = 1.5

    /** CLIP's face layer leans to "man" by about this much on the faces the face model is unsure of. */
    private const val CLIP_LEAN = 0.3

    /** Whoever is covered now stays covered until this much (in log-odds) past the bar: see [select]. */
    private const val HOLD = 0.35

    /** A face this much inside a cover that is up counts as covered now ([coveredNow]). */
    private const val COVERED_NOW = 0.6f

    private const val FUSE_FACE_WEIGHT = 0.5
    private const val FUSE_FACE_ALONE = 0.25
    private const val FUSE_FACE_SURE = 2.0

    fun faceThreshold(level: JudgeLevel): Float = when (level) {
        JudgeLevel.Relaxed -> 0.6f
        JudgeLevel.Balanced -> 0.5f
        // 0.42 covered hardly anyone more than Balanced (94 % against 93 %), so "Highest" was no real choice.
        JudgeLevel.Strict -> 0.25f
    }

    fun personThreshold(level: JudgeLevel): Float = when (level) {
        JudgeLevel.Relaxed -> 0.7f
        JudgeLevel.Balanced -> 0.6f
        JudgeLevel.Strict -> 0.45f
    }

    fun levelOf(s: CoverSensitivity): JudgeLevel = when (s) {
        CoverSensitivity.Highest -> JudgeLevel.Strict
        CoverSensitivity.High -> JudgeLevel.Balanced
        CoverSensitivity.Low -> JudgeLevel.Relaxed
    }

    /** Whether the face model's answer needs [secondLook]. A child is covered for neither choice, so it does not. */
    fun unsure(female: Float, child: Float?): Boolean = (child ?: 0f) < CHILD_AT && kotlin.math.abs(logOdds(female)) < SURE_ALONE

    /**
     * The answer for a face the face model was [unsure] of, with CLIP's answer about the same picture: the mean of
     * both. The two models err on different faces: on the unsure ones each alone is right 67 times in 100, both together
     * 77 times. Of all faces, that takes the mistakes from 5.9 to 4.9 in 100 (1,288 faces, sharp and at 32 pixels,
     * 2026-12-23).
     */
    fun secondLook(face: Float, clip: Float): Float = (1 / (1 + exp(-(logOdds(face) + logOdds(clip) + CLIP_LEAN) / 2))).toFloat()

    /**
     * Which waiting picture is judged next: a face first (70 ms, and the face decides for the whole person), then a
     * face that is asked again, then a body; the oldest of its kind. In turn of arrival a face waited for every body
     * before it, at 0.4 s each. [turns] must not be empty.
     */
    fun nextUp(turns: List<JudgeTurn>): Int = turns.indices.minBy { turns[it].ordinal }

    /** Which picture is let go when too many wait (by place in the queue, oldest first): the oldest of those that come last. */
    fun letGo(turns: List<JudgeTurn>): Int = turns.indices.maxBy { turns[it].ordinal }

    /**
     * What an answer says when it is clear enough to stand alone, for every choice and level: 1 a woman, -1 a man, 0 a child
     * (covered for neither). Null: not judged, or it wavers, and the body has a say too ([select]).
     */
    fun verdict(female: Float?, child: Float?): Int? = when {
        female == null -> null
        (child ?: 0f) >= CHILD_AT -> 0
        logOdds(female) >= FUSE_FACE_SURE -> 1
        logOdds(female) <= -FUSE_FACE_SURE -> -1
        else -> null
    }

    /**
     * Whether the faces of person [p] among [areas] tell all there is to know about it: it is covered or left open with them
     * ([select]), so its body, 0.4 to 0.8 s of CLIP on a slow phone, need not be judged.
     */
    fun toldByFace(p: CoverArea, areas: List<CoverArea>): Boolean {
        if (p.kind != CoverKind.Person) return false
        val own = areas.filter { it.kind == CoverKind.Face && holdsFace(p, listOf(it)) }
        return own.isNotEmpty() && own.all { verdict(it.female, it.child) != null }
    }

    /** [frameW] is the width of the picture the boxes are fractions of, in pixels. */
    fun faceCounts(f: CoverArea, frameW: Int): Boolean = f.kind == CoverKind.Face && f.width * frameW >= FACE_MIN_PX

    fun personCounts(p: CoverArea): Boolean = p.kind == CoverKind.Person && p.score >= PERSON_MIN_SCORE && p.height >= PERSON_MIN_REL

    /**
     * The covers for [choice]. With [CoverGender.All] everything found is covered, judged or not. [held]: these are
     * covered now, and stay so a little past the bar ([HOLD]): an answer that wavers around it (0.49, 0.52, 0.48 on
     * three crops of one face) must not make a cover come and go.
     */
    fun select(areas: List<CoverArea>, choice: CoverGender, level: JudgeLevel, frameW: Int, held: Boolean = false): List<CoverArea> {
        if (choice == CoverGender.All) return areas
        val hold = if (held) HOLD else 0.0
        val faces = areas.filter { faceCounts(it, frameW) }
        val people = areas.filter { personCounts(it) }
        return areas.filter { a ->
            when {
                faceCounts(a, frameW) -> faceCovered(a, people, choice, logOdds(faceThreshold(level)) - hold)
                // A doubtful body with a face in it goes by that face, like any other.
                personCounts(a) || a.kind == CoverKind.Person && holdsFace(a, faces) -> personCovered(a, faces, people, choice, level, hold)
                // Too small or too doubtful to judge: left alone, as on Windows; at Strict, covered.
                else -> level == JudgeLevel.Strict || held
            }
        }
    }

    /**
     * Whether [a] is covered by one of [covers] now, so that it stays so ([select], held). One that is not judged needs a
     * cover of about its own size: a doubtful "body" (0.43) around four photos took them all in for as long as the page
     * stood, because one of them had a cover (owner's phone, 2026-12-23).
     */
    fun coveredNow(a: CoverArea, covers: List<CoverArea>, frameW: Int): Boolean {
        val judged = faceCounts(a, frameW) || personCounts(a)
        return covers.any { CoverRules.inside(a, it) > COVERED_NOW && (judged || it.area >= COVERED_NOW * a.area) }
    }

    /** [bar]: the log-odds of being a woman (or, turned round, a man) from which this face is covered. */
    private fun faceCovered(f: CoverArea, people: List<CoverArea>, choice: CoverGender, bar: Double): Boolean {
        val fp = f.female ?: return true // not judged yet: covered until it is
        if ((f.child ?: 0f) >= CHILD_AT) return false
        val z = logOdds(fp)
        val body = if (kotlin.math.abs(z) < FUSE_FACE_SURE) bodyOf(f, people) else null
        val both = body?.female?.let { FUSE_FACE_WEIGHT * z + (1 - FUSE_FACE_WEIGHT) * logOdds(it) }
        // With a bar under one half (Strict) a face that is neither passes both ways.
        return when (choice) {
            CoverGender.Women -> (if (both == null) z else max(both, z - FUSE_FACE_ALONE)) >= bar
            CoverGender.Men -> (if (both == null) z else min(both, z + FUSE_FACE_ALONE)) <= -bar
            CoverGender.All -> true
        }
    }

    private fun personCovered(
        p: CoverArea,
        faces: List<CoverArea>,
        people: List<CoverArea>,
        choice: CoverGender,
        level: JudgeLevel,
        hold: Double,
    ): Boolean {
        // A person whose face counts is decided through that face: covered with it, so the body is not left
        // showing under a covered face. A box that holds faces judged both ways (two people in one box) is left
        // to its faces, so the other person is not covered with it.
        val own = faces.filter { holdsFace(p, listOf(it)) }
        if (own.isNotEmpty()) return own.all { faceCovered(it, people, choice, logOdds(faceThreshold(level)) - hold) }
        val fp = p.female ?: return true // not judged yet
        if ((p.child ?: 0f) >= CHILD_AT) return false
        val bar = logOdds(personThreshold(level)) - hold
        return when (choice) {
            CoverGender.Women -> logOdds(fp) >= bar
            CoverGender.Men -> logOdds(fp) <= -bar
            CoverGender.All -> true
        }
    }

    /**
     * The order in which [areas] are sent to CLIP, which judges a few at a time and takes seconds on a slow
     * phone: faces first (a person whose face shows is decided by the face), then people with no face, then
     * people whose face is also waiting (their body only helps). Largest first in each group. Before, the
     * largest went first, so big body boxes kept faces waiting and their covers up (owner's phone, 2026-11-16).
     */
    fun judgeOrder(areas: List<CoverArea>, frameW: Int): List<CoverArea> {
        val faces = areas.filter { faceCounts(it, frameW) }.sortedByDescending { it.area }
        val people = areas.filter { personCounts(it) }.sortedByDescending { it.area }
        val (withFace, alone) = people.partition { holdsFace(it, faces) }
        return faces + alone + withFace
    }

    /**
     * The covers [who] keeps from [chosen]. With [CoverWho.People] a person is covered as a whole; a chosen face
     * that no chosen person holds is covered as a face, since the person model often finds no body around a
     * small face (a profile picture in a feed). Before, such a face was left open: a woman's profile picture
     * stayed uncovered in "Women" with "Whole people only" (owner's phone, 2026-11-16).
     */
    fun byWho(chosen: List<CoverArea>, who: CoverWho): List<CoverArea> = when (who) {
        CoverWho.Both -> chosen
        CoverWho.Faces -> chosen.filter { it.kind == CoverKind.Face }
        CoverWho.People -> {
            val people = chosen.filter { it.kind == CoverKind.Person }
            people + chosen.filter { it.kind == CoverKind.Face && people.none { p -> holdsFace(p, listOf(it)) } }
        }
    }

    /** Whether box [b] holds one of [faces]: its centre, or a good part of it. */
    fun holdsFace(b: CoverArea, faces: List<CoverArea>): Boolean = faces.any { f ->
        val cx = (f.left + f.right) / 2
        val cy = (f.top + f.bottom) / 2
        if (cx in b.left..b.right && cy in b.top..b.bottom) return@any true
        val ix = min(b.right, f.right) - max(b.left, f.left)
        val iy = min(b.bottom, f.bottom) - max(b.top, f.top)
        ix > 0 && iy >= 0.9f * f.height && ix * iy >= HOLD_FACE_SHARE * f.area
    }

    /** The smallest judged person whose box holds the face's centre. */
    fun bodyOf(f: CoverArea, people: List<CoverArea>): CoverArea? {
        val cx = (f.left + f.right) / 2
        val cy = (f.top + f.bottom) / 2
        return people.filter { it.female != null && cx in it.left..it.right && cy in it.top..it.bottom }.minByOrNull { it.area }
    }

    /** The region CLIP sees, in fractions: a face widened by [FACE_CROP_MARGIN] each side, a body as found. */
    fun region(a: CoverArea): CoverArea {
        val m = if (a.kind == CoverKind.Face) FACE_CROP_MARGIN else 0f
        return a.copy(
            left = (a.left - m * a.width).coerceIn(0f, 1f),
            top = (a.top - m * a.height).coerceIn(0f, 1f),
            right = (a.right + m * a.width).coerceIn(0f, 1f),
            bottom = (a.bottom + m * a.height).coerceIn(0f, 1f),
        )
    }

    fun logOdds(p: Float): Double {
        val q = p.toDouble().coerceIn(1e-6, 1 - 1e-6)
        return ln(q / (1 - q))
    }
}

/**
 * Remembers CLIP's answers between frames, so each face or person is judged once while it stays on the screen
 * (CLIP takes a fraction of a second on a phone). An area found again in about the same place takes the stored
 * answer; answers not seen for [keepMs] are forgotten.
 *
 * Answers are kept by place, and a place can get another face: a list of profile pictures scrolled by one row
 * faster than a scroll can be measured gave a woman the "man" of the picture before her, and she stayed open
 * while the answer was renewed on every frame. So each answer keeps the look of its place ([FaceLook]), and
 * every frame that shows the place checks it there, at the same coordinates ([verify]): when the picture there
 * changed, the answer goes. The look is not compared between two findings of a face, because the detector
 * draws a slightly different box each time (up to a fifth of a small face on the owner's phone), and that
 * alone made answers go and come back. A measured scroll ([shift]) moves the answers and their places with the
 * page. A picture cut out for CLIP goes through the scrolls that came after it was cut ([mark], [place]), so
 * its answer lands where that face is when the answer is ready, and is checked there like any other.
 *
 * When the page moved, every place may show another face now: the move could not be measured ([unsure]), or a
 * page that repeats itself was measured one repeat off ([shift]). On a list the look of a place is mostly the
 * list's own layout (a picture in the same frame on white), so a woman who scrolled into a man's place looked like
 * him (0.78) and took his answer for good (owner's phone, 2026-11-17). After a move, an answer is given to no face,
 * and no cover comes down on its word, until its place shows its look again closely ([FaceLook.SURE]); otherwise
 * the face there is judged again, covered while it waits. A face whose move was measured right passes at once.
 *
 * A face that is covered while it waits cannot show its look, so on a page that moved after it was cut out the answer was
 * never used and a man's cover stayed for as long as the page stood (owner's phone, women chosen, 2026-12-23). The answer is
 * therefore kept for the picture too ([answered]): a finding and its cover know the picture the face was cut out in
 * ([CoverArea.picture]), wherever they went since, and the cover comes down on that answer. The face then shows, and is
 * checked like any other ([bring]).
 */
class JudgeMemory(private val keepMs: Long = 6000) {
    private class Seen(
        val area: CoverArea,
        val female: Float,
        val child: Float?,
        val at: Long,
        val look: FloatArray?,
        /** False after a move of the page, until the place shows the look again closely. */
        val sure: Boolean = true,
        val picture: Long? = null,
    ) {
        fun at(area: CoverArea = this.area, at: Long = this.at, look: FloatArray? = this.look, sure: Boolean = this.sure) =
            Seen(area, female, child, at, look, sure, picture)
    }

    /** A change of the page: a scroll by [dy], everything ([all]), or a move that was not measured. Number [n], in order. */
    private class Event(val n: Long, val dy: Float, val all: Boolean = false)

    /** The answer given for one picture, and the look of the face in it. */
    private class Given(val female: Float, val child: Float?, val look: FloatArray?)

    private var seen: List<Seen> = emptyList()

    /** The last answers by picture, oldest first. */
    private val given = LinkedHashMap<Long, Given>()

    /** For the picture of a person, those of the faces it holds, cut out of the same frame; oldest first. */
    private val facesOf = LinkedHashMap<Long, List<Long>>()
    private val events = ArrayDeque<Event>()
    private var count = 0L

    /**
     * [areas] with the answers stored for them by place; a matched answer is kept alive. With [lookAt] (the
     * look of an area on this frame), the answer moves to the area found and its look starts again from there;
     * where the frame does not show enough of that area, the answer stays where it was, with its look.
     */
    @Synchronized
    fun annotate(areas: List<CoverArea>, now: Long, lookAt: ((CoverArea) -> FloatArray?)? = null): List<CoverArea> {
        seen = seen.filter { now - it.at <= keepMs }
        return areas.map { a ->
            val m = seen.filter { it.sure && matches(it.area, a) }.maxByOrNull { CoverRules.overlap(it.area, a) } ?: return@map a
            val look = if (lookAt == null) m.look else lookAt(a)
            seen = seen - m + if (lookAt == null || look != null) m.at(a, now, look) else m.at(at = now)
            a.copy(female = m.female, child = m.child, picture = m.picture ?: a.picture)
        }
    }

    /**
     * Checks every answer's place on this frame, at the coordinates it was kept for. Its look now ([lookAt],
     * the parts under covers left out) must be the look kept, on the parts both show; when it is not, the
     * picture there changed (another face came, or the page did) and the answer goes. A kept look follows slow
     * changes (a person talking, the light) while the whole place shows. A place mostly under a cover
     * ([underCover]) cannot be checked and is kept alive: it is that face's cover, and when it comes down the
     * face is checked and found again with its answer, not judged again. A place that cannot be told now (a
     * blank, too small, too little in common) keeps its answer until a frame tells. After a move of the page
     * ([shift], [unsure]) the look must match closely ([FaceLook.SURE]) before the answer is used again; a move is
     * measured a few pixels off, so it is looked for a little higher and lower too ([nearby]). While the page is still
     * [moving] the places are further off than that (36 pixels, owner's phone, 2026-12-23): an answer that does not match
     * waits, unused, for the page to stand. Returns how many went.
     */
    @Synchronized
    fun verify(now: Long, underCover: (CoverArea) -> Boolean, moving: Boolean = false, lookAt: (CoverArea) -> FloatArray?): Int {
        val before = seen.size
        seen = seen.mapNotNull { s ->
            if (underCover(s.area)) return@mapNotNull s.at(at = maxOf(s.at, now))
            val look = lookAt(s.area) ?: return@mapNotNull s
            // No look to check against: kept as it is, unless the page moved since (nothing can show it is there).
            val was = s.look ?: return@mapNotNull if (s.sure) s.at(look = look) else null
            val alike = FaceLook.compare(was, look) ?: return@mapNotNull s
            when {
                !s.sure && alike < FaceLook.SURE -> if (moving) s else nearby(s, was, lookAt)
                alike < FaceLook.SAME -> null
                FaceLook.whole(look) -> s.at(look = look, sure = true)
                else -> s.at(sure = true)
            }
        }
        return before - seen.size
    }

    /** The answer [s] at the place close by that shows its look [was]; null when none does. */
    private fun nearby(s: Seen, was: FloatArray, lookAt: (CoverArea) -> FloatArray?): Seen? {
        var best: Seen? = null
        var most = FaceLook.SURE_NEARBY
        for (by in NEARBY) {
            val area = s.area.copy(top = s.area.top + by, bottom = s.area.bottom + by)
            val look = lookAt(area) ?: continue
            val alike = FaceLook.compare(was, look) ?: continue
            if (alike < most) continue
            most = alike
            best = s.at(area, look = if (FaceLook.whole(look)) look else s.look, sure = true)
        }
        return best
    }

    /**
     * The page moved and the move could not be measured: every place may show another face now. No answer is
     * used again until [verify] finds its look at its place closely; answers being worked out land unsure too.
     */
    @Synchronized
    fun unsure() {
        seen = seen.map { it.at(sure = false) }
        log(Event(++count, 0f))
    }

    /**
     * The answer stored for [area] by place alone, without keeping it alive or moving it: for a cover's own
     * area (the frame shows the cover, not the face) and for the diagnostic line.
     */
    @Synchronized
    fun peek(area: CoverArea, now: Long): CoverArea {
        val m = seen.filter { it.sure && now - it.at <= keepMs && matches(it.area, area) }.maxByOrNull { CoverRules.overlap(it.area, area) }
        return if (m == null) area else area.copy(female = m.female, child = m.child)
    }

    /** To keep with a picture cut out now: [store] and [place] then know which changes came after it. */
    @Synchronized
    fun mark(): Long = count

    /**
     * The answer for [area], cut out when [mark] gave [since] (null: just now), with its [look]. Stored where
     * that area is now; dropped when it left the screen since then. [picture]: the number of the picture it was given for,
     * for the cover that waits for it ([answered]).
     */
    @Synchronized
    fun store(
        area: CoverArea, female: Float, child: Float?, now: Long, since: Long? = null, look: FloatArray? = null, picture: Long? = null,
    ) {
        if (picture != null) keep(picture, Given(female, child, look))
        val from = since ?: count
        val here = place(area, from) ?: return
        // Cut before the page moved: the face may not be where it was taken to be, so [verify] checks it first.
        val sure = events.none { it.n > from }
        seen = seen.filter { !matches(it.area, here) } + Seen(here, female, child, now, look, sure, picture)
        if (seen.size > MAX) seen = seen.sortedByDescending { it.at }.take(MAX)
    }

    private fun keep(picture: Long, answer: Given) {
        given.remove(picture)
        given[picture] = answer
        if (given.size > MAX) given.remove(given.keys.first())
    }

    /** The person cut out in picture [person] holds the faces cut out in [faces], out of the same frame. */
    @Synchronized
    fun holds(person: Long, faces: List<Long>) {
        facesOf[person] = faces
        if (facesOf.size > MAX) facesOf.remove(facesOf.keys.first())
    }

    /**
     * [area], the face or person cut out in [picture] or its cover, with the answer for that picture; null while there is
     * none. A person has the answer of its faces once they are clear and agree ([PeopleJudge.verdict]): covers of men stayed
     * until the slow answer about the body came, or for good when its picture was let go (owner's phone, 2026-12-23).
     */
    @Synchronized
    fun answered(picture: Long, area: CoverArea): CoverArea? =
        (given[picture] ?: byFaces(picture))?.let { area.copy(female = it.female, child = it.child) }

    private fun byFaces(person: Long): Given? {
        val faces = facesOf[person]?.map { given[it] ?: return null }.orEmpty()
        val verdicts = faces.map { PeopleJudge.verdict(it.female, it.child) }.distinct()
        return if (verdicts.size == 1 && verdicts.single() != null) faces.first() else null
    }

    /**
     * A look found the face [area] on its frame, and it is at [here] now, on a page that moves. When a face that was judged
     * is thought to be near there and looks the same closely ([lookAt], on that frame, where the found box says exactly where
     * it is), its answer goes to [here], still to be checked by [verify], and its picture is returned: a man who was judged
     * before the scroll is not covered and judged again in it. The box is not found to the pixel, so it is tried a little
     * beside too ([AROUND]).
     */
    @Synchronized
    fun recognise(area: CoverArea, here: CoverArea, now: Long, lookAt: (CoverArea) -> FloatArray?): Long? {
        var best: Seen? = null
        var most = FaceLook.SURE_NEARBY
        for (s in seen) {
            val was = s.look ?: continue
            if (s.picture == null || s.area.kind != area.kind || !closeTo(s.area, here)) continue
            val alike = AROUND.maxOf { (dx, dy) -> lookAt(centred(s.area, area, dx, dy))?.let { FaceLook.compare(was, it) } ?: 0f }
            if (alike < most) continue
            most = alike
            best = s
        }
        val picture = best?.picture ?: return null
        val at = centred(best.area, here)
        keep(picture, Given(best.female, best.child, best.look))
        seen = seen.filter { !matches(it.area, at) } + best.at(at, now, sure = false)
        return picture
    }

    private fun closeTo(a: CoverArea, b: CoverArea): Boolean =
        kotlin.math.abs(a.left + a.right - b.left - b.right) / 2 <= CLOSE_X && kotlin.math.abs(a.top + a.bottom - b.top - b.bottom) / 2 <= CLOSE_Y

    /** [a] in its size, with its middle where that of [on] is, [dx] and [dy] beside it. */
    private fun centred(a: CoverArea, on: CoverArea, dx: Float = 0f, dy: Float = 0f): CoverArea {
        val x = (on.left + on.right) / 2 + dx
        val y = (on.top + on.bottom) / 2 + dy
        return a.copy(left = x - a.width / 2, top = y - a.height / 2, right = x + a.width / 2, bottom = y + a.height / 2)
    }

    /**
     * The face cut out in [picture] is at [area] now: its answer goes there. It is used for what is found there only when the
     * place looks as the picture did ([verify]); any other face is judged itself.
     */
    @Synchronized
    fun bring(picture: Long, area: CoverArea, now: Long) {
        val g = given[picture] ?: return
        seen = seen.filter { !matches(it.area, area) } + Seen(area, g.female, g.child, now, g.look, sure = false, picture)
    }

    /** Where [area], cut out when [mark] gave [since], is now; null when it left the screen, or too much happened since to tell. */
    @Synchronized
    fun place(area: CoverArea, since: Long): CoverArea? {
        if (since < count - events.size || since > count) return null
        var a = area
        for (e in events) {
            if (e.n <= since) continue
            if (e.all) return null
            a = a.copy(top = a.top - e.dy, bottom = a.bottom - e.dy)
            if (a.bottom <= 0f || a.top >= 1f) return null
        }
        return a
    }

    /** Everything changed (another screen, a rotation): every answer goes, and so do answers being worked out. */
    @Synchronized
    fun reset() {
        seen = emptyList()
        log(Event(++count, 0f, all = true))
    }

    /**
     * The page moved by [dy] (a share of the screen's height; positive: up, as when scrolling down): every
     * stored answer moves with it, so the faces keep their answers ([ScrollShift]), once [verify] finds each at its
     * new place. Answers that left the screen are dropped.
     */
    @Synchronized
    fun shift(dy: Float) {
        seen = seen.mapNotNull { s ->
            val a = s.area.copy(top = s.area.top - dy, bottom = s.area.bottom - dy)
            if (a.bottom <= 0f || a.top >= 1f) null else s.at(a, sure = false)
        }
        log(Event(++count, dy))
    }

    private fun log(e: Event) {
        events.addLast(e)
        while (events.size > MAX_EVENTS) events.removeFirst()
    }

    /**
     * The same face or person as before. A person's box must overlap a lot: an answer must not pass to a
     * different box that merely overlaps it (a box that also takes in the photo below is someone else).
     */
    private fun matches(a: CoverArea, b: CoverArea): Boolean =
        CoverRules.same(a, b, if (a.kind == CoverKind.Face) FACE_MATCH else PERSON_MATCH)

    private companion object {
        const val FACE_MATCH = 0.45f
        const val PERSON_MATCH = 0.6f
        const val MAX = 64

        /**
         * Where else an answer is looked for after a move, as shares of the screen's height: 2 to 20 pixels of the capture,
         * up and down. A scroll was told 61 pixels and read 56 on the owner's phone; at the place alone a face of 48 pixels
         * that is 3 pixels off is known again 28 times in a hundred, with these 99 (1,467 labelled faces, 2026-12-23).
         */
        val NEARBY = (1..10).flatMap { listOf(it * 0.0025f, it * -0.0025f) }

        /** Places tried around a found box: 2 pixels of the capture to each side, and 4 up and down. */
        val AROUND = listOf(0f to 0f, 0f to 0.0025f, 0f to -0.0025f, 0f to 0.005f, 0f to -0.005f, 0.0055f to 0f, -0.0055f to 0f)

        /** How far from where it is thought to be a face is still recognised: a page that moves is that far off at most. */
        const val CLOSE_X = 0.03f
        const val CLOSE_Y = 0.1f

        /** Changes kept for pictures being judged: 16 seconds of scrolling at the capture's pace (8 a second). */
        const val MAX_EVENTS = 128
    }
}

/** CLIP's picture preparation: 224 x 224, CLIP's mean and spread taken off, channel by channel. */
object ClipInput {
    const val SIZE = 224
    private val MEAN = floatArrayOf(0.48145466f, 0.4578275f, 0.40821073f)
    private val STD = floatArrayOf(0.26862954f, 0.26130258f, 0.27577711f)

    /** Writes the ARGB [pixels] of one 224 x 224 picture into [out] as image [at] of a batch. */
    fun normalize(pixels: IntArray, out: FloatArray, at: Int) {
        val n = SIZE * SIZE
        val base = at * 3 * n
        for (i in 0 until n) {
            val p = pixels[i]
            out[base + i] = (((p shr 16) and 0xFF) / 255f - MEAN[0]) / STD[0]
            out[base + n + i] = (((p shr 8) and 0xFF) / 255f - MEAN[1]) / STD[1]
            out[base + 2 * n + i] = ((p and 0xFF) / 255f - MEAN[2]) / STD[2]
        }
    }
}

/**
 * Explicit pictures, by the nsfwjs model (classes drawing, hentai, neutral, porn, sexy), with Ruwano for
 * Windows' thresholds for a video frame (its picture thresholds plus 0.10).
 */
object AdultRule {
    const val HENTAI = 1
    const val PORN = 3
    const val SEXY = 4

    data class Bars(val porn: Float, val hentai: Float, val sexy: Float, val sum: Float)

    fun bars(level: JudgeLevel): Bars = when (level) {
        JudgeLevel.Relaxed -> Bars(0.65f, 0.90f, 0.80f, 0.95f)
        JudgeLevel.Balanced -> Bars(0.40f, 0.65f, 0.50f, 0.70f)
        JudgeLevel.Strict -> Bars(0.25f, 0.50f, 0.35f, 0.55f)
    }

    fun adult(p: FloatArray, level: JudgeLevel): Boolean {
        if (p.size != 5 || !p.all { it.isFinite() }) return false
        val b = bars(level)
        return p[PORN] >= b.porn || p[HENTAI] >= b.hentai || p[SEXY] >= b.sexy || p[HENTAI] + p[PORN] + p[SEXY] >= b.sum
    }
}

/**
 * The look of a place on the screen: its brightness in [N] x [N] blocks. Blocks under Ruwano's covers are
 * left out (the frame shows the cover there), and two looks are compared on the blocks both show, each made
 * independent of light and contrast there. CLIP's answer for a place stays only while the place keeps its look
 * ([JudgeMemory.verify]). Measured on 600 FairFace faces of 56 px (the size of a face on the capture), at
 * [SAME]: the same face moved by 2 px and grown by 1 % (a person talking, frame to frame) always passes; moved
 * by 4 px and grown by 3 % (fast movement) fails 3 % of the time, and is then judged again; a different face
 * passes 1.5 % of the time.
 */
object FaceLook {
    const val N = 8
    const val SAME = 0.75f

    /**
     * After a move of the page ([JudgeMemory.shift], [JudgeMemory.unsure]). On the owner's phone, a list of profile
     * pictures: the same face at the same place read 0.93-1.0, and 0.92-1.0 moved by up to 4 px; a woman in the
     * place of a man read 0.78.
     */
    const val SURE = 0.9f

    /**
     * The same for a place a little beside the one expected ([JudgeMemory.verify]). With several places tried, a woman and a
     * man would pass for each other 0.5 times in a hundred at [SURE]; with this bar about 0.15, against 0.2 for the one place at
     * [SURE] (30,000 pairs of labelled faces, 2026-12-23).
     */
    const val SURE_NEARBY = 0.93f

    /** Blocks two looks must both show to be compared: half the place. */
    private const val MIN_BLOCKS = N * N / 2

    /** Less spread than this (out of 255) over the blocks compared is a flat place: a blank or a plain colour. */
    private const val FLAT = 2f

    /** Samples per block side at most: a large box is read sparsely, a face of 56 px pixel by pixel. */
    private const val SAMPLES = 7

    /**
     * The look of [area] in a [w] x [h] ARGB frame: the mean brightness of each block, NaN for a block whose
     * middle lies under one of [covers]. Null when the area is too small, or less than half of it can be seen.
     */
    fun of(px: IntArray, w: Int, h: Int, area: CoverArea, covers: List<CoverArea> = emptyList()): FloatArray? {
        if (w <= 0 || h <= 0 || px.size < w * h) return null
        val left = area.left * w
        val top = area.top * h
        val bw = area.width * w / N
        val bh = area.height * h / N
        if (bw < 1f || bh < 1f) return null
        val v = FloatArray(N * N)
        var shown = 0
        for (i in 0 until N) {
            val y0 = (top + i * bh).toInt().coerceIn(0, h - 1)
            val y1 = (top + (i + 1) * bh).toInt().coerceIn(y0 + 1, h)
            val sy = maxOf(1, (y1 - y0) / SAMPLES)
            val cy = (y0 + y1) / 2f / h
            for (j in 0 until N) {
                val x0 = (left + j * bw).toInt().coerceIn(0, w - 1)
                val x1 = (left + (j + 1) * bw).toInt().coerceIn(x0 + 1, w)
                val cx = (x0 + x1) / 2f / w
                if (covers.any { cx >= it.left && cx <= it.right && cy >= it.top && cy <= it.bottom }) {
                    v[i * N + j] = Float.NaN
                    continue
                }
                val sx = maxOf(1, (x1 - x0) / SAMPLES)
                var sum = 0
                var n = 0
                var y = y0
                while (y < y1) {
                    var x = x0
                    val row = y * w
                    while (x < x1) {
                        val c = px[row + x]
                        sum += (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
                        n++
                        x += sx
                    }
                    y += sy
                }
                v[i * N + j] = sum.toFloat() / n
                shown++
            }
        }
        return if (shown < MIN_BLOCKS) null else v
    }

    /** Whether [look] shows every block (no cover on any of it). */
    fun whole(look: FloatArray): Boolean = look.none { it.isNaN() }

    /**
     * How alike two looks of the same place are (-1..1), on the blocks both show. Null when that cannot be told:
     * too few blocks in common, or the place is flat now (a blank: the next look decides). A place that was flat
     * and is not now has changed (0); one flat both times is the same (1).
     */
    fun compare(was: FloatArray, now: FloatArray): Float? {
        if (was.size != now.size) return null
        val common = was.indices.filter { !was[it].isNaN() && !now[it].isNaN() }
        if (common.size < MIN_BLOCKS) return null
        val (ma, sa) = spread(was, common)
        val (mb, sb) = spread(now, common)
        return when {
            sa < FLAT && sb < FLAT -> 1f
            sb < FLAT -> null
            sa < FLAT -> 0f
            else -> common.sumOf { ((was[it] - ma) / sa * (now[it] - mb) / sb).toDouble() }.toFloat() / common.size
        }
    }

    private fun spread(v: FloatArray, at: List<Int>): Pair<Float, Float> {
        val mean = at.sumOf { v[it].toDouble() }.toFloat() / at.size
        val sd = kotlin.math.sqrt(at.sumOf { ((v[it] - mean) * (v[it] - mean)).toDouble() }.toFloat() / at.size)
        return mean to sd
    }
}

package com.ruwano.launcher.data.screen

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import com.ruwano.launcher.core.AdultRule
import com.ruwano.launcher.core.ClipInput
import com.ruwano.launcher.core.ClipText
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.JudgeLevel
import com.ruwano.launcher.core.JudgeMemory
import com.ruwano.launcher.core.JudgeTurn
import com.ruwano.launcher.core.PeopleJudge
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.tensorflow.lite.Interpreter

/**
 * CLIP ViT-B/32 (OpenAI, MIT), image half. Made from Xenova's 4-bit ONNX build (the file Ruwano for Windows
 * uses) by tools/clip-int8: the same weights in 8-bit integer math, which a phone without fast float math runs
 * about 2.5 times faster (owner's phone, 1515 faces: 957 -> 388 ms a face). On that phone its answers differ
 * from the 4-bit file's on 4-9 of the 1515 faces; the 4-bit file's own answers differ on 33-60 of them when
 * each face is cut 2-3 pixels further over, as between two screen frames.
 */
class ClipModel(context: Context) {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    val text: ClipText

    init {
        // Mapped straight from the APK (the file is stored uncompressed), so no second copy is read into the Java
        // heap. ONNX Runtime still builds its own copy of the weights while it loads an .onnx file (audit F5): about
        // the model's size in native memory for as long as the cover runs. Only the ORT format with
        // "session.use_ort_model_bytes_directly" would use the mapped bytes as they are.
        val model = context.assets.openFd(MODEL).use { fd ->
            FileInputStream(fd.fileDescriptor).use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
        }
        session = env.createSession(
            model,
            OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(THREADS)
                // Idle pool threads sleep instead of spinning: three models run beside MediaPipe and LiteRT.
                addConfigEntry("session.intra_op.allow_spinning", "0")
                // Without these, ONNX Runtime keeps the largest amount of working memory it ever needed for
                // good. With them it gives the memory back after each run; the answers are the same.
                setCPUArenaAllocator(false)
                setMemoryPatternOptimization(false)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            },
        )
        // A text file that cannot be read must not leave the session behind: no one would close it (its native memory
        // is about the model's size).
        text = try {
            checkNotNull(ClipText.parse(context.assets.open(TEXT).bufferedReader().use { it.readText() })) {
                "clip_text.txt is not usable"
            }
        } catch (e: Throwable) {
            runCatching { session.close() }
            throw e
        }
    }

    private val px = IntArray(ClipInput.SIZE * ClipInput.SIZE)
    private val data = FloatArray(3 * ClipInput.SIZE * ClipInput.SIZE)

    /**
     * The image embedding of one 224 x 224 crop. One crop a run: the 8-bit model scales each run's numbers by
     * the largest of them, so in a batch one face's answer would depend on the faces sent with it. Batches
     * saved nothing measurable either (owner's phone: 388 ms alone, 372 ms each in twos).
     */
    fun embed(crop: Bitmap): FloatArray {
        val s = ClipInput.SIZE
        crop.getPixels(px, 0, s, 0, 0, s, s)
        ClipInput.normalize(px, data, 0)
        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, s.toLong(), s.toLong())).use { input ->
            session.run(mapOf("pixel_values" to input)).use { r ->
                val out = r.get("image_embeds").orElse(r.get(0)) as OnnxTensor
                val v = out.floatBuffer
                return FloatArray(v.remaining()) { v.get(it) }
            }
        }
    }

    /** The chance that [face], a picture cut out for [FaceJudgeModel], is a woman: asked when that model is unsure. */
    fun faceAgain(face: Bitmap): Float {
        val big = Bitmap.createScaledBitmap(face, ClipInput.SIZE, ClipInput.SIZE, true)
        try {
            return text.femaleFrom(embed(big), body = false)
        } finally {
            if (big !== face) big.recycle()
        }
    }

    fun close() {
        runCatching { session.close() }
    }

    companion object {
        const val MODEL = "models/clip_vision_int8.onnx"
        const val TEXT = "models/clip_text.txt"
        private const val THREADS = 4
    }
}

/** nsfwjs MobileNetV2 (Infinite Red, MIT), converted from Ruwano for Windows' copy to TFLite. 224 x 224 RGB in 0..1. */
class AdultModel(context: Context) {
    private val interpreter: Interpreter
    private val input = ByteBuffer.allocateDirect(4 * SIZE * SIZE * 3).order(ByteOrder.nativeOrder())
    private val px = IntArray(SIZE * SIZE)
    private val out = Array(1) { FloatArray(5) }

    init {
        val model = context.assets.openFd(MODEL).use { fd ->
            FileInputStream(fd.fileDescriptor).use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
        }
        interpreter = Interpreter(model, Interpreter.Options().setNumThreads(2))
    }

    /** Class probabilities (drawing, hentai, neutral, porn, sexy) of a 224 x 224 picture. */
    fun classify(b: Bitmap): FloatArray {
        b.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        input.rewind()
        for (p in px) {
            input.putFloat(((p shr 16) and 0xFF) / 255f)
            input.putFloat(((p shr 8) and 0xFF) / 255f)
            input.putFloat((p and 0xFF) / 255f)
        }
        input.rewind()
        interpreter.run(input, out)
        return out[0].copyOf()
    }

    fun close() {
        runCatching { interpreter.close() }
    }

    companion object {
        const val MODEL = "models/adult_detector.tflite"
        const val SIZE = 224

        fun available(context: Context): Boolean = runCatching { context.assets.openFd(MODEL).close() }.isSuccess
    }
}

/**
 * Runs CLIP and the explicit-image model on their own thread, so the capture loop never waits for them. The loop
 * hands over small crops (224 x 224) and reads the answers from [memory] and [adultCovers] on later frames.
 *
 * Faces and people are cut out on the frame that shows them, the moment they are found ([offer]), and wait in
 * a queue. Before, they were cut out when CLIP was free, from the newest frame: by then Ruwano had covered
 * them, so CLIP was shown the cover (a blur or a plain colour) and its answer about it uncovered women or kept
 * men covered.
 */
class PeopleJudgeWorker(private val context: Context) {
    val memory = JudgeMemory()
    private val thread = HandlerThread("ruwano-judge").apply { start() }
    private val handler = Handler(thread.looper)

    /** A face or person cut out of the frame that showed it, its look there, and [JudgeMemory.mark] of that moment. */
    private class Waiting(
        /** The number of the picture ([offer]). */
        val id: Long,
        val area: CoverArea,
        val crop: Bitmap,
        val look: FloatArray?,
        val since: Long,
        /** Cut out for [FaceJudgeModel] (a face, with its own margin and size); else for CLIP. */
        val forFace: Boolean = false,
        val cutAt: Long = SystemClock.elapsedRealtime(),
        /** The face model's answer, when it was unsure and CLIP is asked about the same picture. */
        val first: FaceJudgeModel.Answer? = null,
    ) {
        val turn: JudgeTurn get() = if (!forFace) JudgeTurn.Body else if (first == null) JudgeTurn.Face else JudgeTurn.FaceAgain

        fun again(answer: FaceJudgeModel.Answer) = Waiting(id, area, crop, look, since, forFace, cutAt, answer)
    }

    /** Cut out, not judged yet, oldest first. Guarded by itself. */
    private val waiting = ArrayDeque<Waiting>()

    /** The last number given to a picture; the first is 1. Capture thread only. */
    private var pictures = PeopleJudge.NO_PICTURE

    /** The picture CLIP is judging now, if any. */
    @Volatile private var judging: Waiting? = null
    private val adultBusy = AtomicBoolean(false)
    private val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0

    @Volatile private var clip: ClipModel? = null

    /** Judges faces (70 ms on the owner's phone); CLIP judges people without a face, and the faces this is unsure of (360 ms). */
    @Volatile private var faceModel: FaceJudgeModel? = null

    @Volatile private var faceFailed = false

    private val faceFileThere: Boolean by lazy { FaceJudgeModel.available(context) }

    @Volatile private var adultModel: AdultModel? = null

    /** Explicit areas found, with the time each was last seen. Guarded by itself. */
    private val adultSeen = ArrayList<Pair<CoverArea, Long>>()

    @Volatile private var lastAdultCheck = 0L

    /** Counts finished work (a model loaded, a judging done): the capture loop looks again when it changes. */
    private val done = java.util.concurrent.atomic.AtomicInteger()
    val answers: Int get() = done.get()

    /** True while pictures wait for a model or are being judged. */
    val isBusy: Boolean get() = judging != null || adultBusy.get() || synchronized(waiting) { waiting.isNotEmpty() }

    val adultAvailable: Boolean get() = adultModel != null

    /** True while the whole screen is covered as explicit. */
    fun wholeCovered(now: Long): Boolean = synchronized(adultSeen) {
        adultSeen.any { it.first.area >= 0.99f && now - it.second <= ADULT_KEEP_MS }
    }

    /** True when the explicit-image check should run on this frame. */
    fun adultDue(now: Long): Boolean = adultModel != null && now - lastAdultCheck >= ADULT_EVERY_MS

    /**
     * The explicit covers for this frame: the whole screen for a short while after it looked explicit, and every
     * person found where an explicit person was seen (a covered person keeps the cover while found again).
     */
    fun adultCovers(people: List<CoverArea>, now: Long): List<CoverArea> = synchronized(adultSeen) {
        adultSeen.removeAll { now - it.second > ADULT_KEEP_MS }
        val out = ArrayList<CoverArea>()
        if (adultSeen.any { it.first.area >= 0.99f }) out += WHOLE
        for (p in people) {
            val i = adultSeen.indexOfFirst { it.first.area < 0.99f && com.ruwano.launcher.core.CoverRules.overlap(it.first, p) > 0.4f }
            if (i >= 0) {
                adultSeen[i] = p to now
                out += p
            }
        }
        out
    }

    @Volatile private var clipWanted = false

    @Volatile private var adultWanted = false

    // Set on the judge thread, read by the capture loop too. A model that failed to load is not tried again.
    // On Android's low-memory phones CLIP is not tried at all: it is the largest model by far, and loading it there
    // could end the process that also runs the home screen and the filter (council review, 2026-12-13). The face
    // judge stands in, or everyone is covered.
    @Volatile private var clipFailed = runCatching {
        context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
    }.getOrDefault(false)
    private var adultFailed = false

    /** CLIP is wanted and can be loaded: faces cut out now will be judged (once it has loaded, if it is loading). */
    val canJudge: Boolean get() = clipWanted && !(clipFailed && (faceFailed || !faceFileThere))

    /**
     * Says which models the person's choices need now. CLIP is the largest thing Ruwano holds in memory
     * (about 200 MB while loaded) and is only needed for the women / men choice; the explicit-picture model
     * only while that switch is on. A model is loaded when it becomes needed and let go when it no longer is.
     * Called on every pass of the capture loop; does nothing when nothing changed.
     */
    fun want(clip: Boolean, adult: Boolean) {
        if (clip == clipWanted && adult == adultWanted) return
        clipWanted = clip
        adultWanted = adult
        handler.post { loadOrFree() }
    }

    /** The face judge is loaded while the women / men choice needs it, and let go when it does not. */
    private fun loadOrFreeFaceModel() {
        if (clipWanted && faceModel == null && !faceFailed && faceFileThere) {
            faceModel = try {
                FaceJudgeModel(context)
            } catch (e: Throwable) {
                Log.e(TAG, "Face judge failed to load", e)
                faceFailed = true
                null
            }
            if (faceModel != null) handler.post(judgeNext)
        } else if (!clipWanted) {
            faceModel?.close()
            faceModel = null
        }
    }

    private fun loadOrFree() {
        loadOrFreeFaceModel()
        if (clipWanted && clip == null && !clipFailed) {
            clip = try {
                ClipModel(context)
            } catch (e: Throwable) {
                Log.e(TAG, "CLIP failed to load", e)
                clipFailed = true
                null
            }
            // What was cut out while CLIP loaded is judged now, or let go when it cannot load.
            if (clip != null) handler.post(judgeNext) else if (faceModel == null) clearWaiting()
        } else if (!clipWanted) {
            clip?.close()
            clip = null
            clearWaiting()
        }
        if (adultWanted && adultModel == null && !adultFailed && AdultModel.available(context)) {
            adultModel = try {
                AdultModel(context)
            } catch (e: Throwable) {
                Log.e(TAG, "Explicit-image model failed to load", e)
                adultFailed = true
                null
            }
        } else if (!adultWanted) {
            adultModel?.close()
            adultModel = null
        }
        done.incrementAndGet()
    }

    /** False while CLIP loads, and for good when it cannot be loaded on this phone: the caller then covers everyone. */
    val ready: Boolean get() = clip != null || faceModel != null

    /**
     * Cuts [areas] out of [frame] now, while it shows them, and queues them for CLIP in this order, each with its
     * look on this frame ([looks], [com.ruwano.launcher.core.FaceLook]). [areas] must not lie under a cover:
     * the frame would show the cover. An area already waiting or being judged is not cut again; when
     * [MAX_WAITING] wait, one is let go ([PeopleJudge.letGo]). [since]: [JudgeMemory.mark] of the moment [frame] was on the
     * screen, for a frame that is not the newest; [areas] are places on [frame].
     * @return the number of the picture each area is judged from ([JudgeMemory.answered]); an area that is not judged has none.
     */
    fun offer(frame: Bitmap, areas: List<CoverArea>, looks: List<FloatArray?>, since: Long = memory.mark()): Map<CoverArea, Long> {
        if (!canJudge) return emptyMap()
        val numbers = HashMap<CoverArea, Long>()
        var added = false
        for ((k, a) in areas.withIndex()) {
            // Already cut out, maybe before a scroll: compared where that picture is now.
            val here = memory.place(a, since) ?: continue
            val known = synchronized(waiting) { waiting.firstOrNull { isNow(it, here) } ?: judging?.takeIf { isNow(it, here) } }
            if (known != null) {
                numbers[a] = known.id
                continue
            }
            // Cut on the capture thread, while the frame is still alive. Too small or no memory: not judged.
            val forFace = a.kind == com.ruwano.launcher.core.CoverKind.Face && faceWanted()
            // No CLIP and none coming: a person cut out would be dropped unjudged and asked again every tick, which kept
            // the loop from resting at 8 a second (council review, 2026-12-15).
            if (!forFace && clip == null && clipFailed) continue
            val crop = (
                if (forFace) {
                    faceCrop(frame, a, FaceJudgeModel.SIZE, FaceJudgeModel.MARGIN)
                } else {
                    crop(frame, PeopleJudge.region(a), ClipInput.SIZE, cover = true)
                }
                ) ?: continue
            numbers[a] = ++pictures
            val dropped = synchronized(waiting) {
                waiting.addLast(Waiting(pictures, a, crop, looks.getOrNull(k), since, forFace))
                if (waiting.size > MAX_WAITING) waiting.removeAt(PeopleJudge.letGo(waiting.map { it.turn })) else null
            }
            dropped?.crop?.recycle()
            added = true
        }
        link(numbers)
        if (added) {
            handler.removeCallbacks(judgeNext)
            handler.post(judgeNext)
        }
        return numbers
    }

    /** Tells [memory] which of these pictures of people hold which of the faces. */
    private fun link(numbers: Map<CoverArea, Long>) {
        val (people, rest) = numbers.keys.partition { it.kind == com.ruwano.launcher.core.CoverKind.Person }
        for (p in people) {
            val own = rest.filter { PeopleJudge.holdsFace(p, listOf(it)) }.mapNotNull(numbers::get)
            if (own.isNotEmpty()) numbers[p]?.let { memory.holds(it, own) }
        }
    }

    /** Whether the answer for [picture] is still to come. Ask this before [JudgeMemory.answered]: the answer is there once this says no. */
    fun expects(picture: Long): Boolean = synchronized(waiting) { judging?.id == picture || waiting.any { it.id == picture } }

    /** Judges one waiting picture ([PeopleJudge.nextUp]), then comes back for the next, so explicit checks can run in between. */
    private val judgeNext: Runnable = object : Runnable {
        override fun run() {
            if (judgeOne() && synchronized(waiting) { waiting.isNotEmpty() }) handler.post(this)
        }
    }

    /** False when there was nothing to judge, or nothing to judge it with. */
    private fun judgeOne(): Boolean {
        if (clip == null && faceModel == null) return false
        val next = synchronized(waiting) {
            if (waiting.isEmpty()) null else waiting.removeAt(PeopleJudge.nextUp(waiting.map { it.turn })).also { judging = it }
        } ?: return false
        var again: Waiting? = null
        try {
            // A face that scrolled away or whose place changed meanwhile would have its answer thrown away.
            // A picture whose model is not there (it is loading, or could not load) is let go; the area stays
            // covered until a later frame cuts it out again. A person whose faces told already is not judged.
            val told = next.turn == JudgeTurn.Body && memory.answered(next.id, next.area) != null
            if (!told && memory.place(next.area, next.since) != null) again = judge(next)
        } catch (e: Throwable) {
            Log.w(TAG, "Judging failed", e)
        } finally {
            // Back in the queue before it stops being the one judged: in between it would be cut out a second time.
            synchronized(waiting) {
                if (again != null) waiting.addLast(again)
                judging = null
            }
            if (again == null) next.crop.recycle()
            // The capture loop uses this answer now instead of after the whole queue.
            done.incrementAndGet()
        }
        return true
    }

    /**
     * The faces that wait, before the next picture of an explicit check (0.25 s each, up to four in a row): 80 ms a face,
     * and men stayed covered for the whole check (owner's phone, 2026-12-23).
     */
    private fun judgeFaces() {
        repeat(MAX_WAITING) {
            if (synchronized(waiting) { waiting.none { it.turn == JudgeTurn.Face } } || !judgeOne()) return
        }
    }

    /**
     * The face model judges a face cut out for it; CLIP judges the rest (people, and faces cut out for CLIP). A face
     * the face model is unsure of is returned, to wait for CLIP: it stays covered until then, so it is not opened
     * on the first answer and covered again on the second. Without CLIP (still loading, or never) the first answer counts.
     */
    private fun judge(w: Waiting): Waiting? {
        val t0 = SystemClock.elapsedRealtime()
        if (w.forFace) {
            val first = w.first ?: (faceModel ?: return null).judge(w.crop)
            val c = clip
            if (w.first == null && c != null && PeopleJudge.unsure(first.female, first.child)) return w.again(first)
            // CLIP failing here must not leave the face without any answer.
            val second = if (w.first == null || c == null) null else runCatching { c.faceAgain(w.crop) }.getOrNull()
            val female = if (second == null) first.female else PeopleJudge.secondLook(first.female, second)
            memory.store(w.area, female, first.child, SystemClock.elapsedRealtime(), w.since, w.look, w.id)
            logJudged(w, SystemClock.elapsedRealtime() - t0, female)
            return null
        }
        val c = clip ?: return null
        val emb = c.embed(w.crop)
        val body = w.area.kind == com.ruwano.launcher.core.CoverKind.Person
        val female = c.text.femaleFrom(emb, body)
        memory.store(w.area, female, c.text.childFrom(emb), SystemClock.elapsedRealtime(), w.since, w.look, w.id)
        logJudged(w, SystemClock.elapsedRealtime() - t0, female)
        return null
    }

    /** Faces are cut out for [FaceJudgeModel] while it is wanted and has not failed to load. */
    private fun faceWanted(): Boolean = clipWanted && !faceFailed && faceFileThere

    /** Diagnostics only (see ScreenCoverService): how long the model took and how long the picture waited; numbers only. */
    private fun logJudged(w: Waiting, ms: Long, female: Float) {
        if (!debuggable && !Log.isLoggable("RuwanoCover", Log.DEBUG)) return
        val waited = SystemClock.elapsedRealtime() - w.cutAt
        val left = synchronized(waiting) { waiting.size }
        val model = w.turn.name
        Log.i("RuwanoCover", "judged kind=${w.area.kind} model=$model ms=$ms sinceCutMs=$waited female=%.2f left=$left".format(female))
    }

    private fun isNow(w: Waiting, a: CoverArea): Boolean = memory.place(w.area, w.since)?.let { sameArea(it, a) } == true

    private fun clearWaiting() {
        val gone = synchronized(waiting) { waiting.toList().also { waiting.clear() } }
        gone.forEach { it.crop.recycle() }
    }

    /**
     * Starts the explicit-picture check of [areas] (the whole screen, people) when none is running.
     * @return true when it was started.
     */
    fun checkAdult(frame: Bitmap, areas: List<CoverArea>, level: JudgeLevel): Boolean {
        if (adultModel == null) return false
        if (areas.isEmpty() || !adultBusy.compareAndSet(false, true)) return false
        lastAdultCheck = SystemClock.elapsedRealtime()
        val crops = areas.mapNotNull { a -> crop(frame, a, AdultModel.SIZE, cover = false)?.let { a to it } }
        if (crops.isEmpty()) {
            adultBusy.set(false)
            return false
        }
        val posted = handler.post {
            try {
                // Read again on the judge thread, which loads and closes the models: a change of choices posted
                // before this may have closed the model the capture loop saw, and a closed interpreter must not run.
                val m = adultModel ?: return@post
                val found = crops.filter { (a, b) ->
                    judgeFaces()
                    val p = m.classify(b)
                    // Debug builds only: the five scores and the size of the area, never the picture.
                    if (debuggable || Log.isLoggable("RuwanoCover", Log.DEBUG)) {
                        Log.i("RuwanoCover", "explicit area=%.2f scores=%s".format(a.area, p.joinToString { "%.2f".format(it) }))
                    }
                    AdultRule.adult(p, level)
                }.map { it.first }
                val at = SystemClock.elapsedRealtime()
                synchronized(adultSeen) { found.forEach { adultSeen += it to at } }
            } catch (e: Throwable) {
                Log.w(TAG, "Explicit check failed", e)
            } finally {
                crops.forEach { it.second.recycle() }
                adultBusy.set(false)
                done.incrementAndGet()
            }
        }
        // The judge thread already ended (the cover is stopping): the pictures are let go now and no check runs.
        if (!posted) {
            crops.forEach { it.second.recycle() }
            adultBusy.set(false)
            return false
        }
        return true
    }

    fun close() {
        handler.post {
            clearWaiting()
            clip?.close()
            faceModel?.close()
            adultModel?.close()
            clip = null
            faceModel = null
            adultModel = null
            thread.quitSafely()
        }
    }

    companion object {
        /** The whole screen, as an area. */
        val WHOLE = CoverArea(0f, 0f, 1f, 1f, 1f, com.ruwano.launcher.core.CoverKind.Person)
        private const val ADULT_EVERY_MS = 700L

        /** Pictures waiting for CLIP at most; at 0.4 s each that is about three seconds of work. */
        private const val MAX_WAITING = 12
        private const val ADULT_KEEP_MS = 4000L
        private const val TAG = "Ruwano"
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private const val SAME_AREA = 0.5f

        private fun sameArea(a: CoverArea, b: CoverArea) = com.ruwano.launcher.core.CoverRules.same(a, b, SAME_AREA)

        /**
         * A [size] x [size] picture of [a] (fractions of [frame]). With [cover] the short side fills the square and
         * the middle is kept (as CLIP's preparation does); without it the whole area is squeezed in.
         */
        private fun crop(frame: Bitmap, a: CoverArea, size: Int, cover: Boolean): Bitmap? {
            if (frame.isRecycled) return null
            val l = (a.left * frame.width).roundToInt().coerceIn(0, frame.width - 1)
            val t = (a.top * frame.height).roundToInt().coerceIn(0, frame.height - 1)
            val r = (a.right * frame.width).roundToInt().coerceIn(l + 1, frame.width)
            val b = (a.bottom * frame.height).roundToInt().coerceIn(t + 1, frame.height)
            var src = Rect(l, t, r, b)
            if (cover) {
                val side = min(src.width(), src.height())
                val cx = src.centerX()
                val cy = src.centerY()
                src = Rect(max(0, cx - side / 2), max(0, cy - side / 2), 0, 0).let { s -> Rect(s.left, s.top, s.left + side, s.top + side) }
            }
            if (src.width() < 2 || src.height() < 2) return null
            return try {
                val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                Canvas(out).drawBitmap(frame, src, Rect(0, 0, size, size), paint)
                out
            } catch (expected: RuntimeException) {
                // Out of memory for one small picture, or a frame recycled meanwhile: this area waits for the next frame.
                null
            }
        }

        /**
         * A [size] x [size] picture of the face [a] (fractions of [frame]) for [FaceJudgeModel]: a square around the
         * face box, as wide as its longer side widened by [margin] of itself each side. Where the square reaches past
         * the frame the picture is black, as the model was shown faces at a screen's edge.
         */
        fun faceCrop(frame: Bitmap, a: CoverArea, size: Int, margin: Float): Bitmap? {
            if (frame.isRecycled) return null
            val fw = frame.width.toFloat()
            val fh = frame.height.toFloat()
            val side = max(a.width * fw, a.height * fh) * (1 + 2 * margin)
            if (side < 4f) return null
            val left = (a.left + a.right) / 2 * fw - side / 2
            val top = (a.top + a.bottom) / 2 * fh - side / 2
            val il = max(0f, left)
            val it = max(0f, top)
            val ir = min(fw, left + side)
            val ib = min(fh, top + side)
            if (ir - il < 2f || ib - it < 2f) return null
            val k = size / side
            val x0 = il.roundToInt()
            val y0 = it.roundToInt()
            val from = Rect(x0, y0, ir.roundToInt().coerceAtLeast(x0 + 1), ib.roundToInt().coerceAtLeast(y0 + 1))
            val to = android.graphics.RectF((il - left) * k, (it - top) * k, (ir - left) * k, (ib - top) * k)
            return try {
                val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                Canvas(out).apply {
                    drawColor(android.graphics.Color.BLACK)
                    drawBitmap(frame, from, to, paint)
                }
                out
            } catch (expected: RuntimeException) {
                null
            }
        }
    }
}

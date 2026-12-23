package com.ruwano.launcher.data.screen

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
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverKind
import com.ruwano.launcher.core.JudgeLevel
import com.ruwano.launcher.core.JudgeMemory
import com.ruwano.launcher.core.JudgeTurn
import com.ruwano.launcher.core.PeopleJudge
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.tensorflow.lite.Interpreter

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
 * Runs the judges ([JudgeModel]) and the explicit-image model on their own thread, so the capture loop never waits for
 * them. The loop hands over small crops and reads the answers from [memory] and [adultCovers] on later frames.
 *
 * Faces and people are cut out on the frame that shows them, the moment they are found ([offer]), and wait in
 * a queue. Before, they were cut out when the model was free, from the newest frame: by then Ruwano had covered
 * them, so the model was shown the cover (a blur or a plain colour) and its answer about it uncovered women or
 * kept men covered.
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
        val cutAt: Long = SystemClock.elapsedRealtime(),
        /** The face model's answer, when it was unsure and the larger model is asked about the same picture. */
        val first: JudgeModel.Answer? = null,
    ) {
        val isFace: Boolean get() = area.kind == CoverKind.Face
        val turn: JudgeTurn get() = if (!isFace) JudgeTurn.Body else if (first == null) JudgeTurn.Face else JudgeTurn.FaceAgain

        fun again(answer: JudgeModel.Answer) = Waiting(id, area, crop, look, since, cutAt, answer)
    }

    /** Cut out, not judged yet, oldest first. Guarded by itself. */
    private val waiting = ArrayDeque<Waiting>()

    /** The last number given to a picture; the first is 1. Capture thread only. */
    private var pictures = PeopleJudge.NO_PICTURE

    /** The picture being judged now, if any. */
    @Volatile private var judging: Waiting? = null
    private val adultBusy = AtomicBoolean(false)
    private val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Judges people without a face, and the faces [faceModel] is unsure of (170 ms on the owner's phone). */
    @Volatile private var peopleModel: JudgeModel? = null

    /** Judges every face first (80 ms). */
    @Volatile private var faceModel: JudgeModel? = null

    @Volatile private var faceFailed = !JudgeModel.available(context, JudgeModel.FACE)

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

    @Volatile private var judgeWanted = false

    @Volatile private var adultWanted = false

    // Set on the judge thread, read by the capture loop too. A model that failed to load is not tried again.
    // On Android's low-memory phones the model for people is not tried at all: it is the largest, and loading it there
    // could end the process that also runs the home screen and the filter (council review, 2026-12-13). The face
    // judge stands in, or everyone is covered.
    @Volatile private var peopleFailed = runCatching {
        context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
    }.getOrDefault(false)
    private var adultFailed = false

    /** A judge is wanted and can be loaded: faces cut out now will be judged (once it has loaded, if it is loading). */
    val canJudge: Boolean get() = judgeWanted && !(peopleFailed && faceFailed)

    /**
     * Says which models the person's choices need now: the judges ([judge]) for the women / men choice only, the
     * explicit-picture model only while that switch is on. A model is loaded when it becomes needed and let go when
     * it no longer is.
     * Called on every pass of the capture loop; does nothing when nothing changed.
     */
    fun want(judge: Boolean, adult: Boolean) {
        if (judge == judgeWanted && adult == adultWanted) return
        judgeWanted = judge
        adultWanted = adult
        handler.post { loadOrFree() }
    }

    /** The face judge is loaded while the women / men choice needs it, and let go when it does not. */
    private fun loadOrFreeFaceModel() {
        if (judgeWanted && faceModel == null && !faceFailed) {
            faceModel = try {
                JudgeModel(context, JudgeModel.FACE)
            } catch (e: Throwable) {
                Log.e(TAG, "Face judge failed to load", e)
                faceFailed = true
                null
            }
            if (faceModel != null) handler.post(judgeNext)
        } else if (!judgeWanted) {
            faceModel?.close()
            faceModel = null
        }
    }

    private fun loadOrFree() {
        loadOrFreeFaceModel()
        if (judgeWanted && peopleModel == null && !peopleFailed) {
            peopleModel = try {
                JudgeModel(context, JudgeModel.PEOPLE)
            } catch (e: Throwable) {
                Log.e(TAG, "People judge failed to load", e)
                peopleFailed = true
                null
            }
            // What was cut out while it loaded is judged now, or let go when it cannot load.
            if (peopleModel != null) handler.post(judgeNext) else if (faceModel == null) clearWaiting()
        } else if (!judgeWanted) {
            peopleModel?.close()
            peopleModel = null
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

    /** False while the judges load, and for good when none can be loaded on this phone: the caller then covers everyone. */
    val ready: Boolean get() = peopleModel != null || faceModel != null

    /**
     * Cuts [areas] out of [frame] now, while it shows them, and queues them to be judged in this order, each with its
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
            val isFace = a.kind == CoverKind.Face
            // No model for people and none coming: a person cut out would be dropped unjudged and asked again every
            // tick, which kept the loop from resting at 8 a second (council review, 2026-12-15).
            if (!isFace && peopleModel == null && peopleFailed) continue
            val crop = (
                if (isFace) faceCrop(frame, a, JudgeModel.CUT, PeopleJudge.FACE_MARGIN) else crop(frame, a, JudgeModel.CUT)
                ) ?: continue
            numbers[a] = ++pictures
            val dropped = synchronized(waiting) {
                waiting.addLast(Waiting(pictures, a, crop, looks.getOrNull(k), since))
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
        val (people, rest) = numbers.keys.partition { it.kind == CoverKind.Person }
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
        if (peopleModel == null && faceModel == null) return false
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
     * The small model judges a face, the larger one a person. A face the small one is unsure of is returned, to wait for
     * the larger: it stays covered until then, so it is not opened on the first answer and covered again on the second.
     * With only one of the two there, that one's answer counts.
     */
    private fun judge(w: Waiting): Waiting? {
        val t0 = SystemClock.elapsedRealtime()
        val large = peopleModel
        val first = w.first ?: if (w.isFace) faceModel?.judge(w.crop) else null
        if (first != null && w.first == null && large != null && PeopleJudge.unsure(first.female, first.child)) return w.again(first)
        // The larger model failing here must not leave a face without any answer.
        val second = if (first != null && w.first == null) null else runCatching { large?.judge(w.crop) }.getOrNull()
        val female = if (first != null && second != null) PeopleJudge.secondLook(first.female, second.female) else (first ?: second ?: return null).female
        memory.store(w.area, female, (first ?: second)?.child, SystemClock.elapsedRealtime(), w.since, w.look, w.id)
        logJudged(w, SystemClock.elapsedRealtime() - t0, female)
        return null
    }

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
        val crops = areas.mapNotNull { a -> crop(frame, a, AdultModel.SIZE)?.let { a to it } }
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
            peopleModel?.close()
            faceModel?.close()
            adultModel?.close()
            peopleModel = null
            faceModel = null
            adultModel = null
            thread.quitSafely()
        }
    }

    companion object {
        /** The whole screen, as an area. */
        val WHOLE = CoverArea(0f, 0f, 1f, 1f, 1f, CoverKind.Person)
        private const val ADULT_EVERY_MS = 700L

        /** Pictures waiting to be judged at most; at 0.18 s for a person that is about two seconds of work. */
        private const val MAX_WAITING = 12
        private const val ADULT_KEEP_MS = 4000L
        private const val TAG = "Ruwano"
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private const val SAME_AREA = 0.5f

        private fun sameArea(a: CoverArea, b: CoverArea) = com.ruwano.launcher.core.CoverRules.same(a, b, SAME_AREA)

        /** A [size] x [size] picture of [a] (fractions of [frame]), all of it, squeezed into the square. */
        private fun crop(frame: Bitmap, a: CoverArea, size: Int): Bitmap? {
            if (frame.isRecycled) return null
            val l = (a.left * frame.width).roundToInt().coerceIn(0, frame.width - 1)
            val t = (a.top * frame.height).roundToInt().coerceIn(0, frame.height - 1)
            val r = (a.right * frame.width).roundToInt().coerceIn(l + 1, frame.width)
            val b = (a.bottom * frame.height).roundToInt().coerceIn(t + 1, frame.height)
            val src = Rect(l, t, r, b)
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
         * A [size] x [size] picture of the face [a] (fractions of [frame]) for [JudgeModel]: a square around the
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

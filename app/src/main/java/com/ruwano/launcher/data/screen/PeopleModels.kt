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
import android.util.Log
import com.ruwano.launcher.core.AdultRule
import com.ruwano.launcher.core.ClipInput
import com.ruwano.launcher.core.ClipText
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.JudgeLevel
import com.ruwano.launcher.core.JudgeMemory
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

/** CLIP ViT-B/32 (OpenAI, MIT; 4-bit ONNX build by Xenova), the same file Ruwano for Windows uses. */
class ClipModel(context: Context) {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    val text: ClipText

    init {
        // Mapped straight from the APK (the file is stored uncompressed): the 64 MB model never sits in the
        // app's own memory, which a phone with little RAM could not spare.
        val model = context.assets.openFd(MODEL).use { fd ->
            FileInputStream(fd.fileDescriptor).use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
        }
        session = env.createSession(
            model,
            OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(THREADS)
                // Without these, ONNX Runtime keeps the largest amount of working memory it ever needed for
                // good. With them it gives the memory back after each run; the answers are the same.
                setCPUArenaAllocator(false)
                setMemoryPatternOptimization(false)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            },
        )
        text = checkNotNull(ClipText.parse(context.assets.open(TEXT).bufferedReader().use { it.readText() })) {
            "clip_text.txt is not usable"
        }
    }

    /** Image embeddings for up to [MAX_BATCH] 224 x 224 crops. */
    fun embed(crops: List<Bitmap>): List<FloatArray> {
        val s = ClipInput.SIZE
        val data = FloatArray(crops.size * 3 * s * s)
        val px = IntArray(s * s)
        crops.forEachIndexed { i, b ->
            b.getPixels(px, 0, s, 0, 0, s, s)
            ClipInput.normalize(px, data, i)
        }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(crops.size.toLong(), 3, s.toLong(), s.toLong())).use { input ->
            session.run(mapOf("pixel_values" to input)).use { r ->
                val out = r.get("image_embeds").orElse(r.get(0)) as OnnxTensor
                val v = out.floatBuffer
                val n = v.remaining() / crops.size
                return List(crops.size) { i -> FloatArray(n) { j -> v.get(i * n + j) } }
            }
        }
    }

    fun close() {
        runCatching { session.close() }
    }

    companion object {
        const val MODEL = "models/clip_vision_q4.onnx"
        const val TEXT = "models/clip_text.txt"
        const val MAX_BATCH = 4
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
 * hands over small crops (224 x 224) and reads the answers from [memory] and [adultAreas] on later frames.
 */
class PeopleJudgeWorker(private val context: Context) {
    val memory = JudgeMemory()
    private val thread = HandlerThread("ruwano-judge").apply { start() }
    private val handler = Handler(thread.looper)
    private val busy = AtomicBoolean(false)
    private val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0

    @Volatile private var clip: ClipModel? = null

    @Volatile private var adultModel: AdultModel? = null

    /** Explicit areas found, with the time each was last seen. Guarded by itself. */
    private val adultSeen = ArrayList<Pair<CoverArea, Long>>()

    @Volatile private var lastAdultCheck = 0L

    /** Counts finished work (a model loaded, a judging done): the capture loop looks again when it changes. */
    private val done = java.util.concurrent.atomic.AtomicInteger()
    val answers: Int get() = done.get()

    /** True while pictures are being judged. */
    val isBusy: Boolean get() = busy.get()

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

    // The two below belong to the judge thread. A model that failed to load is not tried again.
    private var clipFailed = false
    private var adultFailed = false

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

    private fun loadOrFree() {
        if (clipWanted && clip == null && !clipFailed) {
            clip = try {
                ClipModel(context)
            } catch (e: Throwable) {
                Log.e(TAG, "CLIP failed to load", e)
                clipFailed = true
                null
            }
        } else if (!clipWanted) {
            clip?.close()
            clip = null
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
    val ready: Boolean get() = clip != null

    /**
     * Starts judging when the worker is free; otherwise does nothing (the next frame tries again).
     * @param people areas to judge with CLIP, largest first; [adult] pictures (whole screen, people) to check.
     * @return true when the explicit check of [adult] was started.
     */
    fun submit(frame: Bitmap, people: List<CoverArea>, adult: List<CoverArea>, level: JudgeLevel): Boolean {
        if ((people.isEmpty() && adult.isEmpty()) || !busy.compareAndSet(false, true)) return false
        // Crops are cut here, on the capture thread, while the frame is still alive.
        val peopleCrops = people.take(ClipModel.MAX_BATCH).mapNotNull { a ->
            crop(frame, PeopleJudge.region(a), ClipInput.SIZE, cover = true)?.let { a to it }
        }
        if (adult.isNotEmpty()) lastAdultCheck = System.currentTimeMillis()
        val adultCrops = if (adultModel != null) adult.mapNotNull { a -> crop(frame, a, AdultModel.SIZE, cover = false)?.let { a to it } } else emptyList()
        if (peopleCrops.isEmpty() && adultCrops.isEmpty()) {
            busy.set(false)
            return false
        }
        handler.post {
            try {
                val now = System.currentTimeMillis()
                val c = clip
                if (c != null && peopleCrops.isNotEmpty()) {
                    val emb = c.embed(peopleCrops.map { it.second })
                    peopleCrops.forEachIndexed { i, (a, _) ->
                        val body = a.kind == com.ruwano.launcher.core.CoverKind.Person
                        memory.store(a, c.text.femaleFrom(emb[i], body), c.text.childFrom(emb[i]), now)
                    }
                }
                val m = adultModel
                if (m != null && adultCrops.isNotEmpty()) {
                    val found = adultCrops.filter { (a, b) ->
                        val p = m.classify(b)
                        // Debug builds only: the five scores and the size of the area, never the picture.
                        if (debuggable || Log.isLoggable("RuwanoCover", Log.DEBUG)) {
                            Log.i("RuwanoCover", "explicit area=%.2f scores=%s".format(a.area, p.joinToString { "%.2f".format(it) }))
                        }
                        AdultRule.adult(p, level)
                    }.map { it.first }
                    val at = System.currentTimeMillis()
                    synchronized(adultSeen) { found.forEach { adultSeen += it to at } }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Judging failed", e)
            } finally {
                (peopleCrops + adultCrops).forEach { it.second.recycle() }
                busy.set(false)
                done.incrementAndGet()
            }
        }
        return adultCrops.isNotEmpty()
    }

    fun close() {
        handler.post {
            clip?.close()
            adultModel?.close()
            clip = null
            adultModel = null
            thread.quitSafely()
        }
    }

    companion object {
        /** The whole screen, as an area. */
        val WHOLE = CoverArea(0f, 0f, 1f, 1f, 1f, com.ruwano.launcher.core.CoverKind.Person)
        private const val ADULT_EVERY_MS = 700L
        private const val ADULT_KEEP_MS = 4000L
        private const val TAG = "Ruwano"
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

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
    }
}

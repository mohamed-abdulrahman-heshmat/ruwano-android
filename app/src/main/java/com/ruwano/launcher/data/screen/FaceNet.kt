package com.ruwano.launcher.data.screen

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.FaceFinder
import java.io.FileInputStream
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import kotlin.math.roundToInt

/**
 * The face detector: YuNet (75 thousand numbers, 0.2 MB, MIT licence, from OpenCV Zoo), run with ONNX Runtime. One
 * look takes a picture of up to 640 x 640 and finds faces of every size in it at once, with about one false face in a
 * hundred pictures, where the model before needed 15-20 looks at pieces of the screen to find the small ones and
 * made a dozen false faces a picture on the way. The geometry and the arithmetic are in [FaceFinder].
 * Used from one thread only (the capture loop).
 */
class FaceNet(context: Context) {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val model = context.assets.openFd(MODEL).use { fd ->
        FileInputStream(fd.fileDescriptor).use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
    }

    /**
     * True while the detector runs on XNNPACK, ONNX Runtime's engine tuned for phone processors (built into the
     * runtime Ruwano already ships, so no new library). The model is plain float numbers, so its answers are the same
     * faces; only how fast they come changes. Where XNNPACK cannot load or fails on a look, the detector goes back to
     * the plain engine for good and the look is done again there: the cover never stops for it.
     */
    private var fast = true
    private var session: OrtSession = runCatching { env.createSession(model, options(fast = true)) }
        .getOrElse { e ->
            Log.w(TAG, "Face detector: XNNPACK could not load, using the plain engine", e)
            fast = false
            env.createSession(model, options(fast = false))
        }

    init {
        Log.i(TAG, if (fast) "Face detector: XNNPACK" else "Face detector: plain engine")
    }

    private fun options(fast: Boolean) = OrtSession.SessionOptions().apply {
        if (fast) {
            // XNNPACK keeps its own pool of THREADS; the session's pool stays at one so the two do not fight for cores.
            setIntraOpNumThreads(1)
            addXnnpack(mapOf("intra_op_num_threads" to THREADS.toString()))
        } else {
            setIntraOpNumThreads(THREADS)
        }
        // Idle pool threads sleep instead of spinning: three models run beside MediaPipe and LiteRT.
        addConfigEntry("session.intra_op.allow_spinning", "0")
        setCPUArenaAllocator(false)
        setMemoryPatternOptimization(false)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }

    /** One run of the detector; a failure on XNNPACK moves to the plain engine and runs again there. */
    private fun <T> runModel(input: OnnxTensor, read: (OrtSession.Result) -> T): T = try {
        session.run(mapOf(session.inputNames.first() to input)).use(read)
    } catch (e: ai.onnxruntime.OrtException) {
        if (!fast) throw e
        Log.w(TAG, "Face detector: XNNPACK failed on a look, using the plain engine", e)
        fast = false
        runCatching { session.close() }
        session = env.createSession(model, options(fast = false))
        session.run(mapOf(session.inputNames.first() to input)).use(read)
    }

    private val data = FloatArray(3 * FaceFinder.INPUT * FaceFinder.INPUT)
    private val px = IntArray(FaceFinder.INPUT * FaceFinder.INPUT)

    /** Faces of [frame] found in [region] of it, as areas of the whole frame. */
    fun find(frame: Bitmap, region: FaceFinder.Region): List<CoverArea> {
        if (frame.isRecycled) return emptyList()
        val w = region.w.coerceAtMost(frame.width - region.x)
        val h = region.h.coerceAtMost(frame.height - region.y)
        if (w < 2 || h < 2) return emptyList()
        val sw = (w * region.scale).roundToInt().coerceIn(1, FaceFinder.INPUT)
        val sh = (h * region.scale).roundToInt().coerceIn(1, FaceFinder.INPUT)
        // The detector costs as much as the pixels it is given: a narrow look gets a narrow picture, padded only to
        // the next multiple of 32.
        val padW = FaceFinder.padded(sw)
        val padH = FaceFinder.padded(sh)
        val piece = Bitmap.createBitmap(frame, region.x, region.y, w, h)
        // The piece is freed if scaling fails (short on memory), not left for the collector (council review).
        val scaled = if (sw == w && sh == h) piece else runCatching { Bitmap.createScaledBitmap(piece, sw, sh, true) }.getOrElse { piece.recycle(); throw it }
        if (scaled !== piece) piece.recycle()
        try {
            fill(scaled, sw, sh, padW, padH)
        } finally {
            scaled.recycle()
        }
        val values = FloatBuffer.wrap(data, 0, 3 * padW * padH)
        val boxes = OnnxTensor.createTensor(env, values, longArrayOf(1, 3, padH.toLong(), padW.toLong())).use { input ->
            runModel(input) { r ->
                fun out(from: Int): List<FloatArray> = (from until from + 3).map { i ->
                    val t = r.get(i) as OnnxTensor
                    val b = t.floatBuffer
                    FloatArray(b.remaining()).also { b.get(it) }
                }
                FaceFinder.decode(out(CLS), out(OBJ), out(BBOX), width = padW)
            }
        }
        return FaceFinder.toAreas(boxes, region.copy(w = w, h = h), frame.width, frame.height)
    }

    /** The picture in the detector's order: blue, green, red planes of 0..255, black where the picture ends. */
    private fun fill(b: Bitmap, sw: Int, sh: Int, padW: Int, padH: Int) {
        val plane = padW * padH
        java.util.Arrays.fill(data, 0, 3 * plane, 0f)
        b.getPixels(px, 0, sw, 0, 0, sw, sh)
        for (y in 0 until sh) {
            val row = y * padW
            for (x in 0 until sw) {
                val p = px[y * sw + x]
                val i = row + x
                data[i] = (p and 0xFF).toFloat()
                data[plane + i] = ((p shr 8) and 0xFF).toFloat()
                data[2 * plane + i] = ((p shr 16) and 0xFF).toFloat()
            }
        }
    }

    fun close() {
        runCatching { session.close() }
    }

    companion object {
        const val MODEL = "models/face_detector_yunet.onnx"
        private const val THREADS = 4
        private const val TAG = "Ruwano"

        // The outputs, in the order the file lists them: three class, three object, three box, three landmark grids.
        private const val CLS = 0
        private const val OBJ = 3
        private const val BBOX = 6

        fun available(context: Context): Boolean = runCatching { context.assets.openFd(MODEL).close() }.isSuccess
    }
}

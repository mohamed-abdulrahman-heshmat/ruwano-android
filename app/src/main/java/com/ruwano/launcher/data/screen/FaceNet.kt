package com.ruwano.launcher.data.screen

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.FaceFinder
import java.io.FileInputStream
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import kotlin.math.roundToInt

/**
 * The face detector: YuNet (75 thousand numbers, 0.2 MB, MIT licence, from OpenCV Zoo), run with ONNX Runtime. One
 * look takes a 640 x 640 picture and finds faces of every size in it at once, with about one false face in a
 * hundred pictures, where the model before needed 15-20 looks at pieces of the screen to find the small ones and
 * made a dozen false faces a picture on the way. The geometry and the arithmetic are in [FaceFinder].
 * Used from one thread only (the capture loop).
 */
class FaceNet(context: Context) {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val model = context.assets.openFd(MODEL).use { fd ->
            FileInputStream(fd.fileDescriptor).use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
        }
        session = env.createSession(
            model,
            OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(THREADS)
                setCPUArenaAllocator(false)
                setMemoryPatternOptimization(false)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            },
        )
    }

    private val plane = FaceFinder.INPUT * FaceFinder.INPUT
    private val data = FloatArray(3 * plane)
    private val px = IntArray(plane)

    /** Faces of [frame] found in [region] of it, as areas of the whole frame. */
    fun find(frame: Bitmap, region: FaceFinder.Region): List<CoverArea> {
        if (frame.isRecycled) return emptyList()
        val w = region.w.coerceAtMost(frame.width - region.x)
        val h = region.h.coerceAtMost(frame.height - region.y)
        if (w < 2 || h < 2) return emptyList()
        val sw = (w * region.scale).roundToInt().coerceIn(1, FaceFinder.INPUT)
        val sh = (h * region.scale).roundToInt().coerceIn(1, FaceFinder.INPUT)
        val piece = Bitmap.createBitmap(frame, region.x, region.y, w, h)
        val scaled = if (sw == w && sh == h) piece else Bitmap.createScaledBitmap(piece, sw, sh, true)
        if (scaled !== piece) piece.recycle()
        try {
            fill(scaled, sw, sh)
        } finally {
            scaled.recycle()
        }
        val side = FaceFinder.INPUT.toLong()
        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, side, side)).use { input ->
            session.run(mapOf(session.inputNames.first() to input)).use { r ->
                fun out(from: Int): List<FloatArray> = (from until from + 3).map { i ->
                    val t = r.get(i) as OnnxTensor
                    val b = t.floatBuffer
                    FloatArray(b.remaining()).also { b.get(it) }
                }
                val boxes = FaceFinder.decode(out(CLS), out(OBJ), out(BBOX))
                return FaceFinder.toAreas(boxes, region.copy(w = w, h = h), frame.width, frame.height)
            }
        }
    }

    /** The picture in the detector's order: blue, green, red planes of 0..255, black where the picture ends. */
    private fun fill(b: Bitmap, sw: Int, sh: Int) {
        java.util.Arrays.fill(data, 0f)
        b.getPixels(px, 0, sw, 0, 0, sw, sh)
        val side = FaceFinder.INPUT
        for (y in 0 until sh) {
            val row = y * side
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

        // The outputs, in the order the file lists them: three class, three object, three box, three landmark grids.
        private const val CLS = 0
        private const val OBJ = 3
        private const val BBOX = 6

        fun available(context: Context): Boolean = runCatching { context.assets.openFd(MODEL).close() }.isSuccess
    }
}

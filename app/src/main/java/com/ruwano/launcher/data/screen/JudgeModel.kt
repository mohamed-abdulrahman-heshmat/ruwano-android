package com.ruwano.launcher.data.screen

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.Bitmap
import java.io.FileInputStream
import java.nio.FloatBuffer
import java.nio.channels.FileChannel

/**
 * Says of one picture how likely it shows a woman, and how likely a child. Two networks answer the same way, both
 * trained by tools/face-judge on pictures shown the way a screen shows them: small, soft, and on whatever the page has
 * around them.
 *  - [FACE]: small and quick (80 ms a face on the owner's phone); judges every face first.
 *  - [PEOPLE]: larger (170 ms), and right more often; judges whole people, and the faces [FACE] is unsure of.
 * Used from the judge thread only.
 */
class JudgeModel(context: Context, file: String) {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val model = context.assets.openFd(file).use { fd ->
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
    }

    /** The side of the square picture this network takes, as its file says. */
    private val side = (session.inputInfo.values.first().info as TensorInfo).shape.last().toInt()
    private val px = IntArray(side * side)
    private val data = FloatArray(3 * side * side)

    /** The answer for one picture: the chance it is a woman, and the chance it is a child. */
    class Answer(val female: Float, val child: Float)

    /** [picture] is a square, cut at [CUT] or any other side; it is made this network's own size here. */
    fun judge(picture: Bitmap): Answer {
        val own = if (picture.width == side && picture.height == side) picture else Bitmap.createScaledBitmap(picture, side, side, true)
        own.getPixels(px, 0, side, 0, 0, side, side)
        if (own !== picture) own.recycle()
        val n = side * side
        for (i in 0 until n) {
            val p = px[i]
            data[i] = ((p shr 16) and 0xFF) / 255f
            data[n + i] = ((p shr 8) and 0xFF) / 255f
            data[2 * n + i] = (p and 0xFF) / 255f
        }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, side.toLong(), side.toLong())).use { input ->
            session.run(mapOf(session.inputNames.first() to input)).use { r ->
                val b = (r.get(0) as OnnxTensor).floatBuffer
                val out = FloatArray(b.remaining()).also { b.get(it) }
                // One number for woman, then nine for the age groups of FairFace; a child is under ten.
                return Answer(out[0], (out[1] + out[2]).coerceIn(0f, 1f))
            }
        }
    }

    fun close() {
        runCatching { session.close() }
    }

    companion object {
        const val FACE = "models/face_judge.onnx"
        const val PEOPLE = "models/people_judge.onnx"

        /** The side pictures are cut at: the larger of the two networks' own, so one cut serves both. */
        const val CUT = 224
        private const val THREADS = 4

        fun available(context: Context, file: String): Boolean = runCatching { context.assets.openFd(file).close() }.isSuccess
    }
}

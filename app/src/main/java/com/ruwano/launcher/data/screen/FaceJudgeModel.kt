package com.ruwano.launcher.data.screen

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import java.io.FileInputStream
import java.nio.FloatBuffer
import java.nio.channels.FileChannel

/**
 * Tells a woman's face from a man's, and a child's from an adult's: a small convolutional network (MobileNetV3, 17 MB)
 * trained on FairFace (CC BY 4.0, 87 thousand faces balanced over seven groups of people) and shown faces the way
 * a screen shows them: small, soft, on whatever the page has around them, cut out with different margins. On the
 * owner's phone it takes 70 ms a face where the CLIP model before took 360 ms; it is also a little better on small
 * faces, which are most of what a screen shows (see CHANGELOG). People without a face still go to CLIP.
 * Used from the judge thread only.
 */
class FaceJudgeModel(context: Context) {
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
                // Idle pool threads sleep instead of spinning: three models run beside MediaPipe and LiteRT.
                addConfigEntry("session.intra_op.allow_spinning", "0")
                setCPUArenaAllocator(false)
                setMemoryPatternOptimization(false)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            },
        )
    }

    private val px = IntArray(SIZE * SIZE)
    private val data = FloatArray(3 * SIZE * SIZE)

    /** The answer for one [SIZE] x [SIZE] face picture: the chance it is a woman, and the chance it is a child. */
    class Answer(val female: Float, val child: Float)

    fun judge(face: Bitmap): Answer {
        face.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val n = SIZE * SIZE
        for (i in 0 until n) {
            val p = px[i]
            data[i] = ((p shr 16) and 0xFF) / 255f
            data[n + i] = ((p shr 8) and 0xFF) / 255f
            data[2 * n + i] = (p and 0xFF) / 255f
        }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())).use { input ->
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
        const val MODEL = "models/face_judge.onnx"
        const val SIZE = 128

        /**
         * How far the picture reaches past the detector's face box on each side, in lengths of its longer side. The
         * detector's box already takes in the hair and the chin: it is as tall as a whole FairFace picture (measured on
         * pasted portraits and on real photos alike). With 0.3 more around it the face came out smaller than any the
         * network was trained on: right for 90 of 100 faces on test pages, and for 93 with this (1,467 faces, 2026-12-23).
         */
        const val MARGIN = 0.05f
        private const val THREADS = 4

        fun available(context: Context): Boolean = runCatching { context.assets.openFd(MODEL).close() }.isSuccess
    }
}

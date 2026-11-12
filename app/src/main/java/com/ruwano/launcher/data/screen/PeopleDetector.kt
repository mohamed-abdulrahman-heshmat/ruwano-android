package com.ruwano.launcher.data.screen

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverKind
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverWho

/**
 * Google's open on-device models (MediaPipe, Apache 2.0): BlazeFace for faces, EfficientDet-Lite0 for whole
 * people. Everything runs on the phone; no picture leaves it or is kept.
 */
class PeopleDetector(private val context: Context) {
    private var faces: FaceDetector? = null
    private var people: ObjectDetector? = null

    private fun faces(): FaceDetector? = faces ?: runCatching {
        FaceDetector.createFromOptions(
            context,
            FaceDetector.FaceDetectorOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/face_detector.tflite").build())
                .setRunningMode(RunningMode.IMAGE)
                .setMinDetectionConfidence(FLOOR)
                .setMinSuppressionThreshold(CoverRules.OVERLAP)
                .build(),
        )
    }.onFailure { Log.e(TAG, "Face model failed to load", it) }.getOrNull().also { faces = it }

    private fun people(): ObjectDetector? = people ?: runCatching {
        ObjectDetector.createFromOptions(
            context,
            ObjectDetector.ObjectDetectorOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/person_detector.tflite").build())
                .setRunningMode(RunningMode.IMAGE)
                .setMaxResults(CoverRules.MAX_AREAS)
                .setScoreThreshold(FLOOR)
                .setCategoryAllowlist(listOf("person"))
                .build(),
        )
    }.onFailure { Log.e(TAG, "Person model failed to load", it) }.getOrNull().also { people = it }

    /** Called from one thread only (the capture loop). */
    fun find(bitmap: Bitmap, who: CoverWho = CoverWho.Both): List<CoverArea> {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        if (w < 8 || h < 8) return emptyList()
        val image = BitmapImageBuilder(bitmap).build()
        val out = ArrayList<CoverArea>()
        if (who != CoverWho.People) {
            runCatching { faces()?.detect(image) }.getOrNull()?.detections()?.forEach { d ->
            val b = d.boundingBox()
            out += CoverArea(b.left / w, b.top / h, b.right / w, b.bottom / h, d.categories().maxOfOrNull { it.score() } ?: 0f, CoverKind.Face)
        }
        }
        if (who != CoverWho.Faces) {
            runCatching { people()?.detect(image) }.getOrNull()?.detections()?.forEach { d ->
            val b = d.boundingBox()
            out += CoverArea(b.left / w, b.top / h, b.right / w, b.bottom / h, d.categories().maxOfOrNull { it.score() } ?: 0f, CoverKind.Person)
        }
        }
        return out.map {
            it.copy(left = it.left.coerceIn(0f, 1f), top = it.top.coerceIn(0f, 1f), right = it.right.coerceIn(0f, 1f), bottom = it.bottom.coerceIn(0f, 1f))
        }
    }

    fun close() {
        faces?.close(); faces = null
        people?.close(); people = null
    }

    private companion object {
        const val TAG = "Ruwano"
        const val FLOOR = 0.2f
    }
}

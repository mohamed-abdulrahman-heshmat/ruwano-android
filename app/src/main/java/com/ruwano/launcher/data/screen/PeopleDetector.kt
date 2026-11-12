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
import com.ruwano.launcher.core.CoverTiles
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

    private var frameNo = 0

    /** How many calls of [find] it takes until every piece of a [w] x [h] screen was looked at. */
    fun turns(w: Int, h: Int): Int = maxOf(SMALL_TURNS, CoverTiles.large(w, h).size)

    /**
     * Called from one thread only (the capture loop).
     *
     * The face model sees every picture squeezed to 128 x 128 and the person model to 320 x 320, so on a whole
     * tall screen a face in a feed is a dozen pixels and is missed. The screen is therefore also looked at in
     * pieces ([CoverTiles]): large squares on every frame, the small ones by turns, and one large square per
     * frame for people. Boxes come back in fractions of the whole picture; [CoverRules.keep] merges repeats.
     */
    fun find(bitmap: Bitmap, who: CoverWho = CoverWho.Both): List<CoverArea> {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return emptyList()
        val n = frameNo++
        val out = ArrayList<CoverArea>()
        val large = CoverTiles.large(w, h)
        val small = CoverTiles.small(w, h)
        if (who != CoverWho.People) {
            detect(bitmap, null, CoverKind.Face, out)
            large.forEach { detect(bitmap, it, CoverKind.Face, out) }
            small.filterIndexed { i, _ -> i % SMALL_TURNS == n % SMALL_TURNS }.forEach { detect(bitmap, it, CoverKind.Face, out) }
        }
        if (who != CoverWho.Faces) {
            detect(bitmap, null, CoverKind.Person, out)
            if (large.size > 1) detect(bitmap, large[n % large.size], CoverKind.Person, out)
        }
        return out
    }

    /** Runs one model on [tile] of [frame] (the whole frame when null) and adds what it finds, in frame fractions. */
    private fun detect(frame: Bitmap, tile: CoverTiles.Tile?, kind: CoverKind, out: MutableList<CoverArea>) {
        val piece = if (tile == null) frame else runCatching { Bitmap.createBitmap(frame, tile.x, tile.y, tile.size, tile.size) }.getOrNull() ?: return
        try {
            val image = BitmapImageBuilder(piece).build()
            val found = runCatching {
                if (kind == CoverKind.Face) faces()?.detect(image)?.detections() else people()?.detect(image)?.detections()
            }.getOrNull().orEmpty()
            val ox = tile?.x ?: 0
            val oy = tile?.y ?: 0
            val fw = frame.width.toFloat()
            val fh = frame.height.toFloat()
            for (d in found) {
                val b = d.boundingBox()
                out += CoverArea(
                    ((b.left + ox) / fw).coerceIn(0f, 1f), ((b.top + oy) / fh).coerceIn(0f, 1f),
                    ((b.right + ox) / fw).coerceIn(0f, 1f), ((b.bottom + oy) / fh).coerceIn(0f, 1f),
                    d.categories().maxOfOrNull { it.score() } ?: 0f, kind,
                )
            }
        } finally {
            if (piece !== frame) piece.recycle()
        }
    }

    fun close() {
        faces?.close(); faces = null
        people?.close(); people = null
    }

    private companion object {
        const val TAG = "Ruwano"
        const val FLOOR = 0.2f

        /** The small squares are spread over this many frames. */
        const val SMALL_TURNS = 2
    }
}

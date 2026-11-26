package com.ruwano.launcher.data.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverGender
import com.ruwano.launcher.core.CoverKind
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverSettings
import com.ruwano.launcher.core.CoverStyle
import com.ruwano.launcher.core.FaceFinder
import com.ruwano.launcher.core.PeopleJudge
import com.ruwano.launcher.data.screen.FaceJudgeModel
import com.ruwano.launcher.data.screen.FaceNet
import com.ruwano.launcher.data.screen.PeopleJudgeWorker
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * The cover that lives inside the picture. The safe browser asks for every image of a page itself, and this puts the
 * cover on the faces of the picture before the page ever gets it: nothing is drawn over the screen, so nothing slides,
 * trails or shows in the wrong place while the page scrolls, and a picture that comes back is covered again because
 * it comes back covered. The same face finder and judge as the screen cover ([FaceNet], [FaceJudgeModel]).
 *
 * A picture that cannot be judged (a model that did not load, a failure) is covered whole, never let through.
 * Pictures too small to hold a face (icons, buttons) and pictures with nothing to cover pass untouched. Pictures stay
 * in memory; none is saved or sent anywhere.
 */
class ImageFilter(private val context: Context) {
    /** What to give the page: the picture's [bytes] as [mime]. */
    class Result(val bytes: ByteArray, val mime: String)

    // The models are used from one thread at a time: several pictures can be fetched at once, one is judged at once.
    private val lock = Any()
    private var net: FaceNet? = null
    private var judge: FaceJudgeModel? = null
    private var modelsFailed = false

    /** The picture [bytes] with its covers, or null when the picture can go through as it is. */
    fun filter(bytes: ByteArray, settings: CoverSettings): Result? {
        val bitmap = decode(bytes) ?: return null
        try {
            if (max(bitmap.width, bitmap.height) < MIN_SIDE) return null
            val faces = synchronized(lock) { judged(bitmap, settings) }
            if (faces == null) {
                cover(bitmap, CoverArea(0f, 0f, 1f, 1f, 1f, CoverKind.Face), settings)
                return encode(bitmap)
            }
            if (faces.isEmpty()) return null
            for (f in faces) cover(bitmap, CoverRules.grow(f, GROW), settings)
            return encode(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    /** The faces of [bitmap] to cover, or null when it could not be judged. */
    private fun judged(bitmap: Bitmap, settings: CoverSettings): List<CoverArea>? {
        if (!models()) return null
        val finder = net ?: return null
        val w = bitmap.width
        val found = ArrayList<CoverArea>()
        for (r in regions(w, bitmap.height)) found += runCatching { finder.find(bitmap, r) }.getOrElse { return null }
        val faces = CoverRules.nonMax(found.filter { it.score >= MIN_SCORE }).map { a -> withAnswer(bitmap, a, settings) }
        return PeopleJudge.select(faces, settings.gender, PeopleJudge.levelOf(settings.sensitivity), w)
    }

    /** [a] with the judge's answer about its face; unjudged (so covered) when the judge is missing or fails. */
    private fun withAnswer(bitmap: Bitmap, a: CoverArea, settings: CoverSettings): CoverArea {
        val model = judge
        if (settings.gender == CoverGender.All || model == null) return a
        val crop = PeopleJudgeWorker.faceCrop(bitmap, a, FaceJudgeModel.SIZE, FaceJudgeModel.MARGIN) ?: return a
        return try {
            val answer = model.judge(crop)
            a.copy(female = answer.female, child = answer.child)
        } catch (expected: RuntimeException) {
            a
        } finally {
            crop.recycle()
        }
    }

    private fun models(): Boolean {
        if (net != null) return true
        if (modelsFailed) return false
        return runCatching {
            net = FaceNet(context)
            if (FaceJudgeModel.available(context)) judge = FaceJudgeModel(context)
        }.onFailure { modelsFailed = true }.isSuccess
    }

    /** The detector's looks at a picture: all of it, then pieces at full size where it is larger than the detector's view. */
    private fun regions(w: Int, h: Int): List<FaceFinder.Region> {
        val out = arrayListOf(FaceFinder.whole(w, h))
        if (max(w, h) <= FaceFinder.INPUT) return out
        val step = FaceFinder.INPUT - OVERLAP
        var y = 0
        while (true) {
            var x = 0
            while (true) {
                out += FaceFinder.Region(x, y, min(FaceFinder.INPUT, w - x), min(FaceFinder.INPUT, h - y), 1f)
                if (x + FaceFinder.INPUT >= w) break
                x += step
            }
            if (y + FaceFinder.INPUT >= h) break
            y += step
        }
        return out
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull()
    }

    private fun encode(b: Bitmap): Result {
        val out = ByteArrayOutputStream(b.byteCount / 8)
        b.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
        return Result(out.toByteArray(), "image/jpeg")
    }

    /** Covers [a] (fractions of [b]) in the style the person chose. */
    private fun cover(b: Bitmap, a: CoverArea, settings: CoverSettings) {
        val r = Rect((a.left * b.width).toInt(), (a.top * b.height).toInt(), (a.right * b.width).toInt(), (a.bottom * b.height).toInt())
        if (r.width() < 2 || r.height() < 2) return
        val canvas = Canvas(b)
        if (settings.style == CoverStyle.Black) {
            canvas.drawRect(r, Paint().apply { color = Color.BLACK })
            return
        }
        // Down to a few cells, then back up without smoothing: pixels. The blur style smooths the way back.
        val cells = (CELLS_MAX - (CELLS_MAX - CELLS_MIN) * (settings.strength - 1) / 9f).toInt().coerceAtLeast(CELLS_MIN)
        val long = max(r.width(), r.height()).toFloat()
        val cw = max(1, (r.width() * cells / long).toInt())
        val ch = max(1, (r.height() * cells / long).toInt())
        val small = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        Canvas(small).drawBitmap(b, r, Rect(0, 0, cw, ch), Paint(Paint.FILTER_BITMAP_FLAG))
        val paint = Paint(if (settings.style == CoverStyle.Blur) Paint.FILTER_BITMAP_FLAG else 0)
        if (settings.gray || settings.style == CoverStyle.Gray) paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        canvas.drawBitmap(small, Rect(0, 0, cw, ch), r, paint)
        small.recycle()
    }

    fun close() {
        synchronized(lock) {
            net?.close()
            judge?.close()
            net = null
            judge = null
        }
    }

    private companion object {
        const val MIN_SIDE = 64
        const val MAX_SIDE = 1152
        const val OVERLAP = 96
        const val MIN_SCORE = 0.6f
        const val GROW = 0.3f
        const val QUALITY = 88
        const val CELLS_MAX = 16f
        const val CELLS_MIN = 4
    }
}

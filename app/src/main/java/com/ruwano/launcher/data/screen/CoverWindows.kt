package com.ruwano.launcher.data.screen

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverSettings
import com.ruwano.launcher.core.CoverStyle
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * One small window per covered area, so taps outside the covers still reach the app underneath. Each cover
 * shows the area as large pixel blocks, taken from the last screen capture.
 */
class CoverWindows(private val context: Context, private val wm: WindowManager) {
    private val views = ArrayList<CoverView>()

    fun show(covers: List<CoverArea>, screenW: Int, screenH: Int, frame: Bitmap, scale: Float, settings: CoverSettings = CoverSettings()) {
        if (!Settings.canDrawOverlays(context)) return
        while (views.size > covers.size) runCatching { wm.removeView(views.removeAt(views.size - 1)) }
        covers.forEachIndexed { i, d ->
            val x = (d.left * screenW).roundToInt()
            val y = (d.top * screenH).roundToInt()
            val w = (d.width * screenW).roundToInt().coerceAtLeast(8)
            val h = (d.height * screenH).roundToInt().coerceAtLeast(8)
            val lp = params(x, y, w, h)
            val view = views.getOrNull(i) ?: CoverView(context).also { v -> runCatching { wm.addView(v, lp) }.onSuccess { views += v } }
            view.set(RectF(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat()), frame, scale, settings)
            runCatching { wm.updateViewLayout(view, lp) }
        }
    }

    fun clear() {
        views.forEach { runCatching { wm.removeView(it) } }
        views.clear()
    }

    private fun params(x: Int, y: Int, w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        this.x = x
        this.y = y
        if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    @SuppressLint("ViewConstructor")
    private class CoverView(context: Context) : View(context) {
        private val local = RectF()
        private val clip = Path()
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GRAY }

        /** No smoothing: the small picture is drawn large, which gives the pixel blocks. */
        // Since Android 10 a new Paint smooths bitmaps by default, which turned the blocks into a soft blur.
        private val blocks = Paint().apply { isFilterBitmap = false }

        /** With smoothing: the same small picture drawn large reads as a blur. */
        private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        private val noColor = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        private var picture = blocks
        private var pixels: Bitmap? = null

        /** Prepares the cover here, once per frame, so drawing allocates nothing. */
        fun set(r: RectF, frame: Bitmap, scale: Float, settings: CoverSettings) {
            local.set(0f, 0f, r.width(), r.height())
            val corner = CoverRules.cornerRadius(local.width(), local.height()).toFloat()
            clip.rewind()
            clip.addRoundRect(local, corner, corner, Path.Direction.CW)
            pixels?.recycle()
            pixels = null
            when (settings.style) {
                CoverStyle.Black -> fill.color = Color.BLACK
                CoverStyle.Gray -> fill.color = GRAY
                CoverStyle.Pixelate, CoverStyle.Blur -> {
                    fill.color = GRAY // shown only if the picture could not be made
                    picture = if (settings.style == CoverStyle.Blur) smooth else blocks
                    picture.colorFilter = if (settings.gray) noColor else null
                    pixels = small(r, frame, scale, settings)
                }
            }
            invalidate()
        }

        private fun small(r: RectF, f: Bitmap, scale: Float, settings: CoverSettings): Bitmap? {
            if (f.isRecycled) return null
            val left = (r.left * scale).roundToInt().coerceIn(0, f.width - 1)
            val top = (r.top * scale).roundToInt().coerceIn(0, f.height - 1)
            val w = (r.right * scale).roundToInt().coerceIn(1, f.width) - left
            val h = (r.bottom * scale).roundToInt().coerceIn(1, f.height) - top
            if (w < 2 || h < 2) return null
            return try {
                val crop = Bitmap.createBitmap(f, left, top, w, h)
                val block = settings.block(w, h)
                val small = Bitmap.createScaledBitmap(crop, max(1, w / block), max(1, h / block), settings.style == CoverStyle.Blur)
                if (small !== crop) crop.recycle()
                small
            } catch (expected: RuntimeException) {
                // The frame was recycled meanwhile or memory is short: the cover is drawn as a plain fill.
                null
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.clipPath(clip)
            val p = pixels
            if (p == null || p.isRecycled) canvas.drawRect(local, fill) else canvas.drawBitmap(p, null, local, picture)
        }

        private companion object {
            val GRAY = Color.rgb(107, 114, 128)
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            pixels?.recycle()
            pixels = null
        }
    }
}

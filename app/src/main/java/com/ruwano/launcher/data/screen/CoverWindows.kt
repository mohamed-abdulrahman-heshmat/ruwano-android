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
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.graphics.withTranslation
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverPicture
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverSettings
import com.ruwano.launcher.core.CoverSlots
import com.ruwano.launcher.core.CoverStyle
import com.ruwano.launcher.core.PictureCut
import com.ruwano.launcher.core.SecureScreen
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The covers on the screen. Each shows its area as large pixel blocks, taken from the last screen capture.
 *
 * While the Settings guard or the cover helper runs, all covers are drawn in one window of that service, a clear sheet as
 * large as the screen ([Sheet]): touches go through it. Each cover used to be a window of its own, and Android lays out
 * every window that comes or moves by itself: with eight covers a drawing took 0.2-0.3 s on the owner's phone, while
 * the faces were open (2026-12-23). Without such a service each cover is still a small window of Ruwano's own ([CoverHost]).
 *
 * The windows are used on the main thread only; the pictures are made beforehand on the capture loop's thread ([pictures]).
 */
class CoverWindows(private val app: Context) {
    companion object {
        private const val TAG = "Ruwano"

        /**
         * The picture of each of [covers] (in the same order) for the pixel and blur styles, cut from [frame] and made
         * small. Called on the capture loop's thread, not the main one: cutting and scaling them there made every
         * draw wait on the main thread, which also runs Home (council review, 2026-12-13). Empty for the plain styles,
         * which draw no picture.
         *
         * [before] is what the last call made for the covers still on the screen. The frame shows Ruwano's own covers,
         * so a cover that stayed, or moved with its face, keeps its picture ([CoverPicture.reusable]) instead of a
         * picture of itself blurred again (council, 2026-12-18). A picture is only drawn, never changed or recycled,
         * so two windows may share one.
         */
        internal fun pictures(
            covers: List<CoverArea>,
            screenW: Int,
            screenH: Int,
            frame: Bitmap,
            scale: Float,
            settings: CoverSettings,
            before: CoverPictures? = null,
        ): CoverPictures {
            val made = CoverPictures(emptyList(), emptyList(), settings.style, settings.strength, frame.width, frame.height)
            if (settings.style != CoverStyle.Pixelate && settings.style != CoverStyle.Blur) return made
            val keep = before?.takeIf {
                it.style == made.style && it.strength == made.strength && it.frameW == made.frameW && it.frameH == made.frameH
            }
            val cuts = ArrayList<PictureCut?>(covers.size)
            val bitmaps = ArrayList<Bitmap?>(covers.size)
            for (d in covers) {
                val c = cut(place(d, screenW, screenH), frame, scale)
                val i = if (c == null || keep == null) -1 else CoverPicture.reusable(keep.cuts, c)
                val old = if (keep == null || i < 0) null else keep.bitmaps.getOrNull(i)?.takeUnless { it.isRecycled }
                val was = if (keep == null || old == null) null else keep.cuts.getOrNull(i)
                cuts += if (c != null && was != null) CoverPicture.kept(c, was) else c
                bitmaps += old ?: c?.let { small(it, frame, settings) }
            }
            return CoverPictures(bitmaps, cuts, made.style, made.strength, made.frameW, made.frameH)
        }

        /** Where [d] goes on the screen, in screen pixels. The same for the window and its picture. */
        private fun place(d: CoverArea, screenW: Int, screenH: Int): android.graphics.Rect {
            val x = (d.left * screenW).roundToInt()
            val y = (d.top * screenH).roundToInt()
            val w = (d.width * screenW).roundToInt().coerceAtLeast(8)
            val h = (d.height * screenH).roundToInt().coerceAtLeast(8)
            return android.graphics.Rect(x, y, x + w, y + h)
        }

        /** The part of [f] under the screen rectangle [r], in frame pixels; null when it is too small to cut. */
        private fun cut(r: android.graphics.Rect, f: Bitmap, scale: Float): PictureCut? {
            if (f.isRecycled) return null
            val left = (r.left * scale).roundToInt().coerceIn(0, f.width - 1)
            val top = (r.top * scale).roundToInt().coerceIn(0, f.height - 1)
            val w = (r.right * scale).roundToInt().coerceIn(1, f.width) - left
            val h = (r.bottom * scale).roundToInt().coerceIn(1, f.height) - top
            return if (w < 2 || h < 2) null else PictureCut(left, top, w, h)
        }

        private fun small(c: PictureCut, f: Bitmap, settings: CoverSettings): Bitmap? {
            val w = c.width
            val h = c.height
            return try {
                val block = settings.block(w, h)
                val blur = settings.style == CoverStyle.Blur
                // Blur: a picture twice as fine as the blocks, then a real blur over it (three box passes, close to
                // a Gaussian, like a browser's CSS blur). Only scaling down and up left soft squares (phone test).
                val div = if (blur) max(1, block / 2) else block
                val outW = max(1, w / div)
                val outH = max(1, h / div)
                // Each small pixel is the average of all the frame pixels it stands for, read a band of rows at a time
                // straight from the frame: no cut-out bitmap, and scaling straight down took only a few pixels each,
                // so the picture shimmered while the page moved and one bright pixel could fill a block.
                val px = IntArray(outW * outH)
                val band = IntArray(w * CoverPicture.bandRows(h, outH))
                for (y in 0 until outH) {
                    val y0 = CoverPicture.start(y, h, outH)
                    val rows = CoverPicture.start(y + 1, h, outH) - y0
                    f.getPixels(band, 0, w, c.left, c.top + y0, w, rows)
                    CoverPicture.averageRow(band, w, rows, outW, px, y * outW)
                }
                if (blur) CoverPicture.blur(px, outW, outH, BLUR_RADIUS)
                Bitmap.createBitmap(px, outW, outH, Bitmap.Config.ARGB_8888)
            } catch (expected: RuntimeException) {
                // The frame was recycled meanwhile or memory is short: the cover is drawn as a plain fill.
                null
            } catch (expected: OutOfMemoryError) {
                // An Error, not an exception: on the capture loop it would take Home, the filter and the guard down.
                null
            }
        }

        private const val BLUR_RADIUS = 2

        /** A sheet without covers goes after this long: a layer as large as the screen costs a little battery. */
        private const val EMPTY_MS = 5_000L

        /** WindowManager.LayoutParams.PRIVATE_FLAG_NO_MOVE_ANIMATION, the same number on Android 8 to 13. */
        private const val NO_MOVE_ANIMATION = 0x40

        private val privateFlags: java.lang.reflect.Field? by lazy {
            runCatching { WindowManager.LayoutParams::class.java.getField("privateFlags") }
                .onFailure { Log.w(TAG, "Covers slide to their place on this phone") }.getOrNull()
        }
    }

    private val views = ArrayList<CoverView>()
    private var sheet: Sheet? = null
    private var host: Context? = null
    private var wm: WindowManager? = null

    @Volatile private var type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    /** Whether the covers are the Settings guard's windows now, for the diagnostic line. */
    val byGuard: Boolean get() = type != WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    /** [CoverHost.changes] when Android refused a cover as the guard's window: Ruwano's own are used until it changes. */
    private var guardRefused = -1

    /** Where the covers go now ([CoverHost]). Covers drawn at the other place come down first. */
    private fun ready(): WindowManager? {
        val guard = CoverHost.sheet()?.takeIf { CoverHost.changes != guardRefused }
        val want = guard ?: app
        if (want !== host) {
            clear()
            host = want
            wm = want.getSystemService(WindowManager::class.java)
            type = if (guard != null) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        // The guard's windows need no permission; Ruwano's own need "Display over other apps".
        return if (guard == null && !Settings.canDrawOverlays(app)) null else wm
    }

    /**
     * Draws [covers], each with its picture from [pictures] (made by [CoverWindows.pictures]). False when they cannot be
     * drawn at all: no guard and no "Display over other apps".
     */
    fun show(covers: List<CoverArea>, screenW: Int, screenH: Int, pictures: List<Bitmap?>, settings: CoverSettings = CoverSettings()): Boolean {
        val wm = ready() ?: return false
        val context = host ?: return false
        if (byGuard) {
            if (showSheet(wm, context, covers, screenW, screenH, pictures, settings)) return true
            // Android did not take the service's window: a face must not stay open, so Ruwano's own windows cover it.
            Log.w(TAG, "Cover window refused for the service; using Ruwano's own")
            guardRefused = CoverHost.changes
            return show(covers, screenW, screenH, pictures, settings)
        }
        val slots = CoverSlots.match(views.map { it.area }, covers)
        val before = views.toList()
        views.clear()
        before.filterIndexed { i, _ -> i !in slots }.forEach { runCatching { wm.removeView(it) } }
        var refused = false
        covers.forEachIndexed { i, d ->
            val at = place(d, screenW, screenH)
            val x = at.left
            val y = at.top
            val w = at.width()
            val h = at.height()
            val lp = params(x, y, w, h)
            val old = before.getOrNull(slots[i])?.also { views += it }
            val view = old ?: CoverView(context).also { v ->
                runCatching { wm.addView(v, lp) }
                    .onSuccess {
                        views += v
                        // Drawn above the cover button: the button goes back on top.
                        CoverBubble.raiseOver(android.graphics.Rect(x, y, x + w, y + h))
                    }
                    .onFailure { refused = true }
            }
            view.set(w, h, pictures.getOrNull(i), settings, note(context, d))
            // Moving a window asks Android to lay it out again, which took up to 0.17 s a frame for a few covers on
            // the owner's phone. A cover that stays where it is only draws its new picture.
            val moved = old == null || old.isAt(x, y, w, h) || runCatching { wm.updateViewLayout(old, lp) }.isSuccess
            if (moved) view.placed(x, y, w, h)
            view.area = d
        }
        // Ruwano's own window refused (some makers limit drawing over apps): a face is open, which the caller must
        // know, or the cover would say it is on while it covers nothing.
        return !refused
    }

    /** The cover over a screen Ruwano cannot see says why the screen is covered. */
    private fun note(context: Context, d: CoverArea): String? =
        if (d == SecureScreen.AREA) context.getString(com.ruwano.launcher.R.string.cover_unseen_note) else null

    private fun showSheet(
        wm: WindowManager,
        context: Context,
        covers: List<CoverArea>,
        screenW: Int,
        screenH: Int,
        pictures: List<Bitmap?>,
        settings: CoverSettings,
    ): Boolean {
        sheet?.takeIf { it.gone || it.wide != screenW || it.high != screenH }?.let(::drop)
        val s = sheet ?: Sheet(context, screenW, screenH).also { v ->
            runCatching { wm.addView(v, params(0, 0, screenW, screenH)) }.onFailure { return false }
            sheet = v
            CoverBubble.raise()
        }
        s.removeCallbacks(dropEmpty)
        s.set(covers.map { place(it, screenW, screenH) }, covers.map { note(context, it) }, pictures, settings)
        return true
    }

    /**
     * All covers come down at once. The sheet stays a little while, clear: the next covers are mostly due in a moment, and a
     * window that is there already shows them sooner.
     */
    fun empty() {
        val s = sheet ?: return clear()
        s.set(emptyList(), emptyList(), emptyList(), CoverSettings())
        s.removeCallbacks(dropEmpty)
        s.postDelayed(dropEmpty, EMPTY_MS)
    }

    private val dropEmpty = Runnable { sheet?.let(::drop) }

    private fun drop(s: Sheet) {
        s.removeCallbacks(dropEmpty)
        runCatching { wm?.removeView(s) }
        sheet = null
    }

    /** Runs [then] once what [show] or [empty] last asked for is being drawn, at the latest after [DRAWN_BY_MS]. */
    fun whenDrawn(then: Runnable) {
        val s = sheet
        if (s == null) then.run() else s.whenDrawn(then)
    }

    /** A window the service took away with it (it was turned off) is already gone: removing it fails quietly. */
    fun clear() {
        views.forEach { runCatching { wm?.removeView(it) } }
        views.clear()
        sheet?.let(::drop)
    }

    private fun params(x: Int, y: Int, w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, type,
        // Drawn by the GPU: a window a service adds is otherwise drawn by the main thread, and scaling the cover's
        // picture up took 0.1-0.4 s a frame there on the owner's phone (the covers lagged behind the page).
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        // Screen pixels, as the capture sees them (audit U26): LEFT, not START, which a right-to-left layout mirrors;
        // no inset fitting and the cutout area allowed, so a box is never moved off the face it covers.
        gravity = Gravity.TOP or Gravity.LEFT
        this.x = x
        this.y = y
        moveAtOnce(this)
        if (Build.VERSION.SDK_INT >= 30) {
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    /**
     * Android slides a window that moves to its new place over about a quarter of a second. A cover then ran behind its
     * face all through a scroll, and slid across the page when it went to another face (owner's phone, 2026-12-22).
     * Android 14 has a call for it; before, the same switch is a field that is not in the public API. Where it cannot be
     * set the covers slide, as before.
     */
    private fun moveAtOnce(lp: WindowManager.LayoutParams) {
        if (Build.VERSION.SDK_INT >= 34) {
            lp.setCanPlayMoveAnimation(false)
            return
        }
        val flags = privateFlags ?: return
        runCatching { flags.setInt(lp, flags.getInt(lp) or NO_MOVE_ANIMATION) }
    }

    /** The one window all covers are drawn in, [wide] x [high] screen pixels. */
    @SuppressLint("ViewConstructor")
    private class Sheet(context: Context, val wide: Int, val high: Int) : View(context) {
        private class Placed(val x: Float, val y: Float, val drawing: CoverDrawing)

        private var placed: List<Placed> = emptyList()
        private var waiting: Runnable? = null

        /** The service took it away. */
        var gone = false
            private set

        private val late = Runnable { drawn() }

        fun set(at: List<android.graphics.Rect>, notes: List<String?>, pictures: List<Bitmap?>, settings: CoverSettings) {
            val old = placed
            placed = at.mapIndexed { i, r ->
                val drawing = old.getOrNull(i)?.drawing ?: CoverDrawing(context)
                drawing.set(r.width(), r.height(), pictures.getOrNull(i), settings, notes.getOrNull(i))
                Placed(r.left.toFloat(), r.top.toFloat(), drawing)
            }
            invalidate()
        }

        fun whenDrawn(then: Runnable) {
            waiting = then
            removeCallbacks(late)
            postDelayed(late, DRAWN_BY_MS)
        }

        private fun drawn() {
            removeCallbacks(late)
            val then = waiting ?: return
            waiting = null
            then.run()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            for (p in placed) canvas.withTranslation(p.x, p.y) { p.drawing.draw(this) }
            drawn()
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            gone = true
            drawn()
        }

        private companion object {
            /** A screen that is off draws nothing: what waits for the drawing goes on then. */
            const val DRAWN_BY_MS = 200L
        }
    }

    /** A window of its own for one cover. */
    @SuppressLint("ViewConstructor")
    private class CoverView(context: Context) : View(context) {
        private val drawing = CoverDrawing(context)
        private val at = IntArray(4) { -1 }

        /** The cover it shows ([CoverSlots]). */
        var area: CoverArea? = null

        fun isAt(x: Int, y: Int, w: Int, h: Int) = at[0] == x && at[1] == y && at[2] == w && at[3] == h

        fun placed(x: Int, y: Int, w: Int, h: Int) {
            at[0] = x
            at[1] = y
            at[2] = w
            at[3] = h
        }

        fun set(w: Int, h: Int, image: Bitmap?, settings: CoverSettings, text: String?) {
            drawing.set(w, h, image, settings, text)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            drawing.draw(canvas)
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            // Not recycled: Android takes a window down later. The pictures are small; memory frees them.
            drawing.forget()
        }
    }

    /** How one cover looks, drawn from its top left corner. */
    private class CoverDrawing(private val context: Context) {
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
        private val words = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, NOTE_SP, context.resources.displayMetrics)
        }
        private var note: StaticLayout? = null
        private var noteText: String? = null

        /** Prepares the cover here, once per frame, so drawing allocates nothing. [image] was made on the capture loop. */
        fun set(w: Int, h: Int, image: Bitmap?, settings: CoverSettings, text: String?) {
            local.set(0f, 0f, w.toFloat(), h.toFloat())
            val corner = CoverRules.cornerRadius(local.width(), local.height()).toFloat()
            clip.rewind()
            clip.addRoundRect(local, corner, corner, Path.Direction.CW)
            // Not recycled here: a frame being drawn may still use the old picture. It is small; memory frees it.
            pixels = null
            when (settings.style) {
                CoverStyle.Black -> fill.color = Color.BLACK
                CoverStyle.Gray -> fill.color = GRAY
                CoverStyle.Pixelate, CoverStyle.Blur -> {
                    fill.color = GRAY // shown only if the picture could not be made
                    picture = if (settings.style == CoverStyle.Blur) smooth else blocks
                    picture.colorFilter = if (settings.gray) noColor else null
                    pixels = image
                }
            }
            val width = (w * NOTE_WIDTH).toInt()
            if (text == null || width <= 0) {
                note = null
                noteText = null
            } else if (text != noteText || note?.width != width) {
                noteText = text
                note = StaticLayout.Builder.obtain(text, 0, text.length, words, width).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            }
        }

        fun forget() {
            pixels = null
        }

        fun draw(canvas: Canvas) {
            canvas.clipPath(clip)
            val p = pixels
            if (p == null || p.isRecycled) canvas.drawRect(local, fill) else canvas.drawBitmap(p, null, local, picture)
            val n = note ?: return
            canvas.withTranslation((local.width() - n.width) / 2, (local.height() - n.height) / 2) { n.draw(this) }
        }

        private companion object {
            val GRAY = Color.rgb(107, 114, 128)
            const val NOTE_SP = 18f
            const val NOTE_WIDTH = 0.8f
        }
    }
}

/**
 * The pictures one draw uses ([CoverWindows.pictures]), with where each was cut from the frame and what they were
 * made with, so the next draw can keep those of covers that stayed. Made and read on the capture loop's thread.
 */
internal class CoverPictures(
    val bitmaps: List<Bitmap?>,
    val cuts: List<PictureCut?>,
    val style: CoverStyle,
    val strength: Int,
    val frameW: Int,
    val frameH: Int,
)

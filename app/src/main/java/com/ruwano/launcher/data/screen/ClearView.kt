package com.ruwano.launcher.data.screen

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.RequiresApi
import com.ruwano.launcher.core.ClearWindows
import com.ruwano.launcher.core.CoverArea
import java.lang.ref.WeakReference
import java.util.concurrent.Executor

/**
 * Takes the pictures of a clear look ([ClearWindows]): the app in front, without the covers over it. Android 14 and
 * later, through the cover helper ([CoverScrollService]), after the person agreed to it in Ruwano. The screen cover asks
 * only while it runs and works in the app in front. A picture is looked at in memory and dropped; it is never kept or
 * sent. No text and no content of the window is read, only its place and size.
 */
internal object ClearView {
    /** What came of one request. [bitmap] and [pixels] are at the shared screen's size; null when there is no picture. */
    class Shot(
        val bitmap: Bitmap?,
        val pixels: IntArray?,
        val over: List<CoverArea>,
        /** When it was taken, on the clock of [SystemClock.elapsedRealtimeNanos]. */
        val atNanos: Long,
        /** Android refused because the app marked the window secure. */
        val secure: Boolean = false,
    )

    /** One request: the screen and the picture wanted, in pixels, and the pool its bitmap comes from. */
    class Want(val screenW: Int, val screenH: Int, val w: Int, val h: Int, val pool: Bitmaps)

    @Volatile private var service: WeakReference<AccessibilityService>? = null

    fun up(helper: AccessibilityService) {
        service = WeakReference(helper)
    }

    fun down(helper: AccessibilityService) {
        if (service?.get() === helper) service = null
    }

    /** Whether a picture can be asked for: the Android version, the helper, and the person's yes. */
    fun ready(): Boolean = supported && CoverSettingsStore.clearAgreed.value && service?.get() != null

    val supported: Boolean get() = Build.VERSION.SDK_INT >= FROM

    /**
     * Asks for a picture of the app in front. False when there is no window to take it of ([ClearWindows.pick]) or
     * Android refused at once. Otherwise [deliver] is called on [executor], or never when the app does not answer: the
     * caller keeps its own time limit, and [wanted] tells whether it still waits.
     */
    fun shoot(want: Want, executor: Executor, wanted: () -> Boolean, deliver: (Shot) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < FROM || !ready()) return false
        val helper = service?.get() ?: return false
        return try {
            ask(helper, want, executor, wanted, deliver)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Clear picture refused", e)
            false
        }
    }

    @RequiresApi(FROM)
    private fun ask(helper: AccessibilityService, want: Want, executor: Executor, wanted: () -> Boolean, deliver: (Shot) -> Unit): Boolean {
        val windows = helper.windows.map(::window)
        val target = ClearWindows.pick(windows, want.screenW, want.screenH) ?: return false
        val from = windows.first { it.id == target.id }
        val callback = object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                // On the clock of the frames: Android stamps it on the uptime clock.
                val ago = (SystemClock.uptimeMillis() - screenshot.timestamp).coerceAtLeast(0)
                val at = SystemClock.elapsedRealtimeNanos() - ago * NANOS_PER_MS
                val made = screenshot.hardwareBuffer.use { buffer ->
                    if (wanted()) guarded { Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)?.let { fit(it, from, want) } } else null
                }
                deliver(Shot(made?.first, made?.second, target.over, at))
            }

            override fun onFailure(errorCode: Int) {
                if (Log.isLoggable(DIAG_TAG, Log.DEBUG)) Log.i(DIAG_TAG, "clear picture failed code=$errorCode")
                val secure = errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW
                deliver(Shot(null, null, target.over, SystemClock.elapsedRealtimeNanos(), secure))
            }
        }
        helper.takeScreenshotOfWindow(target.id, executor, callback)
        return true
    }

    /** A picture that did not fit in memory or could not be read is no picture; the ordinary look takes its place. */
    private inline fun <T> guarded(block: () -> T?): T? = try {
        block()
    } catch (e: RuntimeException) {
        Log.w(TAG, "Clear picture could not be read", e)
        null
    } catch (e: OutOfMemoryError) {
        Log.w(TAG, "Clear picture skipped: out of memory", e)
        null
    }

    private fun window(w: AccessibilityWindowInfo): ClearWindows.Window {
        val r = Rect().also(w::getBoundsInScreen)
        val kind = when (w.type) {
            AccessibilityWindowInfo.TYPE_APPLICATION -> ClearWindows.Kind.App
            AccessibilityWindowInfo.TYPE_INPUT_METHOD -> ClearWindows.Kind.Keyboard
            AccessibilityWindowInfo.TYPE_SYSTEM -> ClearWindows.Kind.System
            else -> ClearWindows.Kind.Other
        }
        return ClearWindows.Window(w.id, kind, w.layer, r.left, r.top, r.right, r.bottom)
    }

    /** [hard] (kept by the graphics chip) made readable, at the size and place of a shared frame, with its pixels. */
    private fun fit(hard: Bitmap, window: ClearWindows.Window, want: Want): Pair<Bitmap, IntArray>? {
        val place = ClearWindows.place(hard.width, hard.height, window, want.screenW, want.screenH)
        val soft = if (place == null) null else hard.copy(Bitmap.Config.ARGB_8888, false)
        hard.recycle()
        if (place == null || soft == null) return null
        val out = want.pool.take(want.w, want.h) ?: Bitmap.createBitmap(want.w, want.h, Bitmap.Config.ARGB_8888)
        try {
            out.eraseColor(Color.BLACK)
            val sx = want.w.toFloat() / want.screenW
            val sy = want.h.toFloat() / want.screenH
            val at = android.graphics.RectF(place.left * sx, place.top * sy, place.right * sx, place.bottom * sy)
            Canvas(out).drawBitmap(soft, null, at, COPY)
        } finally {
            soft.recycle()
        }
        val n = want.w * want.h
        val pixels = spare.takeIf { it.size == n } ?: IntArray(n).also { spare = it }
        out.getPixels(pixels, 0, want.w, 0, 0, want.w, want.h)
        if (ClearWindows.seeThrough(pixels)) {
            want.pool.give(out)
            return null
        }
        return out to pixels
    }

    /**
     * The pixels of the last picture, filled again for the next (2.6 MB each). The next is asked for only once the look at
     * this one is over, and pictures are made ready one after the other on the look's thread.
     */
    private var spare = IntArray(0)

    /** Copies pixels as they are, see-through ones too ([ClearWindows.seeThrough] looks for them), scaled smoothly. */
    private val COPY = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }

    /** Android 14: the first version with a picture of one window. */
    private const val FROM = 34
    private const val NANOS_PER_MS = 1_000_000L
    private const val TAG = "Ruwano"
    private const val DIAG_TAG = "RuwanoCover"
}

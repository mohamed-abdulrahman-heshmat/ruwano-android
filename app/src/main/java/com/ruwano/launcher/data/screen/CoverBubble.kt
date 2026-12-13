package com.ruwano.launcher.data.screen

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.ruwano.launcher.CoverResumeActivity
import com.ruwano.launcher.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A small round button over a chosen app while the screen cover is off ([CoverReminder.opened]). One tap turns the
 * cover on ([CoverResumeActivity]: the notice, then Android's prompt). The notice alone was easy to miss: the person
 * had to see it and pull the shade, and "Ruwano protection is on" under it read as if all was well (owner's phone
 * test, 2026-12-13). It goes when another app comes to the front or the cover starts. It can be dragged up and down.
 *
 * Ruwano's own window, so it needs "Display over other apps"; turning the cover on needs it too. Main thread only:
 * every call posts there.
 */
object CoverBubble {
    private const val TAG = "Ruwano"
    private const val SIZE_DP = 52
    private const val EDGE_DP = 12
    private const val TOP_DP = 160
    private const val NAV_DP = 56

    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null

    /** Where the person dragged it, kept while the process lives. */
    private var placedY = -1

    fun show(context: Context) {
        val app = context.applicationContext
        main.post { add(app) }
    }

    fun hide() {
        main.post { remove() }
    }

    private fun add(app: Context) {
        if (view != null || ScreenCoverService.running.value || !Settings.canDrawOverlays(app)) return
        val wm = app.getSystemService(WindowManager::class.java) ?: return
        val density = app.resources.displayMetrics.density
        val size = (SIZE_DP * density).roundToInt()
        val lp = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Not FLAG_LAYOUT_IN_SCREEN: placed below the status bar, where a drag to the top could not hide it under
            // a bar that takes the touches (design audit, 2026-12-13).
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // RIGHT, not END: a window's END follows no layout direction here, and the place stays the same in Arabic.
            gravity = Gravity.TOP or Gravity.RIGHT
            x = (EDGE_DP * density).roundToInt()
            // Kept inside the screen: a place dragged to in portrait can be past the bottom in landscape.
            val maxY = maxY(app, size)
            y = (if (placedY >= 0) placedY else (TOP_DP * density).roundToInt()).coerceIn(0, maxY)
        }
        val v = BubbleView(app, wm, lp)
        runCatching { wm.addView(v, lp) }
            .onSuccess { view = v }
            .onFailure { Log.w(TAG, "Cover button could not be shown", it) }
    }

    /** The lowest place: above the navigation bar's height, so the button never goes under it. */
    private fun maxY(app: Context, size: Int): Int {
        val m = app.resources.displayMetrics
        return (m.heightPixels - size - (NAV_DP * m.density).roundToInt()).coerceAtLeast(0)
    }

    private fun remove() {
        val v = view ?: return
        view = null
        runCatching { v.context.getSystemService(WindowManager::class.java)?.removeView(v) }
    }

    /** Starts first and goes only then: a start Android refused leaves the button there to try again. */
    private fun open(app: Context) {
        runCatching { app.startActivity(CoverResumeActivity.intent(app)) }
            .onSuccess { remove() }
            .onFailure { Log.w(TAG, "Cover could not be turned on from the button", it) }
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private class BubbleView(
        private val app: Context,
        private val wm: WindowManager,
        private val lp: WindowManager.LayoutParams,
    ) : View(app) {
        private val density = app.resources.displayMetrics.density
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ACCENT
            style = Paint.Style.STROKE
            strokeWidth = 2 * density
        }
        private val icon = androidx.core.content.ContextCompat.getDrawable(app, R.drawable.ic_notification)?.mutate()?.apply { setTint(ACCENT) }
        private val slop = ViewConfiguration.get(app).scaledTouchSlop
        private var downRawY = 0f
        private var downY = 0
        private var dragged = false

        init {
            contentDescription = app.getString(R.string.cover_bubble)
            isClickable = true
            // TalkBack says "button", as for every other control (a plain View says nothing of what it is).
            accessibilityDelegate = object : AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = android.widget.Button::class.java.name
                }
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val r = width / 2f
            canvas.drawCircle(r, r, r - ring.strokeWidth, fill)
            canvas.drawCircle(r, r, r - ring.strokeWidth, ring)
            icon?.let {
                val half = (width * ICON_SHARE / 2).roundToInt()
                val c = width / 2
                it.setBounds(c - half, c - half, c + half, c + half)
                it.draw(canvas)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawY = event.rawY
                    downY = lp.y
                    dragged = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - downRawY
                    if (!dragged && abs(dy) > slop) dragged = true
                    if (dragged) {
                        lp.y = (downY + dy.roundToInt()).coerceIn(0, maxY(app, height))
                        placedY = lp.y
                        runCatching { wm.updateViewLayout(this, lp) }
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragged) performClick()
                MotionEvent.ACTION_CANCEL -> dragged = false
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            open(app)
            return true
        }

        private companion object {
            const val ICON_SHARE = 0.5f
            const val SURFACE = 0xFF211F2C.toInt() // RuwanoSurfaceHigh
            const val ACCENT = 0xFFC6A8FF.toInt() // RuwanoAccent
        }
    }
}

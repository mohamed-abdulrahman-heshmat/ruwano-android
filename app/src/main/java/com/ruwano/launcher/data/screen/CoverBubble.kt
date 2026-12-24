package com.ruwano.launcher.data.screen

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.graphics.toArgb
import com.ruwano.launcher.CoverOffActivity
import com.ruwano.launcher.CoverResumeActivity
import com.ruwano.launcher.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A small round button for the screen cover, a switch that stays where it was pressed (owner's phone test,
 * 2026-12-13: it went away once the cover started, and the cover could not be turned off from it).
 *
 * - Cover off, over a chosen app ([CoverReminder.opened]): one tap turns it on ([CoverResumeActivity]: the notice,
 *   then Android's prompt). The notice alone was easy to miss.
 * - Cover on, wherever it works ([ScreenCoverService]): filled, and faded after a few seconds so it hides less of the
 *   app; it answers just the same while faded. Touch and hold turns the cover off ([CoverOffActivity], at the switch's
 *   price: the PIN in Guardian mode, at once in the trial). A plain tap only says so: one touch by mistake while
 *   scrolling must not take the cover away.
 *
 * It goes when another app comes to the front. It can be dragged up and down. Ruwano's own window, so it needs
 * "Display over other apps"; the cover needs it too. Main thread only: every call from outside posts there.
 */
object CoverBubble {
    private const val TAG = "Ruwano"
    private const val SIZE_DP = 52
    private const val RETRY_MS = 5_000L

    /** Main thread only: when adding the button last failed. */
    private var addFailedAt = Long.MIN_VALUE / 2
    private const val EDGE_DP = 12
    private const val TOP_DP = 160
    private const val NAV_DP = 56
    private const val ROOM_PX = 6

    private val main = Handler(Looper.getMainLooper())

    @Volatile private var view: BubbleView? = null

    /** The last answer [on] was given, so the service's watch (four times a second) posts only on a change. */
    @Volatile private var wantOn = false

    /** Where the person dragged it, kept while the process lives. */
    private var placedY = -1

    /** The cover is off and a chosen app came up. */
    fun show(context: Context) {
        val app = context.applicationContext
        main.post { if (!ScreenCoverService.running.value) add(app, on = false) }
    }

    /** The cover runs; [want]: it works on what the screen shows now (not Ruwano, not the lock screen). */
    fun on(context: Context, want: Boolean) {
        if (want == wantOn && (!want || view != null)) return
        wantOn = want
        val app = context.applicationContext
        main.post {
            when {
                want && ScreenCoverService.running.value -> add(app, on = true)
                view?.on == true -> remove()
            }
        }
    }

    fun hide() {
        main.post { remove() }
    }

    /** Where the button is on the screen, in screen pixels with a little room around it; null when it is not there. Any thread. */
    fun place(): Rect? = view?.let { v ->
        runCatching {
            val at = IntArray(2).also(v::getLocationOnScreen)
            Rect(at[0] - ROOM_PX, at[1] - ROOM_PX, at[0] + v.width + ROOM_PX, at[1] + v.height + ROOM_PX)
        }.getOrNull()
    }

    /**
     * A cover window was just added over [r] (screen pixels): windows added later are drawn above, so the button is
     * put back on top when they meet. Main thread.
     */
    fun raiseOver(r: Rect) {
        val v = view ?: return
        val at = IntArray(2).also(v::getLocationOnScreen)
        if (!Rect.intersects(r, Rect(at[0], at[1], at[0] + v.width, at[1] + v.height))) return
        val wm = v.wm
        runCatching {
            wm.removeView(v)
            wm.addView(v, v.lp)
            // Taking it out of its window let go of it ([BubbleView.onDetachedFromWindow]).
            view = v
            // Its waiting fade went with the window.
            v.setOn(v.on)
        }.onFailure {
            view = null
            Log.w(TAG, "Cover button could not be raised", it)
        }
    }

    /** The covers' sheet was just added ([CoverWindows]): the button goes into a window of the same service, above it. */
    fun raise() {
        val v = view ?: return
        val on = v.on
        remove()
        add(v.context.applicationContext, on)
    }

    private fun add(app: Context, on: Boolean) {
        view?.let {
            it.setOn(on)
            return
        }
        // A refused add is tried again at most every few seconds: the cover's watch asks 4 times a second (council review).
        if (SystemClock.elapsedRealtime() - addFailedAt < RETRY_MS) return
        if (!Settings.canDrawOverlays(app)) {
            addFailedAt = SystemClock.elapsedRealtime()
            return
        }
        val service = CoverHost.sheet()
        val wm = (service ?: app).getSystemService(WindowManager::class.java) ?: return
        val density = app.resources.displayMetrics.density
        val size = (SIZE_DP * density).roundToInt()
        val lp = WindowManager.LayoutParams(
            size, size,
            // A service's window, as the covers' sheet is while one runs: Ruwano's own would lie under the covers.
            if (service != null) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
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
        v.setOn(on)
        runCatching { wm.addView(v, lp) }
            .onSuccess { view = v }
            .onFailure {
                addFailedAt = SystemClock.elapsedRealtime()
                Log.w(TAG, "Cover button could not be shown", it)
            }
    }

    /** The lowest place: above the navigation bar's height, so the button never goes under it. */
    private fun maxY(app: Context, size: Int): Int {
        val m = app.resources.displayMetrics
        return (m.heightPixels - size - (NAV_DP * m.density).roundToInt()).coerceAtLeast(0)
    }

    private fun remove() {
        val v = view ?: return
        view = null
        v.stopFading()
        runCatching { v.wm.removeView(v) }
    }

    /** Starts first and goes only then: a start Android refused leaves the button there to try again. */
    private fun turnOn(app: Context) {
        runCatching { app.startActivity(CoverResumeActivity.intent(app)) }
            .onSuccess { remove() }
            .onFailure { Log.w(TAG, "Cover could not be turned on from the button", it) }
    }

    /** The button stays: with a wait the cover runs on, and when it stops the service shows the "on" button instead. */
    private fun turnOff(app: Context) {
        runCatching { app.startActivity(CoverOffActivity.intent(app)) }
            .onFailure { Log.w(TAG, "Cover could not be turned off from the button", it) }
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private class BubbleView(
        private val app: Context,
        val wm: WindowManager,
        val lp: WindowManager.LayoutParams,
    ) : View(app) {
        var on = false
            private set
        private val density = app.resources.displayMetrics.density
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MARK
            style = Paint.Style.STROKE
            strokeWidth = 2 * density
        }
        private val icon = androidx.core.content.ContextCompat.getDrawable(app, R.drawable.ic_notification)?.mutate()
        private val slop = ViewConfiguration.get(app).scaledTouchSlop
        private val holdMs = ViewConfiguration.getLongPressTimeout().toLong()
        private var downRawY = 0f
        private var downY = 0
        private var dragged = false
        private var held = false
        private val hold = Runnable {
            held = true
            performLongClick()
        }
        private val fade = Runnable { animate().alpha(FADED).setDuration(FADE_MS).start() }

        init {
            isClickable = true
            // TalkBack says "button", as for every other control (a plain View says nothing of what it is), and offers
            // "Turn the screen cover off" as the long-press action while the cover runs.
            accessibilityDelegate = object : AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = android.widget.Button::class.java.name
                    if (on) {
                        info.addAction(
                            AccessibilityNodeInfo.AccessibilityAction(
                                AccessibilityNodeInfo.ACTION_LONG_CLICK,
                                app.getString(R.string.cover_bubble_off_action),
                            ),
                        )
                    }
                }
            }
        }

        fun setOn(value: Boolean) {
            on = value
            isLongClickable = value
            contentDescription = app.getString(if (value) R.string.cover_bubble_on else R.string.cover_bubble)
            stopFading()
            if (value) postDelayed(fade, FADE_AFTER_MS)
            invalidate()
        }

        fun stopFading() {
            removeCallbacks(fade)
            animate().cancel()
            alpha = 1f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val r = width / 2f
            // On: filled, the icon cut out of it. Off: an outline, as before, asking to be pressed.
            fill.color = if (on) MARK else BACKGROUND
            canvas.drawCircle(r, r, r - ring.strokeWidth, fill)
            canvas.drawCircle(r, r, r - ring.strokeWidth, ring)
            icon?.let {
                it.setTint(if (on) MARK_ON_YELLOW else MARK)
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
                    held = false
                    stopFading()
                    if (on) postDelayed(hold, holdMs)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - downRawY
                    if (!dragged && !held && abs(dy) > slop) {
                        dragged = true
                        removeCallbacks(hold)
                    }
                    if (dragged) {
                        lp.y = (downY + dy.roundToInt()).coerceIn(0, maxY(app, height))
                        placedY = lp.y
                        runCatching { wm.updateViewLayout(this, lp) }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    removeCallbacks(hold)
                    if (!dragged && !held) performClick()
                    if (on) postDelayed(fade, FADE_AFTER_MS)
                }
                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(hold)
                    dragged = false
                    if (on) postDelayed(fade, FADE_AFTER_MS)
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            if (on) {
                android.widget.Toast.makeText(app, R.string.cover_bubble_hold, android.widget.Toast.LENGTH_SHORT).show()
            } else {
                turnOn(app)
            }
            return true
        }

        override fun performLongClick(): Boolean {
            super.performLongClick()
            if (!on) return false
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            turnOff(app)
            return true
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(hold)
            removeCallbacks(fade)
            super.onDetachedFromWindow()
            // Not by [remove]: the service it belonged to was turned off. The cover's watch puts it back.
            if (view === this) view = null
        }

        private companion object {
            const val ICON_SHARE = 0.5f
            val BACKGROUND = com.ruwano.launcher.ui.RuwanoAndroidCoverBubbleBackground.toArgb()
            val MARK = com.ruwano.launcher.ui.RuwanoAndroidCoverBubbleMark.toArgb()

            /** The icon on the filled button: on yellow, an icon is dark. */
            val MARK_ON_YELLOW = com.ruwano.launcher.ui.RuwanoActionPrimaryLabel.toArgb()

            /** After this long untouched, the "on" button fades; a touch brings it back. */
            const val FADE_AFTER_MS = 3_000L
            const val FADE_MS = 400L

            /** Faded, it still shows where it is; it answers touches just the same. */
            const val FADED = 0.4f
        }
    }
}

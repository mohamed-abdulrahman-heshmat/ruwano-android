package com.ruwano.launcher.data.screen

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.WindowInsets
import android.view.WindowManager
import androidx.annotation.FontRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withTranslation
import com.ruwano.launcher.R
import com.ruwano.launcher.ui.RuwanoSurfaceScreen
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import kotlin.math.min

/**
 * What covers a screen that Ruwano cannot see (core SecureScreen), such as a WhatsApp profile photo. It looks like
 * Ruwano's own "not available" page (DESIGN.md): the same background, letters and sizes. It was a gray block with one
 * line in Android's letters, over the Back button that the line spoke of (owner, 2026-12-24).
 *
 * Drawn by hand, since the covers are drawn in one window that no touch reaches.
 */
internal class UnseenPage(private val context: Context) {
    private val fill = Paint().apply { color = RuwanoSurfaceScreen.toArgb() }
    private val title = words(R.font.ibm_plex_sans_arabic_semibold, TITLE_SP, RuwanoTextPrimary.toArgb())
    private val body = words(R.font.ibm_plex_sans_arabic_regular, BODY_SP, RuwanoTextSecondary.toArgb())
    private val gap = dp(12f)
    private val side = dp(20f)
    private var heading: StaticLayout? = null
    private var reason: StaticLayout? = null
    private var width = 0
    private var bottom = 0

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics)

    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, context.resources.displayMetrics)

    private fun words(@FontRes font: Int, size: Float, ink: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        textSize = sp(size)
        typeface = runCatching { ResourcesCompat.getFont(context, font) }.getOrNull()
    }

    /** Lays the words out for a screen of [w] x [h]. [bar]: the height of the navigation bar, which stays open for Back. */
    fun set(w: Int, h: Int, bar: Int = navigationBar(context)) {
        bottom = h - bar
        if (w == width && heading != null) return
        width = w
        val across = min(w - 2 * side, dp(READING_DP)).toInt().coerceAtLeast(1)
        heading = laid(R.string.cover_unseen_title, title, across, TITLE_LINE_SP)
        reason = laid(R.string.cover_unseen_note, body, across, BODY_LINE_SP)
    }

    private fun laid(text: Int, paint: TextPaint, across: Int, lineSp: Float): StaticLayout {
        val s = context.getString(text)
        // What the letters lack of the line height, or have too much of it: a line is as tall as on every other page.
        val extra = sp(lineSp) - paint.fontSpacing
        return StaticLayout.Builder.obtain(s, 0, s.length, paint, across)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(extra, 1f).build()
    }

    fun draw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), bottom.toFloat(), fill)
        val top = heading ?: return
        val under = reason ?: return
        val x = (width - top.width) / 2f
        val y = (bottom - top.height - gap - under.height) / 2f
        canvas.withTranslation(x, y) { top.draw(this) }
        canvas.withTranslation(x, y + top.height + gap) { under.draw(this) }
    }

    private companion object {
        const val TITLE_SP = 28f
        const val TITLE_LINE_SP = 40f
        const val BODY_SP = 16f
        const val BODY_LINE_SP = 26f
        const val READING_DP = 600f

        /** The height of the navigation bar at the bottom of the screen; 0 when it is at the side, or there is none. */
        @Suppress("DEPRECATION")
        fun navigationBar(context: Context): Int = runCatching {
            val wm = context.getSystemService(WindowManager::class.java)
            if (Build.VERSION.SDK_INT >= 30) {
                wm.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.navigationBars()).bottom
            } else {
                val app = android.util.DisplayMetrics().also(wm.defaultDisplay::getMetrics)
                val real = android.util.DisplayMetrics().also(wm.defaultDisplay::getRealMetrics)
                // What apps do not get can hold a camera's cutout too: never more than the bar itself.
                min(real.heightPixels - app.heightPixels, barHeight(context)).coerceAtLeast(0)
            }
        }.getOrDefault(0)

        @android.annotation.SuppressLint("DiscouragedApi", "InternalInsetResource") // Android 10 and older have no call for it.
        private fun barHeight(context: Context): Int {
            val id = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
            return if (id == 0) 0 else context.resources.getDimensionPixelSize(id)
        }
    }
}

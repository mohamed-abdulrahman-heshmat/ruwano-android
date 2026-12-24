package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Tells an emoji's face from a photo of a face. The face detector takes a drawn face for a real one, and an emoji typed in
 * a chat got a cover (owner, 2026-12-24). The keyboard is not left out by its place: its GIFs and stickers can show real
 * people.
 *
 * A drawing is plain areas of one colour with sharp edges between them; a photo changes a little from each pixel to the
 * next. The score of [measure] adds up how much of each there is, with weights fitted on Android's emoji and about 9,000 cuts
 * of photographed faces. On pictures left out of the fitting, four in five of the emoji taken for faces are told, and 2 in
 * 1,000 photographed faces are taken for a drawing; those were tiny, blurred or washed out.
 *
 * Pure, so it is unit-tested.
 */
object DrawnFace {
    /** Wider than this share of the screen is no emoji: such a face is never taken for a drawing. */
    const val MAX_WIDTH = 0.25f

    private const val MIN_PX = 8

    /** In a face this narrow (pixels) a photo has little room to change, so more is asked. */
    private const val TINY_PX = 24
    private const val BAR = 3.4
    private const val BAR_TINY = 5.0

    /** Black-and-white photos printed hard look drawn; an emoji has colour. */
    private const val MIN_COLOUR = 0.15

    /** So much of the emoji's own yellow was on 2 of 15,778 photographed faces. */
    private const val YELLOW = 0.4

    /** What was measured of one face. [score]: above [BAR] it is a drawing. Shares are 0..1. */
    class Measure(val score: Double, val colour: Double, val yellow: Double, val width: Int) {
        val drawn: Boolean
            get() = yellow > YELLOW || colour >= MIN_COLOUR && score > if (width < TINY_PX) BAR_TINY else BAR
    }

    /**
     * Whether the face [a] of the frame [pixels] ([w] x [h], ARGB) is a drawing. Never yes where it meets one of [covers],
     * the covers that the frame shows: a cover in squares looks drawn, and the face under it is a real one.
     */
    fun isDrawn(pixels: IntArray, w: Int, h: Int, a: CoverArea, covers: List<CoverArea> = emptyList()): Boolean =
        a.kind == CoverKind.Face && a.width <= MAX_WIDTH && covers.none { meets(a, it) } && measure(pixels, w, h, a)?.drawn == true

    private fun meets(a: CoverArea, b: CoverArea) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    /** Null when the face is too small to measure. */
    fun measure(pixels: IntArray, w: Int, h: Int, a: CoverArea): Measure? {
        val left = (a.left * w).roundToInt().coerceIn(0, w)
        val top = (a.top * h).roundToInt().coerceIn(0, h)
        val right = (a.right * w).roundToInt().coerceIn(left, w)
        val bottom = (a.bottom * h).roundToInt().coerceIn(top, h)
        val wide = right - left
        val high = bottom - top
        if (wide < MIN_PX || high < MIN_PX || pixels.size < w * h) return null
        val shades = IntArray(SHADES)
        val steps = Steps()
        var yellow = 0
        var colour = 0.0
        for (y in top until bottom) for (x in left until right) {
            val p = pixels[y * w + x]
            shades[(p shr 12 and 0xf00) or (p shr 8 and 0xf0) or (p shr 4 and 0xf)]++
            colour += colourOf(p)
            if (isYellow(p)) yellow++
            if (x + 1 < right) steps.add(p, pixels[y * w + x + 1])
            if (y + 1 < bottom) steps.add(p, pixels[(y + 1) * w + x])
        }
        val n = (wide * high).toDouble()
        shades.sort()
        fun most(count: Int): Double = (1..count).sumOf { shades[SHADES - it] } / n
        val score = 50.4 + 5.6 * yellow / n - 29.8 * most(3) + 25.4 * most(8) + steps.score() - 10.3 * ln(wide.toDouble())
        return Measure(score, colour / n, yellow / n, wide)
    }

    /** How the colour changes from each pixel to its neighbour. */
    private class Steps {
        private var all = 0
        private var none = 0
        private var hardly = 0
        private var little = 0
        private var some = 0
        private var sharp = 0

        fun add(p: Int, q: Int) {
            val d = max(abs(red(p) - red(q)), max(abs(green(p) - green(q)), abs(blue(p) - blue(q))))
            all++
            if (d <= 2) none++
            when {
                d <= 4 -> hardly++
                d <= 12 -> little++
                d <= 30 -> some++
                d > 50 -> sharp++
            }
        }

        fun score(): Double = (48.5 * none - 55.3 * hardly - 45.5 * little - 30.6 * some + 23.4 * sharp) / all
    }

    private fun red(p: Int) = p shr 16 and 0xff
    private fun green(p: Int) = p shr 8 and 0xff
    private fun blue(p: Int) = p and 0xff

    /** 0 for gray, 1 for a pure colour. */
    private fun colourOf(p: Int): Double {
        val high = max(red(p), max(green(p), blue(p)))
        val low = min(red(p), min(green(p), blue(p)))
        return max(high - low, 1).toDouble() / max(high, 1)
    }

    /** The bright yellow of an emoji: more orange than a lemon, purer than skin. */
    private fun isYellow(p: Int): Boolean {
        val r = red(p)
        val g = green(p)
        val b = blue(p)
        if (r < 200 || r < g || b > g) return false
        val spread = max(r - b, 1)
        val hue = 60.0 * (g - b) / spread
        return hue in 33.0..60.0 && spread >= 0.6 * r
    }

    private const val SHADES = 4096
}

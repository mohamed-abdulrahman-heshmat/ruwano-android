package com.ruwano.launcher.core

/**
 * A window marked secure reaches the screen cover as pure black: Android leaves it out of every screen share.
 * WhatsApp marks its profile photos so (the photo opened from a chat or from the chat list, and the contact page),
 * and so do incognito tabs and many video apps. The cover found no face there and the photo stayed open
 * (owner's phone, 2026-12-19). What cannot be seen is covered whole instead ([SecureCover]).
 *
 * Pure, so it is unit-tested.
 */
object SecureScreen {
    /** A pixel whose red, green and blue are all at most this is black as a secure window is. */
    const val DARK = 3

    /**
     * The share of the looked-at pixels that must be black. A secure window has nothing else in it. An app's own black page
     * (a photo viewer, a video that starts) has a Back arrow and a name on it: about one pixel in a hundred, and at 0.98
     * the whole screen was covered over it. The cover button is left out by its place ([covered] in [blank]), and what
     * other apps leave at the sides by [SIDE_SHARE].
     */
    const val SHARE = 0.999f

    /**
     * The same, counting what stands [SIDE] from the left or right edge and under a page's top bar: another app's floating
     * button, a phone maker's side handle and the navigation buttons of a phone held on its side lie there, over a secure
     * window too. A page's own words and pictures reach the middle, where [SHARE] holds.
     */
    const val SIDE_SHARE = 0.98f
    private const val SIDE = 0.2f
    private const val TOP_BAR = 0.15f

    /** Every [STEP]th pixel of every [STEP]th row is looked at. */
    const val STEP = 4

    /** The bottom of the frame left out, as a share of its height: the navigation bar, which a share still shows. */
    const val BOTTOM_BAR = 0.08f

    /** The cover over a screen that cannot be seen: the whole screen. Its score tells it from the explicit one. */
    val AREA = CoverArea(0f, 0f, 1f, 1f, score = 0f, kind = CoverKind.Person)

    /**
     * Whether the frame ([pixels], [w] x [h], ARGB) shows a secure window: almost every pixel below the status bar
     * ([skipTop] rows) and above the navigation bar is black. Pixels under [covered] (Ruwano's own covers and
     * its button, which the frame shows) are not looked at.
     */
    fun blank(pixels: IntArray, w: Int, h: Int, skipTop: Int, covered: List<CoverArea> = emptyList()): Boolean {
        if (w <= 0 || h <= 0 || pixels.size < w * h) return false
        val top = skipTop.coerceIn(0, h)
        val bottom = (h * (1 - BOTTOM_BAR)).toInt().coerceIn(top, h)
        var looked = 0
        var light = 0
        var aside = 0
        var y = top
        while (y < bottom) {
            val fy = y.toFloat() / h
            var x = 0
            while (x < w) {
                val fx = x.toFloat() / w
                if (covered.none { fx >= it.left && fx < it.right && fy >= it.top && fy < it.bottom }) {
                    looked++
                    val lit = !isDark(pixels[y * w + x])
                    if (lit) light++
                    if (lit && atSide(fx, fy)) aside++
                }
                x += STEP
            }
            y += STEP
        }
        // Covers over most of the frame leave too little to tell.
        val all = ((bottom - top + STEP - 1) / STEP) * ((w + STEP - 1) / STEP)
        if (looked < all / 2) return false
        return light <= looked * (1 - SIDE_SHARE) && light - aside <= looked * (1 - SHARE)
    }

    private fun atSide(fx: Float, fy: Float) = fy > TOP_BAR && (fx < SIDE || fx > 1 - SIDE)

    private fun isDark(p: Int) = (p shr 16 and 0xff) <= DARK && (p shr 8 and 0xff) <= DARK && (p and 0xff) <= DARK
}

/**
 * When the screen is covered whole because it cannot be seen ([SecureScreen]). Under that cover the frame shows
 * the cover, so nothing tells when the secure window is gone. The cover comes down when another screen of an app
 * comes to the front (Android's usage events: going back from WhatsApp's photo is one), when the app reports a
 * scroll (a photo page does not scroll; the page under a closed dialog may), and after a while to look again,
 * for a secure window that went away without another screen coming (a dialog): [knownPeekMs] when screens coming
 * to the front are heard, else [peekMs]. Looking again shows the secure screen for a moment when it is still there. It goes up again when
 * the screen is still black once the frame no longer shows it ([next]'s `settled`).
 *
 * The screen must stay black for [holdMs] first: a screen that is black for a moment while it opens is not covered
 * whole for ten seconds.
 */
class SecureCover(
    private val holdMs: Long = HOLD_MS,
    private val peekMs: Long = PEEK_MS,
    private val knownPeekMs: Long = KNOWN_PEEK_MS,
) {
    /** True while the whole screen is covered. */
    var up = false
        private set

    private var blankSince = -1L
    private var upAt = 0L
    private var upWall = 0L

    /**
     * One tick: [blank] is what the frame shows, [settled] whether it no longer shows a cover that came down. [now]
     * is the running clock, [wall] the phone's date and [screenWall] when a screen of an app last came to the front,
     * on that date (0 when not known), both in ms. [scrolledAt] is when the app last reported a scroll, on the
     * running clock (0 when never). [unseen] is what a picture of the window under the cover told ([ClearWindows],
     * Android 14 and later): true, it still cannot be seen, and the cover need not come down to find out; false, it
     * can be seen now; null, not known. Returns [up].
     */
    fun next(
        blank: Boolean,
        settled: Boolean,
        now: Long,
        wall: Long,
        screenWall: Long,
        scrolledAt: Long = 0L,
        unseen: Boolean? = null,
    ): Boolean {
        if (up) {
            val peek = if (screenWall > 0) knownPeekMs else peekMs
            val peekDue = unseen != true && now - upAt >= peek
            if (unseen == false || screenWall > upWall || scrolledAt > upAt || peekDue) {
                up = false
                blankSince = -1L
            }
            return up
        }
        if (!blank || !settled) {
            blankSince = -1L
            return false
        }
        if (blankSince < 0) blankSince = now
        if (now - blankSince >= holdMs) {
            up = true
            upAt = now
            upWall = wall
            blankSince = -1L
        }
        return up
    }

    fun reset() {
        up = false
        blankSince = -1L
    }

    companion object {
        const val HOLD_MS = 150L
        const val PEEK_MS = 10_000L
        const val KNOWN_PEEK_MS = 30_000L
    }
}

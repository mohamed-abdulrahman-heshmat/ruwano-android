package com.ruwano.launcher.core

/**
 * The clear look: a picture of the app under the covers, without the covers in it.
 *
 * A shared screen shows Ruwano's own covers, so a covered face is not found again: whether it is still there had to be
 * guessed from the screen around it, and covers came down over a face that was there or stayed over one that was gone.
 * From Android 14 an accessibility service may ask for a picture of one window, and Android leaves out whatever lies
 * over that window. Android allows one such picture of a window in a third of a second, so the shared screen still
 * leads (it is quicker, and it is just as clear while no cover is up) and the clear look tells what is under the covers.
 *
 * Pure, so it is unit-tested. The Android side is data/screen/ClearView.
 */
object ClearWindows {
    /** [Other]: windows that hide nothing of the app for a person, such as the covers themselves. */
    enum class Kind { App, Keyboard, System, Other }

    /** One window on the screen, in screen pixels; a higher [layer] is nearer to the person. */
    class Window(val id: Int, val kind: Kind, val layer: Int, val left: Int, val top: Int, val right: Int, val bottom: Int)

    /** The window to take a picture of, and what lies [over] it (the keyboard, the bars), in shares of the screen. */
    class Target(val id: Int, val over: List<CoverArea>)

    /** Where a picture of a window goes on the screen, in screen pixels. */
    data class Place(val left: Int, val top: Int, val right: Int, val bottom: Int)

    /**
     * The app window that a clear look can stand in for the whole screen with, or null when there is none: the front
     * window is a small one (a dialog, a menu, picture-in-picture, split screen), or something large lies over it (the
     * notification shade). The picture would then miss faces a person sees, so the look goes the ordinary way.
     */
    fun pick(windows: List<Window>, w: Int, h: Int): Target? {
        if (w <= 0 || h <= 0) return null
        val app = windows.filter { it.kind == Kind.App }.maxByOrNull { it.layer } ?: return null
        if (share(app, w, h) < WHOLE) return null
        val over = windows.filter { it.layer > app.layer && (it.kind == Kind.Keyboard || it.kind == Kind.System) }
        if (over.any { share(it, w, h) > MUCH }) return null
        return Target(app.id, over.mapNotNull { area(it, w, h) })
    }

    /**
     * Where a picture of [bw] x [bh] pixels of [window] belongs on a [w] x [h] screen: over the whole screen when it is
     * as large as the screen, else over the window. Null when it fits neither (Android scaled the app, or the window
     * changed meanwhile): findings would then land beside the faces.
     */
    fun place(bw: Int, bh: Int, window: Window, w: Int, h: Int): Place? = when {
        near(bw, w) && near(bh, h) -> Place(0, 0, w, h)
        near(bw, window.right - window.left) && near(bh, window.bottom - window.top) ->
            Place(window.left, window.top, window.right, window.bottom)
        else -> null
    }

    /**
     * Whether a person sees through the window ([pixels], ARGB): a sheet or a dialog that fills the screen but draws
     * only a part of it. What shows behind it is not in its picture, so faces there would count as gone.
     */
    fun seeThrough(pixels: IntArray): Boolean {
        var looked = 0
        var clear = 0
        var i = 0
        while (i < pixels.size) {
            looked++
            if (pixels[i] ushr ALPHA_SHIFT < SOLID) clear++
            i += STEP
        }
        return looked == 0 || clear > looked * SEE_THROUGH
    }

    private fun near(a: Int, b: Int) = kotlin.math.abs(a - b) <= SLACK_PX

    private fun share(x: Window, w: Int, h: Int): Float = area(x, w, h)?.area ?: 0f

    private fun area(x: Window, w: Int, h: Int): CoverArea? {
        val a = CoverArea(
            (x.left.toFloat() / w).coerceIn(0f, 1f), (x.top.toFloat() / h).coerceIn(0f, 1f),
            (x.right.toFloat() / w).coerceIn(0f, 1f), (x.bottom.toFloat() / h).coerceIn(0f, 1f), 1f, CoverKind.Person,
        )
        return a.takeIf { it.right > it.left && it.bottom > it.top }
    }

    /** An app window that covers this share of the screen is the screen. */
    private const val WHOLE = 0.85f

    /** Something over the app larger than this hides too much of it (a tall keyboard is under half). */
    private const val MUCH = 0.6f
    private const val SLACK_PX = 4

    /** A prime, so the pixels looked at do not line up in columns. */
    private const val STEP = 37
    private const val SEE_THROUGH = 0.02f
    private const val ALPHA_SHIFT = 24
    private const val SOLID = 250
}

/** How the next look for people is done. */
enum class LookHow {
    /** On the shared screen, as on every Android version. */
    Plain,

    /** On a picture of the app without the covers. */
    Clear,

    /** Not yet: a clear picture is due in a moment, and nothing on the screen changed meanwhile. */
    Wait,
}

/**
 * Whether what a look found may still be shown when the screen changed while it ran. A page that moved once by an
 * unknown amount: no, the next look is right in a moment. A screen that moves all the time (a film that fills it, on a
 * phone whose look takes longer than the time between two frames): every look would be let go and nobody would ever be
 * covered, so from the second look on it is taken as it is, a little behind the picture.
 */
class LateLooks {
    private var dropped = 0

    /** @param changed the page changed since the look's picture was taken; @param left another screen came since. */
    fun usable(changed: Boolean, left: Boolean): Boolean = !left && (!changed || dropped > 0)

    /** A look came back, with the same words as [usable]. */
    fun done(changed: Boolean, left: Boolean) {
        dropped = if (changed && !left) dropped + 1 else 0
    }
}

/**
 * When to take a clear look. Android refuses a second picture of a window within a third of a second. A page that moves
 * is looked at the ordinary way in between, so a new face is not left open for the wait. After a failure the ordinary
 * looks go on alone for a while, longer each time.
 */
class ClearPacing {
    private var askedAt = NEVER
    private var goodAt = NEVER
    private var retryAt = NEVER
    private var failures = 0

    /**
     * @param ready the phone can take clear pictures now
     * @param coversUp covers are on the screen, or may still be in its frames; with none the shared screen is as clear
     * @param moving the newest frame shows a change
     */
    fun how(ready: Boolean, coversUp: Boolean, moving: Boolean, now: Long): LookHow = when {
        !coversUp || !usable(ready, now) -> LookHow.Plain
        due(ready, now) -> LookHow.Clear
        moving -> LookHow.Plain
        else -> LookHow.Wait
    }

    fun usable(ready: Boolean, now: Long): Boolean = ready && now >= retryAt

    fun due(ready: Boolean, now: Long): Boolean = usable(ready, now) && now - askedAt >= GAP_MS

    fun asked(now: Long) {
        askedAt = now
    }

    fun done(ok: Boolean, now: Long) {
        if (ok) {
            failures = 0
            goodAt = now
        } else {
            failures++
            retryAt = now + RETRY_MS * minOf(failures, MAX_STEPS)
        }
    }

    /**
     * Clear looks work here and now. Only they decide then that a cover comes down: an ordinary look cannot see the face
     * under it.
     */
    fun trusted(ready: Boolean, now: Long): Boolean = usable(ready, now) && failures == 0 && now - goodAt <= TRUST_MS

    companion object {
        /** Android's limit is 333 ms between two pictures of one window. */
        const val GAP_MS = 350L
        const val RETRY_MS = 500L
        const val TRUST_MS = 3_000L
        private const val MAX_STEPS = 6

        /** Long ago on any clock, and far from an overflow when it is taken off the time now. */
        private const val NEVER = -1_000_000_000L
    }
}

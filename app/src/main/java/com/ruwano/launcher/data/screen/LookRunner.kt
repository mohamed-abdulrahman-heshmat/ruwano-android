package com.ruwano.launcher.data.screen

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverWho

/**
 * Runs the looks for people on a thread of its own, so the capture loop ([loop]) goes on following the page while
 * a look runs. Everything here is read and written on the capture loop, except the look itself. [epoch] changes
 * when what a running look would find no longer fits the screen; [scrolled] is how far the page has gone since the
 * cover started, in shares of the screen's height (positive: up), so a look's findings can be moved to where the
 * page is when it is done.
 */
internal class LookRunner(
    private val loop: Handler,
    private val detector: () -> PeopleDetector?,
    /** The detector cannot work on this phone (no model loads, or a native error): the cover must end and say so. */
    private val onBroken: () -> Unit = {},
) {
    /** When the look under way started (uptime), for [stuck]. */
    @Volatile private var startedAt = 0L

    /** A look that has not come back for [STUCK_MS]: a native hang. No new face would be looked for again. */
    fun stuck(nowUptime: Long): Boolean = looking && startedAt > 0 && nowUptime - startedAt > 15_000L

    private val thread = HandlerThread("ruwano-detect").apply { start() }
    private val handler = Handler(thread.looper)

    /** A look runs now. */
    private var looking = false

    /** A picture was asked for, for the next look ([ClearView]); no other look starts meanwhile. */
    var asking = false

    val running: Boolean get() = looking || asking
    var epoch = 0
        private set

    /** When [epoch] last changed, on the clock of the frames: a picture taken before that is of the screen before. */
    var invalidatedAt = 0L
        private set

    /** Runs a task on the look's thread, for a picture that is made ready there. */
    val executor = java.util.concurrent.Executor { handler.post(it) }
    var scrolled = 0f
        private set

    /** Where the page was when the look under way began, and whether that look may be ended for a newer one ([moved]). */
    private var startedFrom = 0f
    private var mayStop = false

    @Volatile private var stopAsked = false

    /**
     * The page went on by [share] of the screen's height. A full look at a page that stood still ends then, at its next
     * step: a quick one at the page as it is now finds the faces that came in. It used to run to its end first, and those
     * faces were open for up to 1.8 s (owner's phone, 2026-12-22).
     */
    fun moved(share: Float) {
        scrolled += share
        if (mayStop && kotlin.math.abs(scrolled - startedFrom) > 0.05f) stopAsked = true
    }

    /** As [epoch] and [invalidatedAt], for another screen only ([leave]): what a look found there is never shown here. */
    var places = 0
        private set
    var leftAt = 0L
        private set

    /** The screen is another one, or is covered whole: the look that runs is about what is gone. */
    fun leave() {
        invalidate()
        places++
        leftAt = invalidatedAt
    }

    /** The whole page changed, by a scroll or for another one: a full look at it as it was ends, as in [moved]. */
    fun hurry() {
        if (mayStop) stopAsked = true
    }

    /** When the look under way started ([android.os.SystemClock.elapsedRealtime]); null when none runs. */
    var beganAt: Long? = null
        private set

    /** Looks in a row that failed: an error, or no memory. What they would have found is not known. */
    var failures = 0
        private set

    fun invalidate() {
        epoch++
        if (mayStop) stopAsked = true
        invalidatedAt = android.os.SystemClock.elapsedRealtimeNanos()
    }

    /**
     * Looks at [frame] (held until the look is done); [early] gets the faces as soon as they are found, [done] all. False
     * when no look was started: [done] is then not called. [stoppable]: the look ends early when the page moves on
     * ([moved]); [done] then gets null. [covers]: those that [frame] shows. It gets null for a look that failed too ([failures]): it says nothing about who is
     * there, and an empty list would take covers down over people.
     */
    fun start(
        frame: Frame, who: CoverWho, quick: Boolean, stoppable: Boolean = false, covers: List<CoverArea> = emptyList(),
        early: (List<CoverArea>) -> Unit, done: (List<CoverArea>?) -> Unit,
    ): Boolean {
        if (closed) return false
        val det = detector() ?: return false
        looking = true
        startedAt = android.os.SystemClock.uptimeMillis()
        beganAt = android.os.SystemClock.elapsedRealtime()
        startedFrom = scrolled
        mayStop = stoppable
        stopAsked = false
        frame.retain()
        val posted = handler.post {
            var found: List<CoverArea>? = null
            var failed = true
            try {
                val stop = if (stoppable) ({ stopAsked }) else null
                found = det.find(frame.bitmap, who, quick, stop, covers) { faces -> loop.post { early(faces) } }
                failed = false
                if (det.stopped) found = null
                if (det.broken) loop.post { onBroken() }
            } catch (e: RuntimeException) {
                Log.w("Ruwano", "Look failed", e)
            } catch (e: OutOfMemoryError) {
                // A short phone: this look is let go; the next frame is looked at as usual.
                Log.w("Ruwano", "Look skipped: out of memory", e)
            } catch (e: Error) {
                // A native library that cannot run here (UnsatisfiedLinkError and the like): it took down the whole
                // process, home screen, filter and guard included. The cover ends instead, and says so.
                Log.e("Ruwano", "Look failed for good", e)
                loop.post { onBroken() }
            } finally {
                frame.release()
            }
            loop.post {
                looking = false
                beganAt = null
                mayStop = false
                failures = if (failed) failures + 1 else 0
                done(found)
            }
        }
        // The thread already ended (closed between the check and here): the frame is let go now (audit R17).
        if (!posted) {
            frame.release()
            looking = false
            beganAt = null
            mayStop = false
        }
        return posted
    }

    @Volatile private var closed = false

    /** Runs [last] on the look's thread after a look that is running, then ends the thread. */
    fun close(last: () -> Unit) {
        closed = true
        handler.post {
            last()
            thread.quitSafely()
        }
    }
}

/**
 * Diagnostics only: logs every task on the main thread that takes 30 ms or more (the task's class name and its
 * time), and once every 5 seconds how busy the main thread was. Never content.
 */
internal fun watchMainThread(tag: String) {
    var startedNs = 0L
    var what = ""
    var busyNs = 0L
    var windowStart = System.nanoTime()
    Looper.getMainLooper().setMessageLogging { line ->
        val now = System.nanoTime()
        if (line.startsWith(">>>>>")) {
            startedNs = now
            what = line.substringAfter("} ", line).take(160)
        } else if (line.startsWith("<<<<<") && startedNs != 0L) {
            val took = now - startedNs
            busyNs += took
            if (took >= 30_000_000L) Log.i(tag, "main slow ms=${took / 1_000_000} $what")
            if (now - windowStart >= 5_000_000_000L) {
                Log.i(tag, "main busy=${busyNs * 100 / (now - windowStart)}%")
                busyNs = 0L
                windowStart = now
            }
        }
    }
}

/** Android's lock screen is showing. Asked at most twice a second (it is a call into Android). */
internal class LockWatch(private val context: Context) {
    private var checkedAt = 0L
    private var shown = false

    fun locked(): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - checkedAt >= CHECK_MS) {
            checkedAt = now
            shown = runCatching { context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true }
                .getOrDefault(false)
        }
        return shown
    }

    private companion object {
        const val CHECK_MS = 500L
    }
}

/**
 * Diagnostics only: which part of a tick of the cover loop took long, and whether the tick itself came late. While a tick
 * takes half a second the page goes on without its covers.
 */
internal class Laps {
    private val parts = StringBuilder()
    private var beganAt = 0L
    private var markedAt = 0L
    private var endedAt = 0L

    fun begin() {
        beganAt = android.os.SystemClock.uptimeMillis()
        markedAt = beganAt
        parts.setLength(0)
    }

    /** The part of the tick that is over now was [what]. */
    fun mark(what: String) {
        val now = android.os.SystemClock.uptimeMillis()
        parts.append(' ').append(what).append('=').append(now - markedAt)
        markedAt = now
    }

    /** A line about a tick that took long or began long after the last one ended; null for any other. */
    fun told(): String? {
        val now = android.os.SystemClock.uptimeMillis()
        val gap = if (endedAt == 0L) 0L else beganAt - endedAt
        endedAt = now
        return if (now - beganAt < SLOW_MS && gap < SLOW_MS) null else "tick slow ms=${now - beganAt} since=$gap$parts"
    }

    private companion object {
        const val SLOW_MS = 300L
    }
}

/** Whether the diagnostic lines are on: a debug build, or the log tag set to DEBUG. Read at most once a second. */
internal class DiagSwitch(private val tag: String) {
    private var checkedAt = 0L
    private var isOn = false

    fun on(debuggable: Boolean): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - checkedAt > 1000L) {
            checkedAt = now
            isOn = debuggable || Log.isLoggable(tag, Log.DEBUG)
        }
        return isOn
    }
}

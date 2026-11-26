package com.ruwano.launcher.data.screen

import android.graphics.Bitmap

/** Follows how hot the phone is (Android 10 and later); kept apart so older phones never load it. */
@androidx.annotation.RequiresApi(29)
internal class ThermalWatch(private val power: android.os.PowerManager, private val onChange: (Int) -> Unit) {
    private val listener = android.os.PowerManager.OnThermalStatusChangedListener { onChange(it) }

    fun start() {
        onChange(power.currentThermalStatus)
        power.addThermalStatusListener(listener)
    }

    fun stop() = power.removeThermalStatusListener(listener)
}

/** A captured frame, given back to the system when the capture loop and the cover windows are both done with it. */
internal class Frame(val bitmap: Bitmap, private val done: (Bitmap) -> Unit) {
    private var users = 1

    @Synchronized fun retain() {
        users++
    }

    @Synchronized fun release() {
        if (--users == 0) done(bitmap)
    }
}

/**
 * Bitmaps of the capture's size, given back when nobody uses them any more and filled again with the next
 * frame. A new 2.6 MB bitmap for every frame, several a second while the page moves, kept Android collecting
 * garbage every few seconds ("GC freed 6MB" in the owner's phone's log). Used by the capture loop and the
 * main thread; nothing keeps a frame after a call (the models and covers copy what they need at once).
 */
internal class Bitmaps {
    private val free = ArrayDeque<Bitmap>()

    /** A free bitmap of this size, if one is kept. Bitmaps of the other size (padded or not) stay. */
    @Synchronized fun take(w: Int, h: Int): Bitmap? {
        free.removeAll { it.isRecycled }
        val i = free.indexOfLast { it.width == w && it.height == h }
        return if (i < 0) null else free.removeAt(i)
    }

    /** Kept for the next frame; when full, the oldest goes, so a size from before a rotation does not stay. */
    @Synchronized fun give(b: Bitmap) {
        if (b.isRecycled) return
        if (!b.isMutable) {
            b.recycle()
            return
        }
        if (free.size >= KEEP) free.removeFirst().recycle()
        free.addLast(b)
    }

    @Synchronized fun clear() {
        free.forEach { it.recycle() }
        free.clear()
    }

    private companion object {
        /**
         * The held frame, one a full look took meanwhile, one the covers still copy from, one spare, and on
         * phones that pad rows the padded copy the next frame is read into.
         */
        const val KEEP = 5
    }
}

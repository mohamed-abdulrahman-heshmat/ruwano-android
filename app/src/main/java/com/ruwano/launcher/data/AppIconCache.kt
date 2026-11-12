package com.ruwano.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * High-performance, in-memory cache for app icons as Compose [ImageBitmap].
 * Preloads icons in the background when the app catalog loads, so UI scrolling
 * has zero binder calls, zero disk I/O, and buttery smooth 60/120 FPS performance.
 */
object AppIconCache {
    private val memoryCache = ConcurrentHashMap<String, ImageBitmap>()

    fun get(packageName: String): ImageBitmap? = memoryCache[packageName]

    fun load(context: Context, packageName: String): ImageBitmap? {
        memoryCache[packageName]?.let { return it }
        return try {
            val pm = context.packageManager
            val drawable = pm.getApplicationIcon(packageName)
            val bitmap = drawableToBitmap(drawable)
            val imageBitmap = bitmap.asImageBitmap()
            memoryCache[packageName] = imageBitmap
            imageBitmap
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load an app icon", e)
            null
        }
    }

    /** Preload a collection of package icons on a background thread. */
    fun preload(context: Context, packageNames: Collection<String>) {
        val pm = context.packageManager
        for (pkg in packageNames) {
            if (memoryCache.containsKey(pkg)) continue
            try {
                val drawable = pm.getApplicationIcon(pkg)
                val bitmap = drawableToBitmap(drawable)
                memoryCache[pkg] = bitmap.asImageBitmap()
            } catch (expected: Exception) {
                // No icon for this app (removed meanwhile, or a broken icon): the list shows its first letter.
            }
        }
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width in 1..144 && bmp.height in 1..144) {
                return bmp
            }
            return Bitmap.createScaledBitmap(bmp, 96, 96, true)
        }
        val width = if (drawable.intrinsicWidth in 1..192) drawable.intrinsicWidth else 96
        val height = if (drawable.intrinsicHeight in 1..192) drawable.intrinsicHeight else 96
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    fun clear() {
        memoryCache.clear()
    }
}

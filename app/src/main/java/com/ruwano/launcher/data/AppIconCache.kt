package com.ruwano.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory cache of app icons as Compose [ImageBitmap], used only while "Show app icons" is on (off by default).
 * The launcher preloads every icon on a background thread when the setting is turned on, so scrolling makes no
 * binder calls, and clears the cache when it is turned off.
 */
object AppIconCache {
    private val memoryCache = ConcurrentHashMap<String, ImageBitmap>()

    /**
     * Goes up when icons were added or dropped. Rows read icons through [rememberAppIcon], which reads this, so
     * a row drawn before its icon was loaded shows it as soon as it is (before, it kept the first letter).
     */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun get(packageName: String): ImageBitmap? = memoryCache[packageName]

    /** Atomic: icons are added on the loading thread while a package change drops one on the main thread. */
    private fun bump() = _version.update { it + 1 }

    fun load(context: Context, packageName: String): ImageBitmap? {
        memoryCache[packageName]?.let { return it }
        return try {
            val pm = context.packageManager
            val drawable = pm.getApplicationIcon(packageName)
            val bitmap = drawableToBitmap(drawable)
            val imageBitmap = bitmap.asImageBitmap()
            memoryCache[packageName] = imageBitmap
            bump()
            imageBitmap
        } catch (e: Exception) {
            // Not the error itself: its message names the app.
            Log.w(TAG, "Failed to load an app icon: ${e.javaClass.simpleName}")
            null
        }
    }

    /** Preload a collection of package icons on a background thread. */
    fun preload(context: Context, packageNames: Collection<String>) {
        val pm = context.packageManager
        var added = 0
        for (pkg in packageNames) {
            if (memoryCache.containsKey(pkg)) continue
            try {
                val drawable = pm.getApplicationIcon(pkg)
                val bitmap = drawableToBitmap(drawable)
                memoryCache[pkg] = bitmap.asImageBitmap()
                // The first screenful shows early instead of after every icon of the phone was loaded.
                if (++added % SHOW_EVERY == 0) bump()
            } catch (expected: Exception) {
                // No icon for this app (removed meanwhile, or a broken icon): the row shows the name alone.
            }
        }
        if (added % SHOW_EVERY != 0) bump()
    }

    /** One app changed (installed, updated, removed): only its icon is loaded again. */
    fun forget(packageName: String) {
        if (memoryCache.remove(packageName) != null) bump()
    }

    private const val SHOW_EVERY = 12
    private const val MAX_PX = 96

    /**
     * Icons are drawn at 30-56 dp; [MAX_PX] covers that on a 3x screen's list rows. Larger icons (adaptive icons
     * report up to 192 px) only cost memory and time to put on screen.
     */
    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width in 1..MAX_PX && bmp.height in 1..MAX_PX) {
                return bmp
            }
            return Bitmap.createScaledBitmap(bmp, MAX_PX, MAX_PX, true)
        }
        val width = if (drawable.intrinsicWidth in 1..MAX_PX) drawable.intrinsicWidth else MAX_PX
        val height = if (drawable.intrinsicHeight in 1..MAX_PX) drawable.intrinsicHeight else MAX_PX
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    fun clear() {
        memoryCache.clear()
        bump()
    }
}

/** The icon of [packageName] from [AppIconCache], or null (the row shows the name alone) until it is loaded. */
@Composable
fun rememberAppIcon(packageName: String): ImageBitmap? {
    val version by AppIconCache.version.collectAsState()
    return remember(packageName, version) { AppIconCache.get(packageName) }
}

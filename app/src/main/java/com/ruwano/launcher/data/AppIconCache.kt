package com.ruwano.launcher.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * In-memory cache of app icons as Compose [ImageBitmap], used only while "Show app icons" is on (off by default).
 * [start] is the one place icons are loaded: on its own thread, for every app in [AppCatalog], whenever the setting
 * is on or the list changes; turning the setting off lets them go. Screens only read the cache, so scrolling makes
 * no binder calls, and a cover in another activity finds the icon already there.
 */
object AppIconCache {
    private val started = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Once per process, from [com.ruwano.launcher.RuwanoApp]. */
    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val app = context.applicationContext
        scope.launch {
            combine(AppPrefsStore.showIcons, AppCatalog.apps) { on, apps -> on to apps }.collectLatest { (on, apps) ->
                if (on) preload(app, apps.map { it.packageName }) else clear()
            }
        }
    }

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

    /**
     * Loads the icons not loaded yet, on [scope]'s thread only. It stops between icons when cancelled: turning icons off
     * or a new list of apps then takes effect at once, not after every icon of the phone was drawn for nothing.
     */
    private suspend fun preload(context: Context, packageNames: Collection<String>) {
        val pm = context.packageManager
        var added = 0
        try {
            for (pkg in packageNames) {
                currentCoroutineContext().ensureActive()
                if (memoryCache.containsKey(pkg)) continue
                try {
                    val bitmap = runCatching { drawableToBitmap(pm.getApplicationIcon(pkg)) }
                        // Some apps' own icon cannot be drawn into a bitmap; their launcher activity's icon usually can.
                        .recoverCatching { drawableToBitmap(launcherIcon(pm, pkg) ?: throw it) }
                        .getOrThrow()
                    memoryCache[pkg] = bitmap.asImageBitmap()
                    // The first screenful shows early instead of after every icon of the phone was loaded.
                    if (++added % SHOW_EVERY == 0) bump()
                } catch (e: Exception) {
                    // I-02: no icon (removed meanwhile, or a broken drawable). The row shows the app's first letter in
                    // the same circle. Logged on the phone only, with the kind of failure and no package name.
                    Log.w("AppIconCache", "Icon could not be drawn: ${e.javaClass.simpleName}")
                }
            }
        } finally {
            // Also when the load was stopped partway: icons added since the last bump must still show.
            if (added % SHOW_EVERY != 0) bump()
        }
    }

    /** One app changed (installed, updated, removed): only its icon is loaded again. */
    fun forget(context: Context, packageName: String) {
        if (memoryCache.remove(packageName) != null) bump()
        // Loaded again at once: the list of apps may not change (an update keeps the same entry), and then nothing
        // else would load it, so the row kept the first letter for good (phone test: Files, CloudVeil Messenger).
        if (AppPrefsStore.showIcons.value) {
            val app = context.applicationContext
            scope.launch {
                preload(app, listOf(packageName))
                // Icons turned off while it loaded (the cache was cleared meanwhile): drop what this put back.
                if (!AppPrefsStore.showIcons.value && memoryCache.remove(packageName) != null) bump()
            }
        }
    }

    private fun launcherIcon(pm: android.content.pm.PackageManager, pkg: String): Drawable? {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        return pm.queryIntentActivities(main, 0).firstOrNull()?.loadIcon(pm)
    }

    private const val SHOW_EVERY = 12
    private const val MAX_PX = 96

    /**
     * I-01: one shape for every icon, Ruwano's own soft square rather than whatever mask the phone maker chose.
     * It echoes the search field and the cards (owner's choice: a soft square over a circle).
     * - An adaptive icon: both layers drawn at their full 108-unit size, so the visible 72 units fill the square.
     * - A legacy icon (any shape of its own): shrunk to [LEGACY_SCALE] of the square and set on a neutral plate,
     *   never stretched or cut.
     * Always [MAX_PX] square: icons are drawn at 32-56 dp, which that covers on a 3x screen.
     */
    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val size = MAX_PX
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val corner = size * CORNER_SHARE
        val shape = Path().apply { addRoundRect(0f, 0f, size.toFloat(), size.toFloat(), corner, corner, Path.Direction.CW) }
        canvas.clipPath(shape)
        if (drawable is AdaptiveIconDrawable) {
            // The layers are 108 units with the icon in the middle 72: draw them half again as large, centred.
            val extra = size / 4
            drawable.background?.let { it.setBounds(-extra, -extra, size + extra, size + extra); it.draw(canvas) }
            drawable.foreground?.let { it.setBounds(-extra, -extra, size + extra, size + extra); it.draw(canvas) }
        } else {
            canvas.drawPaint(Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PLATE })
            val inner = (size * LEGACY_SCALE).toInt()
            val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: inner
            val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: inner
            // Keeps the icon's own proportions inside the inner square.
            val scale = inner.toFloat() / maxOf(w, h)
            val dw = (w * scale).toInt()
            val dh = (h * scale).toInt()
            val left = (size - dw) / 2
            val top = (size - dh) / 2
            drawable.setBounds(left, top, left + dw, top + dh)
            drawable.draw(canvas)
        }
        return bitmap
    }

    /** Corner radius as a share of the icon's side: 8dp on a 32dp row icon, as in AppIcon's ICON_SHAPE. */
    private const val CORNER_SHARE = 0.25f

    /** The share of the square a legacy icon takes: about the 66 of 108 units that adaptive icons keep safe. */
    private const val LEGACY_SCALE = 0.64f

    /** The plate behind legacy icons: the lightest color of the palette, which suits icons drawn for light backgrounds. */
    private val PLATE = com.ruwano.launcher.ui.RuwanoTextPrimary.toArgb()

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

package com.ruwano.launcher.data.screen

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ruwano.launcher.MainActivity
import com.ruwano.launcher.R
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Covers faces and people on the screen. With the person's consent Android shares the screen with this
 * service; each frame is checked on the phone and found areas get a pixelated cover on top. Nothing is
 * recorded, stored or sent. Android shows its own "sharing your screen" mark while it runs, and anyone can
 * stop it from there.
 */
class ScreenCoverService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var windows: CoverWindows? = null
    private var detector: PeopleDetector? = null
    private val tracker = CoverTracker()
    private val main = Handler(Looper.getMainLooper())
    private val worker = HandlerThread("ruwano-cover").apply { start() }
    private val loop = Handler(worker.looper)
    @Volatile private var stopped = false
    @Volatile private var screenW = 0
    @Volatile private var screenH = 0

    /** Guards [reader]: the capture loop reads it while a rotation replaces it. */
    private val readerLock = Any()

    private val onStop = object : MediaProjection.Callback() {
        override fun onStop() = stopSelf()
    }

    private val tick = object : Runnable {
        override fun run() {
            if (stopped) return
            val started = System.currentTimeMillis()
            try {
                step()
            } catch (e: RuntimeException) {
                Log.w(TAG, "Screen cover frame failed", e)
            }
            val spent = System.currentTimeMillis() - started
            loop.postDelayed(this, max(10L, 1000L / CoverRules.FPS - spent))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (projection != null) return START_NOT_STICKY
        val code = intent?.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_DATA)
        }
        if (code != Activity.RESULT_OK || data == null || !begin(code, data)) stopSelf()
        return START_NOT_STICKY
    }

    private fun begin(code: Int, data: Intent): Boolean {
        // Android requires the foreground notice before the screen can be shared.
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
        try {
            ServiceCompat.startForeground(this, NOTICE_ID, notice(), type)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Screen cover could not start", e)
            return false
        }
        val mp = runCatching { getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data) }.getOrNull()
            ?: return false
        projection = mp
        mp.registerCallback(onStop, main)
        val m = metrics()
        screenW = m.widthPixels
        screenH = m.heightPixels
        val w = max(2, (screenW * SCALE).roundToInt())
        val h = max(2, (screenH * SCALE).roundToInt())
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        reader = r
        display = try {
            mp.createVirtualDisplay(
                "ruwano-cover", w, h, m.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, main,
            )
        } catch (e: RuntimeException) {
            // Android 14+ refuses a consent that was already used.
            Log.e(TAG, "Screen cover could not open the capture", e)
            return false
        }
        windows = CoverWindows(this, getSystemService(WindowManager::class.java))
        detector = PeopleDetector(this)
        _running.value = true
        loop.post(tick)
        return true
    }

    /** The phone was turned: capture and cover at the new size, and drop covers placed for the old one. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val d = display ?: return
        val m = metrics()
        if (m.widthPixels == screenW && m.heightPixels == screenH) return
        val w = max(2, (m.widthPixels * SCALE).roundToInt())
        val h = max(2, (m.heightPixels * SCALE).roundToInt())
        try {
            val next = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            synchronized(readerLock) {
                val old = reader
                d.resize(w, h, m.densityDpi)
                d.surface = next.surface
                reader = next
                old?.close()
                screenW = m.widthPixels
                screenH = m.heightPixels
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Screen cover could not follow the rotation", e)
        }
        windows?.clear()
        loop.post { tracker.reset() }
    }

    private fun step() {
        val frame = grab() ?: return
        val found = CoverRules.keep(detector?.find(frame).orEmpty())
        val covers = tracker.update(grid(frame), found, System.currentTimeMillis()).map { CoverRules.grow(it) }
        val w = screenW
        val h = screenH
        if (covers.isEmpty()) {
            frame.recycle()
            main.post { if (!stopped) windows?.clear() }
            return
        }
        main.post {
            // The covers copy the parts they need, so the frame's memory is given back at once instead of
            // waiting for the garbage collector (eight full frames arrive every second).
            if (!stopped) windows?.show(covers, w, h, frame, SCALE)
            frame.recycle()
        }
    }

    /** Copies the newest frame into a bitmap (some phones pad each row). */
    private fun grab(): Bitmap? {
        return synchronized(readerLock) { grabLocked() }
    }

    private fun grabLocked(): Bitmap? {
        val image = runCatching { reader?.acquireLatestImage() }.getOrNull() ?: return null
        return try {
            val plane = image.planes[0]
            val padding = plane.rowStride - plane.pixelStride * image.width
            val padded = Bitmap.createBitmap(image.width + padding / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            if (padding == 0) padded else Bitmap.createBitmap(padded, 0, 0, image.width, image.height).also { padded.recycle() }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Frame copy failed", e)
            null
        } finally {
            image.close()
        }
    }

    private fun grid(frame: Bitmap): IntArray {
        val small = Bitmap.createScaledBitmap(frame, GRID, GRID, true)
        val px = IntArray(GRID * GRID)
        small.getPixels(px, 0, GRID, 0, 0, GRID, GRID)
        small.recycle()
        return IntArray(px.size) { i ->
            val c = px[i]
            (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
        }
    }

    private fun metrics(): DisplayMetrics {
        val dm = DisplayMetrics()
        val wm = getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            dm.widthPixels = b.width()
            dm.heightPixels = b.height()
            dm.densityDpi = resources.displayMetrics.densityDpi
        } else {
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        }
        return dm
    }

    private fun notice(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.cover_channel), NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(
            this, NOTICE_ID, MainActivity.homeIntent(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle(getString(R.string.cover_notification))
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopped = true
        loop.removeCallbacks(tick)
        main.post { windows?.clear() }
        display?.release()
        synchronized(readerLock) {
            reader?.close()
            reader = null
        }
        projection?.unregisterCallback(onStop)
        projection?.stop()
        loop.post {
            detector?.close()
            worker.quitSafely()
        }
        tracker.reset()
        _running.value = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Ruwano"
        private const val SCALE = 0.5f
        private const val GRID = 16
        private const val NOTICE_ID = 44
        private const val CHANNEL = "ruwano_cover"
        private const val ACTION_STOP = "com.ruwano.launcher.STOP_COVER"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        fun start(context: Context, code: Int, data: Intent) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ScreenCoverService::class.java).putExtra(EXTRA_CODE, code).putExtra(EXTRA_DATA, data),
            )
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ScreenCoverService::class.java).setAction(ACTION_STOP))
        }
    }
}

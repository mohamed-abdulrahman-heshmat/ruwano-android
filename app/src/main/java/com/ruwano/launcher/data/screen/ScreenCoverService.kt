package com.ruwano.launcher.data.screen

import android.app.Activity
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
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverGender
import com.ruwano.launcher.core.CoverKind
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverSettings
import com.ruwano.launcher.core.CoverTracker
import com.ruwano.launcher.core.CoverWho
import com.ruwano.launcher.core.JudgeLevel
import com.ruwano.launcher.core.PeopleJudge
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    private var judge: PeopleJudgeWorker? = null
    private val power by lazy { getSystemService(android.os.PowerManager::class.java) }
    private val debuggable by lazy { applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 }
    private var lastDebugLog = 0L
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
            // Screen off: nothing to cover. Look again in a second instead of eight times a second.
            if (!power.isInteractive) {
                loop.postDelayed(this, IDLE_MS)
                return
            }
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
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }
        if (code != Activity.RESULT_OK || data == null || !begin(code, data)) stopSelf()
        return START_NOT_STICKY
    }

    private fun begin(code: Int, data: Intent): Boolean {
        // Android requires the foreground notice before the screen can be shared.
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
        try {
            // The same notice as the other protection services, so only one line shows.
            ServiceCompat.startForeground(this, com.ruwano.launcher.data.NoticeIds.PROTECTION, com.ruwano.launcher.data.protectionNotice(this), type)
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
        CoverSettingsStore.init(this)
        windows = CoverWindows(this, getSystemService(WindowManager::class.java))
        detector = PeopleDetector(this)
        judge = PeopleJudgeWorker(applicationContext)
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
        loop.post {
            tracker.reset()
            judge?.memory?.reset()
        }
    }

    private fun step() {
        val frame = grab() ?: return
        val settings = CoverSettingsStore.settings.value
        val now = System.currentTimeMillis()
        val level = PeopleJudge.levelOf(settings.sensitivity)
        // Faces and people are both looked for: women or men are judged from both, explicit pictures from people.
        val kept = CoverRules.keep(detector?.find(frame, CoverWho.Both).orEmpty(), settings.sensitivity.strictness)
        val w = judge
        val (chosen, toJudge) = chooseByGender(kept, settings, level, frame.width, now)
        val byKind = chosen.filter { settings.who.takes(it.kind) }
        val people = kept.filter { PeopleJudge.personCounts(it) }
        val checkAdult = settings.adult && w != null && w.adultDue(now)
        w?.submit(frame, toJudge, if (checkAdult) listOf(PeopleJudgeWorker.WHOLE) + people.take(ADULT_PEOPLE) else emptyList(), level)
        val adult = if (settings.adult && w != null) w.adultCovers(people, now) else emptyList()
        val found = byKind + adult.filter { a -> byKind.none { CoverRules.overlap(it, a) > SAME_AREA } }
        logDebug(kept, toJudge.size, found.size, adult.size, now)
        val covers = tracker.update(grid(frame), found, now).map { if (it.area >= WHOLE_SCREEN) it else CoverRules.grow(it) }
        val sw = screenW
        val sh = screenH
        if (covers.isEmpty()) {
            frame.recycle()
            main.post { if (!stopped) windows?.clear() }
            return
        }
        main.post {
            // The covers copy the parts they need, so the frame's memory is given back at once instead of
            // waiting for the garbage collector (eight full frames arrive every second).
            if (!stopped) windows?.show(covers, sw, sh, frame, SCALE, settings)
            frame.recycle()
        }
    }

    /**
     * The areas the women / men choice covers, and the areas CLIP still has to judge (largest first).
     * With "everyone", or while CLIP is not available (it loads in a few seconds) or at all, everyone is covered.
     */
    private fun chooseByGender(
        kept: List<CoverArea>,
        settings: CoverSettings,
        level: JudgeLevel,
        frameW: Int,
        now: Long,
    ): Pair<List<CoverArea>, List<CoverArea>> {
        val w = judge
        if (settings.gender == CoverGender.All || w == null || !w.ready) return kept to emptyList()
        val annotated = w.memory.annotate(kept, now)
        val toJudge = annotated.filter { PeopleJudge.needsJudging(it, frameW) && it.female == null }.sortedByDescending { it.area }
        val selected = PeopleJudge.select(annotated, settings.gender, level, frameW)
        // A cover put up while its face was waiting for CLIP comes down once CLIP clears it: the face is
        // under the cover now, so it would not be found again to say so. Only a waiting cover (female == null)
        // comes down this way. One that went up on CLIP's word stays until the screen around it changes: a
        // later frame that finds the face without its body, or the body without its face, can judge the same
        // person differently, and that must not uncover them.
        tracker.drop { cover ->
            val judged = w.memory.annotate(listOf(cover), now).single()
            cover.female == null && judged.female != null &&
                PeopleJudge.select(listOf(judged), settings.gender, level, frameW).isEmpty() &&
                selected.none { CoverRules.overlap(it, cover) > SAME_PERSON }
        }
        return selected to toJudge
    }

    private fun CoverWho.takes(kind: CoverKind): Boolean = when (this) {
        CoverWho.Both -> true
        CoverWho.Faces -> kind == CoverKind.Face
        CoverWho.People -> kind == CoverKind.Person
    }

    /** Debug builds only, once a second: boxes and scores, never pictures or app names. */
    private fun logDebug(kept: List<CoverArea>, judging: Int, covers: Int, adult: Int, now: Long) {
        if (!debuggable || now - lastDebugLog < DEBUG_LOG_MS) return
        lastDebugLog = now
        val w = judge
        val seen = (w?.memory?.annotate(kept, now) ?: kept).joinToString { x ->
            "%s[%.2f,%.2f,%.2f,%.2f s=%.2f f=%s c=%s]".format(x.kind.name.take(1), x.left, x.top, x.right, x.bottom, x.score, x.female, x.child)
        }
        Log.d("RuwanoCover", "ready=${w?.ready} judge=$judging covers=$covers adult=$adult kept=$seen")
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
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
        }
        return dm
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
            judge?.close()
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
        private const val ADULT_PEOPLE = 3
        private const val SAME_AREA = 0.8f
        private const val SAME_PERSON = 0.4f
        private const val WHOLE_SCREEN = 0.99f
        private const val DEBUG_LOG_MS = 1000L
        private const val IDLE_MS = 1000L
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

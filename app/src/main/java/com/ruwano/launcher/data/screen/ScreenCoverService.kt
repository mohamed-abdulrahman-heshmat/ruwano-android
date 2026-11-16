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
import com.ruwano.launcher.core.CoverGhosts
import com.ruwano.launcher.core.CoverPacing
import com.ruwano.launcher.core.CoverPass
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverSettings
import com.ruwano.launcher.core.CoverTracker
import com.ruwano.launcher.core.CoverWho
import com.ruwano.launcher.core.FaceLook
import com.ruwano.launcher.core.FrameCells
import com.ruwano.launcher.core.JudgeLevel
import com.ruwano.launcher.core.OpenView
import com.ruwano.launcher.core.PeopleJudge
import com.ruwano.launcher.core.ScrollShift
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
    private val pacing = CoverPacing()
    private val ghosts = CoverGhosts()
    private var judge: PeopleJudgeWorker? = null

    // The fields below belong to the capture loop thread.

    /** The newest frame. Kept so that an answer that comes later can be applied without waiting for a new one. */
    private var held: Frame? = null
    private var lastCells: IntArray? = null
    private var pixels = IntArray(0)

    /** The pixels of the frame before [pixels], for [OpenView]. */
    private var prevPixels = IntArray(0)

    /** Since when the covers leave nothing of the page open (0 when they do). See [BLIND_HOLD_MS]. */
    private var blindSince = 0L

    /** How long the last search for people took, and the last look between covers: for the diagnostic line. */
    private var lastDetectMs = 0L

    /** Quick looks in a row while the screen keeps changing (see [look]). */
    private var quickInARow = 0

    /** Height of Android's status bar in screen pixels, left out of the change test ([FrameCells.of]). */
    private val statusBarPx by lazy {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id != 0) resources.getDimensionPixelSize(id) else 0
    }

    /** The last scroll [followScroll] measured, in frame pixels (0: none), for the diagnostic line. */
    private var lastShift = 0

    /** For the diagnostic line: what the last look found and dropped, and answers the last check let go. */
    private var lastFound = ""
    private var lastVerified = 0

    /** Faces waiting for CLIP that the last frame showed under a cover (so not cut out), for the diagnostic line. */
    private var lastHiddenWaiting = 0
    private var lastOpen: OpenView.Change? = null

    /** What was found on the screen as it is now; grows while a still screen is looked at piece by piece. */
    private var seen: List<CoverArea> = emptyList()

    /** The covers on the screen now. */
    private var shown: List<CoverArea> = emptyList()

    /** The covers of the last few ticks: a frame can still show the ones before [shown]. */
    private val lately = ArrayDeque<List<CoverArea>>()

    /** A cover came down or shrank: what it hid is looked at once the frame without it arrives. */
    private var revealed = false
    private var lastSettings: CoverSettings? = null

    /** The last tick left something for a later one: areas CLIP has not judged, an explicit check not done. */
    private var owed = false
    private var appliedAnswers = 0
    private var adultChecked = false

    @Volatile private var thermal = 0
    private var thermalWatch: ThermalWatch? = null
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

    /** Android ended the screen sharing (its own stop control, a lock, another capture), not Ruwano's switch. */
    @Volatile private var endedByAndroid = false

    private val onStop = object : MediaProjection.Callback() {
        override fun onStop() {
            endedByAndroid = true
            stopSelf()
        }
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
                pass()
            } catch (e: RuntimeException) {
                Log.w(TAG, "Screen cover frame failed", e)
            }
            val spent = System.currentTimeMillis() - started
            loop.postDelayed(this, max(10L, CoverPacing.intervalMs(thermal) - spent))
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
        if (Build.VERSION.SDK_INT >= 29) thermalWatch = ThermalWatch(power) { thermal = it }.also { it.start() }
        _running.value = true
        if (diagnostics()) watchMainThread()
        CoverReminder.started(this)
        com.ruwano.launcher.data.clearCoverOffNotice(this)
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
            pacing.reset()
            lastCells = null
            blindSince = 0L
            seen = emptyList()
            shown = emptyList()
            lately.clear()
            ghosts.reset()
        }
    }

    /**
     * One tick. Android sends a new frame only when the screen changed, so most ticks on a still screen have
     * none. [CoverPacing] decides what the tick does: look for people, go on with what was found (an answer
     * from CLIP or the explicit-picture check is owed), or nothing.
     */
    private fun pass() {
        // Ruwano's own screens and Android's lock screen are never covered: the owner asked for nothing to be
        // covered there, and the lock screen's clock and face-unlock picture were taken for faces.
        if (OwnScreens.showing || locked()) {
            ownScreen()
            return
        }
        val fresh = grab()
        if (fresh != null) {
            held?.release()
            held = Frame(fresh.bitmap)
        }
        // A cover that just came down can still be in the frame: see [CoverGhosts].
        val settled = ghosts.settled(fresh?.drawnNs, System.nanoTime())
        val frame = held ?: return
        val settings = CoverSettingsStore.settings.value
        val w = judge
        w?.want(clip = settings.gender != CoverGender.All, adult = settings.adult)
        var changed = settings != lastSettings
        var relook = false
        lastSettings = settings
        if (fresh != null && differs(fresh.bitmap)) changed = true
        // What a cover hid is looked at on the first frame that shows the screen without it.
        if (revealed && settled) {
            relook = true
            revealed = false
        }
        val answers = w?.answers ?: 0
        val waiting = owed || answers != appliedAnswers || w?.isBusy == true
        val turns = detector?.turns(frame.bitmap.width, frame.bitmap.height) ?: 1
        val decision = pacing.next(changed || relook, waiting, turns)
        logPass(decision, fresh != null, changed, waiting)
        when (decision) {
            CoverPass.Rest -> return
            CoverPass.Detect -> look(frame.bitmap, settings, changed, changed || relook)
            CoverPass.Reuse -> Unit
        }
        if (changed || relook) adultChecked = false
        appliedAnswers = answers
        owed = step(frame, settings, changed)
    }

    /**
     * Looks for people on [bitmap]. A screen that is changing ([fresh]) gets quick looks (sure faces, 0.15-0.3 s
     * on the owner's phone), so covers keep up with it; the full looks (1.5-2.2 s there, small faces and people)
     * follow once it is still. Before, every other look was a full one: during and right after a swipe the
     * capture stood still for two seconds, no scroll was measured, and women who scrolled out from under their
     * covers stayed open that long (owner's phone, 2026-11-17). A screen that never stops changing (a video)
     * still gets a full look after [QUICK_IN_A_ROW] quick ones.
     */
    private fun look(bitmap: Bitmap, settings: CoverSettings, changed: Boolean, fresh: Boolean) {
        val t0 = android.os.SystemClock.elapsedRealtime()
        val quick = fresh && quickInARow < QUICK_IN_A_ROW
        quickInARow = if (quick) quickInARow + 1 else 0
        // What lies under a cover is the cover, not the screen: it is not found a second time.
        val raw = detector?.find(bitmap, looksFor(settings), quick).orEmpty()
        val notUnder = raw.filterNot { CoverRules.hidden(it, shown) }
        val found = notUnder.filterNot { ghosts.hides(it) }
        lastFound = "found=${raw.size}-under${raw.size - notUnder.size}-ghost${notUnder.size - found.size}"
        lastDetectMs = android.os.SystemClock.elapsedRealtime() - t0
        // A still screen gives the same findings again; only new ones are added.
        seen = if (changed) found else (seen + found).distinct().takeLast(MAX_SEEN)
    }

    /**
     * What the detectors look for. Women or men are judged from faces and people, and explicit pictures
     * from people, so both are needed then. With "everyone" and explicit pictures off, only what the person
     * chose to cover is looked for, and the other model is never loaded.
     */
    private fun looksFor(settings: CoverSettings): CoverWho =
        if (settings.gender == CoverGender.All && !settings.adult) settings.who else CoverWho.Both

    /**
     * Whether [fresh] shows something else than the frame before it. Putting up, moving or redrawing a cover
     * also gives a new frame; only a change outside the covers counts. Tells the tracker when the change is
     * a whole new screen.
     */
    private fun differs(fresh: Bitmap): Boolean {
        val swap = prevPixels
        prevPixels = pixels
        pixels = swap
        val cells = cells(fresh)
        val last = lastCells
        lastCells = cells
        if (last == null) return true
        val covered = lately.flatten()
        if (FrameCells.newScreen(last, cells, covered)) tracker.newScreen()
        if (!FrameCells.same(last, cells, covered)) {
            blindSince = 0L
            followScroll(fresh.width, fresh.height, covered)
            return true
        }
        // The cells saw no change, but covers may hide most of the screen: look at the real pixels between them.
        return shown.isNotEmpty() && prevPixels.size == pixels.size && movedUnderCovers(fresh.width, fresh.height, covered)
    }

    /**
     * The page scrolled: the covers move with it and stay over their faces ([CoverTracker.shift]), and CLIP's
     * answers move with it, so faces keep them instead of waiting (covered) for CLIP again ([ScrollShift]). A
     * scroll that cannot be measured moves nothing: an answer then stays only where its place still shows the
     * same picture ([JudgeMemory.verify]), and covers stay until the screen around them changes.
     */
    private fun followScroll(w: Int, h: Int, covered: List<CoverArea>) {
        if (prevPixels.size != pixels.size) return
        val dy = ScrollShift.estimate(prevPixels, pixels, w, h, covered)
        lastShift = dy ?: 0
        if (diagnostics()) Log.i(DIAG_TAG, if (dy == null) "scroll unmeasured ${ScrollShift.lastWhy}" else "scroll dy=$dy")
        if (dy == null) return
        tracker.shift(dy.toFloat() / h)
        judge?.memory?.shift(dy.toFloat() / h)
    }

    /**
     * For a screen the covers fill (see [OpenView]): true when the page moved under them, or when nothing of it
     * is open and the covers have not been looked at again for [BLIND_HOLD_MS]. The covers then come down on
     * the next look unless found again.
     */
    private fun movedUnderCovers(w: Int, h: Int, covered: List<CoverArea>): Boolean {
        val open = OpenView.compare(prevPixels, pixels, w, h, covered)
        lastOpen = open
        if (!OpenView.mostlyCovered(open, w, h)) {
            blindSince = 0L
            return false
        }
        if (OpenView.moved(open)) {
            // The page moved under covers that fill the screen: they belong to what was there before.
            logOpen("moved-under-covers", open)
            blindSince = 0L
            tracker.newScreen()
            judge?.memory?.reset()
            return true
        }
        if (!OpenView.blind(open, w, h)) {
            blindSince = 0L
            return false
        }
        // Nothing of the page is open, so a scroll cannot be seen at all. The covers are looked at again after a
        // while instead of staying for good. Android sends frames only when something on the screen changed.
        val now = android.os.SystemClock.elapsedRealtime()
        if (blindSince == 0L) blindSince = now
        if (now - blindSince < BLIND_HOLD_MS) return false
        logOpen("blind-recheck", open)
        blindSince = 0L
        tracker.newScreen()
        return true
    }

    /**
     * One of Ruwano's own screens is in front: nothing is looked for and nothing is covered. What was found
     * before belongs to another screen and is forgotten, so the next screen starts clean.
     */
    private fun ownScreen() {
        if (shown.isNotEmpty() || seen.isNotEmpty() || lastCells != null) {
            val change = ghosts.changing(shown, emptyList())
            shown = emptyList()
            seen = emptyList()
            lately.clear()
            lastCells = null
            blindSince = 0L
            revealed = false
            owed = false
            tracker.reset()
            pacing.reset()
            main.post {
                if (!stopped) windows?.clear()
                ghosts.applied(change, System.nanoTime())
            }
        }
        held?.release()
        held = null
        // Frames are still taken so that the first one after leaving is a new one.
        grab()?.bitmap?.recycle()
    }

    /** Chooses and shows the covers for [seen]. Returns true when a later tick has something left to do. */
    private fun step(frame: Frame, settings: CoverSettings, changed: Boolean): Boolean {
        val bitmap = frame.bitmap
        val now = System.currentTimeMillis()
        val level = PeopleJudge.levelOf(settings.sensitivity)
        val kept = CoverRules.keep(seen, settings.sensitivity.strictness)
        val w = judge
        // An answer stays only while its place looks the same on the frames that show it (see JudgeMemory). The
        // covers on the screen, and those that may still be in this frame, are left out of every look.
        val inFrame = shown + ghosts.areas
        val lookAt = { a: CoverArea -> FaceLook.of(pixels, bitmap.width, bitmap.height, a, inFrame) }
        if (settings.gender != CoverGender.All) lastVerified = w?.memory?.verify(now, { CoverRules.hidden(it, inFrame) }, lookAt) ?: 0
        val (chosen, toJudge) = chooseByGender(kept, lookAt, settings, level, bitmap.width, now)
        val byKind = PeopleJudge.byWho(chosen, settings.who)
        val people = kept.filter { PeopleJudge.personCounts(it) }
        // Only what this frame shows is cut out for CLIP. Under a cover the frame shows the cover, and an answer
        // about a cover is about nobody; such a face keeps its cover until the screen shows it again.
        val open = toJudge.filterNot { CoverRules.hidden(it, shown, UNDER_COVER) || ghosts.hides(it) }
        lastHiddenWaiting = toJudge.size - open.size
        if (open.isNotEmpty()) w?.offer(bitmap, open, open.map(lookAt))
        val checkAdult = settings.adult && w != null && w.adultDue(now)
        if (checkAdult && w?.checkAdult(bitmap, listOf(PeopleJudgeWorker.WHOLE) + people.take(ADULT_PEOPLE), level) == true) adultChecked = true
        val adult = if (settings.adult && w != null) w.adultCovers(people, now) else emptyList()
        val found = byKind + adult.filter { a -> byKind.none { CoverRules.overlap(it, a) > SAME_AREA } }
        logDebug(kept, toJudge.size, found.size, adult.size, now)
        val covers = tracker.update(grid(bitmap), found, now).map { if (it.area >= WHOLE_SCREEN) it else CoverRules.grow(it) }
        // The same covers over the same screen are already up: drawing them again would only make Android
        // send a new frame, and the loop would never rest.
        if (changed || covers != shown) show(frame, covers, settings)
        // Owed: the explicit check of this screen, and the end of a whole-screen cover (it comes down after a
        // while to look again, which only a tick can do). Pictures waiting for CLIP keep the loop going through
        // the worker being busy.
        return settings.adult && w != null && (w.adultAvailable && !adultChecked || w.wholeCovered(now))
    }

    private fun show(frame: Frame, covers: List<CoverArea>, settings: CoverSettings) {
        if (CoverRules.uncovers(shown, covers)) revealed = true
        val change = ghosts.changing(shown, covers)
        shown = covers
        lately.addLast(covers)
        if (lately.size > LATELY) lately.removeFirst()
        if (covers.isEmpty()) {
            main.post {
                if (!stopped) windows?.clear()
                ghosts.applied(change, System.nanoTime())
            }
            return
        }
        val sw = screenW
        val sh = screenH
        frame.retain()
        main.post {
            // The covers copy the parts they need; the frame is given back as soon as nobody uses it.
            if (!stopped) windows?.show(covers, sw, sh, frame.bitmap, SCALE, settings)
            frame.release()
            ghosts.applied(change, System.nanoTime())
        }
    }

    /** One number per screen cell, see [FrameCells]. */
    private fun cells(frame: Bitmap): IntArray {
        val n = frame.width * frame.height
        if (pixels.size != n) pixels = IntArray(n)
        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
        return FrameCells.of(pixels, frame.width, frame.height, skipTop = (statusBarPx * frame.height / screenH.coerceAtLeast(1)))
    }

    /** Follows how hot the phone is (Android 10 and later); kept apart so older phones never load it. */
    @androidx.annotation.RequiresApi(29)
    private class ThermalWatch(private val power: android.os.PowerManager, private val onChange: (Int) -> Unit) {
        private val listener = android.os.PowerManager.OnThermalStatusChangedListener { onChange(it) }

        fun start() {
            onChange(power.currentThermalStatus)
            power.addThermalStatusListener(listener)
        }

        fun stop() = power.removeThermalStatusListener(listener)
    }

    /** A captured frame, given back to the system when the capture loop and the cover windows are both done with it. */
    private class Frame(val bitmap: Bitmap) {
        private var users = 1

        @Synchronized fun retain() {
            users++
        }

        @Synchronized fun release() {
            if (--users == 0) bitmap.recycle()
        }
    }

    /**
     * The areas the women / men choice covers, and the areas CLIP still has to judge (largest first).
     * With "everyone", or while CLIP is not available (it loads in a few seconds) or at all, everyone is covered.
     */
    private fun chooseByGender(
        kept: List<CoverArea>,
        lookAt: (CoverArea) -> FloatArray?,
        settings: CoverSettings,
        level: JudgeLevel,
        frameW: Int,
        now: Long,
    ): Pair<List<CoverArea>, List<CoverArea>> {
        val w = judge
        if (settings.gender == CoverGender.All || w == null) return kept to emptyList()
        // CLIP is loading (a few seconds): everyone is covered, and what the screen shows is cut out now, so
        // it is judged once CLIP is there. The screen will have covered them by then.
        if (!w.ready) return kept to if (w.canJudge) PeopleJudge.judgeOrder(kept, frameW) else emptyList()
        val annotated = w.memory.annotate(kept, now, lookAt)
        val toJudge = PeopleJudge.judgeOrder(annotated.filter { it.female == null }, frameW)
        val selected = PeopleJudge.select(annotated, settings.gender, level, frameW)
        // A cover put up while its face was waiting for CLIP comes down once CLIP clears it: the face is
        // under the cover now, so it would not be found again to say so. Only a waiting cover (female == null)
        // comes down this way. One that went up on CLIP's word stays until the screen around it changes: a
        // later frame that finds the face without its body, or the body without its face, can judge the same
        // person differently, and that must not uncover them.
        tracker.drop { cover ->
            val judged = w.memory.peek(cover, now)
            cover.female == null && judged.female != null &&
                PeopleJudge.select(listOf(judged), settings.gender, level, frameW).isEmpty() &&
                selected.none { CoverRules.overlap(it, cover) > SAME_PERSON }
        }
        return selected to toJudge
    }

    /** Debug builds only, once a second: boxes and scores, never pictures or app names. */
    private fun logDebug(kept: List<CoverArea>, judging: Int, covers: Int, adult: Int, now: Long) {
        if (!diagnostics() || now - lastDebugLog < DEBUG_LOG_MS) return
        lastDebugLog = now
        val w = judge
        val seen = kept.map { w?.memory?.peek(it, now) ?: it }.joinToString { x ->
            "%s[%.2f,%.2f,%.2f,%.2f s=%.2f f=%s c=%s]".format(x.kind.name.take(1), x.left, x.top, x.right, x.bottom, x.score, x.female, x.child)
        }
        val open = lastOpen?.let { "${it.changed}/${it.open}" } ?: "-"
        Log.i(
            DIAG_TAG,
            "detectMs=$lastDetectMs ${detector?.lastStats} open=$open shift=$lastShift hiddenWaiting=$lastHiddenWaiting ready=${w?.ready} judge=$judging " +
                "covers=$covers adult=$adult kept=$seen",
        )
    }

    /**
     * Diagnostics only: logs every task on the main thread that takes 30 ms or more (the task's class name and
     * its time), and once every 5 seconds how busy the main thread was. Never content.
     */
    private fun watchMainThread() {
        watchingMain = true
        var startedNs = 0L
        var what = ""
        var busyNs = 0L
        var windowStart = System.nanoTime()
        Looper.getMainLooper().setMessageLogging { line ->
            val now = System.nanoTime()
            if (line.startsWith(">>>>>")) {
                startedNs = now
                what = line.substringAfter("} ", line).take(MAIN_LOG_CHARS)
            } else if (line.startsWith("<<<<<") && startedNs != 0L) {
                val took = now - startedNs
                busyNs += took
                if (took >= SLOW_MAIN_NS) Log.i(DIAG_TAG, "main slow ms=${took / 1_000_000} $what")
                if (now - windowStart >= MAIN_WINDOW_NS) {
                    Log.i(DIAG_TAG, "main busy=${busyNs * 100 / (now - windowStart)}%")
                    busyNs = 0L
                    windowStart = now
                }
            }
        }
    }

    /** Android's lock screen is showing. Asked at most twice a second (it is a call into Android). */
    private fun locked(): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lockCheckedAt >= LOCK_CHECK_MS) {
            lockCheckedAt = now
            lockShown = runCatching { getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true }
                .getOrDefault(false)
        }
        return lockShown
    }

    private var lockCheckedAt = 0L
    private var lockShown = false

    /** One line per pass that does work (diagnostics only; numbers, never pictures). */
    private fun logPass(decision: CoverPass, fresh: Boolean, changed: Boolean, waiting: Boolean) {
        if (decision == CoverPass.Rest || !diagnostics()) return
        Log.i(
            DIAG_TAG,
            "pass=$decision fresh=$fresh changed=$changed waiting=$waiting shown=${shown.size} lastDetectMs=$lastDetectMs " +
                "$lastFound kept=${seen.size} dropped=$lastVerified ghosts=${ghosts.areas.size} ${tracker.lastLetGo}",
        )
    }

    /** One line when the look between covers decides something (diagnostics only; numbers, never pictures). */
    private fun logOpen(what: String, open: OpenView.Change) {
        if (diagnostics()) Log.i(DIAG_TAG, "$what changed=${open.changed} open=${open.open} covers=${shown.size}")
    }

    /** Debug builds, or any build after `adb shell setprop log.tag.RuwanoCover DEBUG` (read at most once a second). */
    private fun diagnostics(): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - diagCheckedAt > DEBUG_LOG_MS) {
            diagCheckedAt = now
            diagOn = debuggable || Log.isLoggable(DIAG_TAG, Log.DEBUG)
        }
        return diagOn
    }

    private var diagCheckedAt = 0L
    private var diagOn = false

    /** The main thread's message log was set by [watchMainThread]; it is taken off when the cover stops. */
    private var watchingMain = false

    /** A copy of a captured frame and the time Android drew it (on the clock of System.nanoTime). */
    private class Grabbed(val bitmap: Bitmap, val drawnNs: Long)

    /** Copies the newest frame into a bitmap (some phones pad each row). */
    private fun grab(): Grabbed? {
        return synchronized(readerLock) { grabLocked() }
    }

    private fun grabLocked(): Grabbed? {
        val image = runCatching { reader?.acquireLatestImage() }.getOrNull() ?: return null
        return try {
            val plane = image.planes[0]
            val padding = plane.rowStride - plane.pixelStride * image.width
            val padded = Bitmap.createBitmap(image.width + padding / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            val bitmap = if (padding == 0) padded else Bitmap.createBitmap(padded, 0, 0, image.width, image.height).also { padded.recycle() }
            Grabbed(bitmap, image.timestamp)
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
        if (watchingMain) Looper.getMainLooper().setMessageLogging(null)
        loop.removeCallbacks(tick)
        main.post { windows?.clear() }
        display?.release()
        synchronized(readerLock) {
            reader?.close()
            reader = null
        }
        projection?.unregisterCallback(onStop)
        projection?.stop()
        if (Build.VERSION.SDK_INT >= 29) thermalWatch?.stop()
        loop.post {
            held?.release()
            held = null
            detector?.close()
            judge?.close()
            worker.quitSafely()
        }
        tracker.reset()
        if (_running.value) CoverReminder.stopped(this, byAndroid = endedByAndroid)
        _running.value = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Ruwano"
        private const val SCALE = 0.5f
        private const val GRID = 16
        private const val MAX_SEEN = 400
        private const val LATELY = 3
        private const val ADULT_PEOPLE = 3
        private const val SAME_AREA = 0.8f
        private const val SAME_PERSON = 0.4f
        private const val WHOLE_SCREEN = 0.99f

        /** Quick looks at most in a row on a screen that keeps changing, before a full one (see look()). */
        private const val QUICK_IN_A_ROW = 4

        /**
         * A face cut out for CLIP must have no cover on it: a fifth of a blur over a woman's face once made CLIP
         * answer 0.30 for a face it answers 0.78-0.88 for when clear (owner's phone, 2026-11-17).
         */
        private const val UNDER_COVER = 0.02f
        private const val DEBUG_LOG_MS = 1000L
        private const val IDLE_MS = 1000L

        /** Covers that leave nothing of the page open are looked at again after this long (see differs()). */
        private const val BLIND_HOLD_MS = 10_000L
        private const val LOCK_CHECK_MS = 500L

        /** `adb shell setprop log.tag.RuwanoCover DEBUG` turns the once-a-second diagnostic line on in any build. */
        private const val DIAG_TAG = "RuwanoCover"
        private const val SLOW_MAIN_NS = 30_000_000L
        private const val MAIN_WINDOW_NS = 5_000_000_000L
        private const val MAIN_LOG_CHARS = 160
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

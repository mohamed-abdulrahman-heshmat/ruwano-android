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
import com.ruwano.launcher.core.AwaitedMove
import com.ruwano.launcher.core.ClearPacing
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverFollow
import com.ruwano.launcher.core.CoverGender
import com.ruwano.launcher.core.CoverGhosts
import com.ruwano.launcher.core.CoverKind
import com.ruwano.launcher.core.CoverPacing
import com.ruwano.launcher.core.CoverPass
import com.ruwano.launcher.core.CoverPlaces
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverSettings
import com.ruwano.launcher.core.CoverStyle
import com.ruwano.launcher.core.CoverTracker
import com.ruwano.launcher.core.CoverWho
import com.ruwano.launcher.core.FaceLook
import com.ruwano.launcher.core.FrameCells
import com.ruwano.launcher.core.JudgeLevel
import com.ruwano.launcher.core.LateLooks
import com.ruwano.launcher.core.LatelyCovered
import com.ruwano.launcher.core.LookHow
import com.ruwano.launcher.core.LostMove
import com.ruwano.launcher.core.NewestFrame
import com.ruwano.launcher.core.OpenView
import com.ruwano.launcher.core.PageBars
import com.ruwano.launcher.core.PageFollow
import com.ruwano.launcher.core.PeopleJudge
import com.ruwano.launcher.core.PhotoBounds
import com.ruwano.launcher.core.PhotoSizes
import com.ruwano.launcher.core.QuickLooks
import com.ruwano.launcher.core.ScrollShift
import com.ruwano.launcher.core.SecureCover
import com.ruwano.launcher.core.SecureScreen
import com.ruwano.launcher.core.StaticBands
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
@Suppress("LargeClass") // 630 lines after the follow and sticky patch; splitting it is a separate change
class ScreenCoverService : Service() {
    // Latin digits in every language (see LatinDigits). Only the resources: the base context stays Android's.
    private val latinDigits = com.ruwano.launcher.data.LatinDigitsContext.Cache()
    override fun getResources(): android.content.res.Resources = latinDigits.of(baseContext, super.getResources())

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var windows: CoverWindows? = null
    private var detector: PeopleDetector? = null
    private val tracker = CoverTracker()
    private val pacing = CoverPacing()
    private val ghosts = CoverGhosts()

    /** The whole screen covered because it cannot be seen ([SecureScreen]). Loop thread. */
    private val secure = SecureCover()

    /** [secure] is up, for [frontWatch] on its own thread: it then reads the screens that come to the front. */
    @Volatile private var secureUp = false
    private var judge: PeopleJudgeWorker? = null

    // The fields below belong to the capture loop thread.

    /** The newest frame. Kept so that an answer that comes later can be applied without waiting for a new one. */
    private var held: Frame? = null

    /** A frame taken while a full look ran ([pageMoved]); the next pass takes it as its new frame. */
    private var pending: Grabbed? = null
    private var peekPixels = IntArray(0)

    /**
     * The last passes did not look ([ownScreen]): Ruwano's own screen, the lock screen, or an app the person did
     * not choose for the cover. The first pass that looks again looks at [held], the screen as it is now: Android
     * sends a frame only when the screen changes, and a chosen app that came to the front during those passes
     * may send no other.
     */
    private var away = false

    /**
     * For covering in chosen apps only: whether the app in front is one the cover works in. Read on a thread of
     * its own ([frontWatch]), so a look that holds the capture loop for seconds on a slow phone does not leave
     * the covers of a chosen app over the next app for that long (2.7-3.7 s on the emulator before).
     */
    @Volatile private var here = true
    private val frontThread = HandlerThread("ruwano-front").apply { start() }
    private val frontLoop = Handler(frontThread.looper)
    private var lastCells: IntArray? = null
    private var pixels = IntArray(0)

    /** The pixels of the frame before [pixels], for [OpenView]. */
    private var prevPixels = IntArray(0)

    /** Since when the covers leave nothing of the page open (0 when they do). See [BLIND_HOLD_MS]. */
    private var blindSince = 0L

    /** How long the last search for people took, and the last look between covers: for the diagnostic line. */
    private var lastDetectMs = 0L

    /** Which looks are quick ones while the screen keeps changing (see [look]). */
    private val quickLooks = QuickLooks()

    /** A move that was not measured, while the app may still say how far it was. */
    private val awaited = AwaitedMove()

    /** The screen changed while a look ran: the next decision treats it as a change. */
    private var changedMeanwhile = false

    /** Height of Android's status bar in screen pixels, left out of the change test ([FrameCells.of]). */
    private val statusBarPx by lazy {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id != 0) resources.getDimensionPixelSize(id) else 0
    }

    /** The last scroll [followScroll] measured, in frame pixels (0: none). */
    private var lastShift = 0

    /** For the diagnostic line: what the last look found and dropped, and answers the last check let go. */
    private var lastFound = ""
    private var lastVerified = 0

    /** Faces waiting to be judged that the last frame showed under a cover (so not cut out), for the diagnostic line. */
    private var lastHiddenWaiting = 0
    private var lastOpen: OpenView.Change? = null

    /** What was found on the screen as it is now; grows while a still screen is looked at piece by piece. */
    private var seen: List<CoverArea> = emptyList()

    /**
     * The page moved under the covers by an amount that could not be measured, and has not been looked at since.
     * The covers stayed where they were, so the next look finds faces partly under covers that are no longer
     * theirs; such a finding counts (see [look]).
     */
    private var movedUnder = false

    /** When the last two frames were taken (a clock in nanoseconds), to ask [ScrollFeed] how far the page moved between them. */
    private var prevAt = 0L
    private var frameAt = 0L

    /** How far the page moved, from the app's word and the pixels. */
    private val page = PageFollow()

    /** When to look at a picture without the covers in it ([ClearView], Android 14 and later). */
    private val clear = ClearPacing()

    /** Whether a look the page changed under is still shown (a film that never stops moving). */
    private val late = LateLooks()

    /** The picture asked for and not come yet (0: none); a later number makes an older answer void. */
    @Volatile private var clearAsk = 0
    private var clearAsks = 0

    /**
     * The next tick looks without the covers although the page is still: covers are up that only an ordinary look has
     * seen since the page moved ([clearOwed]), or a cover seemed to have nobody under it ([clearDoubt], a full look).
     */
    private var clearOwed = false
    private var clearDoubt = false

    /** [look] put the look off to a later tick ([LookHow.Wait]). */
    private var waited = false

    /** Whether the window under the cover of [secure] still cannot be seen, from a picture of it; null: not known. */
    private var windowUnseen: Boolean? = null
    private var unseenAskedAt = 0L

    /** When that answer took the cover down, and until when it is not asked again because the screen was still black. */
    private var unseenDownAt = 0L
    private var unseenDistrustUntil = 0L

    /** The covers on the screen now. */
    private var shown: List<CoverArea> = emptyList()

    /** Where a frame can still show covers: [shown], and the ones before them. */
    private val lately = LatelyCovered()

    /** When the newest frame was on the screen ([System.nanoTime]). */
    private var frameNs = 0L
    private var prevNs = 0L

    /** A cover came down or shrank: what it hid is looked at once the frame without it arrives. */
    private var revealed = false
    private var lastSettings: CoverSettings? = null
    private var lastHost = CoverHost.changes

    /** The last tick left something for a later one: areas not judged yet, an explicit check not done. */
    private var owed = false
    private var appliedAnswers = 0
    private var adultChecked = false

    /** The screen was off at the last tick, and the spare frame bitmaps were let go then. Loop thread only. */
    private var asleep = false

    @Volatile private var thermal = 0
    private var thermalWatch: ThermalWatch? = null
    private val power by lazy { getSystemService(android.os.PowerManager::class.java) }
    private val debuggable by lazy { applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 }
    private var lastDebugLog = 0L
    private val main = Handler(Looper.getMainLooper())

    /**
     * Ahead of the threads that look for faces and judge them: they keep every core busy for a second at a time, and a frame
     * then waited up to 0.3 s to be taken while the page moved on under the covers (owner's phone, 2026-12-23).
     */
    private val worker = HandlerThread("ruwano-cover", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val loop = Handler(worker.looper)

    /**
     * The looks for people run on a thread of their own ([lookAsync]), so the capture loop goes on following the
     * page while a look takes 0.3-2 s on a slow phone: the covers kept still for that long before, and a scroll
     * left them behind (owner's phone, Files, 2026-11-26).
     */
    private val looks = LookRunner(loop, { detector }, onBroken = { endBroken("detector") })

    /**
     * The cover cannot do its work (no model loads, the look hangs, every frame fails, or covers cannot be drawn): it
     * ends and the person is told (CoverReminder's notice), instead of staying on while covering nothing.
     */
    private fun endBroken(why: String) {
        Log.w(TAG, "Screen cover ended: $why")
        main.post {
            if (stopped) return@post
            endedByAndroid = true
            stopSelf()
        }
    }

    /** Frames in a row whose work failed; past [MAX_FAILED_FRAMES] the cover ends. Loop thread only. */
    private var failedTicks = 0

    /** Since when covers were wanted but could not be drawn (no permission to draw); 0 when they could. Main thread. */
    private var undrawnSince = 0L

    /** Whether Android's lock screen is showing. */
    private val lock = LockWatch(this)

    /** The same, for [frontWatch] on its own thread (a LockWatch is not shared between threads). */
    private val frontLock = LockWatch(this)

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
                // The spare frame bitmaps (2.6 MB each) wait unused until the screen is on again: let go once, the
                // frame held for the next pass stays.
                if (!asleep) {
                    asleep = true
                    bitmaps.clear()
                }
                loop.postDelayed(this, IDLE_MS)
                return
            }
            asleep = false
            val started = android.os.SystemClock.uptimeMillis()
            if (looks.stuck(started)) return endBroken("look hung")
            laps.begin()
            try {
                pass()
                failedTicks = 0
            } catch (e: RuntimeException) {
                Log.w(TAG, "Screen cover frame failed", e)
                if (++failedTicks >= MAX_FAILED_FRAMES) return endBroken("frames failing")
            } catch (e: OutOfMemoryError) {
                // A 2.6 MB frame or a cut-out did not fit on a phone short of memory. This frame is let go, and the
                // ones kept for later too; the cover goes on with the next frame instead of taking down the process
                // that also runs the home screen, the website filter and the settings guard.
                Log.w(TAG, "Screen cover frame skipped: out of memory", e)
                dropFrames()
            }
            val spent = android.os.SystemClock.uptimeMillis() - started
            if (diagnostics()) laps.told()?.let { Log.i(DIAG_TAG, it) }
            // Covers came down to see what is under them: the frame without them is there at once, and each moment counts.
            val every = if (revealed) REVEALED_MS else CoverPacing.intervalMs(thermal)
            loop.postDelayed(this, max(10L, every - spent))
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
        if (code != Activity.RESULT_OK || data == null || !begin(code, data)) {
            // Started with startForegroundService (the fallback) and stopping before startForeground took the whole
            // app down on Android 8 to 11. The notice is put up first; where Android refuses it, nothing is lost.
            // Android 14 and later refuse it without a valid consent (the type is the screen-sharing one): there the
            // fallback never starts this service in the foreground (see start), so nothing is owed.
            if (Build.VERSION.SDK_INT < 34) {
                runCatching {
                    ServiceCompat.startForeground(this, com.ruwano.launcher.data.NoticeIds.PROTECTION, com.ruwano.launcher.data.protectionNotice(this), 0)
                }
            }
            stopSelf()
        }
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
        CoverSettingsStore.forgetRemoved(this)
        // Turning the cover on adds protection: an "off" wait left from an earlier run must not stop this one.
        CoverSettingsStore.cancelOff(this)
        windows = CoverWindows(this)
        detector = PeopleDetector(this)
        judge = PeopleJudgeWorker(applicationContext)
        if (Build.VERSION.SDK_INT >= 29) thermalWatch = ThermalWatch(power) { thermal = it }.also { it.start() }
        _running.value = true
        com.ruwano.launcher.data.CoverTileService.changed(this)
        // The shared notice gets its "Turn cover off" action.
        com.ruwano.launcher.data.relabelProtectionNotice(this)
        if (diagnostics()) watchMainThread(DIAG_TAG)
        CoverReminder.started(this)
        com.ruwano.launcher.data.clearCoverOffNotice(this)
        loop.post(tick)
        frontLoop.post(frontWatch)
        return true
    }

    /** The phone was turned: capture and cover at the new size, and drop covers placed for the old one. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        turns.incrementAndGet()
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
                dropParked()
                old?.close()
                screenW = m.widthPixels
                screenH = m.heightPixels
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Screen cover could not follow the rotation", e)
        }
        windows?.clear()
        loop.post {
            pageGone()
            tracker.reset()
            judge?.memory?.reset()
            pacing.reset()
            lastCells = null
            blindSince = 0L
            seen = emptyList()
            shown = emptyList()
            lately.clear()
            ghosts.reset()
            movedUnder = false
            looks.leave()
        }
    }

    /**
     * One tick. Android sends a new frame only when the screen changed, so most ticks on a still screen have
     * none. [CoverPacing] decides what the tick does: look for people, go on with what was found (an answer
     * from a judge or the explicit-picture check is owed), or nothing.
     */
    private fun pass() {
        val settings = CoverSettingsStore.settings.value
        if (!looksHere(settings)) {
            ownScreen()
            return
        }
        // Back from Ruwano's screen or another app: the last frame Android sent meanwhile, if no newer one came.
        val fresh = newest() ?: unpark()
        if (fresh != null) {
            held?.release()
            held = Frame(fresh.bitmap, bitmaps::give)
        }
        laps.mark("frame")
        // A cover that just came down can still be in the frame: see [CoverGhosts].
        val settled = ghosts.settled(fresh?.drawnNs, System.nanoTime(), lately.atOnce)
        val frame = held ?: return
        val w = judge
        w?.want(judge = settings.gender != CoverGender.All, adult = settings.adult)
        // The covers moved to the Settings guard's windows or back ([CoverHost]): they are drawn again there.
        val host = CoverHost.changes
        var changed = settings != lastSettings || away || host != lastHost
        lastHost = host
        away = false
        if (settings.gender != (lastSettings?.gender ?: settings.gender)) tracker.askAgain()
        lastSettings = settings
        if (pageChanged(fresh, frame)) changed = true
        laps.mark("move")
        if (coverUnseen(frame, settings, settled, changed)) return
        val relook = relookNow(settled)
        val answers = w?.answers ?: 0
        val waiting = owed || answers != appliedAnswers || w?.isBusy == true
        val turns = detector?.turns(frame.bitmap.width, frame.bitmap.height) ?: 1
        val (decision, fresher) = decideTick(changed || relook, waiting, turns, settled)
        logPass(decision, fresh != null, changed, waiting)
        val looked = when (decision) {
            CoverPass.Rest -> return
            CoverPass.Detect -> look(frame, settings, changed, fresher)
            CoverPass.Reuse -> false
        }
        laps.mark("look")
        keepWaiting(fresher)
        if (changed || relook) adultChecked = false
        appliedAnswers = answers
        owed = step(frame, settings, changed, looked)
        laps.mark("step")
    }

    /** Whether [fresh], the frame this tick brought (null: none), shows a change, or a wait for the app's word ended. */
    private fun pageChanged(fresh: Grabbed?, frame: Frame): Boolean {
        val differs = fresh != null && differs(fresh)
        val moved = endWait(frame.bitmap.height, noFrame = fresh == null) or differs or lostMove()
        val more = fresh != null && takeRest(frame.bitmap)
        return astray(frame.bitmap) || moved || more
    }

    /**
     * A photo that the edge of the screen or another cover cut off: its cover takes in the rest as soon as a frame shows it
     * ([PhotoBounds.rest]). Only the check on the still page did, 0.8 s after a scroll, and the photo was half open until then.
     */
    private fun takeRest(b: Bitmap): Boolean {
        if (!unchecked || page.waiting || pixels.size != b.width * b.height) return false
        val over = if (lately.atOnce) inNewest() else lately.mayShow(frameNs, ghosts) + ghosts.areas
        val grown = tracker.extend { a ->
            val drawn = CoverRules.cover(a)
            val others = over.filterNot { CoverRules.overlap(it, drawn) > SAME_AREA }
            PhotoBounds.rest(pixels, b.width, b.height, a, others, bars.top, bars.bottom, sizes.page(a))
        }
        if (grown.isEmpty()) return false
        seen = seen.map { f -> grown.firstOrNull { CoverRules.overlap(it.first, f) > SAME_AREA }?.let { f.copy(photo = it.second.photo) } ?: f }
        return true
    }

    /** When the page last moved, or may have ([nowMs]). */
    private var movedAt = 0L

    /** The frame that showed the last scroll ([movePage]), on the clock of [frameAt]. A clip that plays does not count, as in [movedAt]. */
    private var scrolledAt = 0L

    /** The covers went with a scroll, or were found during one, and have not been checked since ([astray]). */
    private var unchecked = false

    /**
     * The covers were put right since the last scroll. Once is enough: again and again would open the faces each time. Only
     * those that moved then, or that a look on the moving page gave since, are still to be checked.
     */
    private var righted = false

    /**
     * The page stands still after a scroll: a cover that is not at the edges of its photo ([PhotoBounds.beside]) moves there,
     * or goes on the next look when the way is not seen. Whatever made the scroll be counted wrong, the covers are right again
     * a moment after it. The page, not the picture: a clip that plays on it changes the picture all the time.
     */
    private fun astray(b: Bitmap): Boolean {
        if (!unchecked || ghosts.pending || page.waiting || pixels.size != b.width * b.height) return false
        if (nowMs() - maxOf(ScrollFeed.lastHeardNanos / NANOS_PER_MS, movedAt) < SETTLED_MS) return false
        if (!lately.arrived(System.nanoTime(), ghosts)) return false
        unchecked = false
        val wrong = tracker.settle { if (righted && !it.guessed) CoverTracker.Place(0f, seen = false) else placeOf(it, b) }
        confirmSeen()
        if (wrong.isEmpty()) return false
        logAstray(wrong, b.height)
        seen = seen.mapNotNull { f -> wrong.firstOrNull { CoverRules.overlap(it.first, f) > SAME_AREA }?.let { return@mapNotNull it.second } ?: f }
        judge?.memory?.unsure()
        // Those that moved are looked at once more where they are now: a wrong move would stay for as long as the page stands.
        unchecked = !righted && wrong.any { (from, to) -> to != null && to.top != from.top }
        // A look that runs now sees the covers where they were: the part of a photo that stuck out would get a cover of its own.
        // Not those that go: the face that this look finds there is the one to cover.
        rightMoves = (if (righted) rightMoves else emptyList()) + wrong.flatMap { (from, to) -> if (to == null) emptyList() else listOf(from, to) }
        rightedAt = frameAt
        righted = true
        if (wrong.any { it.second == null }) {
            looks.invalidate()
            movedUnder = true
        }
        return true
    }

    /**
     * The page confirmed some covers: what was found says so too, or the next step would make them guesses again. By place: the
     * tracker's own carry more, such as what was judged about the person.
     */
    private fun confirmSeen() {
        val sure = tracker.current.filterNot { it.guessed }
        seen = seen.map { f -> if (f.guessed && sure.any { it.kind == f.kind && CoverRules.overlap(it, f) > SAME_AREA }) f.copy(guessed = false) else f }
    }

    private fun logAstray(wrong: List<Pair<CoverArea, CoverArea?>>, h: Int) {
        if (!diagnostics()) return
        val how = wrong.joinToString { (from, to) -> if (to == null) "gone" else "${((to.top - from.top) * h).toInt()}" }
        Log.i(DIAG_TAG, "covers astray after a scroll: $how")
    }

    /** The covers [astray] moved since the last scroll, where they were and where they are, and the frame that told it. */
    private var rightMoves: List<CoverArea> = emptyList()
    private var rightedAt = 0L

    /** Where cover [a] is on the frame [b] of a page that stands still ([PhotoBounds.beside]). */
    private fun placeOf(a: CoverArea, b: Bitmap): CoverTracker.Place {
        val drawn = bars.clip(CoverRules.cover(a), a) ?: return CoverTracker.Place(0f, seen = false)
        val others = shown.filterNot { CoverRules.overlap(it, drawn) > SAME_AREA }
        // By now more photos were seen than when this one was found.
        val known = sizes.fit(a, moving = false)
        val at = PhotoBounds.beside(pixels, b.width, b.height, known, others, bars.top, bars.bottom, sizes.page(known))
        // One edge found now tells where the other is.
        val photo = at.photo?.let { sizes.fit(known.copy(photo = it), moving = false).photo } ?: known.photo
        if (diagnostics()) {
            val was = "%.3f-%.3f page=${a.photo?.above}/${a.photo?.below}".format(a.photo?.top ?: 0f, a.photo?.bottom ?: 0f)
            val now = "%.3f-%.3f page=${photo?.above}/${photo?.below}".format(photo?.top ?: 0f, photo?.bottom ?: 0f)
            val how = "guessed=${a.guessed} by=${at.by} seen=${at.seen}"
            Log.i(DIAG_TAG, "settle x=%.2f %.3f-%.3f photo=$was now=$now $how".format(drawn.left, drawn.top, drawn.bottom))
        }
        return CoverTracker.Place(at.by?.let { it.toFloat() / b.height }, at.seen, photo)
    }

    private val lost = LostMove()

    /** [followed]: every cover found its own way ([followCovers]), so none was left behind. */
    private fun sawMove(dy: Int?, fromPixels: Int?, still: Float, followed: Boolean) {
        val measured = followed || fromPixels != null && dy != null && kotlin.math.abs(dy - fromPixels) <= PageFollow.SLACK
        val moved = (dy ?: 0) != 0 || still < PageFollow.STAYED
        if (moved) movedAt = nowMs()
        lost.saw(prevAt, frameAt, moved, measured)
    }

    /**
     * The page went somewhere without the covers and nobody can say how far ([LostMove]): they come down on the look after
     * the next one unless found again, and that look takes a face half under one of them for a face.
     */
    private fun lostMove(): Boolean {
        if (!lost.missed(ScrollFeed.lostNanos)) return false
        if (diagnostics()) Log.i(DIAG_TAG, "scroll lost: the first report of a list")
        movedAt = nowMs()
        pageMovedUnderCovers()
        tracker.newScreen()
        return true
    }

    /** A look put off ([waited]) is still to be done, as the same kind of look, in a tick or two. */
    private fun keepWaiting(fresher: Boolean) {
        if (!waited) return
        waited = false
        pacing.postponed()
        changedMeanwhile = changedMeanwhile || fresher
    }

    /** What a cover hid is looked at on the first frame that shows the screen without it. */
    private fun relookNow(settled: Boolean): Boolean {
        if (clearOwed || clearDoubt) {
            clearOwed = false
            return true
        }
        if (!revealed || !settled) return false
        revealed = false
        // A quick look first (0.25 s on a slow phone), however many went before: those saw the covers, not the page. A
        // full one came straight after them, and what the covers had hidden stayed open for its 1-2 s.
        quickLooks.revealed()
        return true
    }

    /** The cover button's place in the frame. */
    private fun button(): CoverArea? = CoverBubble.place()?.let { r ->
        val w = screenW.coerceAtLeast(1).toFloat()
        val h = screenH.coerceAtLeast(1).toFloat()
        CoverArea(r.left / w, r.top / h, r.right / w, r.bottom / h, score = 1f, kind = CoverKind.Person)
    }

    /**
     * A screen that cannot be seen ([SecureScreen]) is covered whole, and nothing is looked for under that cover.
     * True while it is up. When it comes down the step after it draws the covers of what is found again: the
     * cover coming down counts as a cover taken away, so what it hid is looked at on the first frame without it.
     */
    private fun coverUnseen(frame: Frame, settings: CoverSettings, settled: Boolean, changed: Boolean): Boolean {
        val b = frame.bitmap
        val skipTop = statusBarPx * b.height / screenH.coerceAtLeast(1)
        val covered = inNewest().filter { it != SecureScreen.AREA } + listOfNotNull(button())
        val blank = pixels.size == b.width * b.height && SecureScreen.blank(pixels, b.width, b.height, skipTop, covered)
        val wasUp = secure.up
        val heard = ScrollFeed.lastHeardNanos / NANOS_PER_MS
        if (wasUp) askUnseen(b) else windowUnseen = null
        val up = secure.next(
            blank, settled, android.os.SystemClock.elapsedRealtime(), System.currentTimeMillis(), FrontApp.screenAt, heard, windowUnseen,
        )
        secureUp = up
        val at = nowMs()
        if (wasUp && !up && windowUnseen == false) unseenDownAt = at
        // Down on its word and black again: the two pictures disagree on this screen, and the cover would blink.
        if (!wasUp && up && unseenDownAt > 0 && at - unseenDownAt < UNSEEN_KEEP_MS) unseenDistrustUntil = at + UNSEEN_DISTRUST_MS
        val whole = listOf(SecureScreen.AREA)
        if (!up) {
            // Down now, at once: a tick that rests would leave it up while nothing could take it down any more (the
            // frame shows the cover, so no change of the screen is seen under it).
            if (wasUp && shown == whole) show(frame, emptyList(), settings)
            return false
        }
        if (!wasUp) {
            // What was found belongs to the screen before; under the cover nothing can be found.
            seen = emptyList()
            looks.leave()
            pageGone()
            tracker.newScreen()
            if (diagnostics()) Log.i(DIAG_TAG, "screen cannot be seen: covered whole")
        }
        // Its own page ([UnseenPage]), whatever the style: a picture of a black screen would be a black screen.
        if (changed || shown != whole) show(frame, whole, settings.copy(style = CoverStyle.Gray))
        return true
    }

    /**
     * [decide], except that while a look runs the tick only follows the page; what changed meanwhile is told to the
     * decision after it. Also tells whether the screen counts as changed for a look this tick starts.
     */
    private fun decideTick(news: Boolean, waiting: Boolean, turns: Int, settled: Boolean): Pair<CoverPass, Boolean> {
        val running = looks.running
        val decision = if (running) CoverPass.Reuse else decide(news || changedMeanwhile, waiting, turns, settled)
        val fresher = news || changedMeanwhile
        if (running) {
            changedMeanwhile = fresher
        } else if (decision != CoverPass.Rest) {
            changedMeanwhile = false
        }
        return decision to fresher
    }

    /**
     * What this tick does ([CoverPacing]). A cover that just came down, with no frame without it yet: a look now
     * would see the cover, and a full look holds the loop for up to 2 s on a slow phone while what the cover hid
     * is open (a woman stayed open that long, owner's phone, 2026-11-17). Answers go on being applied; the look
     * waits for that frame, and is a quick one then.
     */
    private fun decide(changed: Boolean, waiting: Boolean, turns: Int, settled: Boolean): CoverPass {
        val decision = pacing.next(changed, waiting, turns)
        // A picture without the covers has no such cover in it: nothing to wait for.
        return if (decision == CoverPass.Detect && revealed && !settled && !clear.due(clearReady(), nowMs())) CoverPass.Reuse else decision
    }

    private fun nowMs() = android.os.SystemClock.elapsedRealtime()

    /** Debug builds: a file named no_clear in the cache folder leaves the clear looks out, to compare. */
    private fun clearReady(): Boolean = ClearView.ready() && asyncLooks() && !(debuggable && java.io.File(cacheDir, "no_clear").exists())

    /**
     * Clear looks work here: an ordinary look then only adds covers, and leaves it to them to take covers down, because
     * it cannot see the face under a cover.
     */
    private fun clearLeads(): Boolean = clear.trusted(clearReady(), nowMs()) && shown.isNotEmpty()

    /**
     * Asks for a picture of the app without the covers; [use] gets it on this thread. No look starts meanwhile
     * ([LookRunner.asking]). An app that does not answer in [CLEAR_WAIT_MS] is given up for now. False: not asked.
     */
    private fun askClear(like: Bitmap, use: (ClearView.Shot) -> Unit): Boolean {
        val id = ++clearAsks
        clearAsk = id
        looks.asking = true
        clear.asked(nowMs())
        fun over(shot: ClearView.Shot) {
            if (id != clearAsk) {
                shot.bitmap?.let(bitmaps::give)
                return
            }
            clearAsk = 0
            looks.asking = false
            if (stopped) shot.bitmap?.recycle() else guarded { use(shot) }
        }
        val want = ClearView.Want(screenW, screenH, like.width, like.height, bitmaps)
        val asked = ClearView.shoot(want, looks.executor, wanted = { id == clearAsk && !stopped }) { shot -> loop.post { over(shot) } }
        if (asked) {
            loop.postDelayed({ if (id == clearAsk) over(ClearView.Shot(null, null, emptyList(), 0L)) }, CLEAR_WAIT_MS)
        } else {
            clearAsk = 0
            looks.asking = false
            clear.done(false, nowMs())
        }
        return asked
    }

    /**
     * The cover over a screen that cannot be seen is up: asks Android whether the window under it still cannot be seen,
     * so the cover comes down when it can, and does not come down only to find out.
     */
    private fun askUnseen(like: Bitmap) {
        val now = nowMs()
        // The answer is only as good as the last one: without new ones the old rules decide.
        if (now - unseenAskedAt > UNSEEN_KEEP_MS) windowUnseen = null
        // A film may stay on for hours: asked once a second, not as often as for a look.
        if (now < unseenDistrustUntil || looks.running || now - unseenAskedAt < UNSEEN_ASK_MS || !clear.due(clearReady(), now)) return
        unseenAskedAt = now
        val w = like.width
        val h = like.height
        val asked = askClear(like) { shot ->
            val px = shot.pixels
            // Not marked secure, and still black: the film in it is protected, not the window.
            windowUnseen = when {
                shot.secure -> true
                px != null -> SecureScreen.blank(px, w, h, statusBarPx * h / screenH.coerceAtLeast(1))
                else -> null
            }
            shot.bitmap?.let(bitmaps::give)
            clear.done(windowUnseen != null, nowMs())
        }
        if (!asked) windowUnseen = null
    }

    /**
     * A look at the app without the covers ([ClearView]): everyone on the page is found, under a cover or not. What it
     * finds is moved by the scroll since the picture was taken, as in [lookAsync]. False when no picture can be had; the
     * look then goes the ordinary way.
     */
    private fun lookClear(frame: Frame, settings: CoverSettings, replace: Boolean, quick: Boolean): Boolean = askClear(frame.bitmap) { shot ->
        val bitmap = shot.bitmap
        val px = shot.pixels
        clear.done(bitmap != null, nowMs())
        val shotMs = shot.atNanos / NANOS_PER_MS
        if (bitmap == null || px == null) {
            // None came: the next tick looks the ordinary way ([ClearPacing.done]).
            changedMeanwhile = true
            return@askClear
        }
        val left = shot.atNanos < looks.leftAt
        if (!late.usable(shot.atNanos < looks.invalidatedAt, left)) {
            // Of the screen before this one: the next tick looks again.
            bitmaps.give(bitmap)
            late.done(changed = true, left = left)
            changedMeanwhile = true
            return@askClear
        }
        val t0 = nowMs()
        val epoch = looks.epoch
        val place = looks.places
        val from = looks.scrolled + scrolledUntil(shot.atNanos)
        val clearFrame = Frame(bitmap, bitmaps::give)
        val sight = Sight(bitmap, px, shot.over)
        val started = looks.start(
            clearFrame, looksFor(settings), quick,
            early = { faces -> guarded { if (current(epoch, place)) takeInClear(faces, sight, from, replace = false, last = false, full = false) } },
            done = { raw ->
                if (!stopped) {
                    guarded {
                        lastDetectMs = nowMs() - t0
                        if (raw == null) {
                            lookAgain(quick)
                            return@guarded
                        }
                        val here = current(epoch, place)
                        late.done(epoch != looks.epoch, place != looks.places)
                        if (!here) {
                            lastFound = "dropped"
                        } else {
                            takeInClear(raw, sight, from, awaited.saw(shotMs, nowMs()) || replace, last = true, full = !quick)
                            movedUnder = false
                        }
                    }
                }
                clearFrame.release()
            },
        )
        if (!started) clearFrame.release()
    }

    /** How far the page went from the newest frame to [atNanos], as a share of the screen's height (up positive). */
    private fun scrolledUntil(atNanos: Long): Float {
        val px = if (atNanos >= frameAt) ScrollFeed.moved(frameAt, atNanos) else ScrollFeed.moved(atNanos, frameAt)?.unaryMinus()
        return ((px ?: 0.0) / screenH.coerceAtLeast(1)).toFloat()
    }

    /** What a step looks at, and what lies [over] the app in it: the keyboard on a clear picture, else the covers. */
    private class Sight(val bitmap: Bitmap, val pixels: IntArray, val over: List<CoverArea>)

    /** [takeIn] for a clear look: nothing in the picture is a cover, only what is under the keyboard is left out. */
    private fun takeInClear(areas: List<CoverArea>, sight: Sight, from: Float, replace: Boolean, last: Boolean, full: Boolean) {
        val open = areas.filterNot { CoverRules.hidden(it, sight.over, HIDDEN_SHARE) }
        val delta = looks.scrolled - from
        val moved = if (delta == 0f) open else open.mapNotNull { CoverRules.shift(it, delta) }
        val now = CoverRules.steady(moved, tracker.current)
        seen = if (replace) now else CoverRules.join(now, seen, MAX_SEEN)
        val frame = held ?: return
        if (last) lastFound = "clear found=${areas.size}-under${areas.size - open.size}"
        val turns = detector?.turns(frame.bitmap.width, frame.bitmap.height) ?: 1
        if (last) clearDoubt = tracker.clearLook(seen, turns, full)
        // Pictures are cut from it, and faces judged on it, only where they are now.
        val still = kotlin.math.abs(delta) * frame.bitmap.height < 1f
        owed = step(frame, CoverSettingsStore.settings.value, false, last, sight.takeIf { still })
    }

    /**
     * Looks for people on [bitmap]. A screen that is changing ([fresh]) gets quick looks (sure faces, 0.15-0.3 s
     * on the owner's phone), so covers keep up with it; the full looks (1.5-2.2 s there, small faces and people)
     * follow once it is still. Before, every other look was a full one: during and right after a swipe the
     * capture stood still for two seconds, no scroll was measured, and women who scrolled out from under their
     * covers stayed open that long (owner's phone, 2026-11-17). A screen that never stops changing (a video)
     * still gets a full look after a few quick ones ([QuickLooks]).
     */
    private fun look(frame: Frame, settings: CoverSettings, changed: Boolean, fresh: Boolean): Boolean {
        if (asyncLooks()) return lookSoon(frame, settings, changed, fresh)
        val bitmap = frame.bitmap
        val t0 = android.os.SystemClock.elapsedRealtime()
        val quick = quickLooks.next(fresh, scrolling = lastShift != 0)
        // A full look on a still screen stops when the page starts to move ([pageMoved]); the one that comes
        // after the quick ones on a screen that never stops (a video) runs to the end.
        val stopIf = if (!quick && !fresh) ::pageMoved else null
        // After the page moved under the covers by an unknown amount, a face found half under a cover that
        // stayed where it was is a face that moved there, not a picture of the cover: only one that lies almost
        // wholly under the covers is taken for one. Before, such faces were dropped, the old covers came down,
        // and the faces stayed open until the next look (emulator, 0.6.8).
        val share = if (movedUnder) MOVED_UNDER_SHARE else HIDDEN_SHARE
        // The covers this frame shows. Not [shown]: the faces put up below are under those, and are not lost.
        val inFrame = shown
        // The faces of a full look are covered as soon as they are found, not after the person model (0.7-1.3 s
        // more on the owner's phone and the emulator), while the page that just stopped may still be open.
        val early = { faces: List<CoverArea> ->
            val add = faces.filterNot { CoverRules.hidden(it, inFrame, share) || ghosts.hides(it) }
            if (add.isNotEmpty()) {
                seen = CoverRules.join(add, seen, MAX_SEEN)
                step(frame, settings, changed = false, looked = false)
            }
        }
        // What lies under a cover is the cover, not the screen: it is not found a second time.
        val raw = detector?.find(bitmap, looksFor(settings), quick, stopIf, inFrame + ghosts.areas, early).orEmpty()
        if (detector?.stopped == true) {
            // Found on a page that moved since: the next pass follows the move and looks quickly.
            lastFound = "stopped"
            lastDetectMs = android.os.SystemClock.elapsedRealtime() - t0
            return false
        }
        val notUnder = raw.filterNot { CoverRules.hidden(it, inFrame, share) }
        val found = notUnder.filterNot { ghosts.hides(it) }
        lastFound = "found=${raw.size}-under${raw.size - notUnder.size}-ghost${notUnder.size - found.size}${if (movedUnder) "-moved" else ""}"
        lastDetectMs = android.os.SystemClock.elapsedRealtime() - t0
        movedUnder = false
        // A still screen gives the same findings again; only new ones are added.
        seen = if (changed) found else CoverRules.join(found, seen, MAX_SEEN)
        return true
    }

    /**
     * Starts the look: without the covers in the picture when they are up and Android gives one ([ClearPacing]), else on
     * the shared frame.
     */
    private fun lookSoon(frame: Frame, settings: CoverSettings, changed: Boolean, fresh: Boolean): Boolean {
        val coversUp = shown.isNotEmpty() || ghosts.pending
        val ready = coversUp && clearReady()
        val how = clear.how(ready, coversUp, changed, nowMs())
        if (how == LookHow.Wait) {
            waited = true
            return false
        }
        // Covers of a page that is gone wait for two looks: a full one kept them beside the photos for 1-2 s more.
        val quick = quickLooks.next((fresh || tracker.leaving) && !clearDoubt, scrolling = lastShift != 0)
        clearDoubt = false
        // A clear look tells all that is there: what an earlier look found on a page that changed since is let go.
        if (how == LookHow.Clear && lookClear(frame, settings, changed || fresh, quick)) return false
        clearOwed = clear.usable(ready, nowMs())
        // On a screen that never stands still the full look runs to its end, or small faces there were never looked for.
        return lookAsync(frame, settings, changed, quick, stoppable = !quick && !fresh)
    }

    /** Debug builds: a file named sync_look in the cache folder brings back the look that holds the capture loop. */
    private fun asyncLooks(): Boolean = !(debuggable && java.io.File(cacheDir, "sync_look").exists())

    /** Lets go of every frame kept for later: the way out of an out-of-memory error. Loop thread only. */
    private fun dropFrames() {
        held?.release()
        held = null
        pending?.bitmap?.recycle()
        pending = null
        bitmaps.clear()
    }

    /**
     * A look's answer, taken in on the loop thread with the same guard as [tick]: it allocates too, and an error
     * here took down the process that also runs the home screen, the website filter and the settings guard.
     */
    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Screen cover look failed", e)
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Screen cover look skipped: out of memory", e)
            dropFrames()
        }
    }

    /**
     * [look] on the runner's thread: the frame is held for the look, the capture loop goes on ticking, and what the
     * look finds is moved by the scroll that happened meanwhile ([LookRunner.scrolled]) before it joins [seen]. A
     * look whose screen changed for good meanwhile ([LookRunner.epoch]) is let go, but not one after the other
     * ([LateLooks]). The faces of a full look are
     * taken in as soon as they are found, as before, so their covers go up before the person model has run.
     */
    private fun lookAsync(frame: Frame, settings: CoverSettings, changed: Boolean, quick: Boolean, stoppable: Boolean): Boolean {
        val t0 = android.os.SystemClock.elapsedRealtime()
        val share = if (movedUnder) MOVED_UNDER_SHARE else HIDDEN_SHARE
        val inFrame = if (lately.atOnce) inNewest() else shown
        val epoch = looks.epoch
        val place = looks.places
        val from = looks.scrolled
        val over = if (lately.atOnce) inFrame else lately.mayShow(frameNs, ghosts) + inFrame
        // A cover that left a moment ago may still show ([over]); one that is known to is not cut into ([CoverGhosts]).
        val at = LookPlace(page.place(), frameAt, frame.bitmap.height, frame.bitmap, inNewest(), judge?.memory?.mark() ?: 0L)
        // Held until what it found was taken in: faces are cut out of it ([cutFound]).
        frame.retain()
        val started = looks.start(
            frame, looksFor(settings), quick, stoppable, over,
            early = { faces ->
                guarded { if (current(epoch, place)) takeIn(faces, inFrame, share, from, replace = false, early = true, at) }
            },
            done = { raw ->
                if (!stopped) {
                    guarded {
                        lastDetectMs = android.os.SystemClock.elapsedRealtime() - t0
                        if (raw == null) {
                            // Ended for a newer page: the next tick looks quickly at it as it is now.
                            if (looks.failures > 0) lookAgain(quick) else changedMeanwhile = true
                            lastFound = "stopped"
                            return@guarded
                        }
                        val here = current(epoch, place)
                        late.done(epoch != looks.epoch, place != looks.places)
                        if (!here) {
                            lastFound = "dropped"
                        } else {
                            takeIn(raw, inFrame, share, from, replace = awaited.saw(t0, nowMs()) || changed, early = false, at)
                            movedUnder = false
                        }
                        // The page moves on or covers just came down: the next look starts now, not at the next tick.
                        if (revealed || nowMs() - movedAt < GOING_MS) sooner()
                    }
                }
                frame.release()
            },
        )
        if (!started) frame.release()
        return false
    }

    /** The next tick comes at once. Not from a tick itself: that one sets the time of the next. */
    private fun sooner() {
        loop.removeCallbacks(tick)
        loop.postDelayed(tick, SOON_MS)
    }

    /**
     * A look failed, so nobody knows who is there: nothing changes, and it is done again, a full one as a full one. After
     * a few failures in a row the next change of the screen asks for a look, as always: a phone that is short of memory
     * is not kept busy by it.
     */
    private fun lookAgain(quick: Boolean) {
        lastFound = "failed"
        if (looks.failures > LOOK_AGAIN) return
        if (quick) changedMeanwhile = true else clearDoubt = true
    }

    /** Whether what a look found that started at [epoch] and [place] is still shown ([LateLooks]). */
    private fun current(epoch: Int, place: Int): Boolean = !stopped && late.usable(epoch != looks.epoch, place != looks.places)

    /**
     * Where the covers stood on the frame of a look ([PageFollow.place]), and when that frame, [h] high, was on the screen;
     * the frame itself, the covers it shows ([over]) and [com.ruwano.launcher.core.JudgeMemory.mark] of that moment.
     */
    private class LookPlace(
        val place: Pair<Int, Double>?, val frameAt: Long, val h: Int, val bitmap: Bitmap, val over: List<CoverArea>, val mark: Long,
    )

    private var cutPixels = IntArray(0)

    /**
     * Women or men chosen: cuts those of [found] that nobody knows yet out of the frame the look saw them on ([at]), where they
     * are at their exact place. Cut out of the newest frame at the place they were thought to have moved to, a swipe gave half
     * a face or none, and a man was taken for a woman (owner's phone, 2026-12-23). [delta]: how far the page went since.
     * Those judged before the page moved are recognised and not cut out again. Returns the picture of each.
     * While it is [moving] an answer kept for the place alone does not do: the next frame can take it back when it is already
     * under a cover, and the cover then waited for nobody, came down, and showed a woman for two seconds (same phone and day).
     */
    private fun cutFound(found: List<CoverArea>, at: LookPlace, delta: Float, moving: Boolean): Map<CoverArea, Long> {
        val w = judge ?: return emptyMap()
        val settings = CoverSettingsStore.settings.value
        if (settings.gender == CoverGender.All || found.isEmpty() || !w.canJudge) return emptyMap()
        val now = nowMs()
        val b = at.bitmap
        val open = CoverRules.keep(found, settings.sensitivity.strictness).filter { !CoverRules.hidden(it, at.over, UNDER_COVER) }
        val placed = open.mapNotNull { f -> CoverRules.shift(f, delta)?.let { f to w.memory.peek(it, now) } }
        if (!moving && placed.none { (_, here) -> here.female == null }) return emptyMap()
        val n = b.width * b.height
        if (cutPixels.size != n) cutPixels = IntArray(n)
        b.getPixels(cutPixels, 0, b.width, 0, 0, b.width, b.height)
        val lookAt = { a: CoverArea -> FaceLook.of(cutPixels, b.width, b.height, a, at.over) }
        val pictures = HashMap<CoverArea, Long>()
        val told = placed.map { (f, here) ->
            if (here.female != null && (!moving || f.kind != CoverKind.Face)) return@map f.copy(female = here.female, child = here.child)
            val picture = if (f.kind == CoverKind.Face) w.memory.recognise(f, here, now, lookAt) else null
            picture?.let { w.memory.answered(it, f) }?.also { pictures[f] = picture } ?: f
        }
        val new = PeopleJudge.judgeOrder(told.filter { it.female == null && !PeopleJudge.toldByFace(it, told) }, b.width)
        if (new.isNotEmpty()) pictures += w.offer(b, new, new.map(lookAt), at.mark)
        return pictures
    }

    /** How far off [at] was, as the app's word on that frame is by now ([PageFollow.late]), as a share of the height. */
    private fun lateWord(at: LookPlace): Float {
        val then = ScrollFeed.placeAt(at.frameAt - SCREEN_LAG_NANOS, at.h.toDouble() / screenH.coerceAtLeast(1))
        return (PageFollow.late(at.place, ScrollFeed.line, then, at.h * LATE_WORD_MAX) / at.h).toFloat()
    }

    /** Puts what a look found on the screen as it was ([from], [at]) into [seen], moved to where the page is now. */
    private fun takeIn(
        areas: List<CoverArea>, inFrame: List<CoverArea>, share: Float, from: Float, replace: Boolean, early: Boolean, at: LookPlace,
    ) {
        val notUnder = areas.filterNot { CoverRules.hidden(it, inFrame, share) }
        // [inFrame] says exactly what the look's frame showed when all covers are in one window.
        val open = notUnder.filterNot { !lately.atOnce && ghosts.hides(it) }.map(bars::seen)
        sizes.learn(open, from)
        // The app's word on it, or a move measured on the pixels: many apps report none, and the helper can be off.
        val moving = at.frameAt - maxOf(ScrollFeed.lastHeardNanos, scrolledAt) < MOVING_NANOS
        val found = open.map { sizes.fit(it, moving) }
        val better = lateWord(at)
        val delta = looks.scrolled - from + better
        if (better != 0f && found.isNotEmpty() && diagnostics()) Log.i(DIAG_TAG, "found on a moving page: ${(better * at.h).toInt()} off")
        if (found.isNotEmpty() && moving) unchecked = true
        val cut = cutFound(found, at, delta, moving)
        val now = found.mapNotNull { (if (delta == 0f) it else CoverRules.shift(it, delta))?.copy(guessed = moving, picture = cut[it]) }
        val here = if (at.frameAt <= rightedAt) CoverRules.besideMoved(now, rightMoves) else now
        seen = if (replace) here else CoverRules.join(here, seen, MAX_SEEN)
        if (!early) lastFound = "found=${areas.size}-under${areas.size - notUnder.size}-ghost${notUnder.size - found.size}"
        val frame = held ?: return
        owed = step(frame, CoverSettingsStore.settings.value, false, !early && !clearLeads())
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
    private fun differs(grabbed: Grabbed): Boolean {
        val fresh = grabbed.bitmap
        val swap = prevPixels
        prevPixels = pixels
        pixels = swap
        prevAt = frameAt
        val olderNs = frameNs
        prevNs = olderNs
        frameNs = shownNs(grabbed)
        frameAt = android.os.SystemClock.elapsedRealtimeNanos() - (System.nanoTime() - frameNs)
        val cells = cells(fresh)
        val last = lastCells
        lastCells = cells
        if (last == null) return true
        val covered = lately.places(olderNs, ghosts, frameNs)
        val whole = FrameCells.newScreen(last, cells, covered)
        if (!FrameCells.same(last, cells, covered)) {
            blindSince = 0L
            // Covers that just came down can still be in either frame, in place while the page moves.
            val measured = followScroll(fresh.width, fresh.height, if (lately.atOnce) covered else covered + ghosts.areas)
            // A move that waits for the app's word counts as measured, by 0: it can still be another page.
            val other = whole && (page.waiting || !measured) && !barsStay(fresh.width, fresh.height)
            // A long scroll changes most of the screen too, but its covers moved with their faces: they are not
            // the covers of another screen. Before, they came down two looks later while their faces, under them
            // and so not found again, stayed (emulator, 0.6.8).
            if (page.waiting) {
                awaited.wait(whole, nowMs(), other)
                // Another page perhaps: what was found on this one is not given to the tracker again.
                if (whole) {
                    seen = emptyList()
                    looks.hurry()
                }
            } else if (whole && !measured && !redrawn) {
                awaited.end()
                looks.invalidate()
                if (other) pageGone()
                tracker.newScreen()
            }
            return true
        }
        if (prevPixels.size != pixels.size) return false
        if (toldUnderCovers(fresh.width, fresh.height, covered)) return true
        // The cells saw no change, but covers may hide most of the screen: look at the real pixels between them.
        return shown.isNotEmpty() && movedUnderCovers(fresh.width, fresh.height, covered)
    }

    /**
     * Ends the wait for the app's word on the last move ([AwaitedMove]). [noFrame]: the page has not changed since, so a
     * word that came is about that move. Without one in time, the page changed and nobody knows how. True when the covers
     * moved or have to be looked at.
     */
    private fun endWait(h: Int, noFrame: Boolean): Boolean {
        if (!awaited.on) return false
        if (noFrame) {
            val word = ScrollFeed.word(prevAt, frameAt, h.toDouble() / screenH.coerceAtLeast(1))
            if (page.told(word) != 0) {
                lastShift = page.take(word)
                awaited.end()
                movePage(lastShift, h)
                return true
            }
        }
        if (!awaited.over(nowMs())) return false
        val changedAt = awaited.changedAt
        val takenAt = awaited.takenAt
        val whole = awaited.whole
        val otherPage = awaited.otherPage
        awaited.end()
        page.forget()
        if (diagnostics()) Log.i(DIAG_TAG, "scroll never told, whole=$whole looked=${takenAt != Long.MAX_VALUE}")
        if (!whole) {
            pageMovedUnderCovers()
            return true
        }
        // The covers of the page before come down on the next look; those a look at this page put up already stay.
        if (otherPage) pageGone()
        tracker.newScreen(takenAt)
        if (takenAt == Long.MAX_VALUE) {
            judge?.memory?.unsure()
            seen = emptyList()
            // A look that began after the change is about this page: it goes on.
            if ((looks.beganAt ?: 0L) < changedAt) looks.invalidate()
        }
        return true
    }

    /**
     * When [g] was on the screen. Not the time it is looked at: that is up to 0.1 s later, and at the pace of a swipe the
     * covers were then moved 30-70 pixels too little (owner's phone, 2026-12-22).
     */
    private fun shownNs(g: Grabbed): Long {
        val now = System.nanoTime()
        return if (now - g.drawnNs in 0..MAX_AGE_NS) g.drawnNs else now
    }

    /**
     * The page scrolled: the covers move with it and stay over their faces ([CoverTracker.shift]), and the
     * answers move with it, so faces keep them instead of waiting (covered) to be judged again ([ScrollShift]). A
     * scroll that cannot be measured moves nothing: an answer then stays only where its place still shows the
     * same picture ([JudgeMemory.verify]), and covers stay until the screen around them changes. True when the
     * scroll was measured.
     */
    private fun followScroll(w: Int, h: Int, covered: List<CoverArea>): Boolean {
        redrawn = false
        if (prevPixels.size != pixels.size) return false
        val t0 = android.os.SystemClock.elapsedRealtime()
        val s = readScroll(w, h, covered)
        val open = if (s.told != 0 && s.pixels == null) OpenView.compare(prevPixels, pixels, w, h, covered) else null
        val dy = page.move(
            s.word, s.pixels, s.still,
            covered = open != null && OpenView.mostlyCovered(open, w, h) && OpenView.moved(open),
        )
        lastShift = dy ?: 0
        val followed = dy == null && eachFollowed(s.still, w, h, covered)
        sawMove(dy, s.pixels, s.still, followed)
        if (s.told != 0 && dy == s.told) awaited.end()
        if (diagnostics()) logScroll(s, dy, android.os.SystemClock.elapsedRealtime() - t0)
        if (dy == null) return unmeasured(s.still, followed)
        learnBars(w, h, dy)
        movePage(dy, h)
        return true
    }

    /**
     * What is known of a scroll before it is decided: the app's own [word] and how far it says the page went ([told]), how far
     * the [pixels] say, and how much of the page is where it was ([still]). [stood], [calm]: why it is taken to stand.
     */
    private class Scroll(
        val word: PageFollow.Word,
        val told: Int,
        val pixels: Int?,
        val still: Float,
        val stood: Boolean,
        val calm: Boolean,
    )

    private fun readScroll(w: Int, h: Int, covered: List<CoverArea>): Scroll {
        // The app's own bars do not move with the page: left in, they outweigh it when covers hide most of the page.
        // The system's own word on how far the list scrolled comes first (exact, and needs no pixels of the page); the
        // pixels are asked when it is not known (the service is off, or the app's list does not report), and decide when
        // the two disagree ([PageFollow]).
        val word = ScrollFeed.word(prevAt, frameAt, h.toDouble() / screenH.coerceAtLeast(1))
        val told = page.told(word)
        val going = if (nowMs() - wentAt < GOING_MS) wentBy else 0
        val bands = StaticBands.of(prevPixels, pixels, w, h)
        // Only without the app's word: under covers that hide most of the page the last bit of a scroll looks still.
        val stood = told == 0 && ScrollShift.stood(prevPixels, pixels, w, h, covered)
        val measured = if (stood) null else pixelsMoved(w, h, covered, bands, going)
        val calm = !stood && told == 0 && word.now == null && littleShowsAndStays(w, h, covered)
        val fromPixels = measured.takeUnless { calm }
        redrawn = stood || calm || ScrollShift.lastSamePage
        // Covers fill the screen and the app, which does report its scrolls, reports none: the page is where it was. Taken
        // for a move of unknown size before, which let the covers go one after the other over a page that stood still.
        // Not when it told of a move to the side: that has no number here, and the page may be another one.
        val stands = told == 0 && !stood && ScrollShift.lastBlind && word.now != null && !ScrollFeed.heardAcross(frameAt)
        return Scroll(word, told, fromPixels, if (stands || stood || calm) 1f else ScrollShift.lastStill, stood, calm)
    }

    private fun logScroll(s: Scroll, dy: Int?, ms: Long) {
        val share = "still=%.2f".format(s.still)
        val how = "told=${s.told} pixels=${s.pixels} $share age=${(android.os.SystemClock.elapsedRealtimeNanos() - frameAt) / NANOS_PER_MS - ms}"
        val not = "scroll unmeasured ms=$ms $share stood=${s.stood} calm=${s.calm} ${ScrollShift.lastWhy}"
        Log.i(DIAG_TAG, if (dy == null) not else "scroll dy=$dy ms=$ms $how")
    }

    /**
     * The page may have moved, by how much is not known. Whether the covers are where their faces are all the same: each of
     * them [followed] its surroundings.
     */
    private fun unmeasured(still: Float, followed: Boolean): Boolean {
        // Most of the page moved: answers wait until their faces show again closely.
        // A part that changes on a page that stays (a video, an animation) does not count.
        if (still >= PageFollow.STAYED) return false
        if (!followed) {
            pageMovedUnderCovers()
            return false
        }
        page.forget()
        judge?.memory?.unsure()
        seen = emptyList()
        looks.invalidate()
        return true
    }

    /**
     * Too little shows between the covers to measure a move ([ScrollShift.lastBlind]), and what does show is where it was: the
     * page is taken to stand. Taken for a move of unknown size before, a page of which one photo or nothing at all showed lost
     * every cover for half a second (owner's phone, 2026-12-23). An app that reports its scrolls is asked instead.
     */
    private fun littleShowsAndStays(w: Int, h: Int, covered: List<CoverArea>): Boolean =
        ScrollShift.lastBlind && !OpenView.moved(OpenView.compare(prevPixels, pixels, w, h, covered))

    /**
     * How far the pixels say the page went. Each frame is read outside the covers that it shows itself, where that is known
     * ([LatelyCovered.inFrame]): covers move with the page, and the places of both frames together hid so much of it that a
     * page of cards that look alike was taken to have moved by one card less than it did (owner's phone, 2026-12-23).
     */
    private fun pixelsMoved(w: Int, h: Int, covered: List<CoverArea>, bands: List<CoverArea>, going: Int): Int? {
        if (!lately.atOnce) return ScrollShift.estimate(prevPixels, pixels, w, h, covered + bands, going = going)
        val before = lately.inFrame(prevNs, ghosts) + bands
        val now = lately.inFrame(frameNs, ghosts) + bands
        return ScrollShift.estimate(prevPixels, pixels, w, h, before, going = going, coversB = now)
    }

    /** The last two frames show the same page, which stood still ([ScrollShift.lastSamePage], [ScrollShift.stood]). */
    private var redrawn = false

    /** The last move that was measured, and when ([nowMs]). */
    private var wentBy = 0
    private var wentAt = Long.MIN_VALUE / 2

    /**
     * Most of the page moved, by how much is not known: each cover looks for its own surroundings on the new frame and moves
     * with them ([CoverFollow]): a swipe sideways, a grid, a panned photo. When every cover found its place, the page did not
     * move "under" them: they stay up, and no cover comes down to be put up again 1-2 s later.
     */
    private fun eachFollowed(still: Float, w: Int, h: Int, covered: List<CoverArea>): Boolean {
        if (still >= PageFollow.STAYED || nowMs() - followFailedAt < FOLLOW_AGAIN_MS) return false
        return followCovers(w, h, covered).also { if (!it && tracker.movableCount > 0) followFailedAt = nowMs() }
    }

    /**
     * When the covers last did not find their surroundings ([nowMs]). The search takes up to [FOLLOW_BUDGET_MS]: done again on
     * every frame of a fast swipe, the next frame was so far on that nothing could measure it either, and the covers stood
     * beside the photos for 2 s (owner's phone, 2026-12-23).
     */
    private var followFailedAt = Long.MIN_VALUE / 2

    /** What of the app stays while its page moves ([PageBars]). */
    private val bars = PageBars()

    /** How high its photos are ([PhotoSizes]). */
    private val sizes = PhotoSizes()

    /** Another page or app is on the screen: what was learnt of the one before is let go. */
    private fun pageGone() {
        bars.reset()
        sizes.reset()
    }

    /** Whether the app's bars are where they were, though most of the screen changed or the page moved under the covers. */
    private fun barsStay(w: Int, h: Int): Boolean =
        bars.inBoth(prevPixels, pixels, w, h, lately.mayShow(prevNs, ghosts) + shown, statusBarPx * h / screenH.coerceAtLeast(1))

    private fun learnBars(w: Int, h: Int, dy: Int) =
        bars.moved(prevPixels, pixels, w, h, lately.mayShow(prevNs, ghosts) + shown, dy, statusBarPx * h / screenH.coerceAtLeast(1))

    /** The page moved by [dy] pixels of a frame [h] high: the covers, the answers and what was found move with it. */
    private fun movePage(dy: Int, h: Int) {
        val share = dy.toFloat() / h
        unchecked = true
        righted = false
        movedAt = nowMs()
        scrolledAt = frameAt
        if (dy != 0) {
            awaited.scrolled()
            wentBy = dy
            wentAt = movedAt
        }
        looks.moved(share)
        movedSince += share
        tracker.shift(share)
        rightMoves = rightMoves.mapNotNull { CoverRules.shift(it, share) }
        judge?.memory?.shift(share)
        // What was found moves too: a tick that does not look gives it to the tracker again, which before put the
        // covers back where they were before the scroll until the next look.
        seen = seen.mapNotNull { CoverRules.shift(it, share) }
    }

    /**
     * No cell outside the covers changed, but the app says its list moved: covers hide the page, or came down a moment
     * ago and are still left out. The covers, and what a look that runs now will find, go by the app's word. Before, it
     * was not asked here: covers that filled the screen stayed behind, and faces found during a swipe were covered where
     * they had been (owner's phone, 2026-12-22). With covers up, the word can be about another list, over the page: it is
     * not taken when the gaps between them show a page that stood still, and let go in the end ([PageFollow.refused]). Empty
     * gaps say nothing either way, and a word that was waited for ([awaited]) is about the frame before.
     */
    private fun toldUnderCovers(w: Int, h: Int, covered: List<CoverArea>): Boolean {
        val word = ScrollFeed.word(prevAt, frameAt, h.toDouble() / screenH.coerceAtLeast(1))
        val told = page.told(word)
        if (told == 0) return false
        if (!awaited.on && shown.isNotEmpty() && !OpenView.moved(OpenView.compare(prevPixels, pixels, w, h, covered))) {
            ScrollShift.estimate(prevPixels, pixels, w, h, covered + StaticBands.of(prevPixels, pixels, w, h))
            if (!ScrollShift.lastBlind) {
                page.refused(word)
                return false
            }
        }
        lastShift = page.take(word)
        awaited.end()
        if (diagnostics()) Log.i(DIAG_TAG, "scroll dy=$told under covers")
        blindSince = 0L
        lost.saw(prevAt, frameAt, moved = true, measured = false)
        learnBars(w, h, told)
        movePage(told, h)
        return true
    }

    /**
     * The page moved by an unknown amount: moves each cover to where its surroundings went ([CoverFollow]). True
     * when there is a cover to move and every one of them was found; false leaves every cover where it is.
     */
    private fun followCovers(w: Int, h: Int, covered: List<CoverArea>): Boolean {
        // At most FOLLOW_MAX searches (10-40 ms each); covers past them stay where they are until the next look.
        if (tracker.movableCount == 0) return false
        // A screen that cannot be seen ([SecureScreen]) has nothing to follow: each search failed through every
        // size of a pinch, and two covers held the loop for 4 s while a WhatsApp profile photo was open (owner's
        // phone, 2026-12-19).
        if (SecureScreen.blank(pixels, w, h, statusBarPx * h / screenH.coerceAtLeast(1), covered + listOfNotNull(button()))) return false
        val t0 = android.os.SystemClock.elapsedRealtime()
        val maxX = w / 4
        val maxY = h / 6
        // Past the budget the rest stay unknown: the loop does not stand still while faces may be open. Asked inside a
        // search too: the budget used to be looked at only between two of them, and one alone took up to 3.4 s.
        var found = false
        val late = { android.os.SystemClock.elapsedRealtime() - t0 > if (found) FOLLOW_BUDGET_MS else FOLLOW_FIRST_MS }
        val unknown = tracker.followSteps(FOLLOW_MAX, FOLLOW_MISSES) { a ->
            if (late()) return@followSteps null
            val box = CoverRules.cover(a)
            val by = CoverFollow.track(prevPixels, pixels, w, h, box, covered, maxX, maxY, late) ?: return@followSteps null
            found = true
            // A pinch grows or shrinks the cover about the centre it was searched around, with its face.
            CoverRules.Step(by.dx.toFloat() / w, by.dy.toFloat() / h, by.scale, (box.left + box.right) / 2f, (box.top + box.bottom) / 2f)
        }
        if (diagnostics()) Log.i(DIAG_TAG, "follow unknown=$unknown ms=${android.os.SystemClock.elapsedRealtime() - t0}")
        return unknown == 0
    }

    /**
     * The page moved under the covers and nobody knows by how much. What was found belongs to the page as it
     * was: given to the tracker again by a tick that does not look, it kept the old covers up as if found again.
     * The covers themselves stay until the page has been looked at ([CoverTracker.update]).
     */
    private fun pageMovedUnderCovers() {
        judge?.memory?.unsure()
        seen = emptyList()
        looks.invalidate()
        if (shown.isNotEmpty()) movedUnder = true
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
            looks.invalidate()
            if (!barsStay(w, h)) pageGone()
            tracker.newScreen()
            judge?.memory?.reset()
            seen = emptyList()
            movedUnder = true
            return true
        }
        if (!OpenView.blind(open, w, h)) {
            blindSince = 0L
            return false
        }
        return blindTooLong(open)
    }

    /** The rest of [movedUnderCovers], for a page of which nothing is open: whether the covers are looked at again now. */
    private fun blindTooLong(open: OpenView.Change): Boolean {
        // Nothing of the page is open, so a scroll cannot be seen at all. The covers are looked at again after a
        // while instead of staying for good. Android sends frames only when something on the screen changed.
        val now = android.os.SystemClock.elapsedRealtime()
        if (blindSince == 0L) blindSince = now
        if (clear.usable(clearReady(), nowMs())) {
            // What is under the covers can be seen: looked at often, and no cover comes down for it.
            if (now - blindSince < BLIND_CLEAR_MS) return false
            blindSince = now
            return true
        }
        if (now - blindSince < BLIND_HOLD_MS) return false
        // The app said nothing scrolled since the page went out of sight (a photo opened full screen and left as it
        // is): the covers stay up longer. A recheck takes them down, and a face under its own cover is never found
        // again, so the face showed until the next look; on the owner's phone the cover seemed to stop by itself after
        // about 10 s (2026-12-18). Without the app's word (Android 8, or the scroll helper off) it stays 10 s.
        val quiet = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P && ScrollFeed.isConnected &&
            ScrollFeed.lastHeardNanos < blindSince * NANOS_PER_MS
        if (quiet && now - blindSince < BLIND_QUIET_HOLD_MS) return false
        logOpen("blind-recheck", open)
        blindSince = 0L
        looks.invalidate()
        tracker.newScreen()
        seen = emptyList()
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
            movedUnder = false
            secure.reset()
            secureUp = false
            windowUnseen = null
            clearOwed = false
            clearDoubt = false
            looks.leave()
            page.forget()
            awaited.end()
            pageGone()
            tracker.reset()
            pacing.reset()
            // Answers kept by place belong to the screen that was left: one could pass to another face at the same place.
            judge?.memory?.reset()
            main.post {
                if (!stopped) windows?.clear()
                ghosts.applied(change, System.nanoTime())
            }
        }
        // The newest frame is still kept for the first look after this (see [away]), but not copied: a tick here
        // copied a whole frame eight times a second while nothing was looked at (council review, 2026-12-13).
        park()
        away = true
    }

    /**
     * Ruwano's own screens and Android's lock screen are never covered: the owner asked for nothing to be covered
     * there, and the lock screen's clock and face-unlock picture were taken for faces. With covering in chosen
     * apps only, neither is any other app, and nothing is looked for there.
     */
    private fun looksHere(settings: CoverSettings): Boolean = !OwnScreens.showing && !lock.locked() && (here || !CoverPlaces.limited(settings))

    /**
     * With covering in chosen apps only ([CoverPlaces]): whether the app in front is one of them, from usage
     * events read every [FRONT_READ_MS] ([FrontApp]); without Usage access the cover works in every app. When a
     * chosen app leaves the front its covers come down at once; the capture loop then rests ([looksHere]).
     */
    private val frontWatch = object : Runnable {
        override fun run() {
            if (stopped) return
            val settings = CoverSettingsStore.settings.value
            val limited = CoverPlaces.limited(settings)
            // Screen off: nothing is read, and the last answer stays for the moment the screen comes on.
            val awake = power.isInteractive
            if (!limited) {
                here = true
                // The cover over a screen it cannot see comes down when another screen comes to the front.
                if (awake && secureUp) FrontApp.poll(this@ScreenCoverService)
            } else if (awake) {
                val front = if (FrontApp.poll(this@ScreenCoverService)) FrontApp.pkg else null
                val next = CoverPlaces.covers(settings, front)
                if (next != here && diagnostics()) Log.i(DIAG_TAG, "chosen apps: covers=$next known=${front != null}")
                // Ahead of covers still waiting to be drawn: those are dropped when their turn comes ([show]).
                // The loop is told too: back in the app within one tick, it would take the covers as still shown.
                if (here && !next) {
                    main.postAtFrontOfQueue { if (!here && !stopped) windows?.clear() }
                    loop.post { nothingShown() }
                }
                here = next
            }
            // The cover button stays while the cover works here, to turn it off (owner's phone test, 2026-12-13).
            CoverBubble.on(this@ScreenCoverService, awake && here && !OwnScreens.showing && !frontLock.locked())
            frontLoop.postDelayed(this, if ((limited || secureUp) && awake) FRONT_READ_MS else FRONT_IDLE_MS)
        }
    }

    /**
     * Chooses and shows the covers for [seen]. Returns true when a later tick has something left to do. With [sight]
     * (the same page without the covers) faces under a cover are judged and checked too, and the covers' pictures are
     * of what is there.
     */
    private fun step(frame: Frame, settings: CoverSettings, changed: Boolean, looked: Boolean, sight: Sight? = null): Boolean {
        // The covers on the screen, and those that may still be in this frame, are left out of every look.
        val view = sight ?: Sight(frame.bitmap, pixels, inNewest())
        val bitmap = view.bitmap
        // Ages and cadences on the running clock: a date set back or forward never freezes or ends a cover.
        val now = android.os.SystemClock.elapsedRealtime()
        val level = PeopleJudge.levelOf(settings.sensitivity)
        val kept = CoverRules.keep(seen, settings.sensitivity.strictness)
        val w = judge
        // An answer stays only while its place looks the same on the frames that show it (see JudgeMemory).
        val lookAt = { a: CoverArea -> FaceLook.of(view.pixels, bitmap.width, bitmap.height, a, view.over) }
        if (settings.gender != CoverGender.All) lastVerified = w?.memory?.verify(now, { CoverRules.hidden(it, view.over) }, onTheMove(), lookAt) ?: 0
        val chosen = chooseByGender(kept, lookAt, settings, level, bitmap, now, sight)
        val byKind = PeopleJudge.byWho(chosen, settings.who)
        val people = kept.filter { PeopleJudge.personCounts(it) }
        val adult = if (settings.adult && w != null) explicit(w, bitmap, people, level, now) else emptyList()
        val found = byKind + adult.filter { a -> byKind.none { CoverRules.overlap(it, a) > SAME_AREA } }
        logDebug(kept, found.size, adult.size, now)
        // The faces that get no cover: a photo that reaches one of them stops short of it.
        val apart = kept.filter { f -> f.kind == CoverKind.Face && found.none { CoverRules.same(it, f, SAME_AREA) } }
        val covers = CoverRules.drawn(tracker.update(grid(frame.bitmap), found, now, looked), apart)
            .mapNotNull { if (it.area >= WHOLE_SCREEN) it else bars.clip(CoverRules.cover(it, apart), it) }
        // The same covers over the same screen are already up: drawing them again would only make Android
        // send a new frame, and the loop would never rest.
        if (changed || covers != shown) show(frame, covers, settings, sight?.bitmap)
        // Owed: the explicit check of this screen, and the end of a whole-screen cover (it comes down after a
        // while to look again, which only a tick can do). Pictures waiting to be judged keep the loop going through
        // the worker being busy.
        return liftOwed || settings.adult && w != null && (w.adultAvailable && !adultChecked || w.wholeCovered(now))
    }

    /** Covers for explicit pictures, by the checks done so far; begins the next check when it is due. */
    private fun explicit(w: PeopleJudgeWorker, bitmap: Bitmap, people: List<CoverArea>, level: JudgeLevel, now: Long): List<CoverArea> {
        // Not in the moment covers are down for a look: the check took half the processor and that look twice as long.
        val due = !revealed && w.adultDue(now)
        if (due && w.checkAdult(bitmap, listOf(PeopleJudgeWorker.WHOLE) + people.take(ADULT_PEOPLE), level)) adultChecked = true
        // Such a cover waits for no answer about who it is.
        return w.adultCovers(people, now).map { it.copy(picture = null) }
    }

    /** Whether [a] cannot be judged now: a cover lies over it, or on a clear picture ([sight]) the keyboard does. */
    private fun notSeen(a: CoverArea, sight: Sight?): Boolean =
        if (sight != null) CoverRules.hidden(a, sight.over, UNDER_COVER) else CoverRules.hidden(a, inNewest(), UNDER_COVER)

    /** Counts screen turns; see [show]. */
    private val turns = java.util.concurrent.atomic.AtomicInteger(0)

    /** One draw waiting for the main thread; a newer one replaces it ([show]). */
    private class PendingDraw(
        /** The covers' pictures, made on the capture loop ([CoverWindows.pictures]). */
        val pictures: List<Bitmap?>,
        val covers: List<CoverArea>,
        val sw: Int,
        val sh: Int,
        val settings: CoverSettings,
        val change: Int,
        val turn: Int,
    )

    /**
     * At most one draw waits for the main thread. During a scroll the covers change every tick; each step used to post
     * its own draw holding a whole frame, and on a slow main thread they queued up, drawn later and later behind the
     * page (council review). A newer draw replaces a waiting one; its change number is covered by the newer one
     * ([CoverGhosts.applied] keeps the last). A draw holds only the covers' small pictures, cut here on the capture
     * loop, so the main thread no longer cuts and scales them and no frame waits for it.
     */
    private val pendingDraw = java.util.concurrent.atomic.AtomicReference<PendingDraw?>(null)

    /** The pictures [show] made last, and the covers they were made for ([CoverWindows.pictures]). Loop thread only. */
    private var lastPictures: CoverPictures? = null
    private var picturesFor: List<CoverArea>? = null

    /** [clean]: the page without the covers, to cut the covers' pictures from; null cuts them from [frame]. */
    private fun show(frame: Frame, covers: List<CoverArea>, settings: CoverSettings, clean: Bitmap? = null) {
        // The turn first: a screen turn from here on drops this draw ([drawLatest]). The pictures before anything is
        // marked as shown, so a failure while they are made leaves the next step to draw again.
        val turn = turns.get()
        val sw = screenW
        val sh = screenH
        // The last pictures, while the covers they were made for are still the ones on the screen: anything that took
        // the covers down or dropped their draw set [shown] to another list, and the frame then shows no cover there.
        val before = lastPictures.takeIf { clean == null && picturesFor === shown && shown.isNotEmpty() }
        val made = if (covers.isEmpty()) null else CoverWindows.pictures(covers, sw, sh, clean ?: frame.bitmap, SCALE, settings, before)
        val pictures: List<Bitmap?> = made?.bitmaps ?: emptyList()
        // A clear picture has seen what is under them: asked again after each, two looks that differ a little took turns for good.
        // Covers that only went with the page hide the same as before. Taken for covers that came down, they kept every look
        // waiting for a frame without them, which does not come while the page moves: faces that scrolled in stayed open to the
        // end of a swipe, 0.5-1 s (owner's phone, 2026-12-23).
        val were = if (lately.atOnce) shown.mapNotNull { CoverRules.shift(it, movedSince) } else shown
        movedSince = 0f
        if (clean == null && CoverRules.uncovers(were, covers)) revealed = true
        val change = ghosts.changing(were, covers)
        shown = covers
        lastPictures = made
        picturesFor = covers
        lately.show(covers, change, atOnce = windows?.byGuard == true)
        val next = PendingDraw(pictures, covers, sw, sh, settings, change, turn)
        // A waiting draw that is replaced, or one the main thread can no longer take, is dropped: its pictures were
        // never shown, and memory frees them.
        if (pendingDraw.getAndSet(next) == null && !main.post(drawLatest)) pendingDraw.set(null)
    }

    /** How far the page went since [show] drew the covers, as a share of the height. */
    private var movedSince = 0f

    /** The covers that the newest frame shows, and with a window for each cover also those it may still show. */
    private fun inNewest(): List<CoverArea> = if (lately.atOnce) lately.inNewest(frameNs, System.nanoTime(), ghosts) else shown + ghosts.areas

    /** The covers were taken down, or never drawn, outside [show]: their places are watched again as well. */
    private fun nothingShown() {
        shown = emptyList()
        lately.clear()
    }

    private val drawLatest = Runnable {
        val d = pendingDraw.getAndSet(null) ?: return@Runnable
        if (d.covers.isEmpty()) {
            if (!stopped) windows?.empty()
            drawn(d.change)
            return@Runnable
        }
        // A chosen app that left the front meanwhile gets none ([frontWatch]).
        if (!stopped && d.turn == turns.get() && (here || !CoverPlaces.limited(d.settings))) {
            val drew = windows?.show(d.covers, d.sw, d.sh, d.pictures, d.settings) != false
            // "Display over other apps" was taken away and the guard is not there to draw them: faces stay open.
            val now = android.os.SystemClock.uptimeMillis()
            if (drew) {
                undrawnSince = 0L
            } else if (undrawnSince == 0L) {
                undrawnSince = now
            } else if (now - undrawnSince > UNDRAWN_MS) {
                endBroken("covers cannot be drawn")
            }
        } else if (!stopped) {
            // Not drawn: dropped by a change of the screen (a turn, dark mode, the font size), or the chosen app
            // left the front. What was meant to be drawn is not on screen, so the next step must draw again
            // instead of taking it as shown (council review, 2026-12-13: back within one tick left faces open).
            loop.post { nothingShown() }
        }
        drawn(d.change)
    }

    /** Main thread: tells [ghosts] when the screen shows change number [change]. */
    private fun drawn(change: Int) {
        val w = windows
        if (w == null) ghosts.applied(change, System.nanoTime()) else w.whenDrawn { ghosts.applied(change, System.nanoTime()) }
    }

    /**
     * The newest frame: a new one from Android, else one [pageMoved] took during the last look. The one that
     * is not used is given back.
     */
    private fun newest(): Grabbed? {
        val g = grab()
        val p = pending
        pending = null
        if (g == null) return p
        p?.bitmap?.let(bitmaps::give)
        return g
    }

    /**
     * Asked by a full look before each model run (1.2-2.7 s for the whole look on the owner's phone; a swipe
     * that started meanwhile was not followed, and women scrolled out from under their covers stayed open that
     * long). True when a newer frame shows the page moved ([FrameCells.moved]) against the frame being looked
     * at. The frame is kept for the next pass ([pending]), which then follows the scroll.
     */
    private fun pageMoved(): Boolean {
        val g = grab() ?: return false
        pending?.bitmap?.let(bitmaps::give)
        pending = g
        val last = lastCells ?: return false
        val b = g.bitmap
        val n = b.width * b.height
        if (peekPixels.size != n) peekPixels = IntArray(n)
        b.getPixels(peekPixels, 0, b.width, 0, 0, b.width, b.height)
        val cells = FrameCells.of(peekPixels, b.width, b.height, skipTop = statusBarPx * b.height / screenH.coerceAtLeast(1))
        return FrameCells.moved(last, cells, lately.places(frameNs, ghosts, shownNs(g)))
    }

    /** One number per screen cell, see [FrameCells]. */
    private fun cells(frame: Bitmap): IntArray {
        val n = frame.width * frame.height
        if (pixels.size != n) pixels = IntArray(n)
        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
        return FrameCells.of(pixels, frame.width, frame.height, skipTop = (statusBarPx * frame.height / screenH.coerceAtLeast(1)))
    }

    private val bitmaps = Bitmaps()

    /**
     * The areas the women / men choice covers; those that still have to be judged are cut out ([cutOut]).
     * With "everyone", or while no judge is available (they load in a few seconds) or at all, everyone is covered.
     */
    private fun chooseByGender(
        kept: List<CoverArea>,
        lookAt: (CoverArea) -> FloatArray?,
        settings: CoverSettings,
        level: JudgeLevel,
        bitmap: Bitmap,
        now: Long,
        sight: Sight?,
    ): List<CoverArea> {
        val w = judge
        val frameW = bitmap.width
        liftOwed = false
        lastJudging = 0
        if (settings.gender == CoverGender.All || w == null) return kept
        if (!w.ready && !w.canJudge) return kept
        // Asked before the answers are read: an answer is there once it is not expected any more.
        val coming = kept.mapNotNull { a -> a.picture?.takeIf(w::expects) }.toSet()
        val answered = w.memory.annotate(kept, now, lookAt).map { a -> if (a.female == null) byPicture(w, a, now, sight) else a }
        val annotated = cutOut(w, answered, answered.filter { it.female == null && it.picture !in coming }, bitmap, sight, lookAt)
        keepPictures(kept, annotated)
        // The judges are loading (a few seconds): everyone is covered, and what the screen shows was cut out now, so
        // it is judged once they are there. The screen will have covered them by then.
        if (!w.ready) return annotated
        // Whoever is covered now stays covered a little past the bar a new face has to reach ([PeopleJudge.select]).
        val normal = PeopleJudge.select(annotated, settings.gender, level, frameW)
        val up = shown.filter { it.area < WHOLE_SCREEN }
        val sticky = annotated.filter { PeopleJudge.coveredNow(it, up, frameW) }
        val selected = if (sticky.isEmpty()) {
            normal
        } else {
            normal + PeopleJudge.select(annotated, settings.gender, level, frameW, held = true).filter { it !in normal && it in sticky }
        }
        val lifted = liftJudged(w, now) { cover, judged ->
            PeopleJudge.select(listOf(judged), settings.gender, level, frameW).isEmpty() &&
                selected.none { CoverRules.overlap(it, cover) > SAME_PERSON }
        }
        if (lifted.isEmpty()) return selected
        // What was found there goes too, or it would put the same cover up again in this step.
        val under = { a: CoverArea -> a.female == null && lifted.any { CoverRules.overlap(it, a) > SAME_PERSON } }
        seen = seen.filterNot(under)
        return selected.filterNot(under)
    }

    /** Whether the page moves now, or did a moment ago: the places of what was found on it are not exact. */
    private fun onTheMove(): Boolean = nowMs() - movedAt < SETTLED_MS

    /**
     * [a], whose place has no answer that can be checked, with the answer for the picture it was cut out in: while it is under
     * its cover, or while the page moves and it moves along. On a page that stands still the place has to show the same face
     * (see [com.ruwano.launcher.core.JudgeMemory.verify]): the answer is brought there in time.
     */
    private fun byPicture(w: PeopleJudgeWorker, a: CoverArea, now: Long, sight: Sight?): CoverArea {
        val picture = a.picture ?: return a
        val answered = w.memory.answered(picture, a) ?: return a
        if (notSeen(a, sight)) return answered
        if (!onTheMove()) return a
        w.memory.bring(picture, a, now)
        return answered
    }

    /**
     * Cuts those of [toJudge] that [bitmap] shows out to be judged, and returns [all] with their pictures. Under a cover the frame
     * shows the cover, and an answer about a cover is about nobody; such a face keeps its cover until the screen shows it
     * again. While the page moves only a look cuts out ([cutFound]): the places are not exact.
     */
    private fun cutOut(
        w: PeopleJudgeWorker, all: List<CoverArea>, toJudge: List<CoverArea>, bitmap: Bitmap, sight: Sight?, lookAt: (CoverArea) -> FloatArray?,
    ): List<CoverArea> {
        val (told, asked) = toJudge.partition { PeopleJudge.toldByFace(it, all) }
        val wait = PeopleJudge.judgeOrder(asked, bitmap.width)
        if (wait.isEmpty() && told.isEmpty()) return all
        val open = if (sight == null && onTheMove()) emptyList() else wait.filterNot { notSeen(it, sight) }
        lastJudging = wait.size
        lastHiddenWaiting = wait.size - open.size
        val cut = if (open.isEmpty()) emptyMap() else w.offer(bitmap, open, open.map(lookAt))
        val pictures = wait.associateWith { cut[it] ?: PeopleJudge.NO_PICTURE }
        return all.map { a -> if (a in told) a.copy(picture = null) else pictures[a]?.let { a.copy(picture = it) } ?: a }
    }

    /** The findings keep their pictures for the next steps: [now] are [before] after this one. */
    private fun keepPictures(before: List<CoverArea>, now: List<CoverArea>) {
        val new = before.zip(now).filter { (a, b) -> a.picture != b.picture }.associate { (a, b) -> a to b.picture }
        if (new.isNotEmpty()) seen = seen.map { a -> if (a in new) a.copy(picture = new[a]) else a }
    }

    /**
     * A cover put up while its face was waiting to be judged comes down once the answer clears it ([cleared], given the cover
     * and the cover with its answer): the face is under the cover now, so it would not be found again to say so. The answer is
     * the one for the picture its face was cut out in, wherever the page went since, or the one kept for the place. Only a
     * waiting cover (female == null) comes down this way. One that went up on a judge's word stays until the screen around it
     * changes: a later frame that finds the face without its body, or the body without its face, can judge the same person
     * differently, and that must not uncover them.
     *
     * A waiting cover that no answer is coming for (its picture was let go, or its face lay under another cover) would stay
     * for as long as the page stands. It comes down once the page stands still and no look runs (a full one takes up to 2 s,
     * and the face was open until it ended), so its face is seen and judged; once for each
     * place until the page moves again, since a face that cannot be judged at all would come and go for good. A body whose
     * face is covered on its answer stays. Returns those.
     */
    private fun liftJudged(w: PeopleJudgeWorker, now: Long, cleared: (CoverArea, CoverArea) -> Boolean): List<CoverArea> {
        val still = !unchecked && !looks.running && nowMs() - movedAt >= LOST_MS
        if (liftedFor != movedAt) liftedAlone = emptyList()
        liftedFor = movedAt
        val byFace = tracker.current.filter { it.kind == CoverKind.Face && it.female != null }
        // Before the answer is read: see [chooseByGender].
        val alone = tracker.current.filter { waitsAlone(w, it, byFace) }
        var lifted = 0
        val lost = ArrayList<CoverArea>()
        tracker.drop { cover ->
            val picture = cover.picture
            if (cover.female != null || picture == null) return@drop false
            val byPlace = w.memory.peek(cover, now)
            val judged = w.memory.answered(picture, cover) ?: byPlace
            if (judged.female == null) {
                if (cover !in alone) return@drop false
                lost += cover
                return@drop still
            }
            cleared(cover, judged).also { gone ->
                if (gone) lifted++
                if (gone && byPlace.female == null) w.memory.bring(picture, cover, now)
            }
        }
        if (lost.isNotEmpty() && !still) liftOwed = true
        val gone = if (still) lost else emptyList()
        liftedAlone = liftedAlone + gone
        if (lifted + gone.size > 0 && diagnostics()) Log.i(DIAG_TAG, "judged covers off=$lifted, without an answer=${gone.size}")
        return gone
    }

    /** No answer is coming for [cover], it has not come down for that yet, and no covered face ([byFace]) keeps it up. */
    private fun waitsAlone(w: PeopleJudgeWorker, cover: CoverArea, byFace: List<CoverArea>): Boolean {
        val picture = cover.picture ?: return false
        if (cover.female != null || w.expects(picture)) return false
        if (cover.kind == CoverKind.Person && PeopleJudge.holdsFace(cover, byFace)) return false
        return liftedAlone.none { CoverRules.overlap(it, cover) > SAME_PERSON }
    }

    /** A cover waits for an answer that is not coming, and comes down when the page stands still ([liftJudged]). */
    private var liftOwed = false

    /** Where such covers came down since the page moved last, at [liftedFor] ([movedAt]). */
    private var liftedAlone: List<CoverArea> = emptyList()
    private var liftedFor = Long.MIN_VALUE

    /** Diagnostics only: how many waited to be judged on the last step. */
    private var lastJudging = 0

    /** Debug builds only, once a second: boxes and scores, never pictures or app names. */
    private fun logDebug(kept: List<CoverArea>, covers: Int, adult: Int, now: Long) {
        if (!diagnostics() || now - lastDebugLog < DEBUG_LOG_MS) return
        lastDebugLog = now
        val w = judge
        val seen = kept.map { w?.memory?.peek(it, now) ?: it }.joinToString { x ->
            "%s[%.2f,%.2f,%.2f,%.2f s=%.2f f=%s c=%s]".format(x.kind.name.take(1), x.left, x.top, x.right, x.bottom, x.score, x.female, x.child)
        }
        val open = lastOpen?.let { "${it.changed}/${it.open}" } ?: "-"
        Log.i(
            DIAG_TAG,
            "detectMs=$lastDetectMs ${detector?.lastStats} open=$open shift=$lastShift hiddenWaiting=$lastHiddenWaiting ready=${w?.ready} judge=$lastJudging " +
                "host=${if (windows?.byGuard == true) "guard" else "app"} " +
                "covers=$covers adult=$adult kept=$seen " +
                "drawn=${shown.joinToString { "[%.2f,%.2f,%.2f,%.2f]".format(it.left, it.top, it.right, it.bottom) }} " +
                "page=%.2f-%.2f".format(bars.top, bars.bottom),
        )
    }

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
    private fun diagnostics(): Boolean = diag.on(debuggable)

    private val diag = DiagSwitch(DIAG_TAG)
    private val laps = Laps()

    /** A copy of a captured frame and the time Android drew it (on the clock of System.nanoTime). */
    private class Grabbed(val bitmap: Bitmap, val drawnNs: Long)

    private var shortFrame: java.nio.ByteBuffer? = null

    /**
     * [buffer] when it holds [size] bytes. Some phones leave the padding off the last row, and copyPixelsFromBuffer
     * then fails on every frame (audit R16): the rows are copied into a buffer of the full size instead.
     */
    private fun full(buffer: java.nio.ByteBuffer, size: Int): java.nio.ByteBuffer {
        if (buffer.remaining() >= size) return buffer
        val out = shortFrame?.takeIf { it.capacity() >= size } ?: java.nio.ByteBuffer.allocateDirect(size).also { shortFrame = it }
        out.clear()
        out.put(buffer)
        while (out.position() < size) out.put(0.toByte())
        out.flip()
        return out
    }

    /** Copies the newest frame into a bitmap (some phones pad each row). */
    private fun grab(): Grabbed? {
        return synchronized(readerLock) { grabLocked() }
    }

    /**
     * Android's newest frame while nothing is looked at ([ownScreen]), held as it came, not copied. The reader holds
     * two: one parked leaves one for [grabLocked]. Under [readerLock].
     */
    private var parked: android.media.Image? = null

    /** Keeps Android's newest frame in [parked], the one before it given back; a frame a look left goes too. */
    private fun park() {
        pending?.bitmap?.let(bitmaps::give)
        pending = null
        synchronized(readerLock) {
            val image = runCatching { reader?.let(::newestImage) }.onFailure { failed(it) }.getOrNull() ?: return
            parked?.close()
            parked = image
        }
    }

    /** The [parked] frame, copied now, or null when none came while away. */
    private fun unpark(): Grabbed? = synchronized(readerLock) {
        val image = parked ?: return null
        parked = null
        copyOut(image)
    }

    /** Drops the [parked] frame (a new reader, or the end). Under [readerLock]. */
    private fun dropParked() {
        parked?.close()
        parked = null
    }

    /**
     * Frames in a row that could not be read. Past [MAX_FAILED_FRAMES] the cover ends and says so (audit R15): before,
     * it kept capturing, covered nothing and used the battery without a word.
     */
    private var failedFrames = 0

    private fun failed(e: Throwable) {
        Log.w(TAG, "Frame copy failed", e)
        if (++failedFrames == MAX_FAILED_FRAMES) {
            main.post {
                endedByAndroid = true
                stopSelf()
            }
        }
    }

    /** The newest frame that waits in [r], without waiting for the one after it ([NewestFrame]). */
    private fun newestImage(r: ImageReader): android.media.Image? {
        var any = false
        return NewestFrame.take(
            next = {
                // Both places of the reader are taken when one is [parked]: the one just taken is the newest to be had.
                if (any) runCatching { r.acquireNextImage() }.getOrNull() else r.acquireNextImage().also { any = true }
            },
            drop = { it.close() },
            now = ::nowMs,
        )
    }

    private fun grabLocked(): Grabbed? {
        val image = runCatching { reader?.let(::newestImage) }.onFailure { failed(it) }.getOrNull() ?: return null
        // A newer frame came: the one parked while away is old now.
        dropParked()
        return copyOut(image)
    }

    /** Copies [image] into a pooled bitmap and closes it. Under [readerLock]. */
    private fun copyOut(image: android.media.Image): Grabbed? {
        return try {
            val plane = image.planes[0]
            val padding = plane.rowStride - plane.pixelStride * image.width
            val pw = image.width + padding / plane.pixelStride
            val padded = bitmaps.take(pw, image.height) ?: Bitmap.createBitmap(pw, image.height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(full(plane.buffer, pw * image.height * BYTES_PER_PIXEL))
            val bitmap = if (padding == 0) padded else cropped(padded, image.width, image.height)
            failedFrames = 0
            Grabbed(bitmap, image.timestamp)
        } catch (e: RuntimeException) {
            failed(e)
            null
        } finally {
            image.close()
        }
    }

    /**
     * The frame without the row padding, in a pooled bitmap. Bitmap.createBitmap(src, x, y, w, h) made a new,
     * immutable 2.6 MB bitmap for every frame on phones that pad rows, which the pool could not take back, so
     * those phones still collected garbage every few seconds.
     */
    private fun cropped(padded: Bitmap, w: Int, h: Int): Bitmap {
        val out = bitmaps.take(w, h) ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // Drawn at the origin: the padding columns fall outside [out] and are clipped. SRC copies the pixels as
        // they are; the default paint blends, so a see-through pixel would let the reused bitmap's last frame show.
        android.graphics.Canvas(out).drawBitmap(padded, 0f, 0f, COPY)
        bitmaps.give(padded)
        return out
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
        if (diagnostics()) Looper.getMainLooper().setMessageLogging(null)
        loop.removeCallbacks(tick)
        frontLoop.removeCallbacks(frontWatch)
        frontThread.quitSafely()
        main.post { windows?.clear() }
        display?.release()
        synchronized(readerLock) {
            dropParked()
            reader?.close()
            reader = null
        }
        projection?.unregisterCallback(onStop)
        projection?.stop()
        if (Build.VERSION.SDK_INT >= 29) thermalWatch?.stop()
        loop.post {
            held?.release()
            held = null
            pending?.bitmap?.recycle()
            pending = null
            bitmaps.clear()
            judge?.close()
            // On the loop thread, which may be inside the tracker right now: it is not safe across threads.
            pageGone()
            tracker.reset()
            worker.quitSafely()
        }
        looks.close { detector?.close() }
        if (_running.value) CoverReminder.stopped(this, byAndroid = endedByAndroid)
        _running.value = false
        com.ruwano.launcher.data.CoverTileService.changed(this)
        com.ruwano.launcher.data.relabelProtectionNotice(this)
        CoverBubble.on(this, false)
        // Turned off from its button over a chosen app: the button stays there, now to turn it on again (a switch).
        val front = FrontApp.pkg
        if (!endedByAndroid && !OwnScreens.showing && front != null && CoverPlaces.bubbleFor(CoverSettingsStore.settings.value, front, true) == true) {
            CoverReminder.bubbleShown()
            CoverBubble.show(this)
        }
        super.onDestroy()
    }

    companion object {
        private const val BYTES_PER_PIXEL = 4
        private const val MAX_FAILED_FRAMES = 40

        /** How long covers may fail to be drawn before the cover ends and says so. */
        private const val UNDRAWN_MS = 5_000L
        private const val TAG = "Ruwano"
        private const val SCALE = 0.5f

        /** A page that has not changed for this long after a scroll stands still. */
        private const val SETTLED_MS = 250L

        /** A page that stands this long: a cover that no answer is coming for comes down ([liftJudged]). */
        private const val LOST_MS = 1_000L

        /** A frame this soon after a scroll report may still show the page moving. */
        private const val MOVING_NANOS = 500_000_000L

        /**
         * The picture is this much behind the app's word on its list: drawing it and sending it here takes 2-3 screen turns.
         * Faces found during a scroll were 18 pixels off at a slow pace and 50 at a fast one (owner's phone, 2026-12-22).
         */
        private const val SCREEN_LAG_NANOS = 40_000_000L

        /** The app's word on a frame changes by at most this share of the height afterwards. */
        private const val LATE_WORD_MAX = 0.25
        private const val GRID = 16
        private const val MAX_SEEN = 400
        private const val ADULT_PEOPLE = 3
        private const val SAME_AREA = 0.8f
        private const val SAME_PERSON = 0.4f
        private const val WHOLE_SCREEN = 0.99f

        /** Failed looks in a row that are done again at once (see lookAgain()). */
        private const val LOOK_AGAIN = 2

        /**
         * A face cut out to be judged must have no cover on it: a fifth of a blur over a woman's face once made the judge
         * answer 0.30 for a face it answers 0.78-0.88 for when clear (owner's phone, 2026-11-17).
         */
        private const val UNDER_COVER = 0.02f

        /** A finding this much under covers is taken for a picture of them (see [CoverRules.hidden]). */
        private const val HIDDEN_SHARE = 0.5f

        /** The same, on the first look after the page moved under the covers by an unknown amount ([look]). */
        private const val MOVED_UNDER_SHARE = 0.9f

        /** Covers [followCovers] looks for per frame at most: each search costs 10-40 ms on a phone. */
        private const val FOLLOW_MAX = 4

        /** Between two ticks while covers are down for a look: a frame without them comes 20-35 ms after they went. */
        private const val REVEALED_MS = 45L
        private const val SOON_MS = 5L

        /** This many not found, and none before them: the page went further than is searched. */
        private const val FOLLOW_MISSES = 2

        /**
         * How long [followCovers] may search on one frame; one search that tried every pinch size took 2 s. The 52 searches
         * that found every cover's place took 157 ms at most, none that ran into the limit found them all, and the next
         * frame of the swipe was then too far on to be measured (owner's phone, 2026-12-23).
         */
        private const val FOLLOW_BUDGET_MS = 200L

        /**
         * How long it may search before one cover is found. Of 61 searches that found every cover, 44 were done in 61 ms. A
         * swipe that nothing could measure waited the whole [FOLLOW_BUDGET_MS] for nothing each time (owner's phone, 2026-12-23).
         */
        private const val FOLLOW_FIRST_MS = 100L

        /** A swipe goes on the same way for this long after a move that was measured. */
        private const val GOING_MS = 500L

        /** After a search that failed, none for this long: longer than a swipe. */
        private const val FOLLOW_AGAIN_MS = 700L
        private const val DEBUG_LOG_MS = 1000L
        private const val IDLE_MS = 1000L

        /** Copies pixels as they are (no blending) when a frame's row padding is cut off. */
        private val COPY = android.graphics.Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC)
        }

        /** Covers that leave nothing of the page open are looked at again after this long (see differs()). */
        private const val BLIND_HOLD_MS = 10_000L

        /** The same when the page under the covers can be seen ([ClearView]): nothing comes down for it. */
        private const val BLIND_CLEAR_MS = 1_500L

        private const val UNSEEN_ASK_MS = 1_000L
        private const val UNSEEN_KEEP_MS = 5_000L
        private const val UNSEEN_DISTRUST_MS = 60_000L

        /** How long an app may take to give a picture of its window; one that hangs never does. */
        private const val CLEAR_WAIT_MS = 800L

        /** [BLIND_HOLD_MS] when the app reported no scroll meanwhile. */
        private const val BLIND_QUIET_HOLD_MS = 60_000L
        private const val NANOS_PER_MS = 1_000_000L

        /** A frame older than this has a time that is not on this clock ([shownNs]). */
        private const val MAX_AGE_NS = 1_000_000_000L

        /** How often the app in front is read from usage events, for covering in chosen apps only. */
        private const val FRONT_READ_MS = 250L

        /** With every app covered, how often [frontWatch] looks whether that choice changed. */
        private const val FRONT_IDLE_MS = 1_000L

        /** `adb shell setprop log.tag.RuwanoCover DEBUG` turns the once-a-second diagnostic line on in any build. */
        private const val DIAG_TAG = "RuwanoCover"
        private const val ACTION_STOP = "com.ruwano.launcher.STOP_COVER"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        /**
         * Called with Ruwano in front (Android's share-screen answer just came back), so a plain start is allowed. It
         * is used first because a service started with startForegroundService that stops before startForeground (a
         * refused answer, a lost projection) takes the whole app down, filter and guard included (audit R5).
         */
        fun start(context: Context, code: Int, data: Intent) {
            val intent = Intent(context, ScreenCoverService::class.java).putExtra(EXTRA_CODE, code).putExtra(EXTRA_DATA, data)
            try {
                context.startService(intent)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Screen cover started from the background", e)
                // Android 14 and later: a start in the foreground that then fails to share the screen cannot put the
                // notice up, and the whole app is taken down. The cover does not start; the reminder says it is off.
                if (Build.VERSION.SDK_INT >= 34) return
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ScreenCoverService::class.java).setAction(ACTION_STOP))
        }
    }
}

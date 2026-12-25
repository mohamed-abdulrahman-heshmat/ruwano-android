package com.ruwano.launcher.data.screen

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverKind
import com.ruwano.launcher.core.CoverRules
import com.ruwano.launcher.core.CoverTiles
import com.ruwano.launcher.core.CoverWho
import com.ruwano.launcher.core.DrawnFace
import com.ruwano.launcher.core.Extent
import com.ruwano.launcher.core.FaceFinder
import com.ruwano.launcher.core.PhotoBounds

/**
 * Google's open on-device models (MediaPipe, Apache 2.0): BlazeFace for faces, EfficientDet-Lite0 for whole
 * people. Everything runs on the phone; no picture leaves it or is kept.
 */
class PeopleDetector(private val context: Context) {
    private var faces: FaceDetector? = null
    private var people: ObjectDetector? = null

    // A model that failed to load is not tried again at every call (15-20 per look): that burned the processor and
    // filled the log while the cover found nothing (council review of 0.6.12).
    private var facesFailed = false
    private var peopleFailed = false

    // The face detector of the day (YuNet, [FaceNet]); BlazeFace above stays as the way back when it cannot load.
    private var net: FaceNet? = null
    private var netFailed = false

    private fun net(): FaceNet? {
        if (net != null || netFailed || !FaceNet.available(context)) return net
        return runCatching { FaceNet(context) }.onFailure {
            Log.e(TAG, "Face detector failed to load", it)
            netFailed = true
        }.getOrNull().also { net = it }
    }

    /** Debug builds only: a file named engine_old in the cache folder brings back the old face scan, to compare the two. */
    private fun useNet(): Boolean = net() != null && !(debuggable && java.io.File(context.cacheDir, "engine_old").exists())

    private fun faces(): FaceDetector? {
        if (faces != null || facesFailed) return faces
        return runCatching {
            FaceDetector.createFromOptions(
                context,
                FaceDetector.FaceDetectorOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/face_detector.tflite").build())
                    .setRunningMode(RunningMode.IMAGE)
                    .setMinDetectionConfidence(FLOOR)
                    .setMinSuppressionThreshold(CoverRules.OVERLAP)
                    .build(),
            )
        }.onFailure {
            Log.e(TAG, "Face model failed to load", it)
            facesFailed = true
        }.getOrNull().also { faces = it }
    }

    private fun people(): ObjectDetector? {
        if (people != null || peopleFailed) return people
        return runCatching {
            ObjectDetector.createFromOptions(
                context,
                ObjectDetector.ObjectDetectorOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/person_detector.tflite").build())
                    .setRunningMode(RunningMode.IMAGE)
                    .setMaxResults(CoverRules.MAX_AREAS)
                    .setScoreThreshold(FLOOR)
                    .setCategoryAllowlist(listOf("person"))
                    .build(),
            )
        }.onFailure {
            Log.e(TAG, "Person model failed to load", it)
            peopleFailed = true
        }.getOrNull().also { people = it }
    }

    private var frameNo = 0

    /**
     * How many calls of [find] it takes until every piece of a [w] x [h] screen was looked at: one quick look
     * (see [find]) and then the full ones.
     */
    fun turns(w: Int, h: Int): Int = maxOf(SMALL_TURNS, CoverTiles.large(w, h).size) + 1

    /** Time spent in the models during the last [find], for the diagnostic line. Numbers only. */
    var lastStats: String = ""
        private set
    private var faceNs = 0L
    private var faceRuns = 0
    private var personNs = 0L
    private var personRuns = 0

    /** Asked before each model run of the current [find]; true ends it ([stopped]). */
    private var stopIf: (() -> Boolean)? = null

    /** The last [find] ended early because [stopIf] said so; what it returned is incomplete. */
    var stopped = false
        private set

    /**
     * Called from one thread only (the capture loop).
     *
     * The face model sees every picture squeezed to 128 x 128 and the person model to 320 x 320, so on a whole
     * tall screen a face in a feed is a dozen pixels and is missed. The screen is therefore also looked at in
     * pieces ([CoverTiles]): large squares on every frame, the small ones by turns, and one large square per
     * frame for people. Boxes come back in fractions of the whole picture; [CoverRules.keep] merges repeats.
     *
     * [stopIf] is asked before each model run (a full look makes 15-20 on a tall screen, 1.2-2.7 s on the
     * owner's phone): when it says yes, the look ends there and [stopped] is set. The faces come first and the
     * person model, the slowest, last; [onFaces] gets the faces of a full look before the person model runs. [covers]: the
     * covers that [bitmap] shows, for the edges of the photos.
     */
    fun find(
        bitmap: Bitmap,
        who: CoverWho = CoverWho.Both,
        quick: Boolean = false,
        stopIf: (() -> Boolean)? = null,
        covers: List<CoverArea> = emptyList(),
        onFaces: ((List<CoverArea>) -> Unit)? = null,
    ): List<CoverArea> {
        val w = bitmap.width
        val h = bitmap.height
        stopped = false
        peopleOnly = who == CoverWho.People
        if (w < 8 || h < 8) return emptyList()
        this.stopIf = stopIf
        coversIn = covers
        faceNs = 0L
        faceRuns = 0
        personNs = 0L
        personRuns = 0
        val out = ArrayList<CoverArea>()
        val large = CoverTiles.large(w, h)
        val viaNet = who != CoverWho.People && useNet()
        if (quick) {
            // The first look at a screen that just changed: only what can be found fast and for sure. On a slow
            // phone a full look took 1-2 s (owner's phone, 2026-11-16), and the new screen stayed open that long.
            if (who != CoverWho.People) {
                if (viaNet) {
                    netLook(bitmap, listOf(FaceFinder.whole(w, h)), out)
                } else {
                    detect(bitmap, null, CoverKind.Face, out)
                    large.forEach { detect(bitmap, it, CoverKind.Face, out) }
                    // Doubtful faces wait for the full look, which looks at them a second time.
                    out.removeAll { it.kind == CoverKind.Face && it.score < CoverRules.SURE }
                }
            }
            // The person model takes 0.35-0.7 s a run on a slow phone (the face model 0.05 s): it waits for the
            // full look unless only people are looked for.
            if (who == CoverWho.People) detect(bitmap, null, CoverKind.Person, out)
        } else {
            val n = frameNo++
            val small = CoverTiles.small(w, h)
            if (who != CoverWho.People) {
                if (viaNet) {
                    netLook(bitmap, FaceFinder.bands(w, h), out)
                } else {
                    detect(bitmap, null, CoverKind.Face, out)
                    large.forEach { detect(bitmap, it, CoverKind.Face, out) }
                    small.filterIndexed { i, _ -> i % SMALL_TURNS == n % SMALL_TURNS }.forEach { detect(bitmap, it, CoverKind.Face, out) }
                    secondLook(bitmap, out)
                }
                if (who != CoverWho.Faces && !stopped) onFaces?.invoke(out.toList())
            }
            findPeople(bitmap, who, large, n, out)
        }
        this.stopIf = null
        lastStats = "quick=$quick face=${faceRuns}x${faceNs / 1_000_000}ms person=${personRuns}x${personNs / 1_000_000}ms" +
            if (stopped) " stopped" else ""
        return out
    }

    /**
     * The people of a full look ([turn]: its number), and what they say of the photos of the faces in [out]. With [CoverWho.Faces]
     * only that: they get no cover, and are not looked for on a page without photos.
     */
    private fun findPeople(frame: Bitmap, who: CoverWho, large: List<CoverTiles.Tile>, turn: Int, out: MutableList<CoverArea>) {
        val photos = out.mapNotNull { it.photo }
        if (who == CoverWho.Faces && photos.isEmpty()) return
        val tiles = peopleTiles(photos, large, turn, frame.width, frame.height)
        detect(frame, null, CoverKind.Person, out)
        tiles.forEach { detect(frame, it, CoverKind.Person, out) }
        if (!stopped && people != null) nobodyElse(out, tiles, frame.width, frame.height)
        if (who == CoverWho.Faces) out.removeAll { it.kind == CoverKind.Person }
    }

    /** The large squares to look for people in: one by turns, and the one that holds the most of [photos] when that is another. */
    private fun peopleTiles(photos: List<Extent>, large: List<CoverTiles.Tile>, turn: Int, w: Int, h: Int): List<CoverTiles.Tile> {
        if (large.size < 2) return emptyList()
        val best = large.maxByOrNull { t -> photos.sumOf { shown(it, t, w, h).toDouble() } }?.takeIf { photos.isNotEmpty() }
        return listOfNotNull(large[turn % large.size], best).distinct()
    }

    /** Tells each face of [out] whether anybody else may be in its photo ([CoverRules.alone]). */
    private fun nobodyElse(out: MutableList<CoverArea>, tiles: List<CoverTiles.Tile>, w: Int, h: Int) {
        val (faces, people) = out.partition { it.kind == CoverKind.Face }
        val told = CoverRules.alone(faces, people) { p ->
            // A cover over a part of the photo hides who is there.
            coversIn.none { it.left < p.right && it.right > p.left && it.top < p.bottom && it.bottom > p.top } &&
                (tiles.isEmpty() || tiles.any { shown(p, it, w, h) >= SEEN_NEAR })
        }
        out.clear()
        out += told
        out += people
    }

    /** The share of [photo] that lies in [tile]. */
    private fun shown(photo: Extent, tile: CoverTiles.Tile, w: Int, h: Int): Float {
        val x = minOf(photo.right * w, (tile.x + tile.size).toFloat()) - maxOf(photo.left * w, tile.x.toFloat())
        val y = minOf(photo.bottom * h, (tile.y + tile.size).toFloat()) - maxOf(photo.top * h, tile.y.toFloat())
        val whole = (photo.right - photo.left) * w * (photo.bottom - photo.top) * h
        return if (x <= 0f || y <= 0f || whole <= 0f) 0f else x * y / whole
    }

    /**
     * Looks for faces with [FaceNet] in each of [regions] of [frame] and adds what it finds. Its faces are sure
     * ones: the detector's score floor is above [CoverRules.SURE]'s doubt, and a false face is rare, so they need no
     * second look.
     */
    private fun netLook(frame: Bitmap, regions: List<FaceFinder.Region>, out: MutableList<CoverArea>) {
        val detector = net ?: return
        for (region in regions) {
            if (stopped) return
            if (stopIf?.invoke() == true) {
                stopped = true
                return
            }
            val t0 = System.nanoTime()
            val run = runCatching { detector.find(frame, region) }
            if (run.isFailure) {
                // Loaded, but every run fails on this phone (a missing processor feature): the older face scan takes over
                // instead of the cover staying on and finding nothing.
                if (++netRunFailures >= MAX_NET_RUN_FAILURES) {
                    Log.e(TAG, "Face detector keeps failing; using the older one", run.exceptionOrNull())
                    runCatching { net?.close() }
                    net = null
                    netFailed = true
                    // The faces already found in earlier bands still get merged and their photos below.
                    break
                }
            } else {
                netRunFailures = 0
            }
            val found = run.getOrNull().orEmpty()
            faceNs += System.nanoTime() - t0
            faceRuns++
            for (f in found) out += f.copy(score = maxOf(f.score, CoverRules.SURE))
        }
        // The same face found by two bands that share a seam is one face.
        val merged = CoverRules.nonMax(out.filter { it.kind == CoverKind.Face })
        out.removeAll { it.kind == CoverKind.Face }
        out += withPhotos(frame, merged)
    }

    private var coversIn: List<CoverArea> = emptyList()
    private var argb = IntArray(0)
    private var luma = IntArray(0)

    /**
     * [faces] each with the photo it is in ([PhotoBounds]), found now, on a frame that shows the face: later frames
     * show the cover. An emoji's face is dropped ([DrawnFace]): it is nobody. Debug builds: a file named no_photo in the
     * cache folder leaves the photos out, to compare.
     */
    private fun withPhotos(frame: Bitmap, faces: List<CoverArea>): List<CoverArea> {
        if (faces.isEmpty() || frame.isRecycled) return faces
        val w = frame.width
        val h = frame.height
        if (argb.size != w * h) {
            argb = IntArray(w * h)
            luma = IntArray(w * h)
        }
        frame.getPixels(argb, 0, w, 0, 0, w, h)
        val real = faces.filterNot { DrawnFace.isDrawn(argb, w, h, it, coversIn) }
        if (real.isEmpty() || (debuggable && java.io.File(context.cacheDir, "no_photo").exists())) return real
        PhotoBounds.lumaOf(argb, luma)
        return CoverRules.photosApart(real.map { it.copy(photo = PhotoBounds.of(luma, w, h, it, coversIn)) })
    }

    /**
     * Doubtful faces (see [CoverRules.SURE]) are looked at again, each alone in its own square, and dropped
     * when the second look finds no face there. Only the best [MAX_SECOND_LOOKS] are checked; the rest stay.
     */
    private fun secondLook(frame: Bitmap, out: MutableList<CoverArea>) {
        val sure = out.filter { it.score >= CoverRules.SURE }
        val doubtful = CoverRules.nonMax(out.filter { it.score >= CoverRules.SECOND_LOOK_MIN && it.score < CoverRules.SURE })
            // The same face found for sure in another piece needs no second look.
            .filter { d -> sure.none { CoverRules.same(it, d, CoverRules.OVERLAP) } }
            .take(MAX_SECOND_LOOKS)
        for (d in doubtful) {
            // A stopped look is thrown away; a second look that did not run must not drop a face either.
            if (stopped) break
            val again = ArrayList<CoverArea>()
            detect(frame, CoverTiles.around(d, frame.width, frame.height), CoverKind.Face, again)
            if (again.none { CoverRules.confirms(d, it) }) {
                out.removeAll { it.kind == CoverKind.Face && it.score < CoverRules.SURE && CoverRules.same(it, d, CoverRules.OVERLAP) }
            }
            if (debuggable) Log.d("RuwanoCover", "second look %.2f -> %s".format(d.score, again.joinToString { "%.2f".format(it.score) }))
        }
    }

    private val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Runs one model on [tile] of [frame] (the whole frame when null) and adds what it finds, in frame fractions. */
    private fun detect(frame: Bitmap, tile: CoverTiles.Tile?, kind: CoverKind, out: MutableList<CoverArea>) {
        if (stopped) return
        if (stopIf?.invoke() == true) {
            stopped = true
            return
        }
        val piece = if (tile == null) frame else runCatching { Bitmap.createBitmap(frame, tile.x, tile.y, tile.size, tile.size) }.getOrNull() ?: return
        try {
            val image = BitmapImageBuilder(piece).build()
            val t0 = System.nanoTime()
            val found = runCatching {
                if (kind == CoverKind.Face) faces()?.detect(image)?.detections() else people()?.detect(image)?.detections()
            }.getOrNull().orEmpty()
            val took = System.nanoTime() - t0
            if (kind == CoverKind.Face) {
                faceNs += took
                faceRuns++
            } else {
                personNs += took
                personRuns++
            }
            val ox = tile?.x ?: 0
            val oy = tile?.y ?: 0
            val fw = frame.width.toFloat()
            val fh = frame.height.toFloat()
            for (d in found) {
                val b = d.boundingBox()
                out += CoverArea(
                    ((b.left + ox) / fw).coerceIn(0f, 1f), ((b.top + oy) / fh).coerceIn(0f, 1f),
                    ((b.right + ox) / fw).coerceIn(0f, 1f), ((b.bottom + oy) / fh).coerceIn(0f, 1f),
                    d.categories().maxOfOrNull { it.score() } ?: 0f, kind,
                )
            }
        } finally {
            if (piece !== frame) piece.recycle()
        }
    }

    /**
     * No face detector could be loaded: the cover would look and cover nothing. Known once a look has tried them; read
     * on the look thread.
     */
    val broken: Boolean
        get() = if (peopleOnly) {
            people == null && peopleFailed
        } else {
            net == null && faces == null && facesFailed && (netFailed || !FaceNet.available(context))
        }

    /** The last look asked for whole people only: then the people model is the one that must work. */
    @Volatile private var peopleOnly = false

    /** Runs of the face detector in a row that failed. Look thread only. */
    private var netRunFailures = 0

    fun close() {
        // A look that starts after this must not load the models again (audit R17): they would never be closed.
        facesFailed = true
        peopleFailed = true
        netFailed = true
        faces?.close(); faces = null
        people?.close(); people = null
        net?.close(); net = null
    }

    private companion object {
        const val TAG = "Ruwano"
        const val FLOOR = 0.2f

        /** A photo was searched for people when this much of it was in one of the large squares. */
        const val SEEN_NEAR = 0.8f

        /** The small squares are spread over this many frames. */
        const val SMALL_TURNS = 2
        const val MAX_SECOND_LOOKS = 8

        /** Failed runs in a row before the face detector is given up for this run of the cover (about two looks). */
        const val MAX_NET_RUN_FAILURES = 20
    }
}

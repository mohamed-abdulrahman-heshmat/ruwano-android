package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CoverKind { Face, Person }

/**
 * A rectangle of the picture, edges as fractions (0..1) of it; may reach past the screen after a scroll. [above], [below]:
 * the grey of the plain page right there when it was found, or less than 0 when there was none ([PhotoBounds.beside]).
 * [page]: the grey right at its edges, also at its sides; -1 when it is not known.
 */
data class Extent(
    val left: Float, val top: Float, val right: Float, val bottom: Float, val above: Int = -1, val below: Int = -1, val page: Int = -1,
)

/** One found area; edges are fractions (0..1) of the picture. */
data class CoverArea(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val score: Float,
    val kind: CoverKind,
    /** The judge's answer: the probability (0..1) that it shows a woman; null when not judged. See [PeopleJudge]. */
    val female: Float? = null,
    /** The judge's answer: the probability (0..1) that it shows a child; null when not judged. */
    val child: Float? = null,
    /** The photo this face is in ([PhotoBounds]), found on the frame that showed it; null when none was found. */
    val photo: Extent? = null,
    /** A scroll moved it since it was found: it may be under a bar of the app now ([PageBars]). */
    val carried: Boolean = false,

    /** Found on a frame of a moving page, so its place is a guess until the page stands still ([CoverTracker.settle]). */
    val guessed: Boolean = false,

    /**
     * The number of the picture it was cut out in to be judged ([JudgeMemory.answered]), wherever it moved since;
     * [PeopleJudge.NO_PICTURE]: it waits, but nothing was cut out. Null: it does not wait for anybody.
     */
    val picture: Long? = null,

    /**
     * Whether the photo shows nobody else ([CoverRules.alone]): above 0 (how tall the photo was then) when a full look found no
     * sign of one, [CoverRules.SOMEBODY] when it did, 0 while nobody looked.
     */
    val alone: Float = 0f,

    /** "Face only" is chosen: its cover is the face, not the person in the photo ([CoverRules.cover]). */
    val faceOnly: Boolean = false,
) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = (width * height).coerceAtLeast(0f)
}

/** Rules for covering people on the screen. Pure, so it is unit-tested. */
object CoverRules {
    /** A found area is covered when its score is at least strictness / 100. Lower = covers more. */
    const val STRICTNESS = 40
    const val MAX_AREAS = 50
    const val OVERLAP = 0.45f
    const val FPS = 8
    const val CLEAR_AFTER_EMPTY_FRAMES = 2

    fun keep(found: List<CoverArea>, strictness: Int = STRICTNESS): List<CoverArea> =
        nonMax(found.filter { it.score >= strictness / 100f && it.width > 0.01f && it.height > 0.01f }).take(MAX_AREAS)

    /** [new] findings and the [old] ones they do not repeat: one that is given again counts once, whichever picture it has. */
    fun join(new: List<CoverArea>, old: List<CoverArea>, max: Int): List<CoverArea> =
        (new + old).distinctBy { if (it.picture == null) it else it.copy(picture = null) }.take(max)

    fun overlap(a: CoverArea, b: CoverArea): Float {
        val inter = max(0f, min(a.right, b.right) - max(a.left, b.left)) * max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        val union = a.area + b.area - inter
        return if (union <= 0f) 0f else inter / union
    }

    fun nonMax(list: List<CoverArea>): List<CoverArea> {
        val kept = ArrayList<CoverArea>()
        for (d in list.sortedByDescending { it.score }) if (kept.none { same(it, d, OVERLAP) }) kept += d
        return kept
    }

    /** How much of the smaller of two areas lies inside the other (0..1). */
    fun inside(a: CoverArea, b: CoverArea): Float {
        val inter = max(0f, min(a.right, b.right) - max(a.left, b.left)) * max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        val small = min(a.area, b.area)
        return if (small <= 0f) 0f else inter / small
    }

    /**
     * Whether two findings are the same face or person. The screen is looked at in pieces of different sizes,
     * so one face comes back as boxes of different sizes: a face box that lies mostly inside another of up to
     * [FACE_SIZE_RATIO] times its area is the same face, even when their overlap is under [minOverlap].
     * People are matched by overlap only, since one person's box can sit inside a group's.
     */
    fun same(a: CoverArea, b: CoverArea, minOverlap: Float): Boolean {
        if (a.kind != b.kind) return false
        if (overlap(a, b) > minOverlap) return true
        if (a.kind != CoverKind.Face) return false
        val ratio = max(a.area, b.area) / min(a.area, b.area).coerceAtLeast(1e-6f)
        return inside(a, b) > FACE_INSIDE && ratio <= FACE_SIZE_RATIO
    }

    /** True when [after] leaves part of the screen open that [before] covered (a cover came down, moved or shrank). */
    fun uncovers(before: List<CoverArea>, after: List<CoverArea>): Boolean = before.any { b ->
        after.none { a -> a.left <= b.left + EDGE && a.top <= b.top + EDGE && a.right >= b.right - EDGE && a.bottom >= b.bottom - EDGE }
    }

    /**
     * True when at least [share] of [area] lies under [covers]. The capture sees the covers Ruwano drew, and
     * the models can take a pixelated cover for a face or a person: such a finding is a picture of a cover,
     * not of the screen, and must not get a cover of its own.
     */
    fun hidden(area: CoverArea, covers: List<CoverArea>, share: Float = HIDDEN_SHARE): Boolean {
        if (area.area <= 0f) return false
        var under = 0f
        for (c in covers) {
            under += max(0f, min(area.right, c.right) - max(area.left, c.left)) * max(0f, min(area.bottom, c.bottom) - max(area.top, c.top))
        }
        return under >= area.area * share
    }

    /**
     * A face found with a score under [SURE] is looked at a second time, alone in its own square. Text, app
     * icons and patterns can score like a face in one piece of the screen; a real face is a face in both looks.
     */
    const val SURE = 0.6f

    /** The lowest score the second look must give. The lowest strictness a person can choose. */
    const val SECOND_LOOK_MIN = 0.3f

    /** Whether [again], found in the second look, is the doubtful face [first]. */
    fun confirms(first: CoverArea, again: CoverArea): Boolean =
        again.kind == first.kind && again.score >= SECOND_LOOK_MIN && (overlap(first, again) > SECOND_LOOK_OVERLAP || inside(first, again) > FACE_INSIDE)

    private const val SECOND_LOOK_OVERLAP = 0.25f
    private const val HIDDEN_SHARE = 0.5f
    private const val WHOLE_AREA = 0.99f
    private const val EDGE = 0.002f
    private const val FACE_INSIDE = 0.55f
    private const val FACE_SIZE_RATIO = 3f

    /**
     * What a face's cover draws. In a photo whose frame was found it is the whole photo, until a full look says that nobody
     * else is in it ([alone]). Then it is the person: from the photo's upper to its lower edge and [BESIDE] faces to each side
     * of the face's middle, or with [CoverArea.faceOnly] the face and [AROUND_FACE] of it on every side. It always took the whole
     * photo before, so a small face in a wide picture hid all of it (owner, 2026-12-25: "it covers too much"). The height
     * stays the photo's: most pages scroll up and down, and a cover that runs a little behind its face still hides it. On a
     * moving page ([CoverArea.guessed]) the place is not sure: the whole photo until the page stands still.
     */
    fun cover(d: CoverArea, uncovered: List<CoverArea> = emptyList()): CoverArea {
        val whole = photoCover(d, uncovered)
        val photo = d.photo ?: return whole
        if (d.kind != CoverKind.Face || d.guessed || d.alone <= 0f || tall(photo) > d.alone * GREW) return whole
        val near = if (d.faceOnly) grow(d, AROUND_FACE) else column(d)
        return whole.copy(
            left = max(whole.left, near.left),
            top = if (d.faceOnly) max(whole.top, near.top) else whole.top,
            right = min(whole.right, near.right),
            bottom = if (d.faceOnly) min(whole.bottom, near.bottom) else whole.bottom,
        )
    }

    /**
     * [faces] after a full look that also found [hints], everything that could be a person or a face however unsure:
     * [CoverArea.alone] says whether each face's photo shows somebody who is not in the column of a face, whose cover the
     * whole photo has to stay for. [looked]: whether the look searched that photo for people from near; if not, nothing is said.
     */
    fun alone(faces: List<CoverArea>, hints: List<CoverArea>, looked: (Extent) -> Boolean): List<CoverArea> = faces.map { f ->
        val photo = f.photo ?: return@map f
        val there = hints.mapNotNull { within(it, photo) }
        val columns = faces.filter { within(it, photo) != null }.map(::column)
        when {
            there.any { h -> columns.sumOf { inside(h, it).toDouble() } < EXPLAINED } -> f.copy(alone = SOMEBODY)
            looked(photo) -> f.copy(alone = tall(photo))
            else -> f
        }
    }

    /** The part of [a] on [photo], when its middle is there; null when it is not. */
    private fun within(a: CoverArea, photo: Extent): CoverArea? {
        val y = (a.top + a.bottom) / 2
        if (middleX(a) !in photo.left..photo.right || y !in photo.top..photo.bottom) return null
        return a.copy(
            left = max(a.left, photo.left), top = max(a.top, photo.top),
            right = min(a.right, photo.right), bottom = min(a.bottom, photo.bottom),
        )
    }

    /** The height of [photo] for its width: the same wherever the page scrolls or zooms to, more when more of it shows. */
    private fun tall(photo: Extent) = (photo.bottom - photo.top) / (photo.right - photo.left).coerceAtLeast(1e-6f)

    /** From the top to the bottom of the picture, as wide as a person with this face. */
    private fun column(f: CoverArea) = f.copy(
        left = middleX(f) - BESIDE * f.width, top = 0f, right = middleX(f) + BESIDE * f.width, bottom = 1f,
    )

    private fun middleX(d: CoverArea) = (d.left + d.right) / 2

    /** [CoverArea.alone] when the photo may show somebody else. */
    const val SOMEBODY = -1f

    /** A photo that shows this much more of itself than when it was searched may show more people too. */
    private const val GREW = 1.1f

    /** The share of a sign of a person that lies in the columns of the faces when it is one of them. */
    private const val EXPLAINED = 0.5

    /** How far a person reaches from the middle of the face, in widths of the face: shoulders are one and a half, arms two. */
    private const val BESIDE = 2f

    /** The room around the face with "Face only", in sizes of the face: hair, chin, and what the cover lags behind on a scroll. */
    private const val AROUND_FACE = 0.35f

    /**
     * The face grown a little so hair and chin are in it too, joined with its whole photo when the frame of that was found. Where
     * a photo is ([PhotoBounds.beside], [sharesPhoto]); what is drawn is [cover].
     */
    fun photoCover(d: CoverArea, uncovered: List<CoverArea> = emptyList()): CoverArea {
        val g = grow(d)
        val p = d.photo?.let { apart(it, d, uncovered) } ?: return g
        return g.copy(
            left = min(g.left, p.left).coerceIn(0f, 1f),
            top = min(g.top, p.top).coerceIn(0f, 1f),
            right = max(g.right, p.right).coerceIn(0f, 1f),
            bottom = max(g.bottom, p.bottom).coerceIn(0f, 1f),
        )
    }

    /**
     * [photo], cut back where it reaches a face that gets no cover (a man's, when women are covered): photos side
     * by side with hardly a gap between them are found as one, and the cover of one must not take the other's.
     * The cut is midway between the two faces, across the direction in which they lie further apart.
     */
    fun apart(photo: Extent, own: CoverArea, uncovered: List<CoverArea>): Extent {
        var p = photo
        val ox = (own.left + own.right) / 2
        val oy = (own.top + own.bottom) / 2
        for (o in uncovered) {
            val cx = (o.left + o.right) / 2
            val cy = (o.top + o.bottom) / 2
            if (cx < p.left || cx > p.right || cy < p.top || cy > p.bottom) continue
            val dx = abs(cx - ox) / max(own.width, o.width).coerceAtLeast(1e-6f)
            val dy = abs(cy - oy) / max(own.height, o.height).coerceAtLeast(1e-6f)
            p = when {
                dx >= dy && cx > ox -> p.copy(right = min(p.right, max(own.right, (own.right + o.left) / 2)))
                dx >= dy -> p.copy(left = max(p.left, min(own.left, (own.left + o.right) / 2)))
                cy > oy -> p.copy(bottom = min(p.bottom, max(own.bottom, (own.bottom + o.top) / 2)))
                else -> p.copy(top = max(p.top, min(own.top, (own.top + o.bottom) / 2)))
            }
        }
        return p
    }

    /**
     * [faces] of one look, where a photo whose end was not seen stops at the photo below (above) it whose beginning was: a side
     * with no edge goes on for [PhotoBounds.MISS] faces, and in a list of profile pictures the cover of a woman under the app's
     * see-through bar took in the man below her and half of the next one, for as long as the page stood (owner's phone,
     * 2026-12-23). What is cut off belongs to the other photo, which is covered or not by its own face.
     */
    fun photosApart(faces: List<CoverArea>): List<CoverArea> = faces.map { f ->
        val photo = f.photo ?: return@map f
        val column = faces.filter { it !== f }.mapNotNull { it.photo }.filter { overWidth(it, photo) }
        val below = if (photo.below != NOT_SEEN) null else column.filter { it.above >= 0 && it.top in f.bottom..photo.bottom }.minOfOrNull { it.top }
        val above = if (photo.above != NOT_SEEN) null else column.filter { it.below >= 0 && it.bottom in photo.top..f.top }.maxOfOrNull { it.bottom }
        if (below == null && above == null) f else f.copy(photo = photo.copy(top = above ?: photo.top, bottom = below ?: photo.bottom))
    }

    /** Whether [a] and [b] stand one above the other: they share at least half the width of the narrower one. */
    private fun overWidth(a: Extent, b: Extent): Boolean =
        min(a.right, b.right) - max(a.left, b.left) >= min(a.right - a.left, b.right - b.left) / 2

    /** [Extent.above] and [Extent.below] of a side where neither the page, a cover nor the screen's edge was found. */
    private const val NOT_SEEN = -1

    /** Whether the covers of [a] and [b] lie on one photo. */
    fun sharesPhoto(a: CoverArea, b: CoverArea): Boolean = inside(photoCover(a), photoCover(b)) > ONE_PHOTO

    /**
     * Whether the guess [a] cannot be right because of [b]: it lies partly over the photo of [b], and that photo was seen to end
     * on the side where [a] goes on. Two faces in one picture whose edges were not seen, or side by side in one that was cut
     * short, are two people: the second one's cover went, and the face was open until the next look (council review, 2026-12-23).
     */
    fun clash(a: CoverArea, b: CoverArea): Boolean {
        val p = b.photo ?: return false
        val within = a.width * IN_SIDES
        if (a.left + within < p.left || a.right - within > p.right) return false
        val (ca, cb) = photoCover(a) to photoCover(b)
        val ends = if (ca.top + ca.bottom >= cb.top + cb.bottom) p.below else p.above
        return ends >= 0 && sharesPhoto(a, b)
    }

    /** A photo's side can lie this far inside the box of its face. */
    private const val IN_SIDES = 0.3f

    /** Two photos that share more than this of the smaller one are not both where their covers are. */
    private const val ONE_PHOTO = 0.15f

    /**
     * [found] by a look at a frame that showed the covers [moved] before they were put right on their photos: without what lies
     * on those photos, which would be the part that stuck out. The rest is as good as ever: the whole look was let go before,
     * and two faces it had found stayed open for half a second more (owner's phone, 2026-12-23).
     */
    fun besideMoved(found: List<CoverArea>, moved: List<CoverArea>): List<CoverArea> =
        if (moved.isEmpty()) found else found.filter { f -> moved.none { sharesPhoto(f, it) } }

    /**
     * [held] without the people that the cover of a face in a photo hides: their own, grown a
     * little, stuck out of it over the name below (owner's phone, 2026-12-23). Only what is drawn: such a person is still held. The
     * photo's cover as it is drawn, cut back beside the faces that get none ([uncovered]): the body past the cut stays covered.
     */
    fun drawn(held: List<CoverArea>, uncovered: List<CoverArea> = emptyList()): List<CoverArea> {
        val photos = held.filter { it.kind == CoverKind.Face && it.photo != null }.map { cover(it, uncovered) }
        if (photos.isEmpty()) return held
        return held.filterNot { it.kind == CoverKind.Person && it.area < WHOLE_AREA && hidden(it, photos, IN_PHOTO) }
    }

    private const val IN_PHOTO = 0.9f

    /** Grow an area a little so hair and chin are covered too. */
    fun grow(d: CoverArea, f: Float = 0.12f): CoverArea = d.copy(
        left = (d.left - d.width * f).coerceIn(0f, 1f),
        top = (d.top - d.height * f * 1.4f).coerceIn(0f, 1f),
        right = (d.right + d.width * f).coerceIn(0f, 1f),
        bottom = (d.bottom + d.height * f).coerceIn(0f, 1f),
    )

    /**
     * [a] on a page that scrolled by [dy] (a share of the screen's height; positive: up). Null when it left the
     * screen. The whole screen is held by whoever asked for it, and does not move: [a] itself is returned.
     */
    fun shift(a: CoverArea, dy: Float): CoverArea? {
        if (a.area >= WHOLE_AREA) return a
        val top = a.top - dy
        val bottom = a.bottom - dy
        if (bottom <= 0f || top >= 1f) return null
        val photo = a.photo?.takeUnless { it.bottom - dy <= 0f || it.top - dy >= 1f }?.let { it.copy(top = it.top - dy, bottom = it.bottom - dy) }
        return a.copy(top = top.coerceAtLeast(0f), bottom = bottom.coerceAtMost(1f), photo = photo, carried = a.carried || dy != 0f)
    }

    /**
     * [a] moved by ([dx], [dy]) shares of the picture (positive: right and down, as content moves when the page is
     * pulled that way), as [CoverFollow] measured it; null when it left the screen. The whole screen does not move.
     */
    fun moveBy(a: CoverArea, dx: Float, dy: Float): CoverArea? {
        if (a.area >= WHOLE_AREA) return a
        val left = a.left + dx
        val right = a.right + dx
        val top = a.top + dy
        val bottom = a.bottom + dy
        if (right <= 0f || left >= 1f || bottom <= 0f || top >= 1f) return null
        val photo = a.photo?.takeUnless { it.right + dx <= 0f || it.left + dx >= 1f || it.bottom + dy <= 0f || it.top + dy >= 1f }
            ?.let { it.copy(left = it.left + dx, top = it.top + dy, right = it.right + dx, bottom = it.bottom + dy) }
        return a.copy(
            left = left.coerceAtLeast(0f), right = right.coerceAtMost(1f),
            top = top.coerceAtLeast(0f), bottom = bottom.coerceAtMost(1f), photo = photo,
        )
    }

    /**
     * How the content around a cover moved, as [CoverFollow] measured it: shares of the picture right and down, and
     * [scale] for a pinch, about ([cx], [cy]) (the cover's centre before the move, shares of the picture).
     */
    class Step(val dx: Float, val dy: Float, val scale: Float = 1f, val cx: Float = 0f, val cy: Float = 0f)

    /**
     * [a] after the page moved by [step]: moved as [moveBy] when nothing was zoomed, else every edge goes where the
     * content under it went (a zoom about the cover's centre, then the move). Null when it left the screen. The whole
     * screen does not move.
     */
    fun moveBy(a: CoverArea, step: Step): CoverArea? {
        if (step.scale == 1f) return moveBy(a, step.dx, step.dy)
        if (a.area >= WHOLE_AREA) return a
        fun x(v: Float) = step.cx + step.dx + step.scale * (v - step.cx)
        fun y(v: Float) = step.cy + step.dy + step.scale * (v - step.cy)
        val left = x(a.left)
        val right = x(a.right)
        val top = y(a.top)
        val bottom = y(a.bottom)
        if (right <= 0f || left >= 1f || bottom <= 0f || top >= 1f) return null
        val photo = a.photo?.let { Extent(x(it.left), y(it.top), x(it.right), y(it.bottom)) }
            ?.takeUnless { it.right <= 0f || it.left >= 1f || it.bottom <= 0f || it.top >= 1f }
        return a.copy(
            left = left.coerceAtLeast(0f), right = right.coerceAtMost(1f),
            top = top.coerceAtLeast(0f), bottom = bottom.coerceAtMost(1f), photo = photo,
        )
    }

    /**
     * [found] by a clear look, each kept at the place of the cover that is up over it while the two are nearly the same.
     * A detector gives a slightly different box each time; without this the covers trembled over a still picture. What
     * may be left out ([STEADY]) is less than the margin a cover has around its face ([grow]).
     */
    fun steady(found: List<CoverArea>, up: List<CoverArea>): List<CoverArea> = found.map { f ->
        val h = up.filter { it.kind == f.kind && it.area < WHOLE_AREA }.maxByOrNull { overlap(it, f) }
        if (h == null || overlap(h, f) < STEADY || (h.photo == null && f.photo != null)) {
            f
        } else {
            f.copy(left = h.left, top = h.top, right = h.right, bottom = h.bottom, photo = h.photo)
        }
    }

    private const val STEADY = 0.8f

    fun cornerRadius(w: Float, h: Float): Int {
        val s = min(w, h)
        return min(min(max(0.1f * s, 10f), 40f), s / 2f).roundToInt()
    }
}

/**
 * The pieces of the screen the models look at besides the whole of it. Square, because the models squeeze every
 * picture into a square: a square piece keeps faces their real shape and several times larger than they are in
 * a whole tall screen.
 */
object CoverTiles {
    data class Tile(val x: Int, val y: Int, val size: Int)

    /** Neighbouring squares share at least this much, so a face on a seam is whole in one of them. */
    private const val OVERLAP = 0.25f

    /** Squares as wide as the short side, along the long side. One square (the whole picture) gives none. */
    fun large(w: Int, h: Int): List<Tile> {
        val side = min(w, h)
        return if (max(w, h) <= side * (1 + OVERLAP)) emptyList() else squares(w, h, side)
    }

    /** Squares half as wide as the short side, over the whole picture. */
    fun small(w: Int, h: Int): List<Tile> = squares(w, h, max(2, min(w, h) / 2))

    /**
     * The square to look at again for a doubtful face: [SECOND_LOOK] times as wide as the face, around it,
     * moved to stay inside the picture. There the face is as large as the face model expects one to be.
     */
    fun around(area: CoverArea, w: Int, h: Int): Tile {
        val side = (max(area.width * w, area.height * h) * SECOND_LOOK).roundToInt().coerceIn(min(8, min(w, h)), min(w, h))
        val x = ((area.left + area.right) / 2 * w - side / 2f).roundToInt().coerceIn(0, w - side)
        val y = ((area.top + area.bottom) / 2 * h - side / 2f).roundToInt().coerceIn(0, h - side)
        return Tile(x, y, side)
    }

    private const val SECOND_LOOK = 2.5f

    private fun squares(w: Int, h: Int, side: Int): List<Tile> {
        val out = ArrayList<Tile>()
        for (y in starts(h, side)) for (x in starts(w, side)) out += Tile(x, y, side)
        return out
    }

    /** Start positions of [side]-long pieces covering [length] evenly, the last one ending at the edge. */
    private fun starts(length: Int, side: Int): List<Int> {
        if (length <= side) return listOf(0)
        val step = side * (1 - OVERLAP)
        val count = kotlin.math.ceil((length - side) / step).toInt() + 1
        return List(count) { i -> ((length - side).toFloat() * i / (count - 1)).roundToInt() }
    }
}

/**
 * Which covers stay on screen. The capture also sees Ruwano's own covers, so a covered face is not found
 * again on the next frame. Each cover therefore watches the ring of screen just around itself, on a 16x16
 * brightness grid: while that ring looks as it did when the cover went up, the cover stays; when it no longer
 * does (a scroll, a new video frame, another app), the cover goes after a few frames unless the face is found
 * again.
 *
 * The ring is compared with how it looked when the cover went up, not with the frame before: a phone that
 * looks at the screen once a second sees a switch to another app as one change followed by a still screen,
 * and a cover that only counted changes between neighbouring frames stayed up over the new screen.
 *
 * Only the ring counts, and never a cell that is or just was under any cover: another cover going up or coming
 * down elsewhere on the screen must not uncover this one.
 */
class CoverTracker(private val grid: Int = 16, private val cellDiff: Int = 24) {
    /** [ring] is the screen as it was when the cover went up; -1 marks a cell not seen without a cover yet. */
    private class Held(var area: CoverArea, var confirmedAt: Long, val ring: IntArray, var movedFrames: Int = 0, var leaving: Int = STAYS) {
        /** Clear looks in a row that saw nobody here ([clearLook]). */
        var missed = 0
    }

    private var previous: IntArray? = null
    private var held: List<Held> = emptyList()

    /** When [update] last had a look ([Long.MIN_VALUE] before the first update). */
    private var lastLookAt = Long.MIN_VALUE

    /** Areas covered a moment ago, with the time: their cells still change while a cover comes down. */
    private var recent: List<Pair<CoverArea, Long>> = emptyList()

    val current: List<CoverArea> get() = held.map { it.area }

    /** Covers of a page that is gone are up still, and come down on the next look or the one after ([newScreen]). */
    val leaving: Boolean get() = held.any { it.leaving != STAYS }

    /** Diagnostics only: why held covers went on the last [update] (held over 30 s, new screen, ring). */
    var lastLetGo: String = ""
        private set

    /**
     * [looked] says that [found] comes from a look at this frame. Without one ([found] is what an earlier look
     * saw), no cover comes down for a new screen or a changed ring: it waits until the screen as it is now has
     * been looked at, so a face that moved under it is covered anew in the same update that takes it down.
     * Before, the covers of a page that moved came down on the ticks that waited for a frame without the old
     * covers, before any look, and the faces then under them stayed open until the next look (about 0.5 s on
     * the emulator, 0.6.8).
     */
    fun update(cells: IntArray, found: List<CoverArea>, now: Long, looked: Boolean = true): List<CoverArea> {
        if (looked || lastLookAt == Long.MIN_VALUE) lastLookAt = now
        // Looks that stopped coming (a hot phone, a busy look thread) no longer keep every cover up: past this, ticks
        // decide again from the page around each cover (code review, 2026-12-16: covers stayed over pages they left).
        val waitForLook = !looked && now - lastLookAt <= NO_LOOK_MAX_MS
        val prev = previous
        previous = cells
        recent = (recent.filter { now - it.second <= RECENT_MS } + held.map { it.area to now } + found.map { it to now })
        val covered = recent.map { CoverRules.cover(it.first) }
        var hold = 0
        var leave = 0
        var ring = 0
        val kept = held.filter { h ->
            when {
                replaced(h.area, found) -> false
                // Held long enough: it goes unless a look now shows the page around it as it was. A face under its own
                // cover is never found again (it is hidden), so on a still page with something moving elsewhere (a GIF,
                // an ad) the cover came down every 30 seconds and the face showed until the next look.
                // A tick without a look decides nothing: looks run on their own thread, so most ticks have none, and
                // the 30-second check below took the cover down before any look could keep it (council review, 2026-12-15).
                waitForLook -> true
                now - h.confirmedAt > HOLD_MS -> {
                    val still = h.leaving == STAYS && prev != null && !ringMoved(h.ring, cells, h.area, covered)
                    if (still) h.confirmedAt = now else hold++
                    still
                }
                // Put up for a screen that is gone: one more look, and it goes unless it was found again.
                h.leaving != STAYS -> (h.leaving-- > 0).also { if (!it) leave++ }
                else -> {
                    if (prev == null || ringMoved(h.ring, cells, h.area, covered)) h.movedFrames++ else h.movedFrames = 0
                    (h.movedFrames < CoverRules.CLEAR_AFTER_EMPTY_FRAMES).also { if (!it) ring++ }
                }
            }
        }
        lastLetGo = if (hold + leave + ring == 0) "" else "letGo=hold$hold/new$leave/ring$ring"
        held = (found.map { Held(it.copy(alone = alone(it)), now, cells.copyOf()) } + kept).take(CoverRules.MAX_AREAS)
        return current
    }

    /**
     * [CoverArea.alone] of [found], with what was known of its cover that is up: a quick look does not look for people, and
     * one that saw somebody in the photo is right also when the next one misses them. The cover would jump in and out.
     */
    private fun alone(found: CoverArea): Float {
        val known = held.filter { it.area.kind == found.kind }.maxByOrNull { CoverRules.overlap(it.area, found) }
            ?.takeIf { CoverRules.overlap(it.area, found) > SAME }?.area?.alone ?: 0f
        return if (found.alone == 0f || known < 0f) known else found.alone
    }

    /** Whether [found], the covers of this look, take the place of the held cover [a]. */
    private fun replaced(a: CoverArea, found: List<CoverArea>): Boolean =
        // Found again: the new finding takes its place.
        found.any { CoverRules.overlap(it, a) > SAME } ||
            // A scroll brought it here a little off, and the photo it is on has a cover of its own now: two covers over
            // one photo hid the name and the button beside it (owner's phone, 2026-12-22). Its place stays covered.
            // Faces only: a small photo lies inside the cover of a whole person, whose body then opened.
            a.kind == CoverKind.Face && a.carried && found.any { it.photo != null && CoverRules.hidden(a, listOf(CoverRules.cover(it)), DOUBLE) } ||
            // A guess from the moving page, over a photo that a look at the page as it stands now found.
            a.kind == CoverKind.Face && a.guessed && found.any { !it.guessed && CoverRules.clash(a, it) } ||
            // The whole screen is held by whoever asked for it, never by a ring (it has none).
            a.area >= WHOLE

    /**
     * The screen is a different one (see [FrameCells.newScreen]). Call before [update] with the first frame
     * of the new screen: the covers that are up then belong to the old one and come down on the look after
     * this one, unless they are found again. The ring alone cannot tell: where covers overlap it is hidden,
     * and two screens can be equally bright around a cover. Covers found from [before] on, by a look that already saw the
     * new screen, belong to it and stay.
     */
    fun newScreen(before: Long = Long.MAX_VALUE) {
        held.forEach { if (it.leaving == STAYS && it.confirmedAt < before) it.leaving = 1 }
    }

    /**
     * The page scrolled by [dy] (a share of the screen's height; positive: up, as when scrolling down), as
     * [ScrollShift] measured it: every cover moves with it and stays over its face. Before, a cover stayed
     * where it was on the screen, over whatever scrolled in under it, while its face scrolled away open; where
     * the covers around it hid its ring, it stayed there up to [HOLD_MS] (owner's phone, 2026-11-16). Its
     * ring is learnt again at the new place. A cover that left the screen goes.
     */
    fun shift(dy: Float) {
        held = held.mapNotNull { h ->
            val moved = CoverRules.shift(h.area, dy) ?: return@mapNotNull null
            // The whole screen does not move: it keeps what it learnt.
            if (moved === h.area) h else Held(moved, h.confirmedAt, IntArray(h.ring.size) { UNKNOWN }, 0, h.leaving)
        }
    }

    /**
     * Each cover moves by what [move] says for it: how far its surroundings moved, as shares of the picture
     * (right and down positive; see [CoverFollow]), or null when that could not be told, and it then stays. A
     * cover that left the screen goes. Its ring is learnt again at the new place. Returns how many stayed
     * because their move was not known; the whole-screen cover is not counted (it does not move).
     * With a zoom as well as a move ([CoverRules.Step]), a pinched photo's covers grow or shrink with it.
     */
    fun followSteps(max: Int = Int.MAX_VALUE, giveUpAfter: Int = Int.MAX_VALUE, move: (CoverArea) -> CoverRules.Step?): Int {
        // Each cover found moves; one past [max] searches, or not found, stays where it was and is counted. All or
        // nothing left every cover behind on a page with more than [max] faces swiped sideways, and the faces showed
        // until the next look (code review, 2026-12-16). Searching stops at the budget, not at the first miss: only when the
        // first [giveUpAfter] were all missed did the page go further than is searched. The rest would only take the time in
        // which it goes further still.
        var unknown = 0
        var searched = 0
        var found = 0
        held = held.mapNotNull { h ->
            if (h.area.area >= WHOLE) return@mapNotNull h
            val go = searched < max && (found > 0 || searched < giveUpAfter)
            searched++
            val by = if (go) move(h.area) else null
            if (by == null) {
                unknown++
                return@mapNotNull h
            }
            found++
            if (by.dx == 0f && by.dy == 0f && by.scale == 1f) return@mapNotNull h
            val moved = CoverRules.moveBy(h.area, by) ?: return@mapNotNull null
            Held(moved, h.confirmedAt, IntArray(h.ring.size) { UNKNOWN }, 0, h.leaving)
        }
        return unknown
    }

    /**
     * A look on a picture without the covers saw people at [there] ([ClearWindows]). A cover with nobody under it comes
     * down after [limit] such looks in a row: one look does not search every piece of the screen for whole people. A
     * quick look (not [full]) finds only faces of some size, so it says nothing about the other covers. Call before
     * [update]. True while a cover waits for one more full look to be sure.
     */
    fun clearLook(there: List<CoverArea>, limit: Int, full: Boolean = true): Boolean {
        var doubt = false
        held = held.filter { h ->
            when {
                h.area.area >= WHOLE -> true
                there.any { CoverRules.inside(it, h.area) > THERE } -> {
                    h.missed = 0
                    true
                }
                !full && (h.area.kind != CoverKind.Face || h.area.height < QUICK_SEES) -> true
                ++h.missed >= limit -> false
                else -> {
                    doubt = true
                    true
                }
            }
        }
        return doubt && full
    }

    /**
     * What a page that stands still shows of a cover: [by], how far it is from its photo (a share of the height, down
     * positive; 0: it is right or nobody can tell; null: it is wrong and the way is not known), and whether that was [seen].
     * [photo]: its photo as it is known now, when that is another.
     */
    data class Place(val by: Float?, val seen: Boolean, val photo: Extent? = null)

    /**
     * The page stands still after a scroll and [place] says where each cover is. It moves to its photo, and its ring is learnt
     * anew; one whose way is not known goes on the next look unless found again. So does one whose place was a guess
     * ([CoverArea.guessed]) and that lies partly over the cover of a photo known to be there: photos do not overlap, and a face
     * found in a fast scroll left a second cover over the name and the button below it (owner's phone, 2026-12-22). A place that
     * was seen is no guess any more; one that had to move is a guess until the next check. Returns the covers that were not
     * right, each with its new place or null.
     */
    fun settle(place: (CoverArea) -> Place): List<Pair<CoverArea, CoverArea?>> {
        val places = held.map { if (it.area.area >= WHOLE) RIGHT else place(it.area) }
        val doubled = held.indices.map { doubled(it, places) }
        val wrong = ArrayList<Pair<CoverArea, CoverArea?>>()
        held = held.mapIndexed { i, h ->
            val dy = if (doubled[i]) null else places[i].by
            val right = places[i].by == 0f && (places[i].seen || !h.area.guessed) && !contested(i, places)
            val known = h.area.copy(guessed = !right, photo = places[i].photo ?: h.area.photo)
            if (dy == 0f && known.photo == h.area.photo) return@mapIndexed h.also { it.area = known }
            val moved = dy?.let { if (it == 0f) known else CoverRules.shift(known, -it) }
            wrong += h.area to moved
            if (moved == null) h.also { it.leaving = 0 } else Held(moved, h.confirmedAt, IntArray(h.ring.size) { UNKNOWN }, 0, h.leaving)
        }
        return wrong
    }

    /** The covers whose photo shows more of itself than was known, as [photo] says, take that in: each before and after. */
    fun extend(photo: (CoverArea) -> Extent?): List<Pair<CoverArea, CoverArea>> {
        val grown = ArrayList<Pair<CoverArea, CoverArea>>()
        held = held.map { h ->
            val more = (if (h.area.area >= WHOLE) null else photo(h.area)) ?: return@map h
            val area = h.area.copy(photo = more)
            grown += h.area to area
            Held(area, h.confirmedAt, IntArray(h.ring.size) { UNKNOWN }, 0, h.leaving)
        }
        return grown
    }

    /** Whether the place of cover [i] is a guess that the page did not confirm, over a photo whose place is known. */
    private fun doubled(i: Int, places: List<Place>): Boolean {
        val a = held[i].area
        if (!a.guessed || a.kind != CoverKind.Face) return false
        return held.withIndex().any { (j, other) ->
            val b = other.area
            // Two guesses: the one the page confirms is right (two covers for one face, owner's phone, 2026-12-22).
            val known = places[j].by != null && (!b.guessed && places[j].seen || !places[i].seen && (places[j].seen || !b.guessed))
            j != i && b.area < WHOLE && (
                known && CoverRules.clash(a, b.copy(photo = places[j].photo ?: b.photo)) ||
                    // Both guesses, and the page shows both: the one found last ([held] begins with it) went with fewer moves.
                    i > j && b.guessed && places[i].seen && contested(i, j, places)
                )
        }
    }

    /**
     * Whether another cover that the page shows too lies a part of a photo higher or lower than cover [i]: one of the two is
     * wrong, and each hides the side that would tell which. It stays a guess, so the next look decides. Taken for right before,
     * it lay over the name and the button for as long as the page stood (owner's phone, 2026-12-23).
     */
    private fun contested(i: Int, places: List<Place>): Boolean = held.indices.any { it != i && contested(i, it, places) }

    private fun contested(i: Int, j: Int, places: List<Place>): Boolean {
        val a = held[i].area.photo ?: return false
        val b = held[j].area.photo ?: return false
        return places[j].by != null && places[j].seen && held[j].area.area < WHOLE &&
            // Whole photos: of a picture without edges each face has a part, and those can overlap.
            minOf(a.above, a.below, b.above, b.below) >= 0 &&
            abs(a.top - b.top) > APART && abs(a.bottom - b.bottom) > APART && CoverRules.sharesPhoto(held[i].area, held[j].area)
    }

    /** How many covers could move with the page (not the whole screen). */
    val movableCount: Int get() = held.count { it.area.area < WHOLE }

    /**
     * Another choice of who is covered: every cover waits for an answer again, the one given for its face if there is one. Before,
     * a cover from "Everyone" or from the other choice waited for nobody, and stayed for as long as the page stood.
     */
    fun askAgain() {
        held.filter { it.area.area < WHOLE }.forEach {
            it.area = it.area.copy(female = null, child = null, picture = it.area.picture ?: PeopleJudge.NO_PICTURE)
        }
    }

    /** Takes down covers that [gone] says are no longer needed. */
    fun drop(gone: (CoverArea) -> Boolean) {
        held = held.filterNot { gone(it.area) }
    }

    fun reset() {
        previous = null
        held = emptyList()
        recent = emptyList()
        lastLookAt = Long.MIN_VALUE
    }

    /**
     * Whether the screen just around [area] no longer looks like [was]: at least two cells and a quarter of
     * its ring. A cell under a cover is forgotten and learnt again once it is open, so another cover coming
     * down next to this one is not taken for a change of the screen.
     */
    private fun ringMoved(was: IntArray, b: IntArray, area: CoverArea, covered: List<CoverArea>): Boolean {
        val box = CoverRules.cover(area)
        var ring = 0
        var changed = 0
        for (y in 0 until grid) for (x in 0 until grid) {
            val cx = (x + 0.5f) / grid
            val cy = (y + 0.5f) / grid
            val near = cx in (box.left - RING)..(box.right + RING) && cy in (box.top - RING)..(box.bottom + RING)
            if (!near) continue
            val i = y * grid + x
            if (covered.any { cx in it.left..it.right && cy in it.top..it.bottom }) {
                was[i] = UNKNOWN
                continue
            }
            if (was[i] == UNKNOWN) {
                was[i] = b[i]
                continue
            }
            ring++
            if (abs(was[i] - b[i]) > cellDiff) changed++
        }
        return changed >= max(2, (ring + 3) / 4)
    }

    private companion object {
        const val SAME = 0.1f

        /** How much of a carried cover's face must lie in the photo of a face found now to be a second cover of it. */
        const val DOUBLE = 0.8f

        const val WHOLE = 0.99f

        /** Covers of one photo begin and end within this of each other (a share of the height). */
        const val APART = 0.02f
        val RIGHT = Place(0f, seen = true)

        /** A cover and a finding that share this much of the smaller one are about the same person. */
        const val THERE = 0.3f

        /** A face this tall (a share of the screen's height) is found by a quick look too. */
        const val QUICK_SEES = 0.06f
        const val UNKNOWN = -1
        const val STAYS = -1

        /** Width of the watched ring, as a share of the screen (a little over one grid cell). */
        const val RING = 0.08f
        const val RECENT_MS = 700L
        const val HOLD_MS = 30_000L

        /** Ticks without a look keep every cover up for at most this long after the last look. */
        const val NO_LOOK_MAX_MS = 4_000L
    }
}

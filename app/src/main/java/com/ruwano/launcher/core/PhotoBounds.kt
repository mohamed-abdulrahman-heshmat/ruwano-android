package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The frame of the photo a face is in, found on the screen picture. A photo in a feed or a page is a rectangle whose
 * edges are long straight lines where its colours meet the page's; inside it, lines that long are rare. So from the
 * face outward, in each of the four directions, the first column or row with a run of strong edges as long as a
 * thumb's width is the photo's edge; where none comes within a few face widths, the search stops there (a photo
 * that runs off the screen, or whose edge is too faint to see). Tested on real portraits placed on feeds, grids and
 * articles, light and dark: the frame found overlaps the real one by 0.85 on average, 74 in 100 by more than 0.8,
 * where a box grown from the face overlapped it by 0.16 (see tools/face-judge).
 *
 * A light photo on a white card has no strong edge (a grey wall of 224 beside white is 31 apart, under [EDGE]): the search
 * went on into the next card, and one cover took two photos, the names and the buttons between them (owner's phone,
 * 2026-12-22). So a side also ends where the page itself begins ([pageBegins]). Pure, so it is unit-tested.
 */
object PhotoBounds {
    /** How different two neighbouring pixels' grey must be to count as an edge. */
    const val EDGE = 32

    /** How far past the face the search goes, in widths (heights) of the face. */
    const val CAP = 7f

    /**
     * How far a side goes where no edge was found within reach, in widths (heights) of the face. A side with no edge
     * must not run on to the reach: it would take in the next photo, or the app's own bars. Tested the same way: the
     * frame found then overlaps the real one by 0.75 on average (0.85 with the full reach), and takes in 37 photos
     * in 424 that are larger than the real one by a third, where the full reach did it for 61.
     */
    const val MISS = 2f

    /** The status bar and the navigation bar, as shares of the screen's height: a photo's cover stops short of them. */
    private const val TOP_BAR = 0.04f
    private const val BOTTOM_BAR = 0.07f

    /** The shortest straight edge that is a photo's border, in pixels of a 360 wide screen. */
    private const val RUN_AT_360 = 70f

    /** The window along the edge that is looked at, at least, in pixels of a 360 wide screen. */
    private const val WINDOW_AT_360 = 60f

    /** How near to the page's grey a pixel must be to be the page, and how far from it to be the photo. */
    private const val PAGE_FLAT = 4
    private const val PAGE_OFF = 6

    /** How much of the lines outside may be off the page's grey, and how much of the photo's last line must be. */
    private const val PAGE_NOISE = 0.04f
    private const val PHOTO_LINE = 0.7f

    /** [Extent.above] and [Extent.below] when that side of the photo lay under a cover the picture shows. */
    const val UNDER = -2

    /** The same when the edge of the screen cut the photo off there: a scroll brings in the rest ([rest]). */
    const val CUT = -3

    /** The rest of a photo is looked for this far out, in widths of the photo: most are not higher than that. */
    private const val TALL = 1.5f

    /** Photos with sides up to this long, in pixels of a 360 wide screen, are small: the edges of larger ones are long enough. */
    private const val SMALL_AT_360 = 140f

    /** More of the inside of a face than this in one grey: that grey is the face's. */
    private const val MUCH = 0.35f

    /** A photo ends at the screen's edge when it comes this near to it (a share of the height). */
    private const val AT_EDGE = 0.002f

    /** The part of a side looked at for the page, each way from the face's middle: in faces, and at least this many pixels of 360. */
    private const val PAGE_WINDOW = 0.8f
    private const val PAGE_WINDOW_AT_360 = 20f

    /** The line looked at for the page is this many pixels outside a cover, and leaves out this share of it at each corner. */
    private const val OUTSIDE = 4
    private const val CORNER = 0.15f

    /** A line with more than this share off the page's grey is not the page: Ruwano's button or a name over it takes less. */
    private const val STRAYED = 0.6f

    /** A line with at most this share off the page's grey is the page again. */
    private const val PAGE_AGAIN = 0.1f

    /** A photo has a line of which more than this share is this far off the page's grey. */
    private const val PHOTO_OFF = 20
    private const val PALE = 0.35f
    private const val NO_PHOTO = -1
    private const val THIN = 10

    /** The edge of a photo can lie this far inside the box of its face. */
    private const val IN_FACE = 0.3f
    private const val CLEARLY = 1.5f
    private const val CLEAR_OF_BAR = 0.008f

    /** A photo this large is the screen, not a photo. */
    private const val MAX_SHARE = 0.9f

    /**
     * The photo [face] is in, from [luma] (the grey of each pixel of the [w] x [h] screen picture, 0..255), or null
     * when the face is too small to tell or the frame found is no photo (it holds the whole screen). [covers]: the covers
     * that picture shows. One that a scroll left beside its photo hid the edge of the photo under it, and the search went on
     * past it into the next card (owner's phone, 2026-12-22): a side ends at a cover at the latest.
     */
    fun of(luma: IntArray, w: Int, h: Int, face: CoverArea, covers: List<CoverArea> = emptyList()): Extent? {
        val room = room(face, covers)
        val wide = search(luma, w, h, face)?.let { whole(luma, w, h, face, it, covers, room) }
        // The grey around the head can be a wall in the photo: the page is what lies above and below all of it.
        val small = framed(luma, w, h, face, room)?.let { if (onWall(it, wide)) framed(luma, w, h, face, room, wide!!.above) else it }
        if (small == null || wide != null && size(wide) <= size(small)) return wide
        return whole(luma, w, h, face, small, covers, room)
    }

    private fun size(e: Extent) = (e.right - e.left) * (e.bottom - e.top)

    /** Whether the plain grey around [small] is a wall in the photo [wide], which has the page above and below it, and not the page. */
    private fun onWall(small: Extent, wide: Extent?): Boolean =
        wide != null && wide.above >= 0 && wide.below >= 0 && abs(wide.above - small.above) > PAGE_OFF

    /** [photo] without what is a cover, the phone's bars or the page, and with what lies above and below it. */
    private fun whole(luma: IntArray, w: Int, h: Int, face: CoverArea, photo: Extent, covers: List<CoverArea>, room: Extent): Extent {
        val highest = min(TOP_BAR, face.top)
        val lowest = max(1f - BOTTOM_BAR, face.bottom)
        val cut = photo.copy(
            left = max(photo.left, room.left), top = maxOf(photo.top, room.top, highest),
            right = min(photo.right, room.right), bottom = minOf(photo.bottom, room.bottom, lowest),
        )
        val first = withPage(luma, w, h, face, cut, covers)
        // Either side can be a button rather than the page: the photo ends at a plain line of any of the two.
        val trimmed = listOf(first.above, first.below).filter { it >= 0 }.distinct()
            .fold(first) { e, grey -> trim(luma, w, h, face, e, grey) }
        val e = if (trimmed == first) first else withPage(luma, w, h, face, trimmed, covers)
        // A button above and the page below: one of the two is not the page, and nobody knows which.
        val known = if (e.above >= 0 && e.below >= 0 && abs(e.above - e.below) > PAGE_OFF) e.copy(above = -1, below = -1) else e
        return known.copy(
            page = around(luma, w, h, e, covers),
            above = if (e.above != UNDER && e.top <= highest + AT_EDGE) CUT else known.above,
            below = if (e.below != UNDER && e.bottom >= lowest - AT_EDGE) CUT else known.below,
        )
    }

    /**
     * The grey right outside [photo], where most of its sides have it; -1 when none lies on a plain page. The line outside its
     * cover, which is a little larger, can be the button of the card above: the photo was then looked for down to its own button,
     * and with both ends hidden there was no grey at all to look for (owner's phone, 2026-12-23).
     */
    private fun around(luma: IntArray, w: Int, h: Int, photo: Extent, covers: List<CoverArea>): Int {
        fun span(from: Float, to: Float, size: Int) = ((from + (to - from) * CORNER) * size).toInt()..((to - (to - from) * CORNER) * size).toInt()
        fun plain(xs: IntRange, ys: IntRange): Int? {
            if (xs.isEmpty() || ys.isEmpty()) return null
            if (xs.first < 0 || ys.first < 0 || xs.last >= w || ys.last >= h) return null
            val here = CoverArea(xs.first.toFloat() / w, ys.first.toFloat() / h, (xs.last + 1f) / w, (ys.last + 1f) / h, 1f, CoverKind.Face)
            if (covers.any { CoverRules.inside(here, it) > 0f }) return null
            val page = luma[(ys.first + ys.last) / 2 * w + (xs.first + xs.last) / 2]
            val off = ys.sumOf { y -> xs.count { abs(luma[y * w + it] - page) > PAGE_FLAT } }
            return page.takeIf { off <= PAGE_NOISE * xs.count() * ys.count() }
        }
        val across = span(photo.left, photo.right, w)
        val down = span(photo.top, photo.bottom, h)
        val (l, r) = (photo.left * w).roundToInt() - 3 to (photo.right * w).roundToInt() + 2
        val (t, b) = (photo.top * h).roundToInt() - 3 to (photo.bottom * h).roundToInt() + 2
        val greys = listOfNotNull(plain(l..l, down), plain(r..r, down), plain(across, t..t), plain(across, b..b))
        return greys.maxByOrNull { one -> greys.count { abs(it - one) <= PAGE_FLAT } } ?: -1
    }

    /**
     * The photo of [face] with what the frame [argb] shows of it past an edge that was not seen before ([UNDER], [CUT]); null
     * when there is nothing more. For a page that still moves: the photo stays where it is thought to be. Arguments as [beside].
     */
    fun rest(
        argb: IntArray, w: Int, h: Int, face: CoverArea, others: List<CoverArea>, from: Float, to: Float, page: Int = -1,
    ): Extent? {
        val photo = face.photo ?: return null
        if (photo.above > UNDER && photo.below > UNDER) return null
        return beside(argb, w, h, face, others, from, to, page).takeIf { it.by == 0 }?.photo
    }

    /**
     * The smallest rectangle around the inside of [face] whose sides all lie on the plain page, or at the screen's edge: a
     * round profile picture, or a photo too small for the long edges that [search] goes by. The cover of one of 40 dp took in the
     * names and the pictures around it, 4 to 18 times its size (measured on pages of small photos, 2026-12-23). Null when no such
     * rectangle is near, it is not small, or a cover ([room]) hides where it would be. Its grey is in [Extent.above]. [page]: the
     * grey of the page when it is known, else -1.
     */
    private fun framed(luma: IntArray, w: Int, h: Int, face: CoverArea, room: Extent, page: Int = -1): Extent? {
        val box = Frame(luma, w, h, face, room)
        if (!box.close(page)) return null
        val greys = if (page >= 0) listOf(page) else box.greys()
        if (greys.isEmpty()) return null
        // A plain wall behind the head is one more grey: the page is the one that all the sides can lie on.
        val found = if (greys.max() - greys.min() <= PAGE_OFF) {
            box.extent(greys[0])
        } else {
            greys.distinct().mapNotNull { grey -> Frame(luma, w, h, face, room).takeIf { it.close(grey) }?.extent(grey) }.minByOrNull(::size)
        }
        return found?.takeIf { max((it.right - it.left) * w, (it.bottom - it.top) * h) <= SMALL_AT_360 * w / 360f }
    }

    /** The four lines around a photo, going out from the inside of its [face] until each is the page. */
    private class Frame(val luma: IntArray, val w: Int, val h: Int, val face: CoverArea, val room: Extent) {
        private val inX = face.width * IN_FACE
        private val inY = face.height * IN_FACE
        private var left = ((face.left + inX) * w).toInt().coerceIn(0, w - 1)
        private var right = ((face.right - inX) * w).toInt().coerceIn(left, w - 1)
        private var top = ((face.top + inY) * h).toInt().coerceIn(0, h - 1)
        private var bottom = ((face.bottom - inY) * h).toInt().coerceIn(top, h - 1)

        /** Greys that much of the face itself has: a smooth cheek is not the page. */
        private val ofFace = BooleanArray(256).also { mine ->
            val count = IntArray(256)
            for (y in top..bottom) for (x in left..right) count[luma[y * w + x].coerceIn(0, 255)]++
            val most = (right - left + 1) * (bottom - top + 1) * MUCH
            for (g in mine.indices) mine[g] = (max(0, g - PAGE_OFF)..min(255, g + PAGE_OFF)).sumOf { count[it] } > most
        }

        // The page is looked for this far out at most.
        private val farX = (face.width * CAP * w).toInt()
        private val farY = (face.height * CAP * h).toInt()
        private val minX = max((room.left * w).toInt(), (face.left * w).toInt() - farX)
        private val maxX = min((room.right * w).toInt() - 1, (face.right * w).toInt() + farX)
        private val minY = max((room.top * h).toInt(), (face.top * h).toInt() - farY)
        private val maxY = min((room.bottom * h).toInt() - 1, (face.bottom * h).toInt() + farY)

        /** Whether all four lines came to lie on the page (of [grey]; -1: each on any one grey) or the screen's edge. */
        fun close(grey: Int): Boolean {
            while (true) {
                val l = left > 0 && !plain(grey, top, bottom) { luma[it * w + left] }
                val r = right < w - 1 && !plain(grey, top, bottom) { luma[it * w + right] }
                val t = top > 0 && !plain(grey, left, right) { luma[top * w + it] }
                val b = bottom < h - 1 && !plain(grey, left, right) { luma[bottom * w + it] }
                if (!l && !r && !t && !b) return true
                if (l) left--
                if (r) right++
                if (t) top--
                if (b) bottom++
                if (left < minX || right > maxX || top < minY || bottom > maxY) return false
            }
        }

        /** The grey under the middle of each line that is not at the screen's edge. */
        fun greys(): List<Int> = listOfNotNull(
            luma[(top + bottom) / 2 * w + left].takeIf { left > 0 }, luma[(top + bottom) / 2 * w + right].takeIf { right < w - 1 },
            luma[top * w + (left + right) / 2].takeIf { top > 0 }, luma[bottom * w + (left + right) / 2].takeIf { bottom < h - 1 },
        )

        fun extent(grey: Int) = Extent((left + 1f) / w, (top + 1f) / h, right.toFloat() / w, bottom.toFloat() / h, grey, grey)

        private inline fun plain(grey: Int, from: Int, to: Int, at: (Int) -> Int): Boolean {
            val page = if (grey >= 0) grey else at((from + to) / 2)
            if (ofFace[page.coerceIn(0, 255)]) return false
            val most = (PAGE_NOISE * (to - from + 1)).toInt()
            var off = 0
            for (i in from..to) if (abs(at(i) - page) > PAGE_FLAT && ++off > most) return false
            return true
        }
    }

    /**
     * [photo] up to the first lines that are the page's [grey] all along it, going out from inside the face. The box of a head
     * at the very top of its photo begins above the photo: the search, which starts at the box, had passed the edge and took in
     * the button of the card above (owner's phone, 2026-12-22).
     */
    private fun trim(luma: IntArray, w: Int, h: Int, face: CoverArea, photo: Extent, grey: Int): Extent {
        val xs = middle(face.copy(left = photo.left, right = photo.right), w)
        fun plain(y: Int) = y in 0 until h && xs.count { abs(luma[y * w + it] - grey) > PAGE_OFF } <= PAGE_NOISE * xs.count()
        val inside = face.height * IN_FACE
        val up = ((face.top + inside) * h).toInt() downTo (photo.top * h).toInt()
        val down = ((face.bottom - inside) * h).toInt()..(photo.bottom * h).toInt()
        val top = up.firstOrNull { plain(it) && plain(it - 1) }
        val bottom = down.firstOrNull { plain(it) && plain(it + 1) }
        return photo.copy(
            top = if (top != null) (top + 1).toFloat() / h else photo.top,
            bottom = if (bottom != null) bottom.toFloat() / h else photo.bottom,
        )
    }

    /** [cut] with the grey of the plain page above and below the cover of [face] ([Extent.above]). */
    private fun withPage(luma: IntArray, w: Int, h: Int, face: CoverArea, cut: Extent, covers: List<CoverArea>): Extent {
        val cover = CoverRules.photoCover(face.copy(photo = cut))
        val above = page(luma, w, h, cover, (cover.top * h).toInt() - OUTSIDE, covers)
        val below = page(luma, w, h, cover, (cover.bottom * h).toInt() + OUTSIDE, covers)
        return cut.copy(above = above, below = below)
    }

    /** The grey of row [y] along [cover] when it is the plain page; [UNDER] when it shows one of [covers], else -1. */
    private fun page(luma: IntArray, w: Int, h: Int, cover: CoverArea, y: Int, covers: List<CoverArea>): Int {
        val at = y.toFloat() / h
        if (covers.any { at in it.top..it.bottom && it.left < cover.right && it.right > cover.left }) return UNDER
        val xs = middle(cover, w)
        if (y !in 0 until h || xs.isEmpty()) return -1
        val page = luma[y * w + (xs.first + xs.last) / 2]
        return if (xs.count { abs(luma[y * w + it] - page) > PAGE_OFF } > PAGE_NOISE * xs.count()) -1 else page
    }

    /** How far each side of the photo around [face] can go before one of [covers]; never less than the face itself. */
    private fun room(face: CoverArea, covers: List<CoverArea>): Extent {
        val across = covers.filter { it.left < face.right && it.right > face.left }
        val beside = covers.filter { it.top < face.bottom && it.bottom > face.top }
        return Extent(
            left = min(face.left, beside.filter { it.left < face.left && it.right < face.right }.maxOfOrNull { it.right } ?: 0f),
            top = min(face.top, across.filter { it.top < face.top && it.bottom < face.bottom }.maxOfOrNull { it.bottom } ?: 0f),
            right = max(face.right, beside.filter { it.right > face.right && it.left > face.left }.minOfOrNull { it.left } ?: 1f),
            bottom = max(face.bottom, across.filter { it.bottom > face.bottom && it.top > face.top }.minOfOrNull { it.top } ?: 1f),
        )
    }

    private fun search(luma: IntArray, w: Int, h: Int, face: CoverArea): Extent? {
        val fx0 = (face.left * w).toInt().coerceIn(0, w - 1)
        val fy0 = (face.top * h).toInt().coerceIn(0, h - 1)
        val fx1 = (face.right * w).toInt().coerceIn(fx0 + 1, w)
        val fy1 = (face.bottom * h).toInt().coerceIn(fy0 + 1, h)
        val fw = fx1 - fx0
        val fh = fy1 - fy0
        val scale = w / 360f
        if (fw < MIN_FACE * scale || fh < MIN_FACE * scale) return null
        val run = (RUN_AT_360 * scale).toInt()
        val window = WINDOW_AT_360 * scale
        val cx = (fx0 + fx1) / 2
        val cy = (fy0 + fy1) / 2
        val y0 = max(0, cy - max(window, 2f * fh).toInt())
        val y1 = min(h, cy + max(window, 2f * fh).toInt())
        val x0 = max(0, cx - max(window, 2f * fw).toInt())
        val x1 = min(w, cx + max(window, 2f * fw).toInt())
        val reachX = (CAP * fw).toInt()
        val reachY = (CAP * fh).toInt()
        // A photo half under the app's tabs shows its sides beside half of the face only: that half is asked when the whole
        // finds none. Its cover took in half the screen and the tabs (owner's phone, 2026-12-22).
        // A vertical edge in column x is a break between x and x + 1; a horizontal one in row y, between y and y + 1.
        val nearX = max(PAGE_WINDOW * fw, PAGE_WINDOW_AT_360 * scale).toInt()
        val nearY = max(PAGE_WINDOW * fh, PAGE_WINDOW_AT_360 * scale).toInt()
        val rows = max(0, cy - nearY) until min(h, cy + nearY)
        val cols = max(0, cx - nearX) until min(w, cx + nearX)
        val column = { x: Int, y: Int -> luma[y * w + x] }
        val row = { y: Int, x: Int -> luma[y * w + x] }
        val leftward = fx0 - 2 downTo max(0, fx0 - 2 - reachX)
        val rightward = fx1 + 1..min(w - 2, fx1 + 1 + reachX)
        val left = leftward.firstOrNull { verticalRun(luma, w, it, y0, y1) >= run || pageBegins(it + 1, -1, w, rows, column) }
            ?: leftward.firstOrNull { halfBegins(it + 1, -1, w, rows, cy, column) }
        val right = rightward.firstOrNull { verticalRun(luma, w, it, y0, y1) >= run || pageBegins(it, 1, w, rows, column) }
            ?: rightward.firstOrNull { halfBegins(it, 1, w, rows, cy, column) }
        val top = (fy0 - 2 downTo max(0, fy0 - 2 - reachY))
            .firstOrNull { horizontalRun(luma, w, it, x0, x1) >= run || pageBegins(it + 1, -1, h, cols, row) }
        val bottom = (fy1 + 1..min(h - 2, fy1 + 1 + reachY))
            .firstOrNull { horizontalRun(luma, w, it, x0, x1) >= run || pageBegins(it, 1, h, cols, row) }
        // No edge within reach: the picture runs off the screen or its edge is faint; the side goes a little way out.
        val missX = (MISS * fw).toInt()
        val missY = (MISS * fh).toInt()
        val l = if (left != null) left + 1 else max(0, fx0 - missX)
        val r = if (right != null) right + 1 else min(w, fx1 + missX)
        val barTop = (TOP_BAR * h).toInt()
        val barBottom = h - (BOTTOM_BAR * h).toInt()
        val t = max(if (top != null) top + 1 else max(0, fy0 - missY), min(barTop, fy0))
        val b = min(if (bottom != null) bottom + 1 else min(h, fy1 + missY), max(barBottom, fy1))
        if (r - l >= w * MAX_SHARE && b - t >= h * MAX_SHARE) return null
        if (r <= l || b <= t || cx !in l..r || cy !in t..b) return null
        return Extent(l.toFloat() / w, t.toFloat() / h, r.toFloat() / w, b.toFloat() / h)
    }

    /** The columns of [cover] away from its corners. */
    private fun middle(cover: CoverArea, w: Int): IntRange {
        val side = cover.width * CORNER
        return ((cover.left + side) * w).toInt().coerceIn(0, w - 1)..((cover.right - side) * w).toInt().coerceIn(0, w - 1)
    }

    /**
     * Where a cover is: [by] pixels (down positive) from its photo, 0 when it is right or nobody can tell, null when it is
     * beside the photo and the way back is not seen. [seen]: the page or the photo's edge shows beside it, so that is known.
     * [photo]: the photo with an edge that was under a cover when it was found and shows now.
     */
    data class Place(val by: Int?, val seen: Boolean, val photo: Extent? = null)

    /**
     * How far the cover of [face] is from its photo on the frame [argb] ([Place]). A scroll counted a little wrong left covers
     * half over their faces for as long as the page stood still (owner's phone, 2026-12-22). The photo had the plain page
     * above and below its cover when it was found ([Extent.above]): where the photo shows there now, it sticks out on that
     * side, and its edge is where the page begins again. A side under another cover ([others]), or outside [from]..[to] where
     * the app's bars are, says nothing. An edge that was not seen ([UNDER], [CUT]) is looked for with the grey of the other
     * side, or the [page]'s.
     */
    fun beside(
        argb: IntArray, w: Int, h: Int, face: CoverArea, others: List<CoverArea>, from: Float, to: Float, page: Int = -1,
    ): Place {
        val photo = face.photo ?: return UNKNOWN
        if (argb.size != w * h) return UNKNOWN
        val cover = CoverRules.photoCover(face)
        val lines = Lines(argb, w, h, middle(cover, w), others.filter { it.left < cover.right && it.right > cover.left }, from, to)
        val top = (cover.top * h).toInt() - OUTSIDE
        val bottom = (cover.bottom * h).toInt() + OUTSIDE
        val reach = (cover.height * h).toInt()
        if (photo.above <= UNDER || photo.below <= UNDER) {
            // A strip of a photo at the edge of the screen says nothing of how high the photo is.
            return uncovered(lines, photo, top, bottom, max(reach, ((photo.right - photo.left) * w * TALL).toInt()), page)
        }
        val offUp = lines.off(top, photo.above)
        val offDown = lines.off(bottom, photo.below)
        val up = if (offUp > STRAYED) lines.pageFrom(top, -1, reach, photo.above) else 0
        val down = if (offDown > STRAYED) lines.pageFrom(bottom, 1, reach, photo.below) else 0
        if (up == null || down == null) return Place(null, seen = true)
        // The line between the photo and the page is a mix of both.
        val by = when {
            up == 0 && down == 0 -> 0
            // Only something as pale as a card's button: it could be a white shirt too, so nobody knows the way.
            up <= 0 && down <= 0 -> null
            // Something on both sides: the photo is the one that sticks out clearly more, the other is a button of a card.
            up > down * CLEARLY -> top - up + 2 - (photo.top * h).roundToInt()
            down > up * CLEARLY -> bottom + down - 1 - (photo.bottom * h).roundToInt()
            else -> null
        }
        return Place(by, seen = offUp >= 0f || offDown >= 0f)
    }

    private val UNKNOWN = Place(0, seen = false)

    /**
     * [photo] had an edge under a cover or past the screen's, and ends there or at the face. That shows now: what sticks out
     * until the page begins is the rest of the photo. The lower half of a photo that a scroll brought in stayed open for as long
     * as the page stood, since its face was under the cover of the upper half (owner's phone, 2026-12-23). A side that was seen
     * says how far the cover is from its place, as in [beside].
     */
    private fun uncovered(lines: Lines, photo: Extent, top: Int, bottom: Int, reach: Int, page: Int): Place {
        val h = lines.h
        val grey = listOf(photo.page, max(photo.above, photo.below), page).firstOrNull { it >= 0 } ?: -1
        val up = lines.sticksOut(top, -1, reach, if (photo.above <= UNDER) grey else photo.above)
        val down = lines.sticksOut(bottom, 1, reach, if (photo.below <= UNDER) grey else photo.below)
        val by = goneBy(photo, h, top, bottom, up, down)
        // The edges on this frame; the cover moves by [by] with its photo.
        val back = by.toFloat() / h
        val (newTop, above) = when {
            photo.above > UNDER -> photo.top to photo.above
            up != null -> (if (up > 0) (top - up + 2f) / h - back else photo.top) to grey
            lines.runsOff(top, -1, reach, grey) -> lines.from - back to CUT
            else -> photo.top to photo.above
        }
        val (newBottom, below) = when {
            photo.below > UNDER -> photo.bottom to photo.below
            down != null -> (if (down > 0) (bottom + down - 1f) / h - back else photo.bottom) to grey
            lines.runsOff(bottom, 1, reach, grey) -> lines.to - back to CUT
            else -> photo.bottom to photo.below
        }
        val found = photo.copy(top = newTop, bottom = newBottom, above = above, below = below)
        return Place(by, seen = up != null || down != null, photo = found.takeIf { it != photo })
    }

    /** How far the edge of [photo] that was seen before is from its place, when the photo sticks out there by [up] or [down] lines. */
    private fun goneBy(photo: Extent, h: Int, top: Int, bottom: Int, up: Int?, down: Int?): Int = when {
        photo.above >= 0 && up != null && up > 0 -> top - up + 2 - (photo.top * h).roundToInt()
        photo.below >= 0 && down != null && down > 0 -> bottom + down - 1 - (photo.bottom * h).roundToInt()
        else -> 0
    }

    /** The lines of a frame above and below a cover, along [xs]; those under [others] or outside [from]..[to] say nothing. */
    private class Lines(
        val argb: IntArray, val w: Int, val h: Int, val xs: IntRange, val others: List<CoverArea>, val from: Float, val to: Float,
    ) {
        private fun open(y: Int): Boolean {
            val at = y.toFloat() / h
            return y in 0 until h && at > from + CLEAR_OF_BAR && at < to - CLEAR_OF_BAR &&
                others.none { at >= it.top - CLEAR_OF_BAR && at <= it.bottom + CLEAR_OF_BAR }
        }

        /** The share of line [y] that is not the [page]'s grey; -1 when that cannot be said. */
        fun off(y: Int, page: Int, by: Int = PAGE_OFF): Float =
            if (page < 0 || !open(y)) -1f else xs.count { abs(greyOf(argb[y * w + it]) - page) > by }.toFloat() / xs.count()

        /** How many lines of a photo there are from [start] until the [page] begins, 0 when it is right there; null: not known. */
        fun sticksOut(start: Int, step: Int, reach: Int, page: Int): Int? {
            val share = off(start, page)
            return if (share < 0f) null else if (share <= STRAYED) 0 else pageFrom(start, step, reach, page)?.takeIf { it > 0 }
        }

        /** Whether a photo goes on from [start] to the end of the page as far as the screen shows it, at most [reach] lines. */
        fun runsOff(start: Int, step: Int, reach: Int, page: Int): Boolean {
            if (off(start, page) <= STRAYED) return false
            val end = (0..reach).firstOrNull { off(start + it * step, page) < 0f } ?: return false
            val at = (start + end * step).toFloat() / h
            return if (step > 0) at >= to - 2 * CLEAR_OF_BAR else at <= from + 2 * CLEAR_OF_BAR
        }

        /**
         * How many lines from [start], going [step], the [page] begins, at most [reach]; null when that is not seen, and
         * [NO_PHOTO] when what sticks out until there is as pale as the button of a card, and not much thinner than one: the
         * pale rim of three photos, 4 pixels off, took their covers down (owner's phone, 2026-12-23).
         */
        fun pageFrom(start: Int, step: Int, reach: Int, page: Int): Int? {
            var photo = false
            for (n in 0..reach) {
                val share = off(start + n * step, page)
                if (share < 0f) return null
                if (share <= PAGE_AGAIN) return if (photo || n < THIN) n else NO_PHOTO
                photo = photo || off(start + n * step, page, PHOTO_OFF) > PALE
            }
            return null
        }
    }

    private fun greyOf(p: Int): Int = (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3

    /**
     * Whether the photo's last line is [line] and the page begins after it, going [step] (1 or -1) outward: two lines there
     * (past the one that mixes both) are one flat grey along the face ([span]), and most of [line] is another. Hair or a
     * shoulder in front of a plain wall does not pass: its edge is not straight for that long.
     */
    private inline fun pageBegins(line: Int, step: Int, lines: Int, span: IntRange, grey: (Int, Int) -> Int): Boolean {
        val near = line + 2 * step
        val far = line + 3 * step
        val count = span.last - span.first + 1
        if (far !in 0 until lines || near !in 0 until lines || line !in 0 until lines || count <= 0) return false
        val page = grey(near, (span.first + span.last) / 2)
        var noise = 0
        val most = (PAGE_NOISE * 2 * count).toInt()
        for (at in span) {
            if (abs(grey(near, at) - page) > PAGE_FLAT) noise++
            if (abs(grey(far, at) - page) > PAGE_FLAT) noise++
            if (noise > most) return false
        }
        return span.count { abs(grey(line, it) - page) > PAGE_OFF } >= PHOTO_LINE * count
    }

    /** [pageBegins] along one of the two halves of [span], before or after [mid]. */
    private fun halfBegins(line: Int, step: Int, lines: Int, span: IntRange, mid: Int, grey: (Int, Int) -> Int): Boolean =
        pageBegins(line, step, lines, span.first..mid, grey) || pageBegins(line, step, lines, mid..span.last, grey)

    /** The grey of every pixel of [argb] pixels, as the mean of red, green and blue. */
    fun lumaOf(argb: IntArray, out: IntArray = IntArray(argb.size)): IntArray {
        for (i in argb.indices) {
            out[i] = greyOf(argb[i])
        }
        return out
    }

    /** The longest run of rows in [y0, y1) where the grey changes by more than [EDGE] between column [x] and the next. */
    private fun verticalRun(g: IntArray, w: Int, x: Int, y0: Int, y1: Int): Int {
        var best = 0
        var cur = 0
        for (y in y0 until y1) {
            if (abs(g[y * w + x + 1] - g[y * w + x]) > EDGE) {
                cur++
                if (cur > best) best = cur
            } else {
                cur = 0
            }
        }
        return best
    }

    /** The longest run of columns in [x0, x1) where the grey changes by more than [EDGE] between row [y] and the next. */
    private fun horizontalRun(g: IntArray, w: Int, y: Int, x0: Int, x1: Int): Int {
        var best = 0
        var cur = 0
        for (x in x0 until x1) {
            if (abs(g[(y + 1) * w + x] - g[y * w + x]) > EDGE) {
                cur++
                if (cur > best) best = cur
            } else {
                cur = 0
            }
        }
        return best
    }

    private const val MIN_FACE = 8f
}

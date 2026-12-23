package com.ruwano.launcher.core

import kotlin.math.abs

/**
 * How high the photos of a page are, by their width, and the grey of the page around them. The cards of a list have photos of
 * one size. A face found right after a scroll can have an edge of its photo under a cover that has not come down yet: the
 * photo then ended at that cover, up to 50 pixels over the button of the card above, or short of its own edge, and the check
 * after the scroll took a short one for one beside its photo and opened the face (owner's phone, 2026-12-22 and 23). With its
 * other edge seen and the size of its neighbours known, that edge is known too. Pure, so it is unit-tested. One thread only.
 */
class PhotoSizes {
    private class Rule(val height: Float, val page: Int)

    /** A photo that was seen, and how far down its page it begins. */
    private class Seen(val photo: Extent, val at: Float)

    private val whole = ArrayDeque<Seen>()

    /**
     * Remembers the photos of [found] whose edges above and below were both seen against the page, which had gone up by
     * [scrolled] (shares of the screen's height). The same one counts once, also when the page went on since: one photo seen
     * twice made a rule for all.
     */
    fun learn(found: List<CoverArea>, scrolled: Float = 0f) {
        for (p in found.mapNotNull { it.photo }) {
            val at = p.top + scrolled
            if (p.above < 0 || p.below < 0 || whole.any { near(it.photo.left, p.left) && abs(it.at - at) < high(p) / 2 }) continue
            whole.addLast(Seen(p, at))
            if (whole.size > KEEP) whole.removeFirst()
        }
    }

    /**
     * [a] with the edge of its photo that was not seen put where its neighbours have it: it was under a cover
     * ([PhotoBounds.UNDER]), or what lies there is not the grey of this page. On a page that stands still ([moving] false) the
     * second only makes a photo shorter: there it can be one that ends at the app's tabs. One whose two edges were both seen
     * is as high as it is: a page can have photos of more than one height.
     */
    fun fit(a: CoverArea, moving: Boolean): CoverArea {
        val found = a.photo ?: return a
        val p = if (moving) inColumn(found, a) else found
        val fitted = rule(p)?.let { high(p, a, it, moving) }?.takeIf { holds(it, a) } ?: p
        return if (fitted == found) a else a.copy(photo = fitted)
    }

    private fun high(p: Extent, a: CoverArea, rule: Rule, moving: Boolean): Extent? {
        // Below 0 is an edge that was not seen, also next to the black page of a dark theme.
        val top = p.above >= 0 && abs(p.above - rule.page) <= GREY
        val bottom = p.below >= 0 && abs(p.below - rule.page) <= GREY
        // Known by its size now, both edges tell where it is on a still page ([PhotoBounds.beside]).
        val fromTop = p.copy(bottom = p.top + rule.height, above = rule.page, below = rule.page)
        val fromBottom = p.copy(top = p.bottom - rule.height, above = rule.page, below = rule.page)
        val fits = listOf(fromTop, fromBottom).filter { holds(it, a) }
        val hidden = p.above == PhotoBounds.UNDER || p.below == PhotoBounds.UNDER
        return when {
            top && bottom -> null
            // Too long: the end that the face is in, or if it can be in both, the one that was seen.
            high(p) > rule.height + SAME -> fits.singleOrNull() ?: if (!top && !bottom || fits.isEmpty()) null else if (top) fromTop else fromBottom
            !top && !bottom || !moving && !hidden -> null
            else -> if (top) fromTop else fromBottom
        }
    }

    /** The grey of the page around photos as wide as that of [a]; -1 when it is not known. */
    fun page(a: CoverArea): Int = a.photo?.let { rule(it) }?.page ?: -1

    /**
     * [p] with both sides of the photos above and below it, when it has one of them: the other was under a cover. Not one that
     * is much narrower: that is a small picture at the side of the column, with a name beside it.
     */
    private fun inColumn(p: Extent, a: CoverArea): Extent {
        val column = whole.map { it.photo }.filter { near(it.left, p.left) || near(it.right, p.right) }
        val most = most(column) { x, y -> near(x.left, y.left) && near(x.right, y.right) } ?: return p
        val one = most.first()
        if (p.right - p.left < (one.right - one.left) / 2) return p
        return if (one.left > a.left || one.right < a.right) p else p.copy(left = one.left, right = one.right)
    }

    /** Whether [photo] holds the face [a]; its edge can lie a little inside the box of the face. */
    private fun holds(photo: Extent, a: CoverArea) =
        photo.top <= a.top + a.height * IN_FACE && photo.bottom >= a.bottom - a.height * IN_FACE

    fun reset() = whole.clear()

    /**
     * What nearly all photos as wide as [p] had in common; null when fewer than two were seen or they differ. Only where
     * photos stand side by side: in a feed of one column, or a chat, each is as high as its picture, and two alike by chance
     * cut the next one short; the check on the still page then moved its cover off the face (council review, 2026-12-23).
     */
    private fun rule(p: Extent): Rule? {
        if (p.right - p.left > SIDE_BY_SIDE) return null
        val alike = whole.map { it.photo }.filter { near(it.right - it.left, p.right - p.left) }
        val most = most(alike) { x, y -> near(high(x), high(y)) }?.takeIf { it.size >= alike.size * NEARLY_ALL } ?: return null
        val greys = most.flatMap { listOf(it.above, it.below) }.sorted()
        return Rule(most.map(::high).sorted()[most.size / 2], greys[greys.size / 2])
    }

    /** Those of [all] that are the [same], when they are at least two and more than half of them. */
    private fun most(all: List<Extent>, same: (Extent, Extent) -> Boolean): List<Extent>? =
        all.map { one -> all.filter { same(one, it) } }.maxByOrNull { it.size }?.takeIf { it.size >= 2 && it.size * 2 > all.size }

    private fun high(p: Extent) = p.bottom - p.top

    private fun near(a: Float, b: Float) = abs(a - b) <= SAME

    private companion object {
        const val KEEP = 8

        /** Widths and heights this near to each other (shares of the screen) are the same. */
        const val SAME = 0.012f

        /** The page has one grey, but for the picture's own rounding. */
        const val GREY = 2

        const val IN_FACE = 0.3f

        /** A photo wider than this has none beside it. */
        const val SIDE_BY_SIDE = 0.5f

        /** This share of the photos has to be of one height: a wall of pictures has a few alike by chance. */
        const val NEARLY_ALL = 0.75f
    }
}

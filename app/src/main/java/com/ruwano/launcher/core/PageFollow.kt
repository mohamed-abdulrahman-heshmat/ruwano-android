package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How far the page moved between two frames, from the two that can tell: the app's own word on where its list is
 * ([ScrollTimeline]) and the pixels ([ScrollShift]).
 *
 * The app's word is exact but can come late, after the frame that already shows the move. Asked only for the stretch
 * between two frames, a late word was lost and the covers stayed that much behind for good (owner's phone, 2026-12-22).
 * So the place the covers were moved to is kept, and each frame asks how far the page is from there: what comes late is
 * made up on the next frame, and what the pixels already told is not counted twice.
 *
 * Pure, so it is unit-tested. One thread only. All in frame pixels, up positive.
 */
class PageFollow {
    /**
     * What the app said. [before] and [now]: where the page was at the two frames, null when not known. [line] changes
     * when places start anew (another app). [recent]: the app reported a scroll a moment ago, so more may be on its way.
     * [atMs]: when the later frame was on the screen.
     */
    class Word(val line: Int, val before: Double?, val now: Double?, val recent: Boolean, val atMs: Long = 0L)

    private var at: Double? = null
    private var line = 0
    private var parted = false
    private var waits = 0

    /** The first frame since the covers last moved whose word was [refused]; null: none was. */
    private var refusedMs: Long? = null

    /** In this scroll the page itself moved when the app said its list did: the two are the same. */
    private var sameList = false

    /** The last frame on which [sameList] was seen. */
    private var sameMs = 0L

    /** The last [move] was 0 only because the app's word on it may still be on its way. */
    val waiting: Boolean get() = waits > 0

    /** How far the app says the page is from where the covers were moved to; 0 when it says nothing. */
    fun told(word: Word): Int {
        val now = word.now ?: return 0
        val from = from(word) ?: return 0
        return (now - from).roundToInt()
    }

    /** The place the covers were moved to. What was refused is owed only as long as the screen can still be behind. */
    private fun from(word: Word): Double? {
        val stale = refusedMs?.let { word.atMs - it > LATE_MS } == true
        return (if (word.line == line && !stale) at else null) ?: word.before
    }

    /** The covers follow the app's word ([told]) without asking the pixels. */
    fun take(word: Word): Int {
        val by = told(word)
        settle(word, by)
        parted = false
        waits = 0
        refusedMs = null
        return by
    }

    /**
     * The move to the new frame; 0 when the page stayed, null when nobody can tell. [pixels] is what the picture says
     * (null: not sure), and [still] the share of it that did not move at all. [covered]: the covers hide most of the
     * page, so the parts that show say little about the rest.
     */
    @Suppress("ReturnCount") // one case after the other, each as it is explained
    fun move(word: Word, pixels: Int?, still: Float, covered: Boolean = false): Int? {
        val told = told(word)
        // The word is then about the frames before, whatever this one shows.
        val late = waiting
        if (told == 0) {
            // Most of the page moved and the app has not said how far yet: the next frame knows.
            if (pixels == null && word.recent && still < STAYED && waits < MAX_WAITS) {
                waits++
                settle(word, 0)
                return 0
            }
            waits = 0
            settle(word, pixels ?: 0)
            return pixels
        }
        waits = 0
        // The app's word is about one list, not always the page: a comment sheet over the feed scrolls too, and moving
        // every cover by it left the faces of the feed open.
        if (pixels == null && still >= STAYED && !covered && !late && notTaken(word, still)) return 0
        if (pixels != null && abs(pixels - told) > max(SLACK, abs(told) / 2)) {
            // They disagree. Once, it may be a late word; again, it is about another list, unless this list was the page a
            // moment ago: then the pixels are wrong, and going by them left the covers 45 pixels off for good.
            if (appIsRight(word, told, pixels, still)) return take(word)
            if (parted) at = word.now else settle(word, pixels)
            parted = true
            return pixels
        }
        val by = take(word)
        if (still < STAYED && word.recent) {
            sameList = true
            sameMs = word.atMs
        }
        return by
    }

    /**
     * The page looks still ([still]) and [word] says it moved: true when the covers do not go by it. The word is let go, but for
     * the list that was the page a moment ago: on a frame newer than its last report the word is a guess that it goes on, and
     * when all of it stands still it had stopped. The covers jumped off such a page by up to 105 pixels (council review,
     * 2026-12-23). The next frame has a better word.
     */
    private fun notTaken(word: Word, still: Float): Boolean {
        if (!isPage(word)) {
            at = word.now
            refusedMs = null
            return true
        }
        if (still < STANDS) return false
        refused(word)
        return true
    }

    /**
     * The list [word] is about was the page a moment ago, so it is the page: under covers that hide most of it the last bit of
     * a scroll looks still, and letting that go left every cover 28-49 pixels off (owner's phone, 2026-12-23).
     */
    private fun isPage(word: Word): Boolean = sameList && word.line == line && word.atMs - sameMs <= SAME_MS

    /**
     * The app and the pixels disagree, and the pixels are the ones that are wrong: this list was the page a moment ago, or
     * the whole page moved and the pixels say the other way. Cards that look alike took them to the card before (told 117,
     * pixels -174, owner's phone, 2026-12-22), and every cover jumped the wrong way for a moment. A word that is only the
     * small rest of a move that is still on its way does not count.
     */
    private fun appIsRight(word: Word, told: Int, pixels: Int, still: Float): Boolean {
        val otherWay = (told < 0) != (pixels < 0) && abs(told) >= abs(pixels) / 2
        return parted && sameList || otherWay && still < STAYED && word.recent
    }

    /**
     * The app's word was not taken: the page stands still, and another list may have moved over it. At the start of a scroll
     * the screen is only behind the word, so it stays owed for a moment ([LATE_MS]); then it is let go, or it would be added
     * to the next real scroll.
     */
    fun refused(word: Word) {
        if (refusedMs == null) refusedMs = word.atMs
        if (at == null || word.line != line) at = word.before
        line = word.line
    }

    /**
     * Where the covers were moved to and the line it is on, kept with a look at this frame: the app's word on a frame gets
     * better afterwards ([late]). Null when the covers do not go by it.
     */
    fun place(): Pair<Int, Double>? = if (refusedMs != null) null else at?.let { line to it }

    /** The covers were moved another way, or belong to a page that is gone: the next word counts from its own frame. */
    fun forget() {
        at = null
        parted = false
        waits = 0
        refusedMs = null
        sameList = false
    }

    /** The covers moved by [by]. With no word on its way nothing is owed: a list that never reports adds up to nothing. */
    private fun settle(word: Word, by: Int) {
        val from = from(word)
        refusedMs = null
        if (word.line != line || !word.recent) sameList = false
        line = word.line
        at = if (word.now == null || from == null || !word.recent) word.now else from + by
    }

    companion object {
        /**
         * How far the page really was from where the covers stood ([place]) on an earlier frame: [then] is what the app says
         * about that frame now, on [line]. The place of a frame newer than the last report is a guess at the pace before it; a
         * slowing page was up to 75 pixels off it, and a face found on that frame kept that error for good (owner's phone,
         * 2026-12-22). 0 when nothing better is known; [most]: more than this is another list.
         */
        fun late(place: Pair<Int, Double>?, line: Int, then: Double?, most: Double): Double {
            if (place == null || then == null || place.first != line) return 0.0
            val by = place.second - then
            return if (abs(by) > most) 0.0 else by
        }

        /**
         * A page whose edges stay in place this much or more did not move as a whole ([ScrollShift.lastStill]):
         * 0.9-1.0 on a still page, 0.05-0.25 after a swipe on the owner's phone.
         */
        const val STAYED = 0.5f

        /** A page of which this much or more is still did not move at all. */
        private const val STANDS = 0.9f

        /** How far the app's word and the pixels may differ and still be the same scroll. */
        const val SLACK = 4

        /** The screen shows a move at most this long after the app reported it. */
        private const val LATE_MS = 400L

        /** A scroll that goes on moves the page again within this time. */
        private const val SAME_MS = 400L

        /** Frames in a row (about 0.1 s each) that wait for a late word. */
        private const val MAX_WAITS = 3
    }
}

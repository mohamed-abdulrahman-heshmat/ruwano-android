package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrollTimelineTest {
    private val ms = 1_000_000L

    @Test fun reportsAtTheSameMomentDoNotRunOffToInfinity() {
        val t = ScrollTimeline()
        t.add(1000 * ms, 100)
        t.add(1000 * ms, 50)
        t.add(1000 * ms - 1, 10)
        val ahead = t.moved(1000 * ms, 1050 * ms)!!
        assertEquals(true, ahead.isFinite())
        assertEquals(160.0, t.moved(900 * ms, 1000 * ms)!!, 1e-6)
    }

    @Test fun reportsAreSummedIntoAPosition() {
        val t = ScrollTimeline()
        t.add(1000 * ms, 100)
        t.add(1100 * ms, 80)
        t.add(1200 * ms, 60)
        assertEquals(240.0, t.moved(900 * ms, 1200 * ms)!!, 1e-6)
    }

    @Test fun theMoveBetweenTwoMomentsInsideAReportIsAShareOfIt() {
        val t = ScrollTimeline()
        t.add(1000 * ms, 100)
        t.add(1100 * ms, 80)
        // 1050 ms is in the middle of the stretch whose move was 80.
        assertEquals(40.0, t.moved(1050 * ms, 1100 * ms)!!, 1e-6)
    }

    @Test fun theFirstReportOfAScrollHappenedInTheStretchBeforeIt() {
        val t = ScrollTimeline()
        t.add(5000 * ms, 100)
        // Nothing moved until a tenth of a second before the report; before that nothing is known.
        assertNull(t.moved(4000 * ms, 4900 * ms))
        assertEquals(100.0, t.moved(4900 * ms, 5000 * ms)!!, 1e-6)
    }

    @Test fun aPauseBetweenReportsIsNotSpreadOver() {
        val t = ScrollTimeline()
        t.add(1000 * ms, 100)
        t.add(2000 * ms, 100)
        assertEquals(0.0, t.moved(1100 * ms, 1900 * ms)!!, 1e-6)
    }

    @Test fun aMomentJustAfterTheLastReportGoesOnAtTheLastPace() {
        val t = ScrollTimeline()
        t.add(1000 * ms, 100)
        t.add(1100 * ms, 100)
        assertEquals(75.0, t.moved(1100 * ms, 1175 * ms)!!, 1e-6)
    }

    @Test fun aMomentLongAfterTheLastReportStaysWhereItWas() {
        val t = ScrollTimeline()
        t.add(1000 * ms, 100)
        t.add(1100 * ms, 100)
        assertEquals(0.0, t.moved(1300 * ms, 3000 * ms)!!, 1e-6)
    }

    @Test fun nothingReportedIsUnknown() {
        assertNull(ScrollTimeline().moved(0, 1000 * ms))
    }

    @Test fun aScrollDownGivesNegativeMoves() {
        val t = ScrollTimeline()
        t.add(1000 * ms, -50)
        t.add(1100 * ms, -50)
        assertEquals(-100.0, t.moved(900 * ms, 1100 * ms)!!, 1e-6)
    }
}

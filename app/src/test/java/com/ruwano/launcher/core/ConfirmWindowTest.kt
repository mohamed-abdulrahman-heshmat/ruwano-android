package com.ruwano.launcher.core

import com.ruwano.launcher.core.ConfirmWindow.State
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfirmWindowTest {
    private val w = 3_600_000L

    @Test fun waitsThenAsks() {
        assertEquals(State.Waiting, ConfirmWindow.state(nowMs = 99, dueAtMs = 100, confirmedAtMs = 0, windowMs = w))
        assertEquals(State.NeedsConfirm, ConfirmWindow.state(nowMs = 200, dueAtMs = 100, confirmedAtMs = 0, windowMs = w))
    }

    @Test fun yesInsideTheWindowConfirms() {
        assertEquals(State.Confirmed, ConfirmWindow.state(nowMs = 500, dueAtMs = 100, confirmedAtMs = 400, windowMs = w))
    }

    @Test fun aLaterYesDoesNotRescueAMissedWait() {
        val due = 100L
        val laterYes = due + w + 10
        assertEquals(State.Missed, ConfirmWindow.state(nowMs = laterYes + 1, dueAtMs = due, confirmedAtMs = laterYes, windowMs = w))
    }

    @Test fun anOldYesDoesNotConfirmANewWait() {
        // The date was set back: the new wait ends before the old yes.
        assertEquals(State.NeedsConfirm, ConfirmWindow.state(nowMs = 1_000, dueAtMs = 900, confirmedAtMs = 5_000_000, windowMs = w))
    }

    @Test fun aYesFromBeforeTheDateWasSetBackDoesNotConfirmInAdvance() {
        // Yes given at 1_000; the date set back; a new wait ends at 500 and its window holds 1_000, but now is 600.
        assertEquals(State.NeedsConfirm, ConfirmWindow.state(nowMs = 600, dueAtMs = 500, confirmedAtMs = 1_000, windowMs = w))
    }

    @Test fun theWindowIncludesBothOfItsEnds() {
        assertEquals(State.Confirmed, ConfirmWindow.state(nowMs = 100, dueAtMs = 100, confirmedAtMs = 100, windowMs = w))
        assertEquals(State.Confirmed, ConfirmWindow.state(nowMs = 100 + w + 5, dueAtMs = 100, confirmedAtMs = 100 + w, windowMs = w))
    }

    @Test fun withNoYesTheLastMillisecondStillAsksAndTheNextOneIsMissed() {
        assertEquals(State.NeedsConfirm, ConfirmWindow.state(nowMs = 100 + w, dueAtMs = 100, confirmedAtMs = 0, windowMs = w))
        assertEquals(State.Missed, ConfirmWindow.state(nowMs = 101 + w, dueAtMs = 100, confirmedAtMs = 0, windowMs = w))
    }

    @Test fun aYesBeforeTheWaitEndedDoesNotCount() {
        assertEquals(State.NeedsConfirm, ConfirmWindow.state(nowMs = 110, dueAtMs = 100, confirmedAtMs = 99, windowMs = w))
    }
}

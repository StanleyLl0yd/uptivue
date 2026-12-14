package com.sl.uptivue.data.system

import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleProbeTest {
    private val pending = ScheduleProbeState.Pending("expected", 100, 15_100)

    @Test
    fun matchingCallbackKeepsSignedOffsetFromRequestedEarliestTime() {
        assertEquals(ScheduleProbeState.Observed(0), observeScheduleCallback(pending, "expected", 15_100))
        assertEquals(ScheduleProbeState.Observed(900), observeScheduleCallback(pending, "expected", 16_000))
        assertEquals(ScheduleProbeState.Observed(-100), observeScheduleCallback(pending, "expected", 15_000))
    }

    @Test
    fun staleMissingDuplicateAndCancelledCallbacksDoNotCreateObservations() {
        assertEquals(pending, observeScheduleCallback(pending, "old", 20_000))
        assertEquals(pending, observeScheduleCallback(pending, null, 20_000))
        for (state in listOf(
            ScheduleProbeState.Unknown,
            ScheduleProbeState.Unavailable,
            ScheduleProbeState.Cancelled,
            ScheduleProbeState.Observed(0),
        )) {
            assertEquals(state, observeScheduleCallback(state, "expected", 20_000))
        }
    }

    @Test
    fun inconsistentMonotonicTimeIsUnavailable() {
        assertEquals(ScheduleProbeState.Unavailable, observeScheduleCallback(pending, "expected", 99))
    }
}

package com.sl.uptivue.core.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class PeriodicEventScheduleTest {
    private val scope = EventScope(UUID(0, 1), 1, UUID(0, 2), UUID(0, 3))
    private val schedule = PeriodicEventSchedule(scope, 100, 100, 40, 10)

    @Test
    fun anchoredWindowsDoNotDriftOrOverlap() {
        assertEquals(EventWindow(scope, 100, 140, 150), schedule.window(0))
        assertEquals(EventWindow(scope, 200, 240, 250), schedule.window(1))
        assertEquals(EventWindow(scope, 10_100, 10_140, 10_150), schedule.window(100))
        val first = requireNotNull(schedule.window(0))
        val second = requireNotNull(schedule.window(1))
        assertTrue(first.acceptsUntil < second.opensAt)
    }

    @Test
    fun currentOrdinalDoesNotCrossSessionOrStart() {
        assertNull(schedule.currentOrdinal(EvaluationMoment(scope.sessionId, 99)))
        assertNull(schedule.currentOrdinal(EvaluationMoment(UUID(0, 4), 200)))
        assertEquals(0L, schedule.currentOrdinal(EvaluationMoment(scope.sessionId, 100)))
        assertEquals(0L, schedule.currentOrdinal(EvaluationMoment(scope.sessionId, 199)))
        assertEquals(1L, schedule.currentOrdinal(EvaluationMoment(scope.sessionId, 200)))
    }

    @Test
    fun aPointInOneWindowCannotSatisfyAnother() {
        val point = WindowEvidence.MatchingPoint(UUID(0, 4), scope, 140)
        val moment = EvaluationMoment(scope.sessionId, 251)
        val first =
            EventWindowEvaluator.evaluate(
                requireNotNull(schedule.window(0)),
                moment,
                Applicability.Unconditional,
                listOf(point),
            )
        val second =
            EventWindowEvaluator.evaluate(
                requireNotNull(schedule.window(1)),
                moment,
                Applicability.Unconditional,
                listOf(point),
            )
        assertEquals(WindowOutcome.ON_TIME, first.outcome)
        assertEquals(WindowOutcome.UNKNOWN, second.outcome)
    }

    @Test
    fun arithmeticOverflowIsUnavailableRatherThanWrapped() {
        assertNull(schedule.window(Long.MAX_VALUE))
        val edge = PeriodicEventSchedule(scope, Long.MAX_VALUE - 10, 100, 10, 0)
        assertEquals(Long.MAX_VALUE, edge.window(0)?.acceptsUntil)
        assertNull(edge.window(1))
        assertNull(PeriodicEventSchedule(scope, Long.MAX_VALUE - 10, 100, 10, 1).window(0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun inclusiveAdjacentWindowsCannotOverlap() {
        PeriodicEventSchedule(scope, 100, 100, 90, 10)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroPeriodRejected() {
        PeriodicEventSchedule(scope, 100, 0, 0, 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeOrdinalRejected() {
        schedule.window(-1)
    }
}

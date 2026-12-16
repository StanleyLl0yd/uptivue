package com.sl.uptivue.core.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class EventWindowEvaluatorTest {
    private val scope = EventScope(id(1), 1, id(2), id(3))
    private val window = EventWindow(scope, 100, 200, 220)

    private fun id(value: Long) = UUID(0, value)

    private fun point(
        value: Long,
        elapsed: Long,
    ) = WindowEvidence.MatchingPoint(id(value), scope, elapsed)

    private fun span(
        value: Long,
        start: Long,
        end: Long,
        kind: SpanKind = SpanKind.VERIFIED_CONTINUITY,
    ) = WindowEvidence.CoverageSpan(id(value), scope, start, end, kind)

    private fun evaluate(
        vararg evidence: WindowEvidence,
        now: Long = 221,
        applicability: Applicability = Applicability.Unconditional,
        session: UUID = scope.sessionId,
    ) = EventWindowEvaluator.evaluate(window, EvaluationMoment(session, now), applicability, evidence.toList())

    @Test
    fun observedAtOpeningAndDeadlineIsOnTime() {
        for (elapsed in listOf(100L, 200L)) {
            val result = evaluate(point(4, elapsed))
            assertEquals(WindowOutcome.ON_TIME, result.outcome)
            assertEquals(id(4), result.eventEvidenceId)
            assertNull(result.coverageEvidenceId)
        }
    }

    @Test
    fun observationWithinGraceIsLate() {
        for (elapsed in listOf(201L, 220L)) {
            val result = evaluate(point(4, elapsed))
            assertEquals(WindowOutcome.LATE, result.outcome)
            assertEquals(id(4), result.eventEvidenceId)
        }
    }

    @Test
    fun outsideWindowAndFuturePointsCannotSatisfyExpectation() {
        assertEquals(WindowOutcome.PENDING, evaluate(point(4, 201), now = 200).outcome)
        val result = evaluate(point(4, 99), point(5, 221))
        assertEquals(WindowOutcome.UNKNOWN, result.outcome)
        assertEquals(WindowUncertainty.COVERAGE, result.uncertainty)
    }

    @Test
    fun missingEventRequiresClosedWindowAndActualCompleteCoverage() {
        val proof = span(4, 100, 220)
        assertEquals(WindowOutcome.PENDING, evaluate(proof, now = 220).outcome)
        val result = evaluate(proof)
        assertEquals(WindowOutcome.NOT_OBSERVED, result.outcome)
        assertEquals(id(4), result.coverageEvidenceId)
        assertNull(result.eventEvidenceId)
    }

    @Test
    fun partialSpansAndFutureAttestationsDoNotEstablishAbsence() {
        assertEquals(WindowOutcome.UNKNOWN, evaluate(span(4, 100, 219)).outcome)
        assertEquals(WindowOutcome.UNKNOWN, evaluate(span(4, 100, 160), span(5, 160, 220)).outcome)
        assertEquals(WindowOutcome.UNKNOWN, evaluate(span(4, 100, 222)).outcome)
    }

    @Test
    fun explicitGapBlocksAbsenceButNotActualMatchingPoint() {
        val proof = span(4, 100, 220)
        val gap = span(5, 150, 151, SpanKind.GAP)
        assertEquals(WindowOutcome.UNKNOWN, evaluate(proof, gap).outcome)
        assertEquals(WindowOutcome.ON_TIME, evaluate(proof, gap, point(6, 190)).outcome)
    }

    @Test
    fun sourceContractRevisionAndSessionRemainIsolated() {
        val alternatives =
            listOf(
                scope.copy(sourceId = id(7)),
                scope.copy(contractId = id(7)),
                scope.copy(revision = 2),
                scope.copy(sessionId = id(7)),
            )
        for (alternative in alternatives) {
            val result =
                evaluate(point(4, 190).copy(scope = alternative), span(5, 100, 220).copy(scope = alternative))
            assertEquals(WindowOutcome.UNKNOWN, result.outcome)
        }
        val reboot = evaluate(point(4, 190), session = id(7))
        assertEquals(WindowUncertainty.SESSION, reboot.uncertainty)
    }

    @Test
    fun unknownConditionIsNotFalseAndFalseIsNotFailure() {
        val event = point(4, 190)
        val unknown = evaluate(event, applicability = Applicability.Unknown)
        assertEquals(WindowOutcome.UNKNOWN, unknown.outcome)
        assertEquals(WindowUncertainty.APPLICABILITY, unknown.uncertainty)
        val inapplicable = evaluate(event, applicability = Applicability.Confirmed(id(5), false))
        assertEquals(WindowOutcome.NOT_APPLICABLE, inapplicable.outcome)
        assertEquals(id(5), inapplicable.prerequisiteEvidenceId)
        val applicable = evaluate(event, applicability = Applicability.Confirmed(id(5), true))
        assertEquals(WindowOutcome.ON_TIME, applicable.outcome)
        assertEquals(id(5), applicable.prerequisiteEvidenceId)
    }

    @Test
    fun duplicatesAndArrivalOrderDoNotAlterEarliestMatchingPoint() {
        val early = point(4, 190)
        val late = point(5, 210)
        val result = evaluate(late, early, early)
        assertEquals(evaluate(early, late), result)
        assertEquals(id(4), result.eventEvidenceId)
    }

    @Test
    fun conflictingDuplicateDoesNotProduceSuccessOrAbsence() {
        val result = evaluate(point(4, 190), point(4, 210), span(5, 100, 220))
        assertEquals(WindowOutcome.UNKNOWN, result.outcome)
        assertEquals(WindowUncertainty.CONFLICTING_EVIDENCE, result.uncertainty)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidWindowRejected() {
        EventWindow(scope, 100, 99, 220)
    }
}

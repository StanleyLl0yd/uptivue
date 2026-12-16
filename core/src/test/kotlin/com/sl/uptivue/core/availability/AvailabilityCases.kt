package com.sl.uptivue.core.availability

import java.util.UUID

object AvailabilityCases {
    private val contract = AvailabilityContract(UUID(1, 1), 1, 1000)
    private val context = ProbeContext(UUID(2, 1), UUID(3, 1))
    private val fail = ProbeOutcome.Failed(ProbeFailure.CONNECTION)
    private val success = ProbeOutcome.HttpResponse(204)

    private fun probe(
        sequence: Long,
        elapsed: Long,
        outcome: ProbeOutcome = fail,
        scope: ProbeContext = context,
        wall: Long = 10000 + elapsed,
    ) = ProbeEvidence(
        UUID(4, sequence),
        contract.id,
        contract.revision,
        sequence,
        wall,
        elapsed,
        elapsed,
        scope,
        outcome,
    )

    private fun assess(
        evidence: ProbeEvidence,
        previous: AvailabilityAssessment? = null,
        rule: AvailabilityContract = contract,
    ) = (AvailabilityEvaluator.evaluate(rule, previous, evidence) as AssessmentResult.Accepted).assessment

    fun graceUsesObservedFailuresAndMonotonicTime() {
        val first = assess(probe(1, 1000))
        check(first.outcome == ContractOutcome.GRACE_PENDING)
        val early = assess(probe(2, 1999, wall = 500), first)
        check(early.outcome == ContractOutcome.GRACE_PENDING)
        val late = assess(probe(3, 2000, wall = 100), early)
        check(late.outcome == ContractOutcome.CONFIRMED_VIOLATION)
        check(late.anchor?.evidenceId == first.latest.id)
    }

    fun zeroGraceConfirmsDirectObservedFailure() {
        val state = assess(probe(1, 1), rule = contract.copy(graceMillis = 0))
        check(state.outcome == ContractOutcome.CONFIRMED_VIOLATION)
    }

    fun successClearsPendingFailure() {
        val first = assess(probe(1, 1000))
        val ok = assess(probe(2, 2000, success), first)
        check(ok.outcome == ContractOutcome.OBSERVED_SUCCESS && ok.anchor == null)
        check(assess(probe(3, 3000), ok).outcome == ContractOutcome.GRACE_PENDING)
    }

    fun missingCoverageNeverConfirmsFailureOrSuccess() {
        val first = assess(probe(1, 1000))
        for (gap in CoverageGap.entries) {
            val unknown = assess(probe(2, 5000, ProbeOutcome.Unobserved(gap)), first)
            check(unknown.outcome == ContractOutcome.UNKNOWN && unknown.anchor == null)
            check(assess(probe(3, 6000), unknown).outcome == ContractOutcome.GRACE_PENDING)
        }
        val missingPath = context.copy(pathToken = null)
        check(assess(probe(1, 1000, fail, missingPath)).outcome == ContractOutcome.UNKNOWN)
        check(assess(probe(1, 1000, success, missingPath)).outcome == ContractOutcome.UNKNOWN)
    }

    fun rawOutcomesWithScopeGapRemainUnknown() {
        val first = assess(probe(1, 1000))
        for (gap in CoverageGap.entries) {
            for (outcome in listOf(success, fail)) {
                val raw = probe(2, 5000, outcome).copy(scopeGap = gap)
                val unknown = assess(raw, first)
                check(unknown.latest == raw)
                check(unknown.outcome == ContractOutcome.UNKNOWN && unknown.anchor == null)
                check(assess(probe(3, 6000), unknown).outcome == ContractOutcome.GRACE_PENDING)
            }
        }
    }

    fun changedPathOrSessionRestartsGrace() {
        val first = assess(probe(1, 1000))
        for (scope in listOf(
            context.copy(pathToken = UUID(3, 2)),
            context.copy(sessionId = UUID(2, 2)),
        )) {
            val changed = assess(probe(2, 5000, scope = scope), first)
            check(changed.outcome == ContractOutcome.GRACE_PENDING)
            check(changed.anchor?.evidenceId == changed.latest.id)
        }
    }

    fun httpStatusIsAnObservedExpectationNotACausalClaim() {
        for (code in listOf(200, 204, 299)) {
            check(
                assess(probe(1, 0, ProbeOutcome.HttpResponse(code))).outcome ==
                    ContractOutcome.OBSERVED_SUCCESS,
            )
        }
        for (code in listOf(100, 301, 401, 404, 500, 599)) {
            val state = assess(probe(1, 0, ProbeOutcome.HttpResponse(code)))
            check(state.outcome == ContractOutcome.GRACE_PENDING)
            check(state.latest.outcome == ProbeOutcome.HttpResponse(code))
        }
    }

    fun duplicateAndOutOfOrderEvidenceDoNotAdvanceGrace() {
        val first = assess(probe(5, 2000))
        check(
            AvailabilityEvaluator.evaluate(contract, first, first.latest) ==
                AssessmentResult.Ignored(IgnoreReason.DUPLICATE),
        )
        check(
            AvailabilityEvaluator.evaluate(contract, first, probe(4, 5000)) ==
                AssessmentResult.Ignored(IgnoreReason.OUT_OF_ORDER),
        )
        check(
            AvailabilityEvaluator.evaluate(contract, first, probe(6, 1999)) ==
                AssessmentResult.Ignored(IgnoreReason.OUT_OF_ORDER),
        )
    }

    fun recoveryRequiresLaterComparableObservedSuccess() {
        val first = assess(probe(1, 1000))
        val violation = assess(probe(2, 2000), first)
        val ok = assess(probe(3, 3000, success), violation)
        check(AvailabilityEvaluator.verifiesRecovery(contract, violation, ok))
        check(!AvailabilityEvaluator.verifiesRecovery(contract, first, ok))
        val changed = assess(probe(3, 3000, success, context.copy(pathToken = UUID(3, 2))), violation)
        check(!AvailabilityEvaluator.verifiesRecovery(contract, violation, changed))
        val restarted = assess(probe(3, 3000, success, context.copy(sessionId = UUID(2, 2))), violation)
        check(!AvailabilityEvaluator.verifiesRecovery(contract, violation, restarted))
        val unknown = assess(probe(3, 3000, ProbeOutcome.Unobserved(CoverageGap.CANCELLED)), violation)
        check(!AvailabilityEvaluator.verifiesRecovery(contract, violation, unknown))
        val concurrent = assess(probe(3, 3000, success).copy(startedElapsedMillis = 1500), violation)
        check(concurrent.outcome == ContractOutcome.UNKNOWN)
        check(concurrent.limitation == AssessmentLimitation.OVERLAPPING_OBSERVATIONS)
        check(!AvailabilityEvaluator.verifiesRecovery(contract, violation, concurrent))
    }

    fun overlappingFailuresDoNotAdvanceGrace() {
        val first = assess(probe(1, 1000).copy(startedElapsedMillis = 500))
        val overlapping = probe(2, 2500).copy(startedElapsedMillis = 900)
        val unknown = assess(overlapping, first)
        check(unknown.outcome == ContractOutcome.UNKNOWN)
        check(unknown.limitation == AssessmentLimitation.OVERLAPPING_OBSERVATIONS)
        check(unknown.latest == overlapping && unknown.anchor == null)
        val later = assess(probe(3, 3000), unknown)
        check(later.outcome == ContractOutcome.GRACE_PENDING)
        check(later.anchor?.evidenceId == later.latest.id)
        val complete = assess(probe(4, 4000), later)
        check(complete.outcome == ContractOutcome.CONFIRMED_VIOLATION)
    }

    fun foreignRevisionAndInvalidEvidenceRejected() {
        check(
            runCatching { assess(probe(1, 1).copy(contractRevision = 2)) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        check(
            runCatching { assess(probe(1, 1).copy(contractId = UUID(9, 9))) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        check(runCatching { contract.copy(graceMillis = -1) }.exceptionOrNull() is IllegalArgumentException)
        check(runCatching { ProbeOutcome.HttpResponse(600) }.exceptionOrNull() is IllegalArgumentException)
        check(
            runCatching { probe(1, 1).copy(startedElapsedMillis = 2) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        check(runCatching { probe(0, 1) }.exceptionOrNull() is IllegalArgumentException)
    }

    fun runAll() {
        graceUsesObservedFailuresAndMonotonicTime()
        zeroGraceConfirmsDirectObservedFailure()
        successClearsPendingFailure()
        missingCoverageNeverConfirmsFailureOrSuccess()
        rawOutcomesWithScopeGapRemainUnknown()
        changedPathOrSessionRestartsGrace()
        httpStatusIsAnObservedExpectationNotACausalClaim()
        duplicateAndOutOfOrderEvidenceDoNotAdvanceGrace()
        recoveryRequiresLaterComparableObservedSuccess()
        overlappingFailuresDoNotAdvanceGrace()
        foreignRevisionAndInvalidEvidenceRejected()
    }
}

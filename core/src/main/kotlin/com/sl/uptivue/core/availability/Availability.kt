package com.sl.uptivue.core.availability

import java.util.UUID

private const val HTTP_STATUS_MIN = 100
private const val HTTP_STATUS_MAX = 599
private const val HTTP_SUCCESS_MIN = 200
private const val HTTP_SUCCESS_MAX = 299

data class AvailabilityContract(
    val id: UUID,
    val revision: Int,
    val graceMillis: Long,
) {
    init {
        require(revision > 0)
        require(graceMillis >= 0)
    }
}

data class ProbeContext(
    val sessionId: UUID,
    val pathToken: UUID?,
) {
    fun comparableTo(other: ProbeContext): Boolean = pathToken != null && this == other
}

enum class ProbeFailure { DNS, CONNECTION, TLS, TIMEOUT, IO }

enum class CoverageGap { NO_DEFAULT_NETWORK, PATH_CHANGED, CANCELLED, RESTRICTED, UNAVAILABLE }

sealed interface ProbeOutcome {
    data class HttpResponse(
        val statusCode: Int,
    ) : ProbeOutcome {
        init {
            require(statusCode in HTTP_STATUS_MIN..HTTP_STATUS_MAX)
        }
    }

    data class Failed(
        val failure: ProbeFailure,
    ) : ProbeOutcome

    data class Unobserved(
        val gap: CoverageGap,
    ) : ProbeOutcome
}

data class ProbeEvidence(
    val id: UUID,
    val contractId: UUID,
    val contractRevision: Int,
    val sequence: Long,
    val completedWallMillis: Long,
    val startedElapsedMillis: Long,
    val completedElapsedMillis: Long,
    val context: ProbeContext,
    val outcome: ProbeOutcome,
    val scopeGap: CoverageGap? = null,
    val stages: ProbeStages? = null,
) {
    init {
        require(contractRevision > 0)
        require(sequence > 0)
        require(startedElapsedMillis >= 0)
        require(completedElapsedMillis >= startedElapsedMillis)
    }
}

enum class ContractOutcome {
    UNKNOWN,
    OBSERVED_SUCCESS,
    GRACE_PENDING,
    CONFIRMED_VIOLATION,
}

data class FailureAnchor internal constructor(
    val evidenceId: UUID,
    val completedElapsedMillis: Long,
    val context: ProbeContext,
)

enum class AssessmentLimitation { OVERLAPPING_OBSERVATIONS }

data class AvailabilityAssessment internal constructor(
    val latest: ProbeEvidence,
    val outcome: ContractOutcome,
    val anchor: FailureAnchor?,
    val limitation: AssessmentLimitation? = null,
)

enum class IgnoreReason { DUPLICATE, OUT_OF_ORDER }

sealed interface AssessmentResult {
    data class Accepted(
        val assessment: AvailabilityAssessment,
    ) : AssessmentResult

    data class Ignored(
        val reason: IgnoreReason,
    ) : AssessmentResult
}

object AvailabilityEvaluator {
    const val RULE_VERSION = 2

    fun evaluate(
        contract: AvailabilityContract,
        previous: AvailabilityAssessment?,
        current: ProbeEvidence,
    ): AssessmentResult {
        require(matches(contract, current))
        val ignored =
            previous?.let { prior ->
                require(matches(contract, prior.latest))
                ignoreReason(prior.latest, current)
            }
        return if (ignored != null) {
            AssessmentResult.Ignored(ignored)
        } else {
            AssessmentResult.Accepted(assess(contract, previous, current))
        }
    }

    private fun ignoreReason(
        last: ProbeEvidence,
        current: ProbeEvidence,
    ): IgnoreReason? =
        when {
            current.id == last.id -> IgnoreReason.DUPLICATE

            current.sequence <= last.sequence -> IgnoreReason.OUT_OF_ORDER

            sameSession(last, current) &&
                current.completedElapsedMillis < last.completedElapsedMillis -> IgnoreReason.OUT_OF_ORDER

            else -> null
        }

    private fun sameSession(
        first: ProbeEvidence,
        second: ProbeEvidence,
    ): Boolean = first.context.sessionId == second.context.sessionId

    private fun assess(
        contract: AvailabilityContract,
        previous: AvailabilityAssessment?,
        current: ProbeEvidence,
    ): AvailabilityAssessment {
        val last = previous?.latest
        val overlaps =
            last != null && sameSession(last, current) &&
                current.startedElapsedMillis < last.completedElapsedMillis
        return when {
            overlaps -> {
                AvailabilityAssessment(
                    current,
                    ContractOutcome.UNKNOWN,
                    null,
                    AssessmentLimitation.OVERLAPPING_OBSERVATIONS,
                )
            }

            current.scopeGap != null ||
                current.outcome is ProbeOutcome.Unobserved ||
                current.context.pathToken == null -> {
                AvailabilityAssessment(current, ContractOutcome.UNKNOWN, null)
            }

            current.outcome is ProbeOutcome.HttpResponse &&
                current.outcome.statusCode in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX -> {
                AvailabilityAssessment(current, ContractOutcome.OBSERVED_SUCCESS, null)
            }

            else -> {
                assessFailure(contract, previous, current)
            }
        }
    }

    private fun assessFailure(
        contract: AvailabilityContract,
        previous: AvailabilityAssessment?,
        current: ProbeEvidence,
    ): AvailabilityAssessment {
        val anchor =
            previous?.anchor?.takeIf { it.context.comparableTo(current.context) }
                ?: FailureAnchor(current.id, current.completedElapsedMillis, current.context)
        val elapsed = current.completedElapsedMillis - anchor.completedElapsedMillis
        val outcome =
            if (elapsed >= contract.graceMillis) {
                ContractOutcome.CONFIRMED_VIOLATION
            } else {
                ContractOutcome.GRACE_PENDING
            }
        return AvailabilityAssessment(current, outcome, anchor)
    }

    fun verifiesRecovery(
        contract: AvailabilityContract,
        violation: AvailabilityAssessment,
        retest: AvailabilityAssessment,
    ): Boolean =
        matches(contract, violation.latest) &&
            matches(contract, retest.latest) &&
            violation.outcome == ContractOutcome.CONFIRMED_VIOLATION &&
            retest.outcome == ContractOutcome.OBSERVED_SUCCESS &&
            violation.latest.context.comparableTo(retest.latest.context) &&
            retest.latest.id != violation.latest.id &&
            retest.latest.sequence > violation.latest.sequence &&
            retest.latest.startedElapsedMillis >= violation.latest.completedElapsedMillis

    private fun matches(
        contract: AvailabilityContract,
        evidence: ProbeEvidence,
    ): Boolean = evidence.contractId == contract.id && evidence.contractRevision == contract.revision
}

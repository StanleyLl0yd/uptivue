package com.sl.uptivue.core.contract

import java.util.UUID

data class EventScope(
    val contractId: UUID,
    val revision: Int,
    val sourceId: UUID,
    val sessionId: UUID,
) {
    init {
        require(revision > 0)
    }
}

data class EventWindow(
    val scope: EventScope,
    val opensAt: Long,
    val deadlineAt: Long,
    val acceptsUntil: Long,
) {
    init {
        require(opensAt >= 0)
        require(deadlineAt >= opensAt)
        require(acceptsUntil >= deadlineAt)
    }
}

data class EvaluationMoment(
    val sessionId: UUID,
    val elapsedMillis: Long,
) {
    init {
        require(elapsedMillis >= 0)
    }
}

sealed interface Applicability {
    data object Unconditional : Applicability

    data object Unknown : Applicability

    data class Confirmed(
        val evidenceId: UUID,
        val satisfied: Boolean,
    ) : Applicability
}

enum class SpanKind { VERIFIED_CONTINUITY, GAP }

sealed interface WindowEvidence {
    val id: UUID
    val scope: EventScope

    data class MatchingPoint(
        override val id: UUID,
        override val scope: EventScope,
        val elapsedMillis: Long,
    ) : WindowEvidence {
        init {
            require(elapsedMillis >= 0)
        }
    }

    // Only verified collection continuity and complete retained observations may attest coverage.
    data class CoverageSpan(
        override val id: UUID,
        override val scope: EventScope,
        val startsAt: Long,
        val endsAt: Long,
        val kind: SpanKind,
    ) : WindowEvidence {
        init {
            require(startsAt >= 0)
            require(endsAt >= startsAt)
        }
    }
}

enum class WindowOutcome { PENDING, ON_TIME, LATE, NOT_OBSERVED, NOT_APPLICABLE, UNKNOWN }

enum class WindowUncertainty { APPLICABILITY, SESSION, COVERAGE, CONFLICTING_EVIDENCE }

data class WindowAssessment(
    val outcome: WindowOutcome,
    val eventEvidenceId: UUID? = null,
    val coverageEvidenceId: UUID? = null,
    val prerequisiteEvidenceId: UUID? = null,
    val uncertainty: WindowUncertainty? = null,
)

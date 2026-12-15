package com.sl.uptivue.core.contract

object EventWindowEvaluator {
    const val RULE_VERSION = 1

    fun evaluate(
        window: EventWindow,
        moment: EvaluationMoment,
        applicability: Applicability,
        evidence: List<WindowEvidence>,
    ): WindowAssessment {
        val prerequisite = applicability as? Applicability.Confirmed
        val assessment =
            when {
                window.scope.sessionId != moment.sessionId -> unknown(WindowUncertainty.SESSION)
                applicability == Applicability.Unknown -> unknown(WindowUncertainty.APPLICABILITY)
                prerequisite?.satisfied == false -> WindowAssessment(WindowOutcome.NOT_APPLICABLE)
                else -> evaluateApplicable(window, moment.elapsedMillis, evidence)
            }
        return assessment.copy(prerequisiteEvidenceId = prerequisite?.evidenceId)
    }

    private fun evaluateApplicable(
        window: EventWindow,
        now: Long,
        evidence: List<WindowEvidence>,
    ): WindowAssessment {
        val scoped = evidence.filter { it.scope == window.scope }.distinct()
        val conflicts = scoped.map { it.id }.toSet().size != scoped.size
        return if (conflicts) {
            unknown(WindowUncertainty.CONFLICTING_EVIDENCE)
        } else {
            assessUnique(window, now, scoped)
        }
    }

    private fun assessUnique(
        window: EventWindow,
        now: Long,
        evidence: List<WindowEvidence>,
    ): WindowAssessment {
        val first =
            evidence
                .filterIsInstance<WindowEvidence.MatchingPoint>()
                .filter { it.elapsedMillis in window.opensAt..minOf(now, window.acceptsUntil) }
                .minWithOrNull(compareBy<WindowEvidence.MatchingPoint> { it.elapsedMillis }.thenBy { it.id })
        return when {
            first != null -> {
                val outcome =
                    if (first.elapsedMillis <= window.deadlineAt) WindowOutcome.ON_TIME else WindowOutcome.LATE
                WindowAssessment(outcome, eventEvidenceId = first.id)
            }

            now <= window.acceptsUntil -> {
                WindowAssessment(WindowOutcome.PENDING)
            }

            else -> {
                assessAbsence(window, now, evidence.filterIsInstance<WindowEvidence.CoverageSpan>())
            }
        }
    }

    private fun assessAbsence(
        window: EventWindow,
        now: Long,
        spans: List<WindowEvidence.CoverageSpan>,
    ): WindowAssessment {
        val gap =
            spans.any {
                it.kind == SpanKind.GAP && it.startsAt <= window.acceptsUntil && it.endsAt >= window.opensAt
            }
        // Do not join partial spans or bridge an explicitly reported interruption.
        val complete =
            spans
                .filter {
                    it.kind == SpanKind.VERIFIED_CONTINUITY &&
                        it.startsAt <= window.opensAt &&
                        it.endsAt >= window.acceptsUntil &&
                        it.endsAt <= now
                }.minByOrNull { it.id }
        return if (gap || complete == null) {
            unknown(WindowUncertainty.COVERAGE)
        } else {
            WindowAssessment(WindowOutcome.NOT_OBSERVED, coverageEvidenceId = complete.id)
        }
    }

    private fun unknown(reason: WindowUncertainty): WindowAssessment {
        return WindowAssessment(WindowOutcome.UNKNOWN, uncertainty = reason)
    }
}

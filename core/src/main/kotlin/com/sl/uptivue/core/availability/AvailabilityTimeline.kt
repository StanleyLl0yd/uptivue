package com.sl.uptivue.core.availability

import java.util.UUID

data class AvailabilityIncident internal constructor(
    val firstFailureId: UUID,
    val confirmation: AvailabilityAssessment,
    val recovery: ProbeEvidence? = null,
)

data class AvailabilityTimeline internal constructor(
    val latest: AvailabilityAssessment?,
    val incidents: List<AvailabilityIncident>,
    val ignoredObservations: Int,
)

object AvailabilityReplay {
    fun replay(
        contract: AvailabilityContract,
        records: Iterable<ProbeEvidence>,
    ): AvailabilityTimeline {
        val seen = HashSet<UUID>()
        val incidents = IncidentAccumulator(contract)
        var latest: AvailabilityAssessment? = null
        var ignored = 0
        for (record in records) {
            require(record.contractId == contract.id && record.contractRevision == contract.revision)
            if (!seen.add(record.id)) {
                ignored++
                continue
            }
            when (val result = AvailabilityEvaluator.evaluate(contract, latest, record)) {
                is AssessmentResult.Ignored -> {
                    ignored++
                }

                is AssessmentResult.Accepted -> {
                    val assessment = result.assessment
                    latest = assessment
                    incidents.observe(assessment)
                }
            }
        }
        return AvailabilityTimeline(latest, incidents.snapshot(), ignored)
    }
}

private class IncidentAccumulator(
    private val contract: AvailabilityContract,
) {
    private val incidents = mutableListOf<AvailabilityIncident>()
    private val open = mutableMapOf<ProbeContext, Int>()

    fun snapshot(): List<AvailabilityIncident> = incidents.toList()

    fun observe(assessment: AvailabilityAssessment) {
        when (assessment.outcome) {
            ContractOutcome.CONFIRMED_VIOLATION -> confirm(assessment)
            ContractOutcome.OBSERVED_SUCCESS -> recover(assessment)
            ContractOutcome.GRACE_PENDING, ContractOutcome.UNKNOWN -> Unit
        }
    }

    private fun confirm(assessment: AvailabilityAssessment) {
        val context = assessment.latest.context
        if (context !in open) {
            open[context] = incidents.size
            incidents +=
                AvailabilityIncident(
                    requireNotNull(assessment.anchor).evidenceId,
                    assessment,
                )
        }
    }

    private fun recover(assessment: AvailabilityAssessment) {
        val context = assessment.latest.context
        val index = open[context] ?: return
        val incident = incidents[index]
        if (AvailabilityEvaluator.verifiesRecovery(contract, incident.confirmation, assessment)) {
            incidents[index] = incident.copy(recovery = assessment.latest)
            open.remove(context)
        }
    }
}

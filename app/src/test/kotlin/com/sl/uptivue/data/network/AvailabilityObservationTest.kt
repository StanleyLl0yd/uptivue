package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.AssessmentResult
import com.sl.uptivue.core.availability.AvailabilityContract
import com.sl.uptivue.core.availability.AvailabilityEvaluator
import com.sl.uptivue.core.availability.AvailabilityReplay
import com.sl.uptivue.core.availability.ConnectionFamilies
import com.sl.uptivue.core.availability.ContractOutcome
import com.sl.uptivue.core.availability.CoverageGap
import com.sl.uptivue.core.availability.NetworkTransport
import com.sl.uptivue.core.availability.PathCapabilities
import com.sl.uptivue.core.availability.ProbeContext
import com.sl.uptivue.core.availability.ProbeEvidence
import com.sl.uptivue.core.availability.ProbeFailure
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class AvailabilityObservationTest {
    private val rule = AvailabilityContract(UUID(1, 1), 1, 0)
    private val context = ProbeContext(UUID(2, 1), UUID(3, 1))

    private fun evidence(
        outcome: ProbeOutcome,
        gap: CoverageGap? = null,
    ) = ProbeEvidence(UUID(4, 1), rule.id, rule.revision, 9, 123, 100, 110, context, outcome, gap)

    @Test fun allOutcomeKindsRoundTripWithoutEndpointOrPayload() {
        for (outcome in listOf(
            ProbeOutcome.HttpResponse(204),
            ProbeOutcome.HttpResponse(503),
        ) + ProbeFailure.entries.map { ProbeOutcome.Failed(it) } +
            CoverageGap.entries.map { ProbeOutcome.Unobserved(it) }) {
            val expected = evidence(outcome)
            assertEquals(expected, AvailabilityObservationRow.from(expected, null).copy(sequence = 9).evidence())
        }
    }

    @Test fun observedStatusWithPathGapRemainsEvidenceButCannotConfirm() {
        val expected = evidence(ProbeOutcome.HttpResponse(204), CoverageGap.PATH_CHANGED)
        val decoded = AvailabilityObservationRow.from(expected, null).copy(sequence = 9).evidence()
        assertEquals(expected, decoded)
        val assessment = AvailabilityEvaluator.evaluate(rule, null, decoded) as AssessmentResult.Accepted
        assertEquals(ContractOutcome.UNKNOWN, assessment.assessment.outcome)
    }

    @Test fun pathContextRoundTripAndIncompleteContextRemainsUnknown() {
        val capabilities = PathCapabilities(setOf(NetworkTransport.WIFI, NetworkTransport.VPN), true, false, true)
        val row = AvailabilityObservationRow.from(evidence(ProbeOutcome.HttpResponse(200)), capabilities)
        assertEquals(capabilities, row.pathCapabilities())
        val incomplete =
            listOf(
                row.copy(platformInternet = null),
                row.copy(platformValidated = null),
                row.copy(metered = null),
                row.copy(transports = null),
                row.copy(transports = ""),
                row.copy(transports = "WIFI,UNKNOWN_FUTURE_TRANSPORT"),
                row.copy(transports = "WIFI,"),
            )
        for (invalid in incomplete) {
            assertNull(invalid.pathCapabilities())
        }
        assertEquals(capabilities, row.copy(transports = "VPN,WIFI").pathCapabilities())
    }

    @Test fun displayedContextBelongsToAcceptedEvidenceRatherThanNewestStoredRow() {
        val accepted = evidence(ProbeOutcome.HttpResponse(503))
        val older =
            accepted.copy(
                id = UUID(4, 2),
                sequence = 10,
                startedElapsedMillis = 80,
                completedElapsedMillis = 90,
                outcome = ProbeOutcome.HttpResponse(204),
            )
        val wifi = PathCapabilities(setOf(NetworkTransport.WIFI), true, true, false)
        val mobile = PathCapabilities(setOf(NetworkTransport.CELLULAR), true, false, true)
        val rows =
            listOf(
                AvailabilityObservationRow.from(accepted, wifi).copy(sequence = accepted.sequence),
                AvailabilityObservationRow.from(older, mobile).copy(sequence = older.sequence),
            )
        val history = ContractHistory(rows, AvailabilityReplay.replay(rule, rows.map { it.evidence() }))
        assertEquals(1, history.timeline.ignoredObservations)
        assertEquals(ContractOutcome.CONFIRMED_VIOLATION, history.timeline.latest?.outcome)
        assertEquals(rows.first(), history.latestRecord())
        assertEquals(wifi, history.latestRecord()?.pathCapabilities())
        assertNull(history.copy(records = rows.drop(1)).latestRecord())
        assertNull(ContractHistory(emptyList(), AvailabilityReplay.replay(rule, emptyList())).latestRecord())
    }

    @Test fun invalidPersistedDataFailsClosed() {
        val row = AvailabilityObservationRow.from(evidence(ProbeOutcome.HttpResponse(200)), null).copy(sequence = 9)
        for (invalid in listOf(row.copy(outcomeKind = "OTHER"), row.copy(httpStatus = 600), row.copy(detail = "DNS"))) {
            assertTrue(runCatching { invalid.evidence() }.isFailure)
        }
    }

    @Test
    fun familyEvidenceRoundTripsAndOldTraceDoesNotInventFamilies() {
        val absent = StageObservation.NOT_OBSERVED
        val completed = StageObservation.COMPLETION_OBSERVED
        val trace = ProbeStages(absent, completed, completed, completed, ConnectionFamilies(completed, absent, absent))
        val expected = evidence(ProbeOutcome.HttpResponse(204)).copy(stages = trace)
        val row = AvailabilityObservationRow.from(expected, null).copy(sequence = expected.sequence)
        assertEquals(expected, row.evidence())
        val old = expected.copy(stages = trace.copy(connectionFamilies = null))
        assertEquals(old, AvailabilityObservationRow.from(old, null).copy(sequence = old.sequence).evidence())
    }
}

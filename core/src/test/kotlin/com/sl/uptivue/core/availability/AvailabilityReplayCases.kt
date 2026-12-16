package com.sl.uptivue.core.availability

import java.util.UUID

object AvailabilityReplayCases {
    private val rule = AvailabilityContract(UUID(11, 1), 1, 100)
    private val wifi = ProbeContext(UUID(12, 1), UUID(13, 1))
    private val vpn = wifi.copy(pathToken = UUID(13, 2))
    private val failed = ProbeOutcome.Failed(ProbeFailure.CONNECTION)
    private val success = ProbeOutcome.HttpResponse(200)
    private val gap = ProbeOutcome.Unobserved(CoverageGap.PATH_CHANGED)

    private fun probe(
        sequence: Long,
        elapsed: Long,
        result: ProbeOutcome = failed,
        context: ProbeContext = wifi,
    ) = ProbeEvidence(UUID(14, sequence), rule.id, rule.revision, sequence, elapsed, elapsed, elapsed, context, result)

    fun deduplicatesViolationsAndKeepsEvidence() {
        val records = listOf(probe(1, 0), probe(2, 100), probe(3, 200), probe(4, 300, success))
        val timeline = AvailabilityReplay.replay(rule, records)
        check(timeline.incidents.size == 1)
        val incident = timeline.incidents.single()
        check(incident.firstFailureId == records[0].id)
        check(incident.confirmation.latest.id == records[1].id)
        check(incident.recovery?.id == records[3].id)
        check(timeline.latest?.outcome == ContractOutcome.OBSERVED_SUCCESS)
    }

    fun unknownAndDifferentPathDoNotResolveIncident() {
        val records = listOf(probe(1, 0), probe(2, 100), probe(3, 200, gap), probe(4, 300, success, vpn))
        val timeline = AvailabilityReplay.replay(rule, records)
        check(timeline.incidents.single().recovery == null)
        check(timeline.latest?.outcome == ContractOutcome.OBSERVED_SUCCESS)
        val recovered = AvailabilityReplay.replay(rule, records + probe(5, 400, success))
        check(
            recovered.incidents
                .single()
                .recovery
                ?.id == probe(5, 400, success).id,
        )
    }

    fun observedHttpSuccessWithScopeGapCannotCloseIncident() {
        val initial = listOf(probe(1, 0), probe(2, 100))
        val ambiguous = probe(3, 200, success).copy(scopeGap = CoverageGap.PATH_CHANGED)
        val timeline = AvailabilityReplay.replay(rule, initial + ambiguous)
        check(timeline.latest?.outcome == ContractOutcome.UNKNOWN)
        check(timeline.latest?.latest == ambiguous)
        check(timeline.incidents.single().recovery == null)
        val retest = probe(4, 300, success)
        check(
            AvailabilityReplay
                .replay(rule, initial + ambiguous + retest)
                .incidents
                .single()
                .recovery == retest,
        )
    }

    fun independentPathsAndRepeatIncident() {
        val records =
            listOf(
                probe(1, 0),
                probe(2, 100),
                probe(3, 200, context = vpn),
                probe(4, 300, context = vpn),
                probe(5, 400, success),
                probe(6, 500),
                probe(7, 600),
            )
        val timeline = AvailabilityReplay.replay(rule, records)
        check(timeline.incidents.size == 3)
        check(timeline.incidents[0].recovery?.id == records[4].id)
        check(timeline.incidents[1].recovery == null)
        check(timeline.incidents[2].recovery == null)
        check(
            timeline.incidents[1]
                .confirmation.latest.context == vpn,
        )
    }

    fun overlappingSuccessAfterFurtherFailureCannotCloseIncident() {
        val records =
            listOf(
                probe(1, 0),
                probe(2, 100),
                probe(3, 300).copy(startedElapsedMillis = 200),
                probe(4, 400, success).copy(startedElapsedMillis = 250),
            )
        val timeline = AvailabilityReplay.replay(rule, records)
        check(timeline.latest?.outcome == ContractOutcome.UNKNOWN)
        check(timeline.latest?.limitation == AssessmentLimitation.OVERLAPPING_OBSERVATIONS)
        check(timeline.incidents.single().recovery == null)
        val later = probe(5, 500, success)
        check(
            AvailabilityReplay
                .replay(rule, records + later)
                .incidents
                .single()
                .recovery == later,
        )
    }

    fun oldDuplicatesAndOutOfOrderAreIgnored() {
        val first = probe(1, 0)
        val second = probe(2, 50)
        val timeline = AvailabilityReplay.replay(rule, listOf(first, second, first.copy(sequence = 3), probe(4, 40)))
        check(timeline.ignoredObservations == 2)
        check(timeline.incidents.isEmpty())
        check(timeline.latest?.latest?.id == second.id)
    }

    fun pathEpochRequiresObservedCallbackContext() {
        val tracker = PathEpochTracker<Int>(UUID(15, 1))
        val wifiCaps = PathCapabilities(setOf(NetworkTransport.WIFI), true, true, false)
        check(tracker.snapshot(null).status == DefaultPathStatus.NO_DEFAULT_NETWORK)
        check(tracker.snapshot(1).status == DefaultPathStatus.UNKNOWN)
        tracker.available(1)
        tracker.capabilitiesChanged(1, wifiCaps)
        check(tracker.snapshot(1).status == DefaultPathStatus.UNKNOWN)
        tracker.linkChanged(1)
        check(tracker.snapshot(1).status == DefaultPathStatus.UNKNOWN)
        tracker.blockedChanged(1, false)
        val first = tracker.snapshot(1)
        check(first.status == DefaultPathStatus.OBSERVED)
        tracker.capabilitiesChanged(1, wifiCaps)
        check(first.context.comparableTo(tracker.snapshot(1).context))
        tracker.linkChanged(1)
        check(!first.context.comparableTo(tracker.snapshot(1).context))
        check(tracker.snapshot(2).status == DefaultPathStatus.UNKNOWN)
        tracker.available(2)
        tracker.lost(1)
        tracker.capabilitiesChanged(2, wifiCaps.copy(transports = setOf(NetworkTransport.VPN)))
        tracker.linkChanged(2)
        tracker.blockedChanged(2, true)
        check(tracker.snapshot(2).status == DefaultPathStatus.RESTRICTED)
        tracker.blockedChanged(2, false)
        check(tracker.snapshot(2).capabilities?.transports == setOf(NetworkTransport.VPN))
        tracker.lost(2)
        check(tracker.snapshot(2).status == DefaultPathStatus.UNKNOWN)
        check(tracker.snapshot(null).status == DefaultPathStatus.NO_DEFAULT_NETWORK)
    }

    fun runAll() {
        deduplicatesViolationsAndKeepsEvidence()
        unknownAndDifferentPathDoNotResolveIncident()
        observedHttpSuccessWithScopeGapCannotCloseIncident()
        independentPathsAndRepeatIncident()
        overlappingSuccessAfterFurtherFailureCannotCloseIncident()
        oldDuplicatesAndOutOfOrderAreIgnored()
        pathEpochRequiresObservedCallbackContext()
    }
}

package com.sl.uptivue.core.availability

import org.junit.Test

class AvailabilityReplayTest {
    @Test fun deduplication() = AvailabilityReplayCases.deduplicatesViolationsAndKeepsEvidence()

    @Test fun noFalseRecovery() = AvailabilityReplayCases.unknownAndDifferentPathDoNotResolveIncident()

    @Test fun rawSuccessWithGap() = AvailabilityReplayCases.observedHttpSuccessWithScopeGapCannotCloseIncident()

    @Test fun independentPaths() = AvailabilityReplayCases.independentPathsAndRepeatIncident()

    @Test fun ordering() = AvailabilityReplayCases.oldDuplicatesAndOutOfOrderAreIgnored()

    @Test fun pathContext() = AvailabilityReplayCases.pathEpochRequiresObservedCallbackContext()

    @Test fun overlappingSuccessAfterFurtherFailureCannotCloseIncident() =
        AvailabilityReplayCases.overlappingSuccessAfterFurtherFailureCannotCloseIncident()
}

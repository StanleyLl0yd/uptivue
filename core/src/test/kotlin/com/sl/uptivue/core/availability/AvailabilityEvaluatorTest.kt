package com.sl.uptivue.core.availability

import org.junit.Test

class AvailabilityEvaluatorTest {
    @Test fun grace() = AvailabilityCases.graceUsesObservedFailuresAndMonotonicTime()

    @Test fun direct() = AvailabilityCases.zeroGraceConfirmsDirectObservedFailure()

    @Test fun clear() = AvailabilityCases.successClearsPendingFailure()

    @Test fun coverage() = AvailabilityCases.missingCoverageNeverConfirmsFailureOrSuccess()

    @Test fun rawScopeGap() = AvailabilityCases.rawOutcomesWithScopeGapRemainUnknown()

    @Test fun context() = AvailabilityCases.changedPathOrSessionRestartsGrace()

    @Test fun http() = AvailabilityCases.httpStatusIsAnObservedExpectationNotACausalClaim()

    @Test fun ordering() = AvailabilityCases.duplicateAndOutOfOrderEvidenceDoNotAdvanceGrace()

    @Test fun recovery() = AvailabilityCases.recoveryRequiresLaterComparableObservedSuccess()

    @Test fun validation() = AvailabilityCases.foreignRevisionAndInvalidEvidenceRejected()

    @Test fun overlappingFailuresDoNotAdvanceGrace() = AvailabilityCases.overlappingFailuresDoNotAdvanceGrace()
}

package com.sl.uptivue.data

import com.sl.uptivue.core.availability.CoverageGap
import com.sl.uptivue.core.availability.ProbeFailure
import com.sl.uptivue.core.availability.ProbeOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineProjectionTest {
    private val network =
        TimelineRow("NETWORK", 1, "fixture", 10, "HTTP", 204, null, null)

    @Test
    fun networkProjectionUsesTheSameOutcomeValidationAsDetailedHistory() {
        assertEquals(ProbeOutcome.HttpResponse(204), network.networkOutcome())
        assertEquals(
            ProbeOutcome.Failed(ProbeFailure.DNS),
            network.copy(outcome = "FAILURE", numericValue = null, detail = "DNS").networkOutcome(),
        )
        assertEquals(
            ProbeOutcome.Unobserved(CoverageGap.CANCELLED),
            network.copy(outcome = "UNKNOWN", numericValue = null, detail = "CANCELLED").networkOutcome(),
        )
        for (invalid in listOf(
            network.copy(detail = "DNS"),
            network.copy(numericValue = null),
            network.copy(numericValue = Long.MAX_VALUE),
            network.copy(outcome = "FAILURE", detail = "DNS"),
            network.copy(outcome = "UNKNOWN", detail = "CANCELLED"),
            network.copy(outcome = "INVALID"),
        )) {
            assertNull(invalid.networkOutcome())
        }
    }

    @Test
    fun onlyCanonicalEvidenceIdsArePresented() {
        val id = "00000000-0000-0000-0000-000000000001"
        assertEquals(id, network.copy(evidenceId = id).canonicalEvidenceId())
        assertNull(network.copy(evidenceId = "1-1-1-1-1").canonicalEvidenceId())
        assertNull(network.copy(evidenceId = "unexpected metadata").canonicalEvidenceId())
    }

    @Test
    fun notificationOffsetCannotBeNegativeButScheduleOffsetCan() {
        val callback =
            network.copy(kind = "CALLBACK", outcome = CallbackSource.SELECTED_NOTIFICATION_POST.name, numericValue = 5)
        assertEquals(5L, callback.callbackOffset())
        assertNull(callback.copy(numericValue = -5).callbackOffset())
        assertNull(callback.copy(numericValue = null).callbackOffset())
        assertNull(callback.copy(detail = "invalid").callbackOffset())
        assertNull(callback.copy(outcome = "INVALID").callbackOffset())
        assertEquals(
            -5L,
            callback.copy(outcome = CallbackSource.OWN_SCHEDULED_WORK.name, numericValue = -5).callbackOffset(),
        )
    }
}

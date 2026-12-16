package com.sl.uptivue.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class EvidenceTest {
    @Test fun testRecordCannotClaimMonitoringCoverage() {
        val session = UUID.randomUUID()
        val record = EvidenceFactory.storageTest(100, 25, session)
        assertEquals(Source.LOCAL_STORAGE_TEST, record.source)
        assertEquals(Provenance.USER_REQUESTED_TEST, record.provenance)
        assertEquals(Outcome.TEST_RECORDED, record.outcome)
        assertEquals(Coverage.POINT_ONLY, record.coverage)
        assertEquals(session, record.sessionId)
        assertEquals(100L, record.wallTimeMillis)
        assertEquals(25L, record.elapsedRealtimeMillis)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidElapsedTimeRejected() {
        EvidenceFactory.storageTest(100, -1, UUID.randomUUID())
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedCoverageRejected() {
        EvidenceFactory.storageTest(100, 0, UUID.randomUUID()).copy(coverage = Coverage.UNKNOWN)
    }

    @Test fun clockRollbackDoesNotAlterElapsedTimeOrIdentity() {
        val session = UUID.randomUUID()
        val first = EvidenceFactory.storageTest(100, 10, session)
        val second = EvidenceFactory.storageTest(50, 20, session)
        assertNotEquals(first.id, second.id)
        assertTrue(second.elapsedRealtimeMillis > first.elapsedRealtimeMillis)
        assertTrue(second.wallTimeMillis < first.wallTimeMillis)
    }
}

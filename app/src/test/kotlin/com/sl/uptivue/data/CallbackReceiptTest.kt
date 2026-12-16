package com.sl.uptivue.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class CallbackReceiptTest {
    @Test
    fun factoryUsesActualReferenceAndStableProcessSession() {
        val notification = CallbackReceiptFactory.capture(CallbackSource.SELECTED_NOTIFICATION_POST, 200, 10, 10, 20)
        val schedule = CallbackReceiptFactory.capture(CallbackSource.OWN_SCHEDULED_WORK, 100, 20, 35, 30)
        assertEquals(10L, notification.offsetMillis)
        assertEquals(-5L, schedule.offsetMillis)
        assertEquals(notification.sessionId, schedule.sessionId)
        assertNotEquals(notification.evidenceId, schedule.evidenceId)
    }

    @Test
    fun malformedTimingAndIdentifiersAreRejected() {
        val row =
            CallbackReceiptRow(
                evidenceId = UUID.randomUUID().toString(),
                sessionId = UUID.randomUUID().toString(),
                source = CallbackSource.SELECTED_NOTIFICATION_POST.name,
                wallTimeMillis = 1,
                startedElapsedMillis = 10,
                referenceElapsedMillis = 10,
                completedElapsedMillis = 20,
            )
        assertEquals(10L, row.receipt().offsetMillis)
        for (invalid in listOf(
            row.copy(evidenceId = "1-1-1-1-1"),
            row.copy(source = "INVALID"),
            row.copy(referenceElapsedMillis = 11),
            row.copy(completedElapsedMillis = 9),
            row.copy(startedElapsedMillis = -1),
        )) {
            assertTrue(runCatching { invalid.receipt() }.isFailure)
        }
    }
}

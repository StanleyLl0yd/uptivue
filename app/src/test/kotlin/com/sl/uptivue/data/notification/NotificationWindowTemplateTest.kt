package com.sl.uptivue.data.notification

import com.sl.uptivue.core.contract.EventScope
import com.sl.uptivue.core.contract.WindowOutcome
import com.sl.uptivue.core.contract.WindowUncertainty
import com.sl.uptivue.data.CallbackReceipt
import com.sl.uptivue.data.CallbackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class NotificationWindowTemplateTest {
    private val scope = EventScope(UUID(0, 1), 1, UUID(0, 2), UUID(0, 3))
    private val waiting =
        requireNotNull(notificationWindow("com.example.source", 100, NotificationWindowTemplate.QUICK, scope))

    private fun receipt(
        completed: Long,
        session: UUID = scope.sessionId,
    ) = CallbackReceipt(UUID(0, 4), session, CallbackSource.SELECTED_NOTIFICATION_POST, 0, 100, 100, completed)

    @Test
    fun actualReceiptMatchesInclusiveCoreWindowWithExclusiveExpiry() {
        val onTime = assessNotificationReceipt(waiting, receipt(30_099))
        assertEquals(WindowOutcome.ON_TIME, onTime.outcome)
        assertEquals(UUID(0, 4), onTime.eventEvidenceId)
        assertEquals(WindowOutcome.LATE, assessNotificationReceipt(waiting, receipt(30_100)).outcome)
        assertEquals(WindowOutcome.LATE, assessNotificationReceipt(waiting, receipt(45_099)).outcome)
        assertEquals(NotificationCheck.Expired, observeNotificationPost(waiting, waiting.source, 45_100))
        assertEquals(WindowOutcome.UNKNOWN, assessNotificationReceipt(waiting, receipt(45_100)).outcome)
    }

    @Test
    fun crossSessionAndWrongReceiptCannotSatisfyWindow() {
        val restarted = assessNotificationReceipt(waiting, receipt(200, UUID(0, 9)))
        assertEquals(WindowUncertainty.SESSION, restarted.uncertainty)
        val wrongSource = receipt(200).copy(source = CallbackSource.OWN_SCHEDULED_WORK)
        assertEquals(WindowOutcome.UNKNOWN, assessNotificationReceipt(waiting, wrongSource).outcome)
        val wrongStart = receipt(200).copy(startedElapsedMillis = 99, referenceElapsedMillis = 99)
        assertEquals(WindowOutcome.UNKNOWN, assessNotificationReceipt(waiting, wrongStart).outcome)
    }

    @Test
    fun invalidOrOverflowingWindowIsUnavailable() {
        assertNull(notificationWindow("invalid", 0, NotificationWindowTemplate.QUICK, scope))
        assertNull(notificationWindow(waiting.source, Long.MAX_VALUE, NotificationWindowTemplate.QUICK, scope))
    }
}

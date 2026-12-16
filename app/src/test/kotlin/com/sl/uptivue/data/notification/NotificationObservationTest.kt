package com.sl.uptivue.data.notification

import com.sl.uptivue.core.contract.EventScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class NotificationObservationTest {
    private val scope = EventScope(UUID(0, 1), 1, UUID(0, 2), UUID(0, 3))
    private val waiting =
        requireNotNull(notificationWindow("com.example.source", 100, NotificationWindowTemplate.STANDARD, scope))

    @Test
    fun acceptsOnlyBoundedPackageIdentifiers() {
        assertTrue(validNotificationSource("com.example.source"))
        assertTrue(validNotificationSource("com.example_2.Source"))
        val invalidSources =
            listOf("", "single", "com..example", "com.2example", "com.example ", "com." + "a".repeat(252))
        for (invalid in invalidSources) {
            assertFalse(validNotificationSource(invalid))
        }
    }

    @Test
    fun onlyMatchingCallbackInsideWindowIsObserved() {
        assertEquals(waiting, observeNotificationPost(waiting, "com.other.app", 200))
        assertEquals(waiting, observeNotificationPost(waiting, null, 200))
        val observed = NotificationCheck.Observed("com.example.source", 100, NotificationWindowTemplate.STANDARD)
        assertEquals(observed, observeNotificationPost(waiting, "com.example.source", 200))
        assertEquals(observed, observeNotificationPost(observed, "com.example.source", 300))
    }

    @Test
    fun observationRetainsTheOriginalTemplate() {
        val quick =
            requireNotNull(notificationWindow(waiting.source, 100, NotificationWindowTemplate.QUICK, scope))
        val observed = observeNotificationPost(quick, quick.source, 200) as NotificationCheck.Observed
        assertEquals(NotificationWindowTemplate.QUICK, observed.template)
        assertEquals(30_099L, quick.deadlineAt)
        assertEquals(45_100L, quick.expiresAt)
    }

    @Test
    fun expiredInterruptedAndUnknownNeverBecomeObservations() {
        assertEquals(NotificationCheck.Expired, observeNotificationPost(waiting, "com.example.source", 120_100))
        assertEquals(NotificationCheck.Interrupted, observeNotificationPost(waiting, "com.example.source", 99))
        for (state in listOf(NotificationCheck.Idle, NotificationCheck.Expired, NotificationCheck.Interrupted)) {
            assertEquals(state, observeNotificationPost(state, "com.example.source", 200))
        }
    }
}

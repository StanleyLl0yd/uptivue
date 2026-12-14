package com.sl.uptivue.data.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationObservationTest {
    private val waiting = NotificationCheck.Waiting("com.example.source", 100, 120_100)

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
        val observed = NotificationCheck.Observed("com.example.source", 100)
        assertEquals(observed, observeNotificationPost(waiting, "com.example.source", 200))
        assertEquals(observed, observeNotificationPost(observed, "com.example.source", 300))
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

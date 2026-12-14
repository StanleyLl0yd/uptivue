package com.sl.uptivue.core.resource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourceGovernorTest {
    private val clear = ResourceSnapshot(false, false, false, false, false, false)

    @Test
    fun onlyAllKnownClearConditionsAllowRepeatedWork() {
        assertNull(clear.limit())
        assertEquals(ResourceLimit.LOW_BATTERY, clear.copy(lowBattery = true).limit())
        assertEquals(ResourceLimit.POWER_SAVE, clear.copy(powerSave = true).limit())
        assertEquals(ResourceLimit.DEVICE_IDLE, clear.copy(deviceIdle = true).limit())
        assertEquals(ResourceLimit.THERMAL, clear.copy(thermal = true).limit())
        assertEquals(ResourceLimit.BACKGROUND_RESTRICTED, clear.copy(backgroundRestricted = true).limit())
        assertEquals(ResourceLimit.METERED, clear.copy(metered = true).limit())
        for (unknown in listOf(
            clear.copy(lowBattery = null),
            clear.copy(powerSave = null),
            clear.copy(deviceIdle = null),
            clear.copy(thermal = null),
            clear.copy(backgroundRestricted = null),
            clear.copy(metered = null),
        )) {
            assertEquals(ResourceLimit.UNKNOWN, unknown.limit())
        }
        assertEquals(ResourceLimit.THERMAL, clear.copy(thermal = true, metered = null).limit())
    }

    @Test
    fun everyModeEnforcesSpacingAndAttemptCount() {
        for (mode in MonitoringIntensity.entries) {
            val budget = SessionBudget(mode, 100)
            var now = 100L
            repeat(mode.maxChecks) {
                assertTrue(budget.admit(now))
                assertFalse(budget.admit(now))
                now += mode.intervalMillis
            }
            assertEquals(mode.maxChecks, budget.attempts)
            assertEquals(BudgetDecision.EXHAUSTED, budget.decision(now))
        }
    }

    @Test
    fun clockRegressionAndDeadlineFailClosed() {
        val budget = SessionBudget(MonitoringIntensity.ENHANCED, 100)
        assertEquals(BudgetDecision.CLOCK_UNKNOWN, budget.decision(99))
        assertTrue(budget.admit(100))
        assertEquals(BudgetDecision.WAIT, budget.decision(15_099))
        assertTrue(budget.admit(15_100))
        assertEquals(BudgetDecision.CLOCK_UNKNOWN, budget.decision(15_099))
        assertEquals(BudgetDecision.EXHAUSTED, budget.decision(180_100))
        assertEquals(0L, budget.remainingMillis(180_100))
        assertFalse(SessionBudget(MonitoringIntensity.ECO, -1).admit(0))
    }
}

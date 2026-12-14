package com.sl.uptivue.ui

import com.sl.uptivue.data.system.ObservedFlag
import com.sl.uptivue.data.system.PowerObservation
import org.junit.Assert.assertEquals
import org.junit.Test

class PowerComparisonTest {
    private val before =
        PowerObservation(
            100,
            20,
            ObservedFlag.NO,
            ObservedFlag.YES,
            ObservedFlag.UNKNOWN,
            ObservedFlag.NO,
        )

    @Test
    fun onlyKnownDifferencesAreCounted() {
        val after =
            before.copy(
                capturedWallMillis = 50,
                capturedElapsedMillis = 10,
                powerSave = ObservedFlag.YES,
                deviceIdle = ObservedFlag.UNKNOWN,
                backgroundRestricted = ObservedFlag.NO,
            )
        assertEquals(PowerComparison(1, 2), comparePowerSnapshots(before, after))
    }

    @Test
    fun unknownDoesNotBecomeEqualityOrChange() {
        val unknown =
            before.copy(
                powerSave = ObservedFlag.UNKNOWN,
                deviceIdle = ObservedFlag.UNKNOWN,
                backgroundRestricted = ObservedFlag.UNKNOWN,
                powerAllowlisted = ObservedFlag.UNKNOWN,
            )
        assertEquals(PowerComparison(0, 0), comparePowerSnapshots(before, unknown))
    }
}

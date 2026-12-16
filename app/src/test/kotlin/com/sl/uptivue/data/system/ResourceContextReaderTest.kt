package com.sl.uptivue.data.system

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResourceContextReaderTest {
    @Test
    fun batterySnapshotUsesLevelScaleAndChargingStatusTogether() {
        assertEquals(true, lowBatterySnapshot(10, 100, BatteryManager.BATTERY_STATUS_DISCHARGING))
        assertEquals(true, lowBatterySnapshot(15, 100, BatteryManager.BATTERY_STATUS_NOT_CHARGING))
        assertEquals(false, lowBatterySnapshot(16, 100, BatteryManager.BATTERY_STATUS_DISCHARGING))
        assertEquals(true, lowBatterySnapshot(3, 20, BatteryManager.BATTERY_STATUS_DISCHARGING))
        assertEquals(false, lowBatterySnapshot(10, 100, BatteryManager.BATTERY_STATUS_CHARGING))
        assertEquals(false, lowBatterySnapshot(100, 100, BatteryManager.BATTERY_STATUS_FULL))
    }

    @Test
    fun invalidBatterySnapshotRemainsUnknown() {
        assertNull(lowBatterySnapshot(-1, 100, BatteryManager.BATTERY_STATUS_DISCHARGING))
        assertNull(lowBatterySnapshot(101, 100, BatteryManager.BATTERY_STATUS_DISCHARGING))
        assertNull(lowBatterySnapshot(0, 0, BatteryManager.BATTERY_STATUS_DISCHARGING))
        assertNull(lowBatterySnapshot(10, 100, BatteryManager.BATTERY_STATUS_UNKNOWN))
    }
}

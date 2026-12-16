package com.sl.uptivue.data.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import com.sl.uptivue.core.resource.ResourceSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ResourceContextReader
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        suspend fun read(): ResourceSnapshot =
            withContext(Dispatchers.IO) {
                ResourceSnapshot(
                    lowBattery = readCondition(::lowBattery),
                    powerSave = powerCondition { it.isPowerSaveMode },
                    deviceIdle = powerCondition { it.isDeviceIdleMode },
                    thermal = powerCondition(::thermalLimit),
                    backgroundRestricted = readCondition(::backgroundRestricted),
                    metered = readCondition(::metered),
                )
            }

        private fun backgroundRestricted(): Boolean? {
            val manager = context.getSystemService(ActivityManager::class.java)
            return manager?.isBackgroundRestricted
        }

        private fun lowBattery(): Boolean? {
            val battery =
                context.registerReceiver(
                    null,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ) ?: return null
            return lowBatterySnapshot(
                battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
                battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN),
            )
        }

        private fun thermalLimit(power: PowerManager): Boolean? =
            power.currentThermalStatus.let { status ->
                if (status in PowerManager.THERMAL_STATUS_NONE..PowerManager.THERMAL_STATUS_SHUTDOWN) {
                    status >= PowerManager.THERMAL_STATUS_SEVERE
                } else {
                    null
                }
            }

        private fun metered(): Boolean? {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
            val network = manager.activeNetwork
            val capabilities = network?.let(manager::getNetworkCapabilities)
            return if (network != null && capabilities != null && manager.activeNetwork == network) {
                !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            } else {
                null
            }
        }

        private fun powerCondition(read: (PowerManager) -> Boolean?): Boolean? =
            readCondition { context.getSystemService(PowerManager::class.java)?.let(read) }

        private fun readCondition(read: () -> Boolean?): Boolean? =
            try {
                read()
            } catch (_: RuntimeException) {
                null
            }
    }

private const val LOW_BATTERY_PERCENT = 15L
private const val MAX_BATTERY_PERCENT = 100L

internal fun lowBatterySnapshot(
    level: Int,
    scale: Int,
    status: Int,
): Boolean? =
    when {
        scale <= 0 || level !in 0..scale -> {
            null
        }

        status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL -> {
            false
        }

        status == BatteryManager.BATTERY_STATUS_DISCHARGING || status == BatteryManager.BATTERY_STATUS_NOT_CHARGING -> {
            level.toLong() * MAX_BATTERY_PERCENT <= scale.toLong() * LOW_BATTERY_PERCENT
        }

        else -> {
            null
        }
    }

package com.sl.uptivue.data.system

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

enum class ObservedFlag { YES, NO, UNKNOWN }

data class PowerObservation(
    val capturedWallMillis: Long,
    val capturedElapsedMillis: Long,
    val powerSave: ObservedFlag,
    val deviceIdle: ObservedFlag,
    val backgroundRestricted: ObservedFlag,
    val powerAllowlisted: ObservedFlag,
)

internal fun readFlag(read: () -> Boolean?): ObservedFlag =
    try {
        when (read()) {
            true -> ObservedFlag.YES
            false -> ObservedFlag.NO
            null -> ObservedFlag.UNKNOWN
        }
    } catch (_: RuntimeException) {
        ObservedFlag.UNKNOWN
    }

class SystemPowerReader
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        fun read(): PowerObservation {
            val powerSave = powerFlag { it.isPowerSaveMode }
            val idle = powerFlag { it.isDeviceIdleMode }
            val restricted = readFlag { context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted }
            val allowlisted = powerFlag { it.isIgnoringBatteryOptimizations(context.packageName) }
            return PowerObservation(
                System.currentTimeMillis(),
                SystemClock.elapsedRealtime(),
                powerSave,
                idle,
                restricted,
                allowlisted,
            )
        }

        private fun powerFlag(read: (PowerManager) -> Boolean): ObservedFlag =
            readFlag { context.getSystemService(PowerManager::class.java)?.let(read) }
    }

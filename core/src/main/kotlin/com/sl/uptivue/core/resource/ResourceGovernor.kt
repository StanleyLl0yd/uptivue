package com.sl.uptivue.core.resource

enum class MonitoringIntensity(
    val maxChecks: Int,
    val intervalMillis: Long,
) {
    ECO(2, 60_000),
    BALANCED(3, 30_000),
    ENHANCED(4, 15_000),
}

enum class ResourceLimit {
    LOW_BATTERY,
    POWER_SAVE,
    DEVICE_IDLE,
    THERMAL,
    BACKGROUND_RESTRICTED,
    METERED,
    UNKNOWN,
}

data class ResourceSnapshot(
    val lowBattery: Boolean?,
    val powerSave: Boolean?,
    val deviceIdle: Boolean?,
    val thermal: Boolean?,
    val backgroundRestricted: Boolean?,
    val metered: Boolean?,
) {
    fun limit(): ResourceLimit? =
        when {
            thermal == true -> ResourceLimit.THERMAL
            lowBattery == true -> ResourceLimit.LOW_BATTERY
            powerSave == true -> ResourceLimit.POWER_SAVE
            deviceIdle == true -> ResourceLimit.DEVICE_IDLE
            backgroundRestricted == true -> ResourceLimit.BACKGROUND_RESTRICTED
            metered == true -> ResourceLimit.METERED
            hasUnknown() -> ResourceLimit.UNKNOWN
            else -> null
        }

    private fun hasUnknown(): Boolean =
        listOf(lowBattery, powerSave, deviceIdle, thermal, backgroundRestricted, metered).any { it == null }
}

internal const val SESSION_MAX_MILLIS = 180_000L

enum class BudgetDecision { READY, WAIT, EXHAUSTED, CLOCK_UNKNOWN }

class SessionBudget(
    private val intensity: MonitoringIntensity,
    private val startedAt: Long,
) {
    private var lastAttemptAt: Long? = null
    var attempts: Int = 0
        private set

    fun decision(now: Long): BudgetDecision {
        val previous = lastAttemptAt
        return when {
            startedAt < 0 || now < startedAt || (previous != null && now < previous) -> BudgetDecision.CLOCK_UNKNOWN
            attempts >= intensity.maxChecks || now - startedAt >= SESSION_MAX_MILLIS -> BudgetDecision.EXHAUSTED
            previous != null && now - previous < intensity.intervalMillis -> BudgetDecision.WAIT
            else -> BudgetDecision.READY
        }
    }

    fun admit(now: Long): Boolean {
        if (decision(now) != BudgetDecision.READY) return false
        lastAttemptAt = now
        attempts += 1
        return true
    }

    fun remainingMillis(now: Long): Long =
        if (startedAt < 0 || now < startedAt || now - startedAt >= SESSION_MAX_MILLIS) {
            0
        } else {
            SESSION_MAX_MILLIS - (now - startedAt)
        }
}

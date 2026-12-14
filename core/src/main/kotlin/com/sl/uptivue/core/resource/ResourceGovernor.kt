package com.sl.uptivue.core.resource

private const val ECO_CHECKS = 2
private const val BALANCED_CHECKS = 3
private const val ENHANCED_CHECKS = 4
private const val ECO_INTERVAL_MILLIS = 60_000L
private const val BALANCED_INTERVAL_MILLIS = 30_000L
private const val ENHANCED_INTERVAL_MILLIS = 15_000L

enum class MonitoringIntensity(
    val maxChecks: Int,
    val intervalMillis: Long,
) {
    ECO(ECO_CHECKS, ECO_INTERVAL_MILLIS),
    BALANCED(BALANCED_CHECKS, BALANCED_INTERVAL_MILLIS),
    ENHANCED(ENHANCED_CHECKS, ENHANCED_INTERVAL_MILLIS),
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

    private fun hasUnknown(): Boolean {
        val flags = listOf(lowBattery, powerSave, deviceIdle, thermal, backgroundRestricted, metered)
        return flags.any { it == null }
    }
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

package com.sl.uptivue.core.contract

/**
 * Periodic windows in one monotonic session. Inclusive windows must not overlap.
 * A caller selects the ordinal explicitly when evaluating past windows.
 */
data class PeriodicEventSchedule(
    val scope: EventScope,
    val firstOpening: Long,
    val periodMillis: Long,
    val deadlineOffset: Long,
    val graceMillis: Long,
) {
    init {
        require(firstOpening >= 0)
        require(periodMillis > 0)
        require(deadlineOffset in 0 until periodMillis)
        require(graceMillis in 0 until (periodMillis - deadlineOffset))
    }

    fun window(ordinal: Long): EventWindow? {
        require(ordinal >= 0)
        if (ordinal > (Long.MAX_VALUE - firstOpening) / periodMillis) return null
        val opening = firstOpening + ordinal * periodMillis
        val remaining = Long.MAX_VALUE - opening
        return if (deadlineOffset > remaining || graceMillis > remaining - deadlineOffset) {
            null
        } else {
            val deadline = opening + deadlineOffset
            EventWindow(scope, opening, deadline, deadline + graceMillis)
        }
    }

    fun currentOrdinal(moment: EvaluationMoment): Long? =
        if (moment.sessionId != scope.sessionId || moment.elapsedMillis < firstOpening) {
            null
        } else {
            (moment.elapsedMillis - firstOpening) / periodMillis
        }
}

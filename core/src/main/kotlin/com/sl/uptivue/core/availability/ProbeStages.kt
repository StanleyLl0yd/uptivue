package com.sl.uptivue.core.availability

enum class StageObservation {
    NOT_OBSERVED,
    STARTED_ONLY,
    COMPLETION_OBSERVED,
    FAILURE_OBSERVED,
    COMPLETION_AND_FAILURE,
}

data class ProbeStages(
    val dns: StageObservation,
    val connection: StageObservation,
    val tls: StageObservation,
    val http: StageObservation,
)

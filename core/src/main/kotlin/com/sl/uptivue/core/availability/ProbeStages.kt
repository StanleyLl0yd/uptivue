package com.sl.uptivue.core.availability

enum class StageObservation {
    NOT_OBSERVED,
    STARTED_ONLY,
    COMPLETION_OBSERVED,
    FAILURE_OBSERVED,
    COMPLETION_AND_FAILURE,
}

data class ConnectionFamilies(
    val ipv4: StageObservation,
    val ipv6: StageObservation,
    val unclassified: StageObservation,
)

data class ProbeStages(
    val dns: StageObservation,
    val connection: StageObservation,
    val tls: StageObservation,
    val http: StageObservation,
    val connectionFamilies: ConnectionFamilies? = null,
)

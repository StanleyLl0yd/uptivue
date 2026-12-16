package com.sl.uptivue.core.evidence

import java.util.UUID

enum class Source { LOCAL_STORAGE_TEST }

enum class Provenance { USER_REQUESTED_TEST }

enum class Outcome { TEST_RECORDED }

enum class Coverage { POINT_ONLY, UNKNOWN }

data class Evidence(
    val id: UUID,
    val source: Source,
    val provenance: Provenance,
    val wallTimeMillis: Long,
    val elapsedRealtimeMillis: Long,
    val sessionId: UUID,
    val outcome: Outcome,
    val coverage: Coverage,
) {
    init {
        require(elapsedRealtimeMillis >= 0)
        require(source == Source.LOCAL_STORAGE_TEST)
        require(provenance == Provenance.USER_REQUESTED_TEST)
        require(outcome == Outcome.TEST_RECORDED)
        require(coverage == Coverage.POINT_ONLY)
    }
}

object EvidenceFactory {
    fun storageTest(
        wallTimeMillis: Long,
        elapsedRealtimeMillis: Long,
        sessionId: UUID,
    ) = Evidence(
        id = UUID.randomUUID(),
        source = Source.LOCAL_STORAGE_TEST,
        provenance = Provenance.USER_REQUESTED_TEST,
        wallTimeMillis = wallTimeMillis,
        elapsedRealtimeMillis = elapsedRealtimeMillis,
        sessionId = sessionId,
        outcome = Outcome.TEST_RECORDED,
        coverage = Coverage.POINT_ONLY,
    )
}

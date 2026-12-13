package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation

internal object StageTraceCodec {
    private const val VERSION = "1"
    private const val STAGE_COUNT = 4
    private const val FIELD_COUNT = STAGE_COUNT + 1
    private const val MAX_LENGTH = 128
    private const val CONNECTION_INDEX = 1
    private const val TLS_INDEX = 2

    fun encode(stages: ProbeStages): String =
        listOf(VERSION, stages.dns.name, stages.connection.name, stages.tls.name, stages.http.name).joinToString(",")

    fun decode(encoded: String?): ProbeStages? {
        val parts =
            encoded
                ?.takeIf { it.length <= MAX_LENGTH }
                ?.split(',')
                ?.takeIf { it.size == FIELD_COUNT && it.first() == VERSION }
        val values =
            parts
                ?.drop(1)
                ?.mapNotNull { field -> StageObservation.entries.firstOrNull { it.name == field } }
                ?.takeIf { it.size == STAGE_COUNT }
        return values?.let {
            ProbeStages(it.first(), it[CONNECTION_INDEX], it[TLS_INDEX], it.last())
        }
    }
}

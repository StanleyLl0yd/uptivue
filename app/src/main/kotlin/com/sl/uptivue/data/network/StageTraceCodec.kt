package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation

internal object StageTraceCodec {
    private const val VERSION = "1"
    private const val FIELD_COUNT = 5
    private const val MAX_LENGTH = 128

    fun encode(stages: ProbeStages): String =
        listOf(VERSION, stages.dns.name, stages.connection.name, stages.tls.name, stages.http.name).joinToString(",")

    fun decode(encoded: String?): ProbeStages? {
        if (encoded == null || encoded.length > MAX_LENGTH) return null
        val parts = encoded.split(',')
        if (parts.size != FIELD_COUNT || parts.first() != VERSION) return null
        val values =
            parts.drop(1).map { field -> StageObservation.entries.firstOrNull { it.name == field } ?: return null }
        return ProbeStages(values[0], values[1], values[2], values[3])
    }
}

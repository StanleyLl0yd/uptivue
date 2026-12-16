package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.ConnectionFamilies
import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation

internal object StageTraceCodec {
    private const val LEGACY_VERSION = "1"
    private const val VERSION = "2"
    private const val STAGE_COUNT = 4
    private const val FAMILY_COUNT = 3
    private const val FULL_COUNT = STAGE_COUNT + FAMILY_COUNT
    private const val LEGACY_MAX_LENGTH = 128
    private const val MAX_LENGTH = 192
    private const val CONNECTION_INDEX = 1
    private const val TLS_INDEX = 2
    private const val IPV6_INDEX = 1

    fun encode(stages: ProbeStages): String {
        val fields = listOf(stages.dns.name, stages.connection.name, stages.tls.name, stages.http.name)
        val families = stages.connectionFamilies
        val encoded =
            if (families == null) {
                listOf(LEGACY_VERSION) + fields
            } else {
                listOf(VERSION) + fields + listOf(families.ipv4.name, families.ipv6.name, families.unclassified.name)
            }
        return encoded.joinToString(",")
    }

    fun decode(encoded: String?): ProbeStages? =
        encoded
            ?.takeIf { it.length <= MAX_LENGTH }
            ?.takeIf { !it.startsWith("$LEGACY_VERSION,") || it.length <= LEGACY_MAX_LENGTH }
            ?.split(',')
            ?.let(::decodeParts)

    private fun decodeParts(parts: List<String>): ProbeStages? {
        val expected =
            when (parts.firstOrNull()) {
                LEGACY_VERSION -> STAGE_COUNT
                VERSION -> FULL_COUNT
                else -> 0
            }
        val fields = parts.drop(1)
        val values = fields.mapNotNull { field -> StageObservation.entries.firstOrNull { it.name == field } }
        return if (expected == 0 || fields.size != expected || values.size != expected) {
            null
        } else {
            val stages = values.take(STAGE_COUNT)
            val families = values.drop(STAGE_COUNT)
            val connectionFamilies =
                if (families.isEmpty()) {
                    null
                } else {
                    ConnectionFamilies(families.first(), families[IPV6_INDEX], families.last())
                }
            ProbeStages(stages.first(), stages[CONNECTION_INDEX], stages[TLS_INDEX], stages.last(), connectionFamilies)
        }
    }
}

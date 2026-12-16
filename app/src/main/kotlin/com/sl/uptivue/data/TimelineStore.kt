package com.sl.uptivue.data

import androidx.room.Dao
import androidx.room.Query
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.data.network.decodeStoredProbeOutcome
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject

internal const val TIMELINE_VISIBLE_LIMIT = 100
internal const val TIMELINE_SEARCH_LIMIT = 64
private const val TIMELINE_QUERY_LIMIT = TIMELINE_VISIBLE_LIMIT + 1
private const val CALLBACK_UUID_PATTERN =
    "[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]-" +
        "[0-9a-f][0-9a-f][0-9a-f][0-9a-f]-" +
        "[0-9a-f][0-9a-f][0-9a-f][0-9a-f]-" +
        "[0-9a-f][0-9a-f][0-9a-f][0-9a-f]-" +
        "[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]" +
        "[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]"

enum class TimelineFilter { ALL, NETWORK, POWER, CALLBACK, TEST }

data class TimelineRow(
    val kind: String,
    val sequence: Long,
    val evidenceId: String,
    val wallTimeMillis: Long,
    val outcome: String,
    val numericValue: Long?,
    val detail: String?,
    val contextGap: String?,
)

internal fun TimelineRow.canonicalEvidenceId(): String? =
    runCatching { UUID.fromString(evidenceId).toString().takeIf { it == evidenceId } }.getOrNull()

internal fun TimelineRow.networkOutcome(): ProbeOutcome? =
    if (kind != TimelineFilter.NETWORK.name) {
        null
    } else {
        runCatching {
            decodeStoredProbeOutcome(outcome, numericValue?.let { Math.toIntExact(it) }, detail)
        }.getOrNull()
    }

internal fun TimelineRow.callbackOffset(): Long? =
    if (kind != TimelineFilter.CALLBACK.name || detail != null || contextGap != null) {
        null
    } else {
        when (outcome) {
            CallbackSource.SELECTED_NOTIFICATION_POST.name -> numericValue?.takeIf { it >= 0 }
            CallbackSource.OWN_SCHEDULED_WORK.name -> numericValue
            else -> null
        }
    }

data class RetainedSourcePoint(
    val source: String,
    val wallTimeMillis: Long?,
)

// Keep the callback CASE consistent with CallbackReceiptRow.receipt() before deriving an offset.
@Dao
interface TimelineDao {
    @Query(
        """
        SELECT 'NETWORK' AS source, (SELECT completedWallMillis FROM availability_observation
            ORDER BY sequence DESC LIMIT 1) AS wallTimeMillis
        UNION ALL
        SELECT 'POWER', (SELECT wallTimeMillis FROM power_snapshot ORDER BY sequence DESC LIMIT 1)
        UNION ALL
        SELECT 'NOTIFICATION', (SELECT wallTimeMillis FROM callback_receipt
            WHERE source = 'SELECTED_NOTIFICATION_POST' ORDER BY sequence DESC LIMIT 1)
        UNION ALL
        SELECT 'SCHEDULE', (SELECT wallTimeMillis FROM callback_receipt
            WHERE source = 'OWN_SCHEDULED_WORK' ORDER BY sequence DESC LIMIT 1)
        UNION ALL
        SELECT 'TEST', (SELECT wallTimeMillis FROM test_evidence ORDER BY sequence DESC LIMIT 1)
        """,
    )
    fun retainedSourcePoints(): Flow<List<RetainedSourcePoint>>

    @Query(
        """
        SELECT kind, sequence, evidenceId, wallTimeMillis, outcome, numericValue, detail, contextGap
        FROM (
            SELECT 'TEST' AS kind, sequence, evidenceId, wallTimeMillis, outcome,
                CAST(NULL AS INTEGER) AS numericValue, CAST(NULL AS TEXT) AS detail,
                CAST(NULL AS TEXT) AS contextGap
            FROM test_evidence
            UNION ALL
            SELECT 'NETWORK', sequence, evidenceId, completedWallMillis, outcomeKind,
                httpStatus, detail, COALESCE(scopeGap, CASE WHEN pathToken IS NULL THEN 'UNAVAILABLE' END)
            FROM availability_observation
            UNION ALL
            SELECT 'POWER', sequence, evidenceId, wallTimeMillis, 'RETAINED',
                NULL, NULL, NULL
            FROM power_snapshot
            UNION ALL
            SELECT 'CALLBACK', sequence, evidenceId, wallTimeMillis, source,
                CASE
                    WHEN typeof(startedElapsedMillis) = 'integer'
                        AND typeof(referenceElapsedMillis) = 'integer'
                        AND typeof(completedElapsedMillis) = 'integer'
                        AND startedElapsedMillis >= 0
                        AND referenceElapsedMillis >= startedElapsedMillis
                        AND completedElapsedMillis >= startedElapsedMillis
                        AND (source = 'OWN_SCHEDULED_WORK' OR
                            (source = 'SELECTED_NOTIFICATION_POST' AND referenceElapsedMillis = startedElapsedMillis))
                        AND typeof(evidenceId) = 'text' AND length(CAST(evidenceId AS BLOB)) = 36
                        AND evidenceId GLOB '$CALLBACK_UUID_PATTERN'
                        AND typeof(sessionId) = 'text' AND length(CAST(sessionId AS BLOB)) = 36
                        AND sessionId GLOB '$CALLBACK_UUID_PATTERN'
                    THEN completedElapsedMillis - referenceElapsedMillis
                    ELSE NULL
                END, NULL, NULL
            FROM callback_receipt
        )
        WHERE (:filter = 'ALL' OR kind = :filter)
        AND (
            :search = ''
            OR CASE
                WHEN :search GLOB '[1-5][0-9][0-9]' THEN
                    kind = 'NETWORK' AND outcome = 'HTTP' AND numericValue = CAST(:search AS INTEGER)
                ELSE instr(lower(evidenceId), lower(:search)) > 0
                    OR lower(outcome) = lower(:search)
                    OR lower(detail) = lower(:search)
                    OR lower(contextGap) = lower(:search)
            END
        )
        ORDER BY wallTimeMillis DESC, kind, sequence DESC, evidenceId
        LIMIT $TIMELINE_QUERY_LIMIT
        """,
    )
    fun rows(
        filter: String,
        search: String,
    ): Flow<List<TimelineRow>>
}

class TimelineRepository
    @Inject
    constructor(
        private val dao: TimelineDao,
    ) {
        val retainedSourcePoints: Flow<List<RetainedSourcePoint>> = dao.retainedSourcePoints()

        fun rows(
            filter: TimelineFilter,
            search: String = "",
        ): Flow<List<TimelineRow>> {
            require(search.length <= TIMELINE_SEARCH_LIMIT)
            return dao.rows(filter.name, search.trim())
        }
    }

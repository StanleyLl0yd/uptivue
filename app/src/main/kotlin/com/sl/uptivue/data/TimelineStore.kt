package com.sl.uptivue.data

import androidx.room.Dao
import androidx.room.Query
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.data.network.decodeStoredProbeOutcome
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

internal const val TIMELINE_VISIBLE_LIMIT = 100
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

// Keep the callback CASE consistent with CallbackReceiptRow.receipt() before deriving an offset.
@Dao
interface TimelineDao {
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
        WHERE :filter = 'ALL' OR kind = :filter
        ORDER BY wallTimeMillis DESC, kind, sequence DESC, evidenceId
        LIMIT $TIMELINE_QUERY_LIMIT
        """,
    )
    fun rows(filter: String): Flow<List<TimelineRow>>
}

class TimelineRepository
    @Inject
    constructor(
        private val dao: TimelineDao,
    ) {
        fun rows(filter: TimelineFilter): Flow<List<TimelineRow>> = dao.rows(filter.name)
    }

package com.sl.uptivue.data.network

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sl.uptivue.core.availability.AvailabilityContract
import com.sl.uptivue.core.availability.AvailabilityReplay
import com.sl.uptivue.core.availability.AvailabilityTimeline
import com.sl.uptivue.core.availability.CoverageGap
import com.sl.uptivue.core.availability.NetworkTransport
import com.sl.uptivue.core.availability.PathCapabilities
import com.sl.uptivue.core.availability.ProbeContext
import com.sl.uptivue.core.availability.ProbeEvidence
import com.sl.uptivue.core.availability.ProbeFailure
import com.sl.uptivue.core.availability.ProbeOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Entity(tableName = "availability_contract")
data class AvailabilityContractRow(
    @PrimaryKey val id: String,
    val revision: Int,
    val graceMillis: Long,
    val endpointCiphertext: ByteArray,
    val createdWallMillis: Long,
)

@Entity(
    tableName = "availability_observation",
    foreignKeys = [
        ForeignKey(
            entity = AvailabilityContractRow::class,
            parentColumns = ["id"],
            childColumns = ["contractId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["evidenceId"], unique = true), Index(value = ["contractId"])],
)
data class AvailabilityObservationRow(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val evidenceId: String,
    val contractId: String,
    val contractRevision: Int,
    val completedWallMillis: Long,
    val startedElapsedMillis: Long,
    val completedElapsedMillis: Long,
    val sessionId: String,
    val pathToken: String?,
    val outcomeKind: String,
    val httpStatus: Int?,
    val detail: String?,
    val scopeGap: String?,
    val transports: String?,
    val platformInternet: Boolean?,
    val platformValidated: Boolean?,
    val metered: Boolean?,
    val stageTrace: String? = null,
) {
    fun pathCapabilities(): PathCapabilities? {
        if (platformInternet == null || platformValidated == null || metered == null) {
            return null
        }
        val decoded =
            transports?.let { encoded ->
                try {
                    encoded.split(',').map(NetworkTransport::valueOf).toSet()
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        return decoded?.takeIf { it.isNotEmpty() }?.let {
            PathCapabilities(it, platformInternet, platformValidated, metered)
        }
    }

    fun evidence(): ProbeEvidence {
        val outcome = decodeStoredProbeOutcome(outcomeKind, httpStatus, detail)
        return ProbeEvidence(
            UUID.fromString(evidenceId),
            UUID.fromString(contractId),
            contractRevision,
            sequence,
            completedWallMillis,
            startedElapsedMillis,
            completedElapsedMillis,
            ProbeContext(UUID.fromString(sessionId), pathToken?.let(UUID::fromString)),
            outcome,
            scopeGap?.let(CoverageGap::valueOf),
            StageTraceCodec.decode(stageTrace),
        )
    }

    companion object {
        fun from(
            evidence: ProbeEvidence,
            path: PathCapabilities?,
        ): AvailabilityObservationRow {
            val result = evidence.outcome
            return AvailabilityObservationRow(
                evidenceId = evidence.id.toString(),
                contractId = evidence.contractId.toString(),
                contractRevision = evidence.contractRevision,
                completedWallMillis = evidence.completedWallMillis,
                startedElapsedMillis = evidence.startedElapsedMillis,
                completedElapsedMillis = evidence.completedElapsedMillis,
                sessionId = evidence.context.sessionId.toString(),
                pathToken = evidence.context.pathToken?.toString(),
                outcomeKind =
                    when (result) {
                        is ProbeOutcome.HttpResponse -> "HTTP"
                        is ProbeOutcome.Failed -> "FAILURE"
                        is ProbeOutcome.Unobserved -> "UNKNOWN"
                    },
                httpStatus = (result as? ProbeOutcome.HttpResponse)?.statusCode,
                detail =
                    when (result) {
                        is ProbeOutcome.HttpResponse -> null
                        is ProbeOutcome.Failed -> result.failure.name
                        is ProbeOutcome.Unobserved -> result.gap.name
                    },
                scopeGap = evidence.scopeGap?.name,
                transports =
                    path
                        ?.transports
                        ?.map { it.name }
                        ?.sorted()
                        ?.joinToString(","),
                platformInternet = path?.internetCapability,
                platformValidated = path?.validatedByPlatform,
                metered = path?.metered,
                stageTrace = evidence.stages?.let(StageTraceCodec::encode),
            )
        }
    }
}

internal fun decodeStoredProbeOutcome(
    kind: String,
    httpStatus: Int?,
    detail: String?,
): ProbeOutcome {
    require(if (kind == "HTTP") detail == null else httpStatus == null)
    return when (kind) {
        "HTTP" -> ProbeOutcome.HttpResponse(requireNotNull(httpStatus))
        "FAILURE" -> ProbeOutcome.Failed(ProbeFailure.valueOf(requireNotNull(detail)))
        "UNKNOWN" -> ProbeOutcome.Unobserved(CoverageGap.valueOf(requireNotNull(detail)))
        else -> error("Unsupported observation kind")
    }
}

data class AvailabilityHistoryRows(
    val contract: AvailabilityContractRow,
    val observations: List<AvailabilityObservationRow>,
)

enum class AppendResult { RECORDED, FULL, CONTRACT_CHANGED }

@Suppress("TooManyFunctions") // Keep transactional quota and revision guards in one Room DAO.
@Dao
abstract class AvailabilityDao {
    @Query("SELECT * FROM availability_contract ORDER BY createdWallMillis DESC, id")
    abstract suspend fun contracts(): List<AvailabilityContractRow>

    @Query("SELECT * FROM availability_contract WHERE id = :id")
    abstract suspend fun contract(id: String): AvailabilityContractRow?

    @Query("SELECT * FROM availability_observation WHERE contractId = :id ORDER BY sequence")
    abstract suspend fun observations(id: String): List<AvailabilityObservationRow>

    @Transaction
    open suspend fun historyRows(id: String): AvailabilityHistoryRows? {
        val saved = contract(id) ?: return null
        return AvailabilityHistoryRows(saved, observations(id))
    }

    @Query("SELECT COUNT(*) FROM availability_observation")
    abstract suspend fun observationCount(): Int

    @Query("SELECT COUNT(*) FROM availability_contract")
    protected abstract suspend fun contractCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertContract(row: AvailabilityContractRow)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertObservation(row: AvailabilityObservationRow)

    @Transaction
    open suspend fun create(row: AvailabilityContractRow): Boolean {
        if (contractCount() >= MAX_CONTRACTS) return false
        insertContract(row)
        return true
    }

    @Transaction
    open suspend fun append(row: AvailabilityObservationRow): AppendResult {
        val contract = contract(row.contractId)
        return when {
            contract?.revision != row.contractRevision -> {
                AppendResult.CONTRACT_CHANGED
            }

            observationCount() >= MAX_OBSERVATIONS -> {
                AppendResult.FULL
            }

            else -> {
                insertObservation(row)
                AppendResult.RECORDED
            }
        }
    }

    @Query("DELETE FROM availability_contract WHERE id = :id")
    abstract suspend fun deleteContract(id: String)

    @Query("DELETE FROM availability_observation WHERE contractId = :id")
    abstract suspend fun deleteHistory(id: String)

    companion object {
        const val MAX_CONTRACTS = 100
        const val MAX_OBSERVATIONS = 10000
    }
}

private const val AVAILABILITY_SCHEMA_VERSION = 2
private const val STAGE_TRACE_SCHEMA_VERSION = 3

val AVAILABILITY_MIGRATION =
    object : Migration(1, AVAILABILITY_SCHEMA_VERSION) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS availability_contract (id TEXT NOT NULL PRIMARY KEY, " +
                    "revision INTEGER NOT NULL, graceMillis INTEGER NOT NULL, " +
                    "endpointCiphertext BLOB NOT NULL, createdWallMillis INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS availability_observation (sequence INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, " +
                    "evidenceId TEXT NOT NULL, contractId TEXT NOT NULL, contractRevision INTEGER NOT NULL, " +
                    "completedWallMillis INTEGER NOT NULL, startedElapsedMillis INTEGER NOT NULL, " +
                    "completedElapsedMillis INTEGER NOT NULL, sessionId TEXT NOT NULL, pathToken TEXT, " +
                    "outcomeKind TEXT NOT NULL, httpStatus INTEGER, detail TEXT, " +
                    "scopeGap TEXT, transports TEXT, platformInternet INTEGER, platformValidated INTEGER, " +
                    "metered INTEGER, FOREIGN KEY(contractId) REFERENCES availability_contract(id) ON UPDATE " +
                    "NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_availability_observation_evidenceId ON " +
                    "availability_observation (evidenceId)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_availability_observation_contractId ON " +
                    "availability_observation (contractId)",
            )
        }
    }

val STAGE_TRACE_MIGRATION =
    object : Migration(AVAILABILITY_SCHEMA_VERSION, STAGE_TRACE_SCHEMA_VERSION) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE availability_observation ADD COLUMN stageTrace TEXT")
        }
    }

data class SavedAvailabilityContract(
    val rule: AvailabilityContract,
    val endpoint: HttpsEndpoint,
) {
    fun address(): String = endpoint.url.toString()
}

data class StoredContractSummary(
    val id: UUID,
    val graceMillis: Long,
    val address: String?,
) {
    override fun toString(): String = "StoredContractSummary(redacted)"
}

data class ContractHistory(
    val records: List<AvailabilityObservationRow>,
    val timeline: AvailabilityTimeline,
) {
    fun latestRecord(): AvailabilityObservationRow? {
        val latest = timeline.latest?.latest ?: return null
        return records.lastOrNull { row ->
            row.evidenceId == latest.id.toString() && row.sequence == latest.sequence
        }
    }
}

@Singleton
class AvailabilityStore
    @Inject
    constructor(
        private val dao: AvailabilityDao,
        private val cipher: EndpointCipher,
    ) {
        suspend fun contracts(): List<StoredContractSummary> =
            withContext(Dispatchers.IO) {
                dao.contracts().map { row ->
                    val id = UUID.fromString(row.id)
                    val address =
                        try {
                            decrypt(row).address()
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    StoredContractSummary(id, row.graceMillis, address)
                }
            }

        suspend fun create(
            endpoint: HttpsEndpoint,
            graceMillis: Long,
        ): UUID? =
            withContext(Dispatchers.IO) {
                require(graceMillis >= 0)
                val id = UUID.randomUUID()
                val row =
                    AvailabilityContractRow(
                        id.toString(),
                        1,
                        graceMillis,
                        cipher.encrypt(id, endpoint.url.toString()),
                        System.currentTimeMillis(),
                    )
                if (dao.create(row)) id else null
            }

        suspend fun load(id: UUID): SavedAvailabilityContract? =
            withContext(Dispatchers.IO) {
                dao.contract(id.toString())?.let(::decrypt)
            }

        suspend fun history(id: UUID): ContractHistory? =
            withContext(Dispatchers.IO) {
                val snapshot = dao.historyRows(id.toString()) ?: return@withContext null
                val row = snapshot.contract
                val records = snapshot.observations
                val rule = AvailabilityContract(id, row.revision, row.graceMillis)
                ContractHistory(records, AvailabilityReplay.replay(rule, records.map { it.evidence() }))
            }

        suspend fun canRecord(): Boolean = dao.observationCount() < AvailabilityDao.MAX_OBSERVATIONS

        suspend fun record(
            evidence: ProbeEvidence,
            capabilities: PathCapabilities?,
        ): AppendResult = dao.append(AvailabilityObservationRow.from(evidence, capabilities))

        suspend fun delete(id: UUID) = dao.deleteContract(id.toString())

        suspend fun clearHistory(id: UUID) = dao.deleteHistory(id.toString())

        private fun decrypt(row: AvailabilityContractRow): SavedAvailabilityContract {
            val id = UUID.fromString(row.id)
            val endpoint = requireNotNull(HttpsEndpoint.parse(cipher.decrypt(id, row.endpointCiphertext)))
            return SavedAvailabilityContract(AvailabilityContract(id, row.revision, row.graceMillis), endpoint)
        }
    }

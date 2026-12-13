package com.sl.uptivue

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sl.uptivue.core.availability.ContractOutcome
import com.sl.uptivue.core.availability.ProbeContext
import com.sl.uptivue.core.availability.ProbeEvidence
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation
import com.sl.uptivue.data.EvidenceDatabase
import com.sl.uptivue.data.network.AVAILABILITY_MIGRATION
import com.sl.uptivue.data.network.STAGE_TRACE_MIGRATION
import com.sl.uptivue.data.network.AppendResult
import com.sl.uptivue.data.network.AvailabilityStore
import com.sl.uptivue.data.network.EndpointCipher
import com.sl.uptivue.data.network.HttpsEndpoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AvailabilityStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun migratedV1RetainsTestEvidenceAndSupportsDurableContractHistory() =
        runBlocking {
            val name = "migration-fixture-${UUID.randomUUID()}.db"
            val firstTestId = UUID.randomUUID().toString()
            try {
                seedVersionOne(name, firstTestId)
                val keyCipher = EndpointCipher()
                var savedId: UUID? = null
                val endpoint = "https://example.test/fixture"
                withDatabase(name) { database ->
                    assertEquals(
                        firstTestId,
                        database
                            .tests()
                            .history()
                            .first()
                            .single()
                            .evidenceId,
                    )
                    val store = AvailabilityStore(database.availability(), keyCipher)
                    val id = requireNotNull(store.create(requireNotNull(HttpsEndpoint.parse(endpoint)), 0))
                    savedId = id
                    val row = requireNotNull(database.availability().contract(id.toString()))
                    assertFalse(String(row.endpointCiphertext, Charsets.ISO_8859_1).contains(endpoint))
                    assertEquals(endpoint, store.load(id)?.address())
                    assertRecordedRecovery(store, database, id)
                }
                withDatabase(name) { database ->
                    val id = requireNotNull(savedId)
                    val store = AvailabilityStore(database.availability(), EndpointCipher())
                    assertEquals(endpoint, store.load(id)?.address())
                    val records = requireNotNull(store.history(id)).records
                    assertEquals(2, records.size)
                    assertNull(records.first().evidence().stages)
                    assertEquals(StageObservation.COMPLETION_OBSERVED, records.last().evidence().stages?.tls)
                    assertHistoryDeletion(store, database, id)
                    assertEquals(
                        firstTestId,
                        database
                            .tests()
                            .history()
                            .first()
                            .single()
                            .evidenceId,
                    )
                }
            } finally {
                context.deleteDatabase(name)
            }
            Unit
        }

    private suspend fun assertRecordedRecovery(
        store: AvailabilityStore,
        database: EvidenceDatabase,
        id: UUID,
    ) {
        val path = ProbeContext(UUID.randomUUID(), UUID.randomUUID())
        val failed =
            ProbeEvidence(
                UUID.randomUUID(),
                id,
                1,
                1,
                200,
                20,
                30,
                path,
                ProbeOutcome.HttpResponse(503),
            )
        val recovered =
            failed.copy(
                id = UUID.randomUUID(),
                completedWallMillis = 300,
                startedElapsedMillis = 40,
                completedElapsedMillis = 50,
                outcome = ProbeOutcome.HttpResponse(204),
                stages =
                    ProbeStages(
                        StageObservation.NOT_OBSERVED,
                        StageObservation.COMPLETION_OBSERVED,
                        StageObservation.COMPLETION_OBSERVED,
                        StageObservation.COMPLETION_OBSERVED,
                    ),
            )
        assertEquals(AppendResult.RECORDED, store.record(failed, null))
        assertEquals(AppendResult.RECORDED, store.record(recovered, null))
        assertAppendGuards(store, failed)
        val snapshot = requireNotNull(database.availability().historyRows(id.toString()))
        assertEquals(id.toString(), snapshot.contract.id)
        assertEquals(
            listOf(failed.id.toString(), recovered.id.toString()),
            snapshot.observations.map { it.evidenceId },
        )
        assertNull(snapshot.observations.first().evidence().stages)
        assertEquals(recovered.stages, snapshot.observations.last().evidence().stages)
        val timeline = requireNotNull(store.history(id)).timeline
        assertEquals(ContractOutcome.OBSERVED_SUCCESS, timeline.latest?.outcome)
        assertEquals(
            recovered.id,
            timeline.incidents
                .single()
                .recovery
                ?.id,
        )
    }

    private suspend fun assertHistoryDeletion(
        store: AvailabilityStore,
        database: EvidenceDatabase,
        id: UUID,
    ) {
        store.clearHistory(id)
        assertTrue(requireNotNull(store.history(id)).timeline.incidents.isEmpty())
        assertNotNull(store.load(id))
        val path = ProbeContext(UUID.randomUUID(), UUID.randomUUID())
        assertEquals(
            AppendResult.RECORDED,
            store.record(
                ProbeEvidence(UUID.randomUUID(), id, 1, 1, 400, 60, 70, path, ProbeOutcome.HttpResponse(200)),
                null,
            ),
        )
        store.delete(id)
        assertNull(store.load(id))
        assertEquals(
            AppendResult.CONTRACT_CHANGED,
            store.record(
                ProbeEvidence(UUID.randomUUID(), id, 1, 1, 500, 80, 90, path, ProbeOutcome.HttpResponse(200)),
                null,
            ),
        )
        assertNull(database.availability().historyRows(id.toString()))
        assertTrue(database.availability().observations(id.toString()).isEmpty())
    }

    private fun seedVersionOne(
        name: String,
        firstTestId: String,
    ) {
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS test_evidence (sequence INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, evidenceId TEXT NOT NULL, source TEXT NOT NULL, " +
                    "provenance TEXT NOT NULL, wallTimeMillis INTEGER NOT NULL, " +
                    "elapsedRealtimeMillis INTEGER NOT NULL, sessionId TEXT NOT NULL, outcome TEXT " +
                    "NOT NULL, coverage TEXT NOT NULL)",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_test_evidence_evidenceId ON test_evidence (evidenceId)")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                    "VALUES(42, 'ed4edcd4e557fe29260a02014eb405bd')",
            )
            db.execSQL(
                "INSERT INTO test_evidence (evidenceId,source,provenance,wallTimeMillis," +
                    "elapsedRealtimeMillis,sessionId,outcome,coverage) VALUES (?,?,?,?,?,?,?,?)",
                arrayOf<Any>(
                    firstTestId,
                    "LOCAL_STORAGE_TEST",
                    "USER_REQUESTED_TEST",
                    100L,
                    10L,
                    UUID.randomUUID().toString(),
                    "TEST_RECORDED",
                    "POINT_ONLY",
                ),
            )
            db.version = 1
        }
    }

    private suspend fun assertAppendGuards(
        store: AvailabilityStore,
        evidence: ProbeEvidence,
    ) {
        val stale = evidence.copy(id = UUID.randomUUID(), contractRevision = evidence.contractRevision + 1)
        assertEquals(AppendResult.CONTRACT_CHANGED, store.record(stale, null))
        assertTrue(runCatching { store.record(evidence, null) }.isFailure)
    }

    private suspend fun withDatabase(
        name: String,
        action: suspend (EvidenceDatabase) -> Unit,
    ) {
        val database =
            Room
                .databaseBuilder(context, EvidenceDatabase::class.java, name)
                .addMigrations(AVAILABILITY_MIGRATION, STAGE_TRACE_MIGRATION)
                .build()
        try {
            action(database)
        } finally {
            database.close()
        }
    }

    @Test fun keystoreCipherBindsIdentityAndRejectsTampering() {
        val id = UUID.randomUUID()
        val address = "https://example.test/fixture"
        val cipher = EndpointCipher()
        val first = cipher.encrypt(id, address)
        val second = cipher.encrypt(id, address)
        assertFalse(first.contentEquals(second))
        assertEquals(address, EndpointCipher().decrypt(id, first))
        assertTrue(runCatching { cipher.decrypt(UUID.randomUUID(), first) }.isFailure)
        val tampered = first.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        assertTrue(runCatching { cipher.decrypt(id, tampered) }.isFailure)
        assertTrue(runCatching { cipher.decrypt(id, byteArrayOf(1)) }.isFailure)
    }
}

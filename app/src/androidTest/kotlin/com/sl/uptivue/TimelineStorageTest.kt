package com.sl.uptivue

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sl.uptivue.core.availability.ProbeContext
import com.sl.uptivue.core.availability.ProbeEvidence
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.data.CallbackReceiptRow
import com.sl.uptivue.data.EvidenceDatabase
import com.sl.uptivue.data.ReceiptSave
import com.sl.uptivue.data.TestEvidenceRow
import com.sl.uptivue.data.network.AppendResult
import com.sl.uptivue.data.network.AvailabilityContractRow
import com.sl.uptivue.data.network.AvailabilityObservationRow
import com.sl.uptivue.data.system.PowerSnapshotRow
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TimelineStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun id() = UUID.randomUUID().toString()

    private fun callback(wallTime: Long) =
        CallbackReceiptRow(
            evidenceId = id(),
            sessionId = id(),
            source = "OWN_SCHEDULED_WORK",
            wallTimeMillis = wallTime,
            startedElapsedMillis = 10,
            referenceElapsedMillis = 20,
            completedElapsedMillis = 25,
        )

    private suspend fun seedNetwork(database: EvidenceDatabase): String {
        val contractId = UUID.randomUUID()
        val dao = database.availability()
        assertTrue(
            dao.create(
                AvailabilityContractRow(contractId.toString(), 1, 0, byteArrayOf(1), 0),
            ),
        )
        val observation =
            ProbeEvidence(
                UUID.randomUUID(),
                contractId,
                1,
                1,
                300,
                1,
                2,
                ProbeContext(UUID.randomUUID(), null),
                ProbeOutcome.HttpResponse(503),
            )
        assertEquals(AppendResult.RECORDED, dao.append(AvailabilityObservationRow.from(observation, null)))
        return contractId.toString()
    }

    private suspend fun seedPoints(database: EvidenceDatabase) {
        assertTrue(
            database.tests().record(
                TestEvidenceRow(
                    evidenceId = id(),
                    source = "LOCAL_STORAGE_TEST",
                    provenance = "USER_REQUESTED_TEST",
                    wallTimeMillis = 100,
                    elapsedRealtimeMillis = 10,
                    sessionId = id(),
                    outcome = "TEST_RECORDED",
                    coverage = "POINT_ONLY",
                ),
            ),
        )
        assertTrue(
            database.powerSnapshots().record(
                PowerSnapshotRow(
                    evidenceId = id(),
                    sessionId = id(),
                    wallTimeMillis = 200,
                    elapsedRealtimeMillis = 10,
                    powerSave = "NO",
                    deviceIdle = "UNKNOWN",
                    backgroundRestricted = "YES",
                    powerAllowlisted = "NO",
                ),
            ),
        )
    }

    @Test
    fun combinesRetainedSourcesAndReflectsDeletion() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                seedPoints(database)
                val contractId = seedNetwork(database)
                assertEquals(ReceiptSave.SAVED, database.callbackReceipts().record(callback(400)))
                val timeline = database.timeline()
                val all = timeline.rows("ALL", "").first()
                assertEquals(listOf("CALLBACK", "NETWORK", "POWER", "TEST"), all.map { it.kind })
                assertEquals(listOf(400L, 300L, 200L, 100L), all.map { it.wallTimeMillis })
                assertEquals(5L, all[0].numericValue)
                assertEquals(503L, all[1].numericValue)
                assertEquals("UNAVAILABLE", all[1].contextGap)
                assertNull(all[2].numericValue)
                for (kind in all.map { it.kind }) {
                    assertEquals(all.filter { it.kind == kind }, timeline.rows(kind, "").first())
                }
                database.callbackReceipts().deleteHistory()
                database.availability().deleteContract(contractId)
                assertEquals(listOf("POWER", "TEST"), timeline.rows("ALL", "").first().map { it.kind })
                database.powerSnapshots().deleteHistory()
                database.tests().deleteTests()
                assertTrue(timeline.rows("ALL", "").first().isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun activeProjectionInvalidatesAfterAppendAndDelete() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val updates = Channel<List<String>>(Channel.CONFLATED)
                val collector =
                    launch {
                        database.timeline().rows("CALLBACK", "").collect { rows ->
                            updates.send(rows.map { it.evidenceId })
                        }
                    }
                try {
                    assertTrue(withTimeout(5_000) { updates.receive() }.isEmpty())
                    val receipt = callback(100)
                    assertEquals(ReceiptSave.SAVED, database.callbackReceipts().record(receipt))
                    assertEquals(listOf(receipt.evidenceId), withTimeout(5_000) { updates.receive() })
                    database.callbackReceipts().deleteHistory()
                    assertTrue(withTimeout(5_000) { updates.receive() }.isEmpty())
                } finally {
                    collector.cancelAndJoin()
                    updates.cancel()
                }
            } finally {
                database.close()
            }
        }

    @Test
    fun literalSearchAppliesBeforeDisplayLimitAndRespectsSource() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                seedPoints(database)
                seedNetwork(database)
                val dao = database.callbackReceipts()
                val oldest = callback(100)
                assertEquals(ReceiptSave.SAVED, dao.record(oldest))
                repeat(101) { assertEquals(ReceiptSave.SAVED, dao.record(callback(200))) }
                val timeline = database.timeline()
                assertTrue(timeline.rows("CALLBACK", "").first().none { it.evidenceId == oldest.evidenceId })
                assertEquals(
                    listOf(oldest.evidenceId),
                    timeline.rows("ALL", oldest.evidenceId.uppercase()).first().map { it.evidenceId },
                )
                assertEquals(503L, timeline.rows("ALL", "503").first().single().numericValue)
                assertTrue(timeline.rows("CALLBACK", "503").first().isEmpty())
                assertEquals("NETWORK", timeline.rows("ALL", "unavailable").first().single().kind)
                assertEquals(101, timeline.rows("CALLBACK", "own_scheduled_work").first().size)
                assertTrue(timeline.rows("ALL", "%").first().isEmpty())
                assertTrue(timeline.rows("ALL", "_").first().isEmpty())
                dao.deleteHistory()
                assertTrue(timeline.rows("ALL", oldest.evidenceId).first().isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun lastRetainedSourcePointsRespectInsertionOrderAndDeletion() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val timeline = database.timeline()
                assertEquals(5, timeline.retainedSourcePoints().first().size)
                assertTrue(timeline.retainedSourcePoints().first().all { it.wallTimeMillis == null })
                seedPoints(database)
                val contract = seedNetwork(database)
                val callbacks = database.callbackReceipts()
                assertEquals(ReceiptSave.SAVED, callbacks.record(callback(400)))
                assertEquals(ReceiptSave.SAVED, callbacks.record(callback(350)))
                val notification =
                    callback(450).copy(
                        source = "SELECTED_NOTIFICATION_POST",
                        referenceElapsedMillis = 10,
                    )
                assertEquals(ReceiptSave.SAVED, callbacks.record(notification))
                val points = timeline.retainedSourcePoints().first().associate { it.source to it.wallTimeMillis }
                assertEquals(
                    mapOf(
                        "NETWORK" to 300L,
                        "POWER" to 200L,
                        "NOTIFICATION" to 450L,
                        "SCHEDULE" to 350L,
                        "TEST" to 100L,
                    ),
                    points,
                )
                callbacks.deleteHistory()
                database.availability().deleteContract(contract)
                val remaining = timeline.retainedSourcePoints().first().associate { it.source to it.wallTimeMillis }
                assertNull(remaining["NETWORK"])
                assertNull(remaining["NOTIFICATION"])
                assertNull(remaining["SCHEDULE"])
                assertEquals(200L, remaining["POWER"])
                assertEquals(100L, remaining["TEST"])
            } finally {
                database.close()
            }
        }

    @Test
    fun invalidRetainedCallbacksRemainVisibleWithoutOffsets() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.callbackReceipts()
                val notification =
                    callback(100).copy(
                        source = "SELECTED_NOTIFICATION_POST",
                        referenceElapsedMillis = 10,
                        completedElapsedMillis = 15,
                    )
                val early = callback(200).copy(completedElapsedMillis = 15)
                assertEquals(ReceiptSave.SAVED, dao.record(notification))
                assertEquals(ReceiptSave.SAVED, dao.record(early))
                val invalid =
                    listOf(
                        callback(300).copy(source = "SELECTED_NOTIFICATION_POST"),
                        callback(301).copy(startedElapsedMillis = -1),
                        callback(302).copy(referenceElapsedMillis = 9),
                        callback(303).copy(completedElapsedMillis = 9),
                        callback(304).copy(source = "INVALID"),
                        callback(305).copy(evidenceId = "1-1-1-1-1"),
                        callback(306).copy(sessionId = "1-1-1-1-1"),
                    )
                for (row in invalid) {
                    assertTrue(runCatching { dao.record(row) }.isFailure)
                    database.openHelper.writableDatabase.execSQL(
                        "INSERT INTO callback_receipt (evidenceId, sessionId, source, wallTimeMillis, " +
                            "startedElapsedMillis, referenceElapsedMillis, completedElapsedMillis) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?)",
                        arrayOf<Any>(
                            row.evidenceId,
                            row.sessionId,
                            row.source,
                            row.wallTimeMillis,
                            row.startedElapsedMillis,
                            row.referenceElapsedMillis,
                            row.completedElapsedMillis,
                        ),
                    )
                }
                val rows = database.timeline().rows("CALLBACK", "").first()
                assertEquals(invalid.size + 2, rows.size)
                val byId = rows.associateBy { it.evidenceId }
                assertEquals(5L, byId.getValue(notification.evidenceId).numericValue)
                assertEquals(-5L, byId.getValue(early.evidenceId).numericValue)
                for (row in invalid) {
                    assertNull(byId.getValue(row.evidenceId).numericValue)
                }
                assertEquals(rows, database.timeline().rows("ALL", "").first())
            } finally {
                database.close()
            }
        }

    @Test
    fun displayBoundDoesNotDeleteOrReplaceRecords() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.callbackReceipts()
                repeat(102) { assertEquals(ReceiptSave.SAVED, dao.record(callback(200))) }
                val rows = database.timeline().rows("CALLBACK", "").first()
                assertEquals(101, rows.size)
                assertEquals((102L downTo 2L).toList(), rows.map { it.sequence })
                assertEquals(102, dao.history().size)
            } finally {
                database.close()
            }
        }
}

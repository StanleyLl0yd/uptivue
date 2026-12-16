package com.sl.uptivue

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sl.uptivue.data.CALLBACK_RECEIPT_MIGRATION
import com.sl.uptivue.data.CallbackReceiptRow
import com.sl.uptivue.data.EvidenceDatabase
import com.sl.uptivue.data.ReceiptSave
import com.sl.uptivue.data.system.PowerSnapshotRow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CallbackReceiptStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun row() =
        CallbackReceiptRow(
            evidenceId = UUID.randomUUID().toString(),
            sessionId = UUID.randomUUID().toString(),
            source = "OWN_SCHEDULED_WORK",
            wallTimeMillis = 100,
            startedElapsedMillis = 20,
            referenceElapsedMillis = 35,
            completedElapsedMillis = 30,
        )

    @Test
    fun boundedAppendAndIdempotentSave() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.callbackReceipts()
                val original = row()
                assertEquals(ReceiptSave.SAVED, dao.record(original))
                assertEquals(ReceiptSave.ALREADY_SAVED, dao.record(original))
                val results = coroutineScope { List(205) { async { dao.record(row()) } }.awaitAll() }
                assertEquals(199, results.count { it == ReceiptSave.SAVED })
                assertEquals(6, results.count { it == ReceiptSave.FULL })
                assertEquals(200, dao.history().size)
                assertEquals(ReceiptSave.ALREADY_SAVED, dao.record(original))
            } finally {
                database.close()
            }
        }

    @Test
    fun conflictAndInvalidRowsCannotAlterHistory() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.callbackReceipts()
                val original = row()
                assertEquals(ReceiptSave.SAVED, dao.record(original))
                val retained = dao.history()
                assertTrue(runCatching { dao.record(original.copy(wallTimeMillis = 101)) }.isFailure)
                assertTrue(runCatching { dao.record(row().copy(completedElapsedMillis = 19)) }.isFailure)
                assertEquals(retained, dao.history())
            } finally {
                database.close()
            }
        }

    @Test
    fun directV4MigrationRetainsPowerEvidence() =
        runBlocking {
            val name = "callback-v4-fixture-${UUID.randomUUID()}.db"
            val power =
                PowerSnapshotRow(
                    evidenceId = UUID.randomUUID().toString(),
                    sessionId = UUID.randomUUID().toString(),
                    wallTimeMillis = 2,
                    elapsedRealtimeMillis = 2,
                    powerSave = "YES",
                    deviceIdle = "NO",
                    backgroundRestricted = "UNKNOWN",
                    powerAllowlisted = "NO",
                )
            try {
                val seed = Room.databaseBuilder(context, EvidenceDatabase::class.java, name).build()
                try {
                    assertTrue(seed.powerSnapshots().record(power))
                } finally {
                    seed.close()
                }
                // V5 is strictly additive; restore the frozen V4 table set and identity.
                context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                    db.execSQL("DROP TABLE callback_receipt")
                    db.execSQL(
                        "UPDATE room_master_table SET identity_hash = ? WHERE id = 42",
                        arrayOf("aa1126efaa78d4c3a291fbd7d7960227"),
                    )
                    db.version = 4
                }
                val migrated =
                    Room
                        .databaseBuilder(context, EvidenceDatabase::class.java, name)
                        .addMigrations(CALLBACK_RECEIPT_MIGRATION)
                        .build()
                try {
                    assertEquals(
                        power,
                        migrated
                            .powerSnapshots()
                            .history()
                            .single()
                            .copy(sequence = 0),
                    )
                    assertTrue(migrated.callbackReceipts().history().isEmpty())
                    assertEquals(ReceiptSave.SAVED, migrated.callbackReceipts().record(row()))
                } finally {
                    migrated.close()
                }
            } finally {
                context.deleteDatabase(name)
            }
        }

    @Test
    fun restartRetentionAndDeletionPreserveOtherEvidence() =
        runBlocking {
            val name = "callback-fixture-${UUID.randomUUID()}.db"
            val original = row()
            val power =
                PowerSnapshotRow(
                    evidenceId = UUID.randomUUID().toString(),
                    sessionId = UUID.randomUUID().toString(),
                    wallTimeMillis = 1,
                    elapsedRealtimeMillis = 1,
                    powerSave = "NO",
                    deviceIdle = "NO",
                    backgroundRestricted = "UNKNOWN",
                    powerAllowlisted = "NO",
                )
            try {
                val first = Room.databaseBuilder(context, EvidenceDatabase::class.java, name).build()
                try {
                    assertEquals(ReceiptSave.SAVED, first.callbackReceipts().record(original))
                    assertTrue(first.powerSnapshots().record(power))
                } finally {
                    first.close()
                }
                val second = Room.databaseBuilder(context, EvidenceDatabase::class.java, name).build()
                try {
                    assertEquals(
                        original,
                        second
                            .callbackReceipts()
                            .history()
                            .single()
                            .copy(sequence = 0),
                    )
                    second.callbackReceipts().deleteHistory()
                    assertTrue(second.callbackReceipts().history().isEmpty())
                    assertEquals(
                        power,
                        second
                            .powerSnapshots()
                            .history()
                            .single()
                            .copy(sequence = 0),
                    )
                } finally {
                    second.close()
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
}

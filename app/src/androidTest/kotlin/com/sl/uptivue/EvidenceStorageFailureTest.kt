package com.sl.uptivue

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sl.uptivue.data.EvidenceDatabase
import com.sl.uptivue.data.TestEvidenceRow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class EvidenceStorageFailureTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun row(id: String = UUID.randomUUID().toString()) =
        TestEvidenceRow(
            evidenceId = id,
            source = "INTERNAL_TEST",
            provenance = "SYNTHETIC",
            wallTimeMillis = 1,
            elapsedRealtimeMillis = 1,
            sessionId = UUID.randomUUID().toString(),
            outcome = "RECORDED",
            coverage = "POINT_ONLY",
        )

    @Test
    fun concurrentQuotaAndAtomicDeletion() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.tests()
                val results = coroutineScope { List(120) { async { dao.record(row()) } }.awaitAll() }
                assertEquals(100, results.count { it })
                val retained = dao.history().first()
                assertEquals(100, retained.size)
                assertEquals(100, retained.map { it.evidenceId }.toSet().size)
                assertFalse(dao.record(row()))
                assertEquals(retained, dao.history().first())
                dao.deleteTests()
                assertTrue(dao.history().first().isEmpty())
                assertTrue(dao.record(row()))
            } finally {
                database.close()
            }
        }

    @Test
    fun rejectedDuplicateAndForcedWriteFailurePreserveEvidence() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.tests()
                val original = row()
                assertTrue(dao.record(original))
                val before = dao.history().first()
                var duplicateFailed = false
                try {
                    dao.record(original)
                } catch (_: SQLiteConstraintException) {
                    duplicateFailed = true
                }
                assertTrue("Duplicate must fail, not replace evidence", duplicateFailed)
                assertEquals(before, dao.history().first())
                database.openHelper.writableDatabase.execSQL(
                    "CREATE TRIGGER reject_test_insert BEFORE INSERT ON test_evidence " +
                        "BEGIN SELECT RAISE(ABORT, 'fixture'); END",
                )
                var writeFailed = false
                try {
                    dao.record(row())
                } catch (_: SQLiteException) {
                    writeFailed = true
                }
                assertTrue("Controlled write failure must propagate", writeFailed)
                assertEquals(before, dao.history().first())
            } finally {
                database.close()
            }
        }

    @Test
    fun cancellationBeforeCommitRollsBackWithoutReplacingEvidence() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.tests()
                assertTrue(dao.record(row()))
                val original = dao.history().first()
                val inserted = CompletableDeferred<Unit>()
                val transaction =
                    launch {
                        database.withTransaction {
                            check(dao.record(row()))
                            inserted.complete(Unit)
                            awaitCancellation()
                        }
                    }
                try {
                    withTimeout(10_000) { inserted.await() }
                } finally {
                    transaction.cancelAndJoin()
                }
                assertEquals(original, dao.history().first())
                assertTrue(dao.record(row()))
                assertEquals(2, dao.history().first().size)
            } finally {
                database.close()
            }
        }
}

package com.sl.uptivue

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sl.uptivue.data.EvidenceDatabase
import com.sl.uptivue.data.system.PowerSnapshotRow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PowerSnapshotStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun row() =
        PowerSnapshotRow(
            evidenceId = UUID.randomUUID().toString(),
            sessionId = UUID.randomUUID().toString(),
            wallTimeMillis = 100,
            elapsedRealtimeMillis = 10,
            powerSave = "NO",
            deviceIdle = "UNKNOWN",
            backgroundRestricted = "YES",
            powerAllowlisted = "NO",
        )

    @Test
    fun quotaAndDeletionAreTransactional() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.powerSnapshots()
                val results = coroutineScope { List(110) { async { dao.record(row()) } }.awaitAll() }
                assertEquals(100, results.count { it })
                val retained = dao.history()
                assertEquals(100, retained.size)
                assertFalse(dao.record(row()))
                assertEquals(retained, dao.history())
                dao.deleteHistory()
                assertTrue(dao.history().isEmpty())
                assertTrue(dao.record(row()))
            } finally {
                database.close()
            }
        }

    @Test
    fun duplicateCannotReplaceRetainedEvidence() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java).build()
            try {
                val dao = database.powerSnapshots()
                val original = row()
                assertTrue(dao.record(original))
                val retained = dao.history()
                assertTrue(runCatching { dao.record(original.copy(powerSave = "YES")) }.isFailure)
                assertTrue(runCatching { dao.record(row().copy(deviceIdle = "INVALID")) }.isFailure)
                assertTrue(runCatching { dao.record(row().copy(sessionId = "invalid")) }.isFailure)
                assertEquals(retained, dao.history())
            } finally {
                database.close()
            }
        }
}

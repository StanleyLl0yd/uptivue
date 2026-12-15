package com.sl.uptivue.data

import android.content.Context
import android.os.SystemClock
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.sl.uptivue.core.evidence.EvidenceFactory
import com.sl.uptivue.data.network.AVAILABILITY_MIGRATION
import com.sl.uptivue.data.network.AvailabilityContractRow
import com.sl.uptivue.data.network.AvailabilityDao
import com.sl.uptivue.data.network.AvailabilityObservationRow
import com.sl.uptivue.data.network.STAGE_TRACE_MIGRATION
import com.sl.uptivue.data.system.POWER_SNAPSHOT_MIGRATION
import com.sl.uptivue.data.system.PowerSnapshotDao
import com.sl.uptivue.data.system.PowerSnapshotRow
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val TEST_RECORD_LIMIT = 100

@Entity(tableName = "test_evidence", indices = [Index(value = ["evidenceId"], unique = true)])
data class TestEvidenceRow(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val evidenceId: String,
    val source: String,
    val provenance: String,
    val wallTimeMillis: Long,
    val elapsedRealtimeMillis: Long,
    val sessionId: String,
    val outcome: String,
    val coverage: String,
)

@Dao
abstract class TestEvidenceDao {
    @Query("SELECT * FROM test_evidence ORDER BY sequence DESC LIMIT $TEST_RECORD_LIMIT")
    abstract fun history(): Flow<List<TestEvidenceRow>>

    @Query("SELECT COUNT(*) FROM test_evidence")
    protected abstract suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insert(row: TestEvidenceRow)

    @Transaction
    open suspend fun record(row: TestEvidenceRow): Boolean {
        if (count() >= TEST_RECORD_LIMIT) return false
        insert(row)
        return true
    }

    @Query("DELETE FROM test_evidence")
    abstract suspend fun deleteTests()
}

@Database(
    entities = [
        TestEvidenceRow::class,
        AvailabilityContractRow::class,
        AvailabilityObservationRow::class,
        PowerSnapshotRow::class,
        CallbackReceiptRow::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class EvidenceDatabase : RoomDatabase() {
    abstract fun tests(): TestEvidenceDao

    abstract fun availability(): AvailabilityDao

    abstract fun powerSnapshots(): PowerSnapshotDao

    abstract fun callbackReceipts(): CallbackReceiptDao

    abstract fun timeline(): TimelineDao
}

@Module
@InstallIn(SingletonComponent::class)
object EvidenceModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): EvidenceDatabase =
        Room
            .databaseBuilder(context, EvidenceDatabase::class.java, "evidence.db")
            .addMigrations(
                AVAILABILITY_MIGRATION,
                STAGE_TRACE_MIGRATION,
                POWER_SNAPSHOT_MIGRATION,
                CALLBACK_RECEIPT_MIGRATION,
            ).setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()

    @Provides
    fun dao(database: EvidenceDatabase): TestEvidenceDao = database.tests()

    @Provides
    fun availability(database: EvidenceDatabase): AvailabilityDao = database.availability()

    @Provides
    fun powerSnapshots(database: EvidenceDatabase): PowerSnapshotDao = database.powerSnapshots()

    @Provides
    fun callbackReceipts(database: EvidenceDatabase): CallbackReceiptDao = database.callbackReceipts()

    @Provides
    fun timeline(database: EvidenceDatabase): TimelineDao = database.timeline()
}

@Singleton
class EvidenceRepository
    @Inject
    constructor(
        private val dao: TestEvidenceDao,
    ) {
        private val sessionId = UUID.randomUUID()
        val history = dao.history()

        suspend fun recordTest(): Boolean {
            val evidence =
                EvidenceFactory.storageTest(
                    System.currentTimeMillis(),
                    SystemClock.elapsedRealtime(),
                    sessionId,
                )
            return dao.record(
                TestEvidenceRow(
                    evidenceId = evidence.id.toString(),
                    source = evidence.source.name,
                    provenance = evidence.provenance.name,
                    wallTimeMillis = evidence.wallTimeMillis,
                    elapsedRealtimeMillis = evidence.elapsedRealtimeMillis,
                    sessionId = evidence.sessionId.toString(),
                    outcome = evidence.outcome.name,
                    coverage = evidence.coverage.name,
                ),
            )
        }

        suspend fun deleteTests() = dao.deleteTests()
    }

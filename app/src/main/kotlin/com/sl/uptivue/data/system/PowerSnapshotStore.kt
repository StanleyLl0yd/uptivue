package com.sl.uptivue.data.system

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val POWER_SNAPSHOT_LIMIT = 100
private const val PREVIOUS_SCHEMA_VERSION = 3
private const val POWER_SCHEMA_VERSION = 4

@Entity(tableName = "power_snapshot", indices = [Index(value = ["evidenceId"], unique = true)])
data class PowerSnapshotRow(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val evidenceId: String,
    val sessionId: String,
    val wallTimeMillis: Long,
    val elapsedRealtimeMillis: Long,
    val powerSave: String,
    val deviceIdle: String,
    val backgroundRestricted: String,
    val powerAllowlisted: String,
) {
    fun validate() {
        require(elapsedRealtimeMillis >= 0)
        require(UUID.fromString(evidenceId).toString() == evidenceId)
        require(UUID.fromString(sessionId).toString() == sessionId)
        val flags = listOf(powerSave, deviceIdle, backgroundRestricted, powerAllowlisted)
        require(flags.all { flag -> ObservedFlag.entries.any { it.name == flag } })
    }

    fun snapshot(): PowerSnapshot {
        require(sequence > 0)
        validate()
        return PowerSnapshot(
            sequence,
            PowerObservation(
                wallTimeMillis,
                elapsedRealtimeMillis,
                ObservedFlag.valueOf(powerSave),
                ObservedFlag.valueOf(deviceIdle),
                ObservedFlag.valueOf(backgroundRestricted),
                ObservedFlag.valueOf(powerAllowlisted),
            ),
        )
    }
}

data class PowerSnapshot(
    val sequence: Long,
    val observation: PowerObservation,
)

@Dao
abstract class PowerSnapshotDao {
    @Query("SELECT * FROM power_snapshot ORDER BY sequence DESC LIMIT $POWER_SNAPSHOT_LIMIT")
    abstract suspend fun history(): List<PowerSnapshotRow>

    @Query("SELECT COUNT(*) FROM power_snapshot")
    protected abstract suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insert(row: PowerSnapshotRow)

    @Transaction
    open suspend fun record(row: PowerSnapshotRow): Boolean {
        require(row.sequence == 0L)
        row.validate()
        if (count() >= POWER_SNAPSHOT_LIMIT) return false
        insert(row)
        return true
    }

    @Query("DELETE FROM power_snapshot")
    abstract suspend fun deleteHistory()
}

val POWER_SNAPSHOT_MIGRATION: Migration =
    object : Migration(PREVIOUS_SCHEMA_VERSION, POWER_SCHEMA_VERSION) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `power_snapshot` " +
                    "(`sequence` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`evidenceId` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `wallTimeMillis` INTEGER NOT NULL, " +
                    "`elapsedRealtimeMillis` INTEGER NOT NULL, `powerSave` TEXT NOT NULL, " +
                    "`deviceIdle` TEXT NOT NULL, " +
                    "`backgroundRestricted` TEXT NOT NULL, `powerAllowlisted` TEXT NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_power_snapshot_evidenceId` " +
                    "ON `power_snapshot` (`evidenceId`)",
            )
        }
    }

@Singleton
class PowerSnapshotRepository
    @Inject
    constructor(
        private val dao: PowerSnapshotDao,
        private val reader: SystemPowerReader,
    ) {
        private val sessionId = UUID.randomUUID().toString()

        suspend fun capture(): Boolean =
            withContext(Dispatchers.IO) {
                val observation = reader.read()
                dao.record(
                    PowerSnapshotRow(
                        evidenceId = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        wallTimeMillis = observation.capturedWallMillis,
                        elapsedRealtimeMillis = observation.capturedElapsedMillis,
                        powerSave = observation.powerSave.name,
                        deviceIdle = observation.deviceIdle.name,
                        backgroundRestricted = observation.backgroundRestricted.name,
                        powerAllowlisted = observation.powerAllowlisted.name,
                    ),
                )
            }

        suspend fun history(): List<PowerSnapshot> = dao.history().map(PowerSnapshotRow::snapshot)

        suspend fun deleteHistory() = dao.deleteHistory()
    }

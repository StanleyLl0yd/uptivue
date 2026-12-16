package com.sl.uptivue.data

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
import java.util.UUID
import javax.inject.Inject

enum class CallbackSource { SELECTED_NOTIFICATION_POST, OWN_SCHEDULED_WORK }

data class CallbackReceipt(
    val evidenceId: UUID,
    val sessionId: UUID,
    val source: CallbackSource,
    val wallTimeMillis: Long,
    val startedElapsedMillis: Long,
    val referenceElapsedMillis: Long,
    val completedElapsedMillis: Long,
) {
    init {
        require(startedElapsedMillis >= 0)
        require(referenceElapsedMillis >= startedElapsedMillis)
        require(completedElapsedMillis >= startedElapsedMillis)
        if (source == CallbackSource.SELECTED_NOTIFICATION_POST) {
            require(referenceElapsedMillis == startedElapsedMillis)
        }
    }

    val offsetMillis: Long get() = completedElapsedMillis - referenceElapsedMillis
}

internal object CallbackReceiptFactory {
    private val sessionId = UUID.randomUUID()

    fun capture(
        source: CallbackSource,
        wallTimeMillis: Long,
        started: Long,
        reference: Long,
        completed: Long,
    ): CallbackReceipt =
        CallbackReceipt(
            UUID.randomUUID(),
            sessionId,
            source,
            wallTimeMillis,
            started,
            reference,
            completed,
        )
}

private const val RECEIPT_LIMIT = 200
private const val PREVIOUS_SCHEMA = 4
private const val RECEIPT_SCHEMA = 5

@Entity(tableName = "callback_receipt", indices = [Index(value = ["evidenceId"], unique = true)])
data class CallbackReceiptRow(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val evidenceId: String,
    val sessionId: String,
    val source: String,
    val wallTimeMillis: Long,
    val startedElapsedMillis: Long,
    val referenceElapsedMillis: Long,
    val completedElapsedMillis: Long,
) {
    fun receipt(): CallbackReceipt =
        CallbackReceipt(
            canonicalId(evidenceId),
            canonicalId(sessionId),
            CallbackSource.valueOf(source),
            wallTimeMillis,
            startedElapsedMillis,
            referenceElapsedMillis,
            completedElapsedMillis,
        )

    private fun canonicalId(value: String): UUID = UUID.fromString(value).also { require(it.toString() == value) }
}

enum class ReceiptSave { SAVED, ALREADY_SAVED, FULL }

@Dao
abstract class CallbackReceiptDao {
    @Query("SELECT * FROM callback_receipt ORDER BY sequence DESC LIMIT $RECEIPT_LIMIT")
    abstract suspend fun history(): List<CallbackReceiptRow>

    @Query("SELECT COUNT(*) FROM callback_receipt")
    protected abstract suspend fun count(): Int

    @Query("SELECT * FROM callback_receipt WHERE evidenceId = :id LIMIT 1")
    protected abstract suspend fun existing(id: String): CallbackReceiptRow?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insert(row: CallbackReceiptRow)

    @Transaction
    open suspend fun record(row: CallbackReceiptRow): ReceiptSave {
        require(row.sequence == 0L)
        row.receipt()
        val previous = existing(row.evidenceId)
        return when {
            previous != null -> {
                require(previous.copy(sequence = 0) == row)
                ReceiptSave.ALREADY_SAVED
            }

            count() >= RECEIPT_LIMIT -> {
                ReceiptSave.FULL
            }

            else -> {
                insert(row)
                ReceiptSave.SAVED
            }
        }
    }

    @Query("DELETE FROM callback_receipt")
    abstract suspend fun deleteHistory()
}

val CALLBACK_RECEIPT_MIGRATION: Migration =
    object : Migration(PREVIOUS_SCHEMA, RECEIPT_SCHEMA) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `callback_receipt` " +
                    "(`sequence` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`evidenceId` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `source` TEXT NOT NULL, " +
                    "`wallTimeMillis` INTEGER NOT NULL, `startedElapsedMillis` INTEGER NOT NULL, " +
                    "`referenceElapsedMillis` INTEGER NOT NULL, `completedElapsedMillis` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_callback_receipt_evidenceId` " +
                    "ON `callback_receipt` (`evidenceId`)",
            )
        }
    }

class CallbackReceiptRepository
    @Inject
    constructor(
        private val dao: CallbackReceiptDao,
    ) {
        suspend fun save(receipt: CallbackReceipt): ReceiptSave =
            dao.record(
                CallbackReceiptRow(
                    evidenceId = receipt.evidenceId.toString(),
                    sessionId = receipt.sessionId.toString(),
                    source = receipt.source.name,
                    wallTimeMillis = receipt.wallTimeMillis,
                    startedElapsedMillis = receipt.startedElapsedMillis,
                    referenceElapsedMillis = receipt.referenceElapsedMillis,
                    completedElapsedMillis = receipt.completedElapsedMillis,
                ),
            )

        suspend fun history(): List<CallbackReceipt> = dao.history().map(CallbackReceiptRow::receipt)

        suspend fun deleteHistory() = dao.deleteHistory()
    }

package com.jadefairbanks.tracktikhelper.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ForwardRecordDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: ForwardRecordEntity): Long

    @Query(
        """
        SELECT * FROM forward_records
        WHERE status IN ('PENDING', 'SENDING')
        ORDER BY createdAtMillis ASC
        """
    )
    suspend fun getPendingRecords(): List<ForwardRecordEntity>

    @Query("SELECT * FROM forward_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ForwardRecordEntity?

    @Query(
        """
        UPDATE forward_records
        SET status = 'SENDING', attemptCount = :attemptCount
        WHERE id = :id
        """
    )
    suspend fun markSending(id: Long, attemptCount: Int)

    @Query(
        """
        UPDATE forward_records
        SET status = 'SENT', sentAtMillis = :sentAtMillis, lastError = NULL
        WHERE id = :id
        """
    )
    suspend fun markSent(id: Long, sentAtMillis: Long)

    @Query(
        """
        UPDATE forward_records
        SET status = 'PENDING', attemptCount = :attemptCount, lastError = :lastError
        WHERE id = :id
        """
    )
    suspend fun markRetryPending(id: Long, attemptCount: Int, lastError: String)

    @Query(
        """
        UPDATE forward_records
        SET status = 'FAILED', attemptCount = :attemptCount, lastError = :lastError
        WHERE id = :id
        """
    )
    suspend fun markFailed(id: Long, attemptCount: Int, lastError: String)

    @Query(
        """
        UPDATE forward_records
        SET status = 'PENDING', lastError = NULL
        WHERE id = :id AND status = 'FAILED'
        """
    )
    suspend fun retryFailedRecord(id: Long)

    @Query(
        """
        SELECT * FROM forward_records
        ORDER BY createdAtMillis DESC, id DESC
        LIMIT :limit
        """
    )
    fun observeRecent(limit: Int = 30): Flow<List<ForwardRecordEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM forward_records
        WHERE status IN ('PENDING', 'SENDING')
        """
    )
    fun observePendingCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM forward_records
        WHERE status = 'SENT'
        ORDER BY sentAtMillis DESC, id DESC
        LIMIT 1
        """
    )
    fun observeLastSent(): Flow<ForwardRecordEntity?>

    @Query(
        """
        DELETE FROM forward_records
        WHERE status IN ('SENT', 'FAILED', 'SKIPPED')
          AND id NOT IN (
            SELECT id FROM forward_records
            ORDER BY createdAtMillis DESC, id DESC
            LIMIT :keepLimit
          )
        """
    )
    suspend fun pruneOldHistory(keepLimit: Int = 100)
}

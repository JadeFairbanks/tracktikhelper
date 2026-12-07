package com.jadefairbanks.tracktikhelper.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DedupeDao {

    @Query("DELETE FROM dedupe_entries WHERE expiresAtMillis <= :nowMillis")
    suspend fun pruneExpired(nowMillis: Long)

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM dedupe_entries
            WHERE dedupeId = :dedupeId AND expiresAtMillis > :nowMillis
        )
        """
    )
    suspend fun existsActive(dedupeId: String, nowMillis: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: DedupeEntryEntity)

    @Query("SELECT COUNT(*) FROM dedupe_entries WHERE expiresAtMillis > :nowMillis")
    suspend fun countActive(nowMillis: Long): Int
}

package com.jadefairbanks.tracktikhelper.data.repo

import androidx.room.withTransaction
import com.jadefairbanks.tracktikhelper.data.db.AppDatabase
import com.jadefairbanks.tracktikhelper.data.db.DedupeEntryEntity
import com.jadefairbanks.tracktikhelper.data.db.ForwardRecordEntity
import com.jadefairbanks.tracktikhelper.data.db.ForwardStatus
import com.jadefairbanks.tracktikhelper.domain.CapturedNotification
import com.jadefairbanks.tracktikhelper.domain.DedupePolicy
import com.jadefairbanks.tracktikhelper.domain.EmailFormatter
import kotlinx.coroutines.flow.Flow

sealed interface EnqueueResult {
    data class Enqueued(val recordId: Long) : EnqueueResult
    data object Duplicate : EnqueueResult
}

class ForwardRepository(private val db: AppDatabase) {

    private val recordDao = db.forwardRecordDao()
    private val dedupeDao = db.dedupeDao()

    val recentHistory: Flow<List<ForwardRecordEntity>> = recordDao.observeRecent(limit = 20)
    val pendingCount: Flow<Int> = recordDao.observePendingCount()
    val lastSent: Flow<ForwardRecordEntity?> = recordDao.observeLastSent()

    suspend fun enqueueIfNew(
        captured: CapturedNotification,
        destinationEmail: String,
        nowMillis: Long = System.currentTimeMillis()
    ): EnqueueResult {
        return db.withTransaction {
            dedupeDao.pruneExpired(nowMillis)

            if (!captured.isTest) {
                val keyPostTimeId = DedupePolicy.keyPostTimeId(
                    notificationKey = captured.notificationKey,
                    postTimeMillis = captured.postTimeMillis
                )
                val inPlaceContentId = DedupePolicy.inPlaceContentId(
                    notificationKey = captured.notificationKey,
                    title = captured.title,
                    body = captured.body
                )

                val isDuplicate = dedupeDao.existsActive(keyPostTimeId, nowMillis) ||
                    dedupeDao.existsActive(inPlaceContentId, nowMillis)

                if (isDuplicate) {
                    return@withTransaction EnqueueResult.Duplicate
                }

                dedupeDao.insert(
                    DedupeEntryEntity(
                        dedupeId = keyPostTimeId,
                        expiresAtMillis = nowMillis + DedupePolicy.KEY_POST_TIME_TTL_MS
                    )
                )
                dedupeDao.insert(
                    DedupeEntryEntity(
                        dedupeId = inPlaceContentId,
                        expiresAtMillis = nowMillis + DedupePolicy.IN_PLACE_CONTENT_TTL_MS
                    )
                )
            }

            val subject = EmailFormatter.formatSubject(captured.title)
            val emailBody = EmailFormatter.formatBody(captured)
            val recordId = recordDao.insert(
                ForwardRecordEntity(
                    notificationKey = captured.notificationKey,
                    title = captured.title,
                    body = captured.body,
                    postTimeMillis = captured.postTimeMillis,
                    packageName = captured.packageName,
                    appName = captured.appName,
                    destinationEmail = destinationEmail.trim(),
                    subject = subject,
                    emailBody = emailBody,
                    status = ForwardStatus.PENDING,
                    createdAtMillis = nowMillis,
                    isTest = captured.isTest
                )
            )
            recordDao.pruneOldHistory(keepLimit = 100)
            EnqueueResult.Enqueued(recordId)
        }
    }

    suspend fun getPendingRecords(): List<ForwardRecordEntity> = recordDao.getPendingRecords()

    suspend fun getById(id: Long): ForwardRecordEntity? = recordDao.getById(id)

    suspend fun markSending(id: Long, attemptCount: Int) = recordDao.markSending(id, attemptCount)

    suspend fun markSent(id: Long, sentAtMillis: Long = System.currentTimeMillis()) =
        recordDao.markSent(id, sentAtMillis)

    suspend fun markRetryPending(id: Long, attemptCount: Int, error: String) =
        recordDao.markRetryPending(id, attemptCount, error.take(500))

    suspend fun markFailed(id: Long, attemptCount: Int, error: String) =
        recordDao.markFailed(id, attemptCount, error.take(500))

    suspend fun retryFailedRecord(id: Long) = recordDao.retryFailedRecord(id)
}

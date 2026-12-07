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
    data class Duplicate(val reason: String, val recordId: Long) : EnqueueResult
}

class ForwardRepository(private val db: AppDatabase) {

    private val recordDao = db.forwardRecordDao()
    private val dedupeDao = db.dedupeDao()

    val recentHistory: Flow<List<ForwardRecordEntity>> = recordDao.observeRecent(limit = 30)
    val pendingCount: Flow<Int> = recordDao.observePendingCount()
    val lastSent: Flow<ForwardRecordEntity?> = recordDao.observeLastSent()

    suspend fun enqueueIfNew(
        captured: CapturedNotification,
        destinationEmail: String,
        nowMillis: Long = System.currentTimeMillis(),
        diagnosticInfo: String? = null
    ): EnqueueResult {
        return db.withTransaction {
            dedupeDao.pruneExpired(nowMillis)

            val subject = EmailFormatter.formatSubject(captured.title)
            val emailBody = EmailFormatter.formatBody(captured)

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

                val matchedKeyPostTime = dedupeDao.existsActive(keyPostTimeId, nowMillis)
                val matchedInPlace = !matchedKeyPostTime && dedupeDao.existsActive(inPlaceContentId, nowMillis)

                if (matchedKeyPostTime || matchedInPlace) {
                    val reason = if (matchedKeyPostTime) {
                        "Duplicate notification (same key + postTime within 7-day window)"
                    } else {
                        "Duplicate in-place update (same key + text within 2-minute window)"
                    }
                    val skippedId = recordDao.insert(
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
                            status = ForwardStatus.SKIPPED,
                            lastError = reason,
                            createdAtMillis = nowMillis,
                            isTest = false,
                            diagnosticInfo = diagnosticInfo
                        )
                    )
                    recordDao.pruneOldHistory(keepLimit = 100)
                    return@withTransaction EnqueueResult.Duplicate(reason = reason, recordId = skippedId)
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
                    isTest = captured.isTest,
                    diagnosticInfo = diagnosticInfo
                )
            )
            recordDao.pruneOldHistory(keepLimit = 100)
            EnqueueResult.Enqueued(recordId)
        }
    }

    suspend fun recordSkipped(
        notificationKey: String,
        title: String,
        body: String,
        postTimeMillis: Long,
        packageName: String,
        appName: String,
        destinationEmail: String,
        reason: String,
        diagnosticInfo: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return db.withTransaction {
            val cleanTitle = title.trim().ifEmpty { "(Empty title)" }
            val recordId = recordDao.insert(
                ForwardRecordEntity(
                    notificationKey = notificationKey,
                    title = cleanTitle,
                    body = body.trim(),
                    postTimeMillis = postTimeMillis,
                    packageName = packageName,
                    appName = appName,
                    destinationEmail = destinationEmail.trim(),
                    subject = EmailFormatter.formatSubject(cleanTitle),
                    emailBody = "",
                    status = ForwardStatus.SKIPPED,
                    lastError = reason.take(500),
                    createdAtMillis = nowMillis,
                    isTest = false,
                    diagnosticInfo = diagnosticInfo?.take(500)
                )
            )
            recordDao.pruneOldHistory(keepLimit = 100)
            recordId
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

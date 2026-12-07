package com.jadefairbanks.tracktikhelper.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

object ForwardStatus {
    const val PENDING = "PENDING"
    const val SENDING = "SENDING"
    const val SENT = "SENT"
    const val FAILED = "FAILED"
    const val SKIPPED = "SKIPPED"
}

@Entity(tableName = "forward_records")
data class ForwardRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val notificationKey: String,
    val title: String,
    val body: String,
    val postTimeMillis: Long,
    val packageName: String,
    val appName: String,
    val destinationEmail: String,
    val subject: String,
    val emailBody: String,
    val status: String = ForwardStatus.PENDING,
    val attemptCount: Int = 0,
    val lastError: String? = null,
    val createdAtMillis: Long,
    val sentAtMillis: Long? = null,
    val isTest: Boolean = false,
    val diagnosticInfo: String? = null
)

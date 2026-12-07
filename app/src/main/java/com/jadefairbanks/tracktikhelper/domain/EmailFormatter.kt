package com.jadefairbanks.tracktikhelper.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CapturedNotification(
    val notificationKey: String,
    val title: String,
    val body: String,
    val postTimeMillis: Long,
    val packageName: String,
    val appName: String,
    val isTest: Boolean = false
)

object EmailFormatter {
    const val SUBJECT_PREFIX = "[TrackTik]"
    const val DEFAULT_DESTINATION_EMAIL = "jadefairbanks98@gmail.com"
    val VANCOUVER_ZONE: ZoneId = ZoneId.of("America/Vancouver")

    private val timestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z", Locale.US)

    fun formatSubject(title: String): String {
        val cleanTitle = title
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { "Notification" }

        return if (cleanTitle.startsWith(SUBJECT_PREFIX)) {
            cleanTitle
        } else {
            "$SUBJECT_PREFIX $cleanTitle"
        }
    }

    fun formatTimestamp(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(VANCOUVER_ZONE)
            .format(timestampFormatter)
    }

    fun formatBody(notification: CapturedNotification): String {
        val formattedTime = formatTimestamp(notification.postTimeMillis)
        val appLine = if (
            notification.appName.isNotBlank() &&
            !notification.appName.equals(notification.packageName, ignoreCase = true)
        ) {
            "${notification.appName} (${notification.packageName})"
        } else {
            notification.packageName
        }

        val cleanTitle = notification.title.trim().ifEmpty { "Notification" }
        val cleanBody = notification.body.trim().ifEmpty { "(No body text)" }

        return buildString {
            appendLine("Title: $cleanTitle")
            appendLine("Message: $cleanBody")
            appendLine("Time received: $formattedTime")
            append("App: $appLine")
        }
    }

    fun createTestNotification(
        nowMillis: Long,
        selectedAppName: String?,
        selectedPackageName: String?
    ): CapturedNotification {
        val pkg = selectedPackageName?.takeIf { it.isNotBlank() }
            ?: "com.jadefairbanks.tracktikhelper"
        val app = selectedAppName?.takeIf { it.isNotBlank() }
            ?: "TrackTik Forwarder"
        return CapturedNotification(
            notificationKey = "test|$nowMillis",
            title = "Test",
            body = "This is a test notification from TrackTik Forwarder verifying delivery to Muse.",
            postTimeMillis = nowMillis,
            packageName = pkg,
            appName = app,
            isTest = true
        )
    }
}

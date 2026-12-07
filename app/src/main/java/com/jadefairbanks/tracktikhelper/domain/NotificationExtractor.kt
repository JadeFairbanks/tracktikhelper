package com.jadefairbanks.tracktikhelper.domain

import android.app.Notification
import android.os.Bundle
import android.service.notification.StatusBarNotification

object NotificationExtractor {

    fun extract(
        sbn: StatusBarNotification,
        appName: String
    ): CapturedNotification? {
        val notification = sbn.notification ?: return null
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val extras = notification.extras

        val extracted = extractFields(
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            titleBig = extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString() },
            subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            tickerText = notification.tickerText?.toString(),
            isGroupSummary = isGroupSummary
        ) ?: return null

        return CapturedNotification(
            notificationKey = sbn.key,
            title = extracted.first,
            body = extracted.second,
            postTimeMillis = sbn.postTime,
            packageName = sbn.packageName,
            appName = appName
        )
    }

    /**
     * Pure extraction helper for unit testing without Android framework mocks.
     * Returns Pair(title, body), or null if the notification should be ignored.
     */
    fun extractFields(
        title: String?,
        titleBig: String?,
        text: String?,
        bigText: String?,
        textLines: List<String>?,
        subText: String?,
        tickerText: String?,
        isGroupSummary: Boolean
    ): Pair<String, String>? {
        if (isGroupSummary) {
            return null
        }

        val resolvedTitle = sequenceOf(title, titleBig, tickerText)
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .firstOrNull()
            .orEmpty()

        val linesText = textLines
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.joinToString("\n")
            ?.takeIf { it.isNotEmpty() }

        val resolvedBody = sequenceOf(bigText, linesText, text, subText)
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .firstOrNull()
            .orEmpty()

        if (resolvedTitle.isEmpty() && resolvedBody.isEmpty()) {
            return null
        }

        val finalTitle = resolvedTitle.ifEmpty { "Notification" }
        return finalTitle to resolvedBody
    }

    @Suppress("unused")
    fun extractFromBundle(extras: Bundle?, tickerText: CharSequence?, isGroupSummary: Boolean): Pair<String, String>? {
        return extractFields(
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            titleBig = extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString() },
            subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            tickerText = tickerText?.toString(),
            isGroupSummary = isGroupSummary
        )
    }
}

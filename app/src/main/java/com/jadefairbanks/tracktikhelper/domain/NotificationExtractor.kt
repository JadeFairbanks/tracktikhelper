package com.jadefairbanks.tracktikhelper.domain

import android.app.Notification
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification

sealed interface ExtractionOutcome {
    data class Captured(
        val notification: CapturedNotification,
        val debugSummary: String
    ) : ExtractionOutcome

    data class Skipped(
        val reason: String,
        val title: String,
        val body: String,
        val debugSummary: String
    ) : ExtractionOutcome
}

data class RawNotificationFields(
    val title: String? = null,
    val titleBig: String? = null,
    val conversationTitle: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val textLines: List<String>? = null,
    val messagingTexts: List<String>? = null,
    val subText: String? = null,
    val summaryText: String? = null,
    val infoText: String? = null,
    val tickerText: String? = null,
    val otherExtraTexts: List<String> = emptyList(),
    val flags: Int = 0,
    val isGroupSummary: Boolean = false,
    val hasNonSummarySiblingInSameGroup: Boolean = false,
    val isOngoing: Boolean = false,
    val isProgress: Boolean = false,
    val hasCustomViews: Boolean = false,
    val groupKey: String? = null,
    val extraKeys: List<String> = emptyList()
)

object NotificationExtractor {

    private val IGNORED_EXTRA_KEYS = setOf(
        Notification.EXTRA_TITLE,
        Notification.EXTRA_TITLE_BIG,
        Notification.EXTRA_CONVERSATION_TITLE,
        Notification.EXTRA_TEXT,
        Notification.EXTRA_BIG_TEXT,
        Notification.EXTRA_TEXT_LINES,
        Notification.EXTRA_SUB_TEXT,
        Notification.EXTRA_SUMMARY_TEXT,
        Notification.EXTRA_INFO_TEXT,
        Notification.EXTRA_TEMPLATE,
        "android.selfDisplayName",
        "android.appInfo",
        "android.reduced.images",
        "android.showWhen",
        "android.showChronometer"
    )

    @Suppress("DEPRECATION")
    fun extract(
        sbn: StatusBarNotification,
        appName: String,
        hasNonSummarySiblingInSameGroup: Boolean = false
    ): ExtractionOutcome {
        val notification = sbn.notification
            ?: return ExtractionOutcome.Skipped(
                reason = "Notification object was null",
                title = "(Empty title)",
                body = "",
                debugSummary = "key=${sbn.key}"
            )

        val extras = notification.extras
        val flags = notification.flags
        val isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
        val progressMax = extras?.getInt(Notification.EXTRA_PROGRESS_MAX, 0) ?: 0
        val progressIndeterminate = extras?.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false) ?: false
        val isProgress = progressMax > 0 || progressIndeterminate
        val hasCustomViews = notification.contentView != null || notification.bigContentView != null

        val messagingTexts = extractMessagingStyleTexts(extras)
        val extraKeys = extras?.keySet()?.sorted().orEmpty()
        val otherExtraTexts = extractFallbackExtraTexts(extras)

        val raw = RawNotificationFields(
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            titleBig = extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
            conversationTitle = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString() },
            messagingTexts = messagingTexts,
            subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            summaryText = extras?.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString(),
            infoText = extras?.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString(),
            tickerText = notification.tickerText?.toString(),
            otherExtraTexts = otherExtraTexts,
            flags = flags,
            isGroupSummary = isGroupSummary,
            hasNonSummarySiblingInSameGroup = hasNonSummarySiblingInSameGroup,
            isOngoing = isOngoing,
            isProgress = isProgress,
            hasCustomViews = hasCustomViews,
            groupKey = sbn.groupKey,
            extraKeys = extraKeys
        )

        return evaluateFields(
            raw = raw,
            notificationKey = sbn.key,
            postTimeMillis = sbn.postTime,
            packageName = sbn.packageName,
            appName = appName
        )
    }

    /**
     * Pure evaluation helper for unit testing without Android framework mocks.
     */
    fun evaluateFields(
        raw: RawNotificationFields,
        notificationKey: String,
        postTimeMillis: Long,
        packageName: String,
        appName: String
    ): ExtractionOutcome {
        val resolvedTitle = sequenceOf(raw.title, raw.titleBig, raw.conversationTitle, raw.tickerText)
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .firstOrNull()
            .orEmpty()

        val linesText = raw.textLines
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.joinToString("\n")
            ?.takeIf { it.isNotEmpty() }

        val messagingText = raw.messagingTexts
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.joinToString("\n")
            ?.takeIf { it.isNotEmpty() }

        val fallbackText = raw.otherExtraTexts
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .takeIf { it.isNotEmpty() }

        val resolvedBody = sequenceOf(
            raw.bigText,
            linesText,
            messagingText,
            raw.text,
            raw.subText,
            raw.summaryText,
            raw.infoText,
            fallbackText
        )
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .firstOrNull()
            .orEmpty()

        val debugSummary = buildString {
            append("flags=0x").append(raw.flags.toString(16))
            append(" summary=").append(raw.isGroupSummary)
            if (raw.isGroupSummary) {
                append(" hasSibling=").append(raw.hasNonSummarySiblingInSameGroup)
            }
            if (raw.isOngoing) append(" ongoing=true")
            if (raw.isProgress) append(" progress=true")
            if (raw.hasCustomViews) append(" customView=true")
            if (!raw.groupKey.isNullOrBlank()) append(" group=").append(raw.groupKey)
            if (raw.extraKeys.isNotEmpty()) {
                append(" extras=").append(raw.extraKeys.joinToString(",", "[", "]"))
            }
        }

        if (raw.isOngoing) {
            return ExtractionOutcome.Skipped(
                reason = "Ongoing/persistent notification (FLAG_ONGOING_EVENT)",
                title = resolvedTitle,
                body = resolvedBody,
                debugSummary = debugSummary
            )
        }

        if (raw.isProgress) {
            return ExtractionOutcome.Skipped(
                reason = "Progress bar notification",
                title = resolvedTitle,
                body = resolvedBody,
                debugSummary = debugSummary
            )
        }

        if (raw.isGroupSummary && raw.hasNonSummarySiblingInSameGroup) {
            return ExtractionOutcome.Skipped(
                reason = "Group summary skipped because individual child notification(s) exist in the same group",
                title = resolvedTitle,
                body = resolvedBody,
                debugSummary = debugSummary
            )
        }

        if (resolvedTitle.isEmpty() && resolvedBody.isEmpty()) {
            if (raw.hasCustomViews) {
                return ExtractionOutcome.Captured(
                    notification = CapturedNotification(
                        notificationKey = notificationKey,
                        title = "Notification",
                        body = "(Custom notification layout — open $appName to view details)",
                        postTimeMillis = postTimeMillis,
                        packageName = packageName,
                        appName = appName
                    ),
                    debugSummary = debugSummary
                )
            }
            return ExtractionOutcome.Skipped(
                reason = "Empty notification (no title, text, or custom layout)",
                title = "",
                body = "",
                debugSummary = debugSummary
            )
        }

        val finalTitle = resolvedTitle.ifEmpty { "Notification" }
        return ExtractionOutcome.Captured(
            notification = CapturedNotification(
                notificationKey = notificationKey,
                title = finalTitle,
                body = resolvedBody,
                postTimeMillis = postTimeMillis,
                packageName = packageName,
                appName = appName
            ),
            debugSummary = debugSummary
        )
    }

    @Suppress("DEPRECATION")
    private fun extractMessagingStyleTexts(extras: Bundle?): List<String> {
        if (extras == null) return emptyList()
        val parcels: Array<out Parcelable>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        } else {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        }
        if (parcels.isNullOrEmpty()) return emptyList()

        return parcels.mapNotNull { item ->
            val bundle = item as? Bundle ?: return@mapNotNull null
            val text = bundle.getCharSequence("text")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val sender = bundle.getCharSequence("sender")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            if (sender != null) "$sender: $text" else text
        }
    }

    @Suppress("DEPRECATION")
    private fun extractFallbackExtraTexts(extras: Bundle?): List<String> {
        if (extras == null) return emptyList()
        val results = mutableListOf<String>()
        for (key in extras.keySet()) {
            if (key in IGNORED_EXTRA_KEYS) continue
            val value = extras.get(key)
            if (value is CharSequence) {
                val text = value.toString().trim()
                if (text.isNotEmpty() && !text.startsWith("android.")) {
                    results.add(text)
                }
            }
        }
        return results
    }
}

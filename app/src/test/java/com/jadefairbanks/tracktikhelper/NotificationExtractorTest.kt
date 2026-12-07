package com.jadefairbanks.tracktikhelper

import com.jadefairbanks.tracktikhelper.domain.ExtractionOutcome
import com.jadefairbanks.tracktikhelper.domain.NotificationExtractor
import com.jadefairbanks.tracktikhelper.domain.RawNotificationFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationExtractorTest {

    private fun eval(raw: RawNotificationFields): ExtractionOutcome {
        return NotificationExtractor.evaluateFields(
            raw = raw,
            notificationKey = "0|com.tracktik.shift|1|null|10001",
            postTimeMillis = 1_700_000_000_000L,
            packageName = "com.tracktik.shift",
            appName = "SHIFT"
        )
    }

    @Test
    fun prefersBigTextOverTruncatedText() {
        val outcome = eval(
            RawNotificationFields(
                title = "Schedule Changed",
                text = "Your shift on Fri Jan 22…",
                bigText = "Your shift on Fri Jan 22 was changed to 12:00-24:00 at BC Ferries."
            )
        )
        assertTrue(outcome is ExtractionOutcome.Captured)
        val captured = (outcome as ExtractionOutcome.Captured).notification
        assertEquals("Schedule Changed", captured.title)
        assertEquals("Your shift on Fri Jan 22 was changed to 12:00-24:00 at BC Ferries.", captured.body)
    }

    @Test
    fun joinsInboxTextLinesWhenBigTextMissing() {
        val outcome = eval(
            RawNotificationFields(
                title = "2 Schedule Updates",
                text = "2 updates",
                textLines = listOf("Shift added: Mon 06:30", "Shift removed: Tue 06:30")
            )
        )
        val captured = (outcome as ExtractionOutcome.Captured).notification
        assertEquals("2 Schedule Updates", captured.title)
        assertEquals("Shift added: Mon 06:30\nShift removed: Tue 06:30", captured.body)
    }

    @Test
    fun capturesStandaloneGroupSummaryWhenNoSiblingChildExists() {
        val outcome = eval(
            RawNotificationFields(
                title = "SHIFT",
                text = "Your shift on Dec 10 has been updated.",
                isGroupSummary = true,
                hasNonSummarySiblingInSameGroup = false,
                groupKey = "0|com.tracktik.shift|g:shifts"
            )
        )
        assertTrue(outcome is ExtractionOutcome.Captured)
        val captured = (outcome as ExtractionOutcome.Captured).notification
        assertEquals("SHIFT", captured.title)
        assertEquals("Your shift on Dec 10 has been updated.", captured.body)
    }

    @Test
    fun skipsGroupSummaryWithReasonWhenChildSiblingExists() {
        val outcome = eval(
            RawNotificationFields(
                title = "SHIFT",
                text = "2 notifications",
                isGroupSummary = true,
                hasNonSummarySiblingInSameGroup = true,
                groupKey = "0|com.tracktik.shift|g:shifts"
            )
        )
        assertTrue(outcome is ExtractionOutcome.Skipped)
        val skipped = outcome as ExtractionOutcome.Skipped
        assertTrue(skipped.reason.contains("Group summary", ignoreCase = true))
        assertTrue(skipped.debugSummary.contains("summary=true"))
    }

    @Test
    fun capturesNotificationWithEmptyTitle() {
        val outcome = eval(
            RawNotificationFields(
                title = "",
                text = "Your schedule changed"
            )
        )
        assertTrue(outcome is ExtractionOutcome.Captured)
        val captured = (outcome as ExtractionOutcome.Captured).notification
        assertEquals("Notification", captured.title)
        assertEquals("Your schedule changed", captured.body)
    }

    @Test
    fun capturesMessagingStyleAndSummaryOrFallbackExtras() {
        val messaging = eval(
            RawNotificationFields(
                conversationTitle = "Dispatch",
                messagingTexts = listOf("Katelyn: Shift updated for Friday")
            )
        )
        val msgNotif = (messaging as ExtractionOutcome.Captured).notification
        assertEquals("Dispatch", msgNotif.title)
        assertEquals("Katelyn: Shift updated for Friday", msgNotif.body)

        val summaryOnly = eval(
            RawNotificationFields(
                summaryText = "Schedule modified"
            )
        )
        val summaryNotif = (summaryOnly as ExtractionOutcome.Captured).notification
        assertEquals("Notification", summaryNotif.title)
        assertEquals("Schedule modified", summaryNotif.body)
    }

    @Test
    fun capturesCustomRemoteViewsEvenWhenStandardExtrasEmpty() {
        val outcome = eval(
            RawNotificationFields(
                hasCustomViews = true
            )
        )
        assertTrue(outcome is ExtractionOutcome.Captured)
        val captured = (outcome as ExtractionOutcome.Captured).notification
        assertEquals("Notification", captured.title)
        assertTrue(captured.body.contains("Custom notification layout"))
    }

    @Test
    fun skipsOngoingProgressAndTrulyEmptyNotificationsWithExplicitReasons() {
        val ongoing = eval(RawNotificationFields(title = "GPS Active", isOngoing = true))
        assertTrue(ongoing is ExtractionOutcome.Skipped)
        assertTrue((ongoing as ExtractionOutcome.Skipped).reason.contains("Ongoing"))

        val progress = eval(RawNotificationFields(title = "Syncing", isProgress = true))
        assertTrue(progress is ExtractionOutcome.Skipped)
        assertTrue((progress as ExtractionOutcome.Skipped).reason.contains("Progress"))

        val empty = eval(RawNotificationFields(title = "   ", text = ""))
        assertTrue(empty is ExtractionOutcome.Skipped)
        assertTrue((empty as ExtractionOutcome.Skipped).reason.contains("Empty notification"))
    }
}

package com.jadefairbanks.tracktikhelper

import com.jadefairbanks.tracktikhelper.domain.NotificationExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationExtractorTest {

    @Test
    fun extractFields_prefersBigTextOverTruncatedText() {
        val result = NotificationExtractor.extractFields(
            title = "Schedule Changed",
            titleBig = null,
            text = "Your shift on Fri Jan 22…",
            bigText = "Your shift on Fri Jan 22 was changed to 12:00-24:00 at BC Ferries.",
            textLines = null,
            subText = null,
            tickerText = null,
            isGroupSummary = false
        )
        assertEquals(
            "Schedule Changed" to "Your shift on Fri Jan 22 was changed to 12:00-24:00 at BC Ferries.",
            result
        )
    }

    @Test
    fun extractFields_joinsInboxTextLinesWhenBigTextMissing() {
        val result = NotificationExtractor.extractFields(
            title = "2 Schedule Updates",
            titleBig = null,
            text = "2 updates",
            bigText = null,
            textLines = listOf("Shift added: Mon 06:30", "Shift removed: Tue 06:30"),
            subText = null,
            tickerText = null,
            isGroupSummary = false
        )
        assertEquals(
            "2 Schedule Updates" to "Shift added: Mon 06:30\nShift removed: Tue 06:30",
            result
        )
    }

    @Test
    fun extractFields_skipsGroupSummaryNotifications() {
        val result = NotificationExtractor.extractFields(
            title = "TrackTik",
            titleBig = null,
            text = "3 notifications",
            bigText = null,
            textLines = null,
            subText = null,
            tickerText = null,
            isGroupSummary = true
        )
        assertNull(result)
    }

    @Test
    fun extractFields_skipsCompletelyEmptyNotifications() {
        val result = NotificationExtractor.extractFields(
            title = "   ",
            titleBig = null,
            text = "",
            bigText = null,
            textLines = emptyList(),
            subText = null,
            tickerText = null,
            isGroupSummary = false
        )
        assertNull(result)
    }

    @Test
    fun extractFields_fallsBackToDefaultTitleWhenOnlyBodyPresent() {
        val result = NotificationExtractor.extractFields(
            title = null,
            titleBig = null,
            text = "Your schedule changed",
            bigText = null,
            textLines = null,
            subText = null,
            tickerText = null,
            isGroupSummary = false
        )
        assertEquals("Notification" to "Your schedule changed", result)
    }
}

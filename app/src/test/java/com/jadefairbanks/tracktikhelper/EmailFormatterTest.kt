package com.jadefairbanks.tracktikhelper

import com.jadefairbanks.tracktikhelper.domain.CapturedNotification
import com.jadefairbanks.tracktikhelper.domain.EmailFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class EmailFormatterTest {

    @Test
    fun formatSubject_addsExactTrackTikPrefix() {
        assertEquals("[TrackTik] Shift Changed", EmailFormatter.formatSubject("Shift Changed"))
    }

    @Test
    fun formatSubject_handlesTestTitleForAC6() {
        assertEquals("[TrackTik] Test", EmailFormatter.formatSubject("Test"))
    }

    @Test
    fun formatSubject_collapsesNewlinesAndWhitespace() {
        assertEquals(
            "[TrackTik] Shift Updated Jan 22",
            EmailFormatter.formatSubject("  Shift\nUpdated\r\n  Jan 22 ")
        )
    }

    @Test
    fun formatSubject_doesNotDoublePrefix() {
        assertEquals(
            "[TrackTik] Schedule Alert",
            EmailFormatter.formatSubject("[TrackTik] Schedule Alert")
        )
    }

    @Test
    fun formatSubject_usesFallbackWhenBlank() {
        assertEquals("[TrackTik] Notification", EmailFormatter.formatSubject("   "))
    }

    @Test
    fun formatTimestamp_rendersInAmericaVancouverTimezone() {
        // Historical 2025 dates are invariant across tzdata versions (before BC permanent DST in 2026)
        val winterEpoch = ZonedDateTime.parse("2025-12-07T18:30:00Z").toInstant().toEpochMilli()
        assertEquals("2025-12-07 10:30:00 PST", EmailFormatter.formatTimestamp(winterEpoch))

        val summerEpoch = ZonedDateTime.parse("2025-07-15T18:30:00Z").toInstant().toEpochMilli()
        assertEquals("2025-07-15 11:30:00 PDT", EmailFormatter.formatTimestamp(summerEpoch))

        // Verify current tzdata alignment for 2026-12-07 in America/Vancouver
        val dec2026 = ZonedDateTime.parse("2026-12-07T18:30:00Z").toInstant().toEpochMilli()
        val expected2026 = Instant.ofEpochMilli(dec2026)
            .atZone(ZoneId.of("America/Vancouver"))
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z", Locale.US))
        assertEquals(expected2026, EmailFormatter.formatTimestamp(dec2026))
    }

    @Test
    fun formatBody_includesRequiredFieldsOnSeparateLines() {
        val epoch = ZonedDateTime.parse("2025-12-07T18:30:00Z").toInstant().toEpochMilli()
        val captured = CapturedNotification(
            notificationKey = "0|com.tracktik.app|1|null|10001",
            title = "Schedule Update",
            body = "Your shift on Fri Jan 22 has been modified.",
            postTimeMillis = epoch,
            packageName = "com.tracktik.app",
            appName = "TrackTik"
        )

        val body = EmailFormatter.formatBody(captured)
        val lines = body.lines()
        assertEquals(4, lines.size)
        assertEquals("Title: Schedule Update", lines[0])
        assertEquals("Message: Your shift on Fri Jan 22 has been modified.", lines[1])
        assertEquals("Time received: 2025-12-07 10:30:00 PST", lines[2])
        assertEquals("App: TrackTik (com.tracktik.app)", lines[3])
    }

    @Test
    fun createTestNotification_producesExpectedSubjectAndFlag() {
        val testNotif = EmailFormatter.createTestNotification(
            nowMillis = 1_700_000_000_000L,
            selectedAppName = "TrackTik Shift",
            selectedPackageName = "com.tracktik.shift"
        )
        assertTrue(testNotif.isTest)
        assertEquals("[TrackTik] Test", EmailFormatter.formatSubject(testNotif.title))
        assertEquals("jadefairbanks98@gmail.com", EmailFormatter.DEFAULT_DESTINATION_EMAIL)
    }
}

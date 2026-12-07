package com.jadefairbanks.tracktikhelper

import com.jadefairbanks.tracktikhelper.email.MimeMessageBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class MimeMessageBuilderTest {

    @Test
    fun buildRawMessage_containsExpectedHeadersAndBase64Utf8Body() {
        val raw = MimeMessageBuilder.buildRawMessage(
            to = "jadefairbanks98@gmail.com",
            from = "jadefairbanks98@gmail.com",
            subject = "[TrackTik] Test",
            body = "Title: Test\nMessage: Shift 06:30–16:30",
            sentAtMillis = 1_700_000_000_000L
        )

        assertTrue(raw.contains("From: jadefairbanks98@gmail.com\r\n"))
        assertTrue(raw.contains("To: jadefairbanks98@gmail.com\r\n"))
        assertTrue(raw.contains("Subject: [TrackTik] Test\r\n"))
        assertTrue(raw.contains("Content-Type: text/plain; charset=UTF-8\r\n"))
        assertTrue(raw.contains("Content-Transfer-Encoding: base64\r\n"))

        val bodyPart = raw.substringAfter("\r\n\r\n").replace("\r\n", "")
        val decodedBody = String(Base64.getDecoder().decode(bodyPart), Charsets.UTF_8)
        assertEquals("Title: Test\nMessage: Shift 06:30–16:30", decodedBody)
    }

    @Test
    fun buildRawMessage_encodesNonAsciiSubjectsAndSanitizesHeaderInjection() {
        val raw = MimeMessageBuilder.buildRawMessage(
            to = "jadefairbanks98@gmail.com\r\nBcc: evil@example.com",
            from = null,
            subject = "[TrackTik] Shift 06:30–16:30",
            body = "Hello"
        )

        assertFalse(raw.contains("\r\nBcc:"))
        assertTrue(raw.contains("Subject: =?UTF-8?B?"))
    }

    @Test
    fun toBase64Url_producesUrlSafeUnpaddedOutput() {
        val raw = MimeMessageBuilder.buildRawMessage(
            to = "jadefairbanks98@gmail.com",
            from = "jadefairbanks98@gmail.com",
            subject = "[TrackTik] Test",
            body = "Test body"
        )
        val encoded = MimeMessageBuilder.toBase64Url(raw)
        assertFalse(encoded.contains("+"))
        assertFalse(encoded.contains("/"))
        assertFalse(encoded.contains("="))

        val decoded = String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
        assertEquals(raw, decoded)
    }
}

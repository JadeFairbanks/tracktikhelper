package com.jadefairbanks.tracktikhelper.email

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

object MimeMessageBuilder {

    private val rfc2822DateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)

    fun buildRawMessage(
        to: String,
        from: String?,
        subject: String,
        body: String,
        sentAtMillis: Long = System.currentTimeMillis()
    ): String {
        val safeTo = sanitizeHeaderAddress(to)
        require(safeTo.isNotEmpty()) { "Recipient email address must not be empty" }

        val safeFrom = from?.let { sanitizeHeaderAddress(it) }?.takeIf { it.isNotEmpty() }
        val encodedSubject = encodeHeaderValue(subject)
        val dateHeader = Instant.ofEpochMilli(sentAtMillis)
            .atOffset(ZoneOffset.UTC)
            .format(rfc2822DateFormatter)

        val encodedBody = Base64.getMimeEncoder(76, byteArrayOf('\r'.code.toByte(), '\n'.code.toByte()))
            .encodeToString(body.toByteArray(Charsets.UTF_8))

        return buildString {
            if (safeFrom != null) {
                append("From: ").append(safeFrom).append("\r\n")
            }
            append("To: ").append(safeTo).append("\r\n")
            append("Subject: ").append(encodedSubject).append("\r\n")
            append("Date: ").append(dateHeader).append("\r\n")
            append("MIME-Version: 1.0\r\n")
            append("Content-Type: text/plain; charset=UTF-8\r\n")
            append("Content-Transfer-Encoding: base64\r\n")
            append("\r\n")
            append(encodedBody)
            append("\r\n")
        }
    }

    fun toBase64Url(rawMimeMessage: String): String {
        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(rawMimeMessage.toByteArray(Charsets.UTF_8))
    }

    internal fun sanitizeHeaderAddress(address: String): String {
        return address
            .replace("\r", "")
            .replace("\n", "")
            .trim()
    }

    internal fun encodeHeaderValue(value: String): String {
        val cleaned = value.replace("\r", " ").replace("\n", " ").trim()
        val isPurePrintableAscii = cleaned.all { ch -> ch.code in 0x20..0x7E }
        if (isPurePrintableAscii) {
            return cleaned
        }
        val b64 = Base64.getEncoder().encodeToString(cleaned.toByteArray(Charsets.UTF_8))
        return "=?UTF-8?B?$b64?="
    }
}

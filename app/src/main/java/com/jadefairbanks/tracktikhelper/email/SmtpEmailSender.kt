package com.jadefairbanks.tracktikhelper.email

import com.jadefairbanks.tracktikhelper.data.prefs.AppPreferences
import com.jadefairbanks.tracktikhelper.data.prefs.EmailTransport
import com.jadefairbanks.tracktikhelper.data.prefs.SecureCredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Optional SMTP fallback sender (Spec Section 4: SMTP with a Gmail app-specific password).
 * Supports implicit TLS (port 465, default) and STARTTLS (port 587).
 * Credentials are read strictly from EncryptedSharedPreferences.
 */
class SmtpEmailSender(
    private val preferences: AppPreferences,
    private val credentialStore: SecureCredentialStore
) : EmailSender {

    override suspend fun send(message: EmailMessage): SendResult = withContext(Dispatchers.IO) {
        val settings = preferences.getSettings()
        val username = settings.smtpUsername?.trim()
        val password = credentialStore.getSmtpAppPassword()
        val host = settings.smtpHost.trim().ifEmpty { "smtp.gmail.com" }
        val port = settings.smtpPort

        if (username.isNullOrBlank() || password.isNullOrBlank()) {
            return@withContext SendResult.PermanentError(
                "SMTP fallback is not configured. Enter your Gmail address and app password in Settings."
            )
        }

        val rawMime = MimeMessageBuilder.buildRawMessage(
            to = message.to,
            from = message.from ?: username,
            subject = message.subject,
            body = message.body
        )

        var socket: Socket? = null
        try {
            socket = if (port == 465) {
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (sslFactory.createSocket() as SSLSocket).apply {
                    connect(InetSocketAddress(host, port), TIMEOUT_MS)
                    soTimeout = TIMEOUT_MS
                    startHandshake()
                }
            } else {
                Socket().apply {
                    connect(InetSocketAddress(host, port), TIMEOUT_MS)
                    soTimeout = TIMEOUT_MS
                }
            }

            var reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            var writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

            expectCode(readResponse(reader), 220)
            sendCommand(writer, "EHLO localhost")
            expectCode(readResponse(reader), 250)

            if (port != 465) {
                sendCommand(writer, "STARTTLS")
                expectCode(readResponse(reader), 220)
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val tlsSocket = (sslFactory.createSocket(socket, host, port, true) as SSLSocket).apply {
                    soTimeout = TIMEOUT_MS
                    startHandshake()
                }
                socket = tlsSocket
                reader = BufferedReader(InputStreamReader(tlsSocket.getInputStream(), Charsets.UTF_8))
                writer = BufferedWriter(OutputStreamWriter(tlsSocket.getOutputStream(), Charsets.UTF_8))

                sendCommand(writer, "EHLO localhost")
                expectCode(readResponse(reader), 250)
            }

            val authToken = Base64.getEncoder()
                .encodeToString("\u0000$username\u0000$password".toByteArray(Charsets.UTF_8))
            sendCommand(writer, "AUTH PLAIN $authToken")
            expectCode(readResponse(reader), 235)

            sendCommand(writer, "MAIL FROM:<$username>")
            expectCode(readResponse(reader), 250)

            sendCommand(writer, "RCPT TO:<${MimeMessageBuilder.sanitizeHeaderAddress(message.to)}>")
            expectCode(readResponse(reader), 250, 251)

            sendCommand(writer, "DATA")
            expectCode(readResponse(reader), 354)

            // Dot-stuffing per RFC 5321 section 4.5.2
            val dotStuffed = rawMime
                .replace("\r\n.", "\r\n..")
                .let { if (it.startsWith(".")) ".$it" else it }
            writer.write(dotStuffed)
            if (!dotStuffed.endsWith("\r\n")) {
                writer.write("\r\n")
            }
            writer.write(".\r\n")
            writer.flush()
            expectCode(readResponse(reader), 250)

            try {
                sendCommand(writer, "QUIT")
                readResponse(reader)
            } catch (_: Exception) {
                // Message already accepted by server.
            }

            SendResult.Success
        } catch (e: SmtpResponseException) {
            if (e.code in 400..499) {
                SendResult.TransientError("SMTP temporary error (${e.code}): ${e.message}")
            } else {
                SendResult.PermanentError("SMTP error (${e.code}): ${e.message}")
            }
        } catch (e: IOException) {
            SendResult.TransientError("SMTP network error: ${e.localizedMessage ?: "offline"}")
        } catch (e: Exception) {
            SendResult.PermanentError("SMTP error: ${e.localizedMessage ?: e.javaClass.simpleName}")
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private class SmtpResponseException(val code: Int, message: String) : Exception(message)

    private fun sendCommand(writer: BufferedWriter, command: String) {
        writer.write(command)
        writer.write("\r\n")
        writer.flush()
    }

    private fun readResponse(reader: BufferedReader): Pair<Int, String> {
        val full = StringBuilder()
        var code = -1
        while (true) {
            val line = reader.readLine() ?: throw IOException("SMTP server closed connection unexpectedly")
            full.append(line).append('\n')
            if (line.length >= 3) {
                code = line.substring(0, 3).toIntOrNull() ?: code
            }
            // Multiline SMTP replies have '-' at index 3; final line has ' ' or ends after code.
            if (line.length < 4 || line[3] == ' ') {
                break
            }
        }
        return code to full.toString().trim()
    }

    private fun expectCode(response: Pair<Int, String>, vararg expected: Int) {
        if (response.first !in expected) {
            throw SmtpResponseException(response.first, response.second)
        }
    }

    companion object {
        private const val TIMEOUT_MS = 25_000
    }
}

class RoutingEmailSender(
    private val preferences: AppPreferences,
    private val gmailApiSender: GmailApiEmailSender,
    private val smtpSender: SmtpEmailSender
) : EmailSender {
    override suspend fun send(message: EmailMessage): SendResult {
        return when (preferences.getSettings().emailTransport) {
            EmailTransport.GMAIL_OAUTH -> gmailApiSender.send(message)
            EmailTransport.SMTP_FALLBACK -> smtpSender.send(message)
        }
    }
}

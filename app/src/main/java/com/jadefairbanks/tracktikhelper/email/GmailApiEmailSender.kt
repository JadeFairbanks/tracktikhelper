package com.jadefairbanks.tracktikhelper.email

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class GmailApiEmailSender(
    private val authManager: GmailTokenProvider,
    private val httpClient: OkHttpClient = defaultHttpClient()
) : EmailSender {

    override suspend fun send(message: EmailMessage): SendResult = withContext(Dispatchers.IO) {
        val token = authManager.getAccessTokenSilently(forceRefresh = false)
            ?: return@withContext SendResult.PermanentError(
                "Google account not authorized for Gmail send. Open the app and sign in."
            )

        val firstAttempt = executeSend(message, token)
        if (firstAttempt is HttpAttempt.Unauthorized) {
            authManager.invalidateToken(token)
            val refreshedToken = authManager.getAccessTokenSilently(forceRefresh = true)
                ?: return@withContext SendResult.PermanentError(
                    "Gmail authorization expired. Open the app and sign in again."
                )
            return@withContext when (val secondAttempt = executeSend(message, refreshedToken)) {
                is HttpAttempt.Done -> secondAttempt.result
                is HttpAttempt.Unauthorized -> SendResult.PermanentError(
                    "Gmail rejected authorization (401). Please sign in again."
                )
            }
        }

        (firstAttempt as HttpAttempt.Done).result
    }

    private sealed interface HttpAttempt {
        data class Done(val result: SendResult) : HttpAttempt
        data object Unauthorized : HttpAttempt
    }

    private fun executeSend(message: EmailMessage, accessToken: String): HttpAttempt {
        val rawMime = MimeMessageBuilder.buildRawMessage(
            to = message.to,
            from = message.from,
            subject = message.subject,
            body = message.body
        )
        // Base64url contains only [A-Za-z0-9_-], so it needs no JSON escaping.
        val encodedRaw = MimeMessageBuilder.toBase64Url(rawMime)
        val payload = """{"raw":"$encodedRaw"}"""

        val request = Request.Builder()
            .url(GMAIL_SEND_ENDPOINT)
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val responseBody = response.body?.string().orEmpty()
                when {
                    code in 200..299 -> HttpAttempt.Done(SendResult.Success)
                    code == 401 -> HttpAttempt.Unauthorized
                    code == 429 || code in 500..599 -> HttpAttempt.Done(
                        SendResult.TransientError("Gmail temporary error ($code): ${extractErrorMessage(responseBody)}")
                    )
                    else -> HttpAttempt.Done(
                        SendResult.PermanentError("Gmail API error ($code): ${extractErrorMessage(responseBody)}")
                    )
                }
            }
        } catch (e: IOException) {
            HttpAttempt.Done(
                SendResult.TransientError("Network error: ${e.localizedMessage ?: "offline"}")
            )
        } catch (e: Exception) {
            HttpAttempt.Done(
                SendResult.PermanentError("Unexpected send error: ${e.localizedMessage ?: e.javaClass.simpleName}")
            )
        }
    }

    private fun extractErrorMessage(body: String): String {
        val match = ERROR_MESSAGE_REGEX.find(body)
        return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?: body.take(180).ifBlank { "no details" }
    }

    companion object {
        private const val GMAIL_SEND_ENDPOINT = "https://gmail.googleapis.com/gmail/v1/users/me/messages/send"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ERROR_MESSAGE_REGEX = Regex(""""message"\s*:\s*"([^"]+)"""")

        private fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS)
                .build()
        }
    }
}

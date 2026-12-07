package com.jadefairbanks.tracktikhelper

import com.jadefairbanks.tracktikhelper.email.EmailMessage
import com.jadefairbanks.tracktikhelper.email.GmailApiEmailSender
import com.jadefairbanks.tracktikhelper.email.GmailTokenProvider
import com.jadefairbanks.tracktikhelper.email.SendResult
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class GmailApiEmailSenderTest {

    private val sampleMessage = EmailMessage(
        to = "jadefairbanks98@gmail.com",
        from = "jadefairbanks98@gmail.com",
        subject = "[TrackTik] Test",
        body = "Title: Test\nMessage: Hello"
    )

    private fun fakeHttpClient(handler: (Interceptor.Chain) -> Response): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain) })
            .build()
    }

    private fun jsonResponse(chain: Interceptor.Chain, code: Int, body: String): Response {
        return Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    @Test
    fun send_succeedsOnHttp200() = runTest {
        var authHeader: String? = null
        val client = fakeHttpClient { chain ->
            authHeader = chain.request().header("Authorization")
            jsonResponse(chain, 200, """{"id":"msg123"}""")
        }
        val tokenProvider = object : GmailTokenProvider {
            override suspend fun getAccessTokenSilently(forceRefresh: Boolean) = "tok-1"
            override suspend fun invalidateToken(token: String) {}
        }

        val sender = GmailApiEmailSender(tokenProvider, client)
        val result = sender.send(sampleMessage)

        assertEquals(SendResult.Success, result)
        assertEquals("Bearer tok-1", authHeader)
    }

    @Test
    fun send_refreshesTokenAndRetriesOnceOn401() = runTest {
        var calls = 0
        var invalidated: String? = null
        val client = fakeHttpClient { chain ->
            calls++
            if (calls == 1) {
                jsonResponse(chain, 401, """{"error":{"message":"Invalid Credentials"}}""")
            } else {
                assertEquals("Bearer tok-fresh", chain.request().header("Authorization"))
                jsonResponse(chain, 200, """{"id":"msg456"}""")
            }
        }
        val tokenProvider = object : GmailTokenProvider {
            override suspend fun getAccessTokenSilently(forceRefresh: Boolean): String {
                return if (forceRefresh) "tok-fresh" else "tok-stale"
            }

            override suspend fun invalidateToken(token: String) {
                invalidated = token
            }
        }

        val sender = GmailApiEmailSender(tokenProvider, client)
        val result = sender.send(sampleMessage)

        assertEquals(SendResult.Success, result)
        assertEquals(2, calls)
        assertEquals("tok-stale", invalidated)
    }

    @Test
    fun send_returnsTransientErrorOnOfflineIoException() = runTest {
        val client = fakeHttpClient { _ ->
            throw IOException("Unable to resolve host gmail.googleapis.com")
        }
        val tokenProvider = object : GmailTokenProvider {
            override suspend fun getAccessTokenSilently(forceRefresh: Boolean) = "tok-1"
            override suspend fun invalidateToken(token: String) {}
        }

        val sender = GmailApiEmailSender(tokenProvider, client)
        val result = sender.send(sampleMessage)

        assertTrue(result is SendResult.TransientError)
    }

    @Test
    fun send_returnsTransientErrorOn503And429() = runTest {
        val tokenProvider = object : GmailTokenProvider {
            override suspend fun getAccessTokenSilently(forceRefresh: Boolean) = "tok-1"
            override suspend fun invalidateToken(token: String) {}
        }

        val sender503 = GmailApiEmailSender(tokenProvider, fakeHttpClient { chain ->
            jsonResponse(chain, 503, """{"error":{"message":"Backend Error"}}""")
        })
        assertTrue(sender503.send(sampleMessage) is SendResult.TransientError)

        val sender429 = GmailApiEmailSender(tokenProvider, fakeHttpClient { chain ->
            jsonResponse(chain, 429, """{"error":{"message":"Rate Limit Exceeded"}}""")
        })
        assertTrue(sender429.send(sampleMessage) is SendResult.TransientError)
    }

    @Test
    fun send_returnsPermanentErrorWhenNotSignedInOr403() = runTest {
        val unauthedProvider = object : GmailTokenProvider {
            override suspend fun getAccessTokenSilently(forceRefresh: Boolean): String? = null
            override suspend fun invalidateToken(token: String) {}
        }
        val senderUnauthed = GmailApiEmailSender(unauthedProvider, fakeHttpClient { chain ->
            jsonResponse(chain, 200, "{}")
        })
        assertTrue(senderUnauthed.send(sampleMessage) is SendResult.PermanentError)

        val authedProvider = object : GmailTokenProvider {
            override suspend fun getAccessTokenSilently(forceRefresh: Boolean) = "tok-1"
            override suspend fun invalidateToken(token: String) {}
        }
        val sender403 = GmailApiEmailSender(authedProvider, fakeHttpClient { chain ->
            jsonResponse(chain, 403, """{"error":{"message":"Insufficient Permission"}}""")
        })
        assertTrue(sender403.send(sampleMessage) is SendResult.PermanentError)
    }
}

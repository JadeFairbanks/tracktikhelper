package com.jadefairbanks.tracktikhelper.email

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.jadefairbanks.tracktikhelper.data.prefs.AppPreferences
import com.jadefairbanks.tracktikhelper.data.prefs.SecureCredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface GmailAuthUiResult {
    data class Authorized(val accessToken: String, val accountEmail: String?) : GmailAuthUiResult
    data class NeedsConsent(val intentSender: IntentSender) : GmailAuthUiResult
    data class Error(val message: String) : GmailAuthUiResult
}

interface GmailTokenProvider {
    suspend fun getAccessTokenSilently(forceRefresh: Boolean = false): String?
    suspend fun invalidateToken(token: String)
}

/**
 * Manages Gmail OAuth 2.0 (`gmail.send`) authorization via Google Play Services Identity
 * AuthorizationClient and stores obtained access tokens only in EncryptedSharedPreferences.
 *
 * No OAuth client secret or credentials are hardcoded; Google Play Services matches the app's
 * package name and signing certificate SHA-1 to the Android OAuth Client ID in Google Cloud.
 */
class GmailAuthManager(
    private val context: Context,
    private val preferences: AppPreferences,
    private val credentialStore: SecureCredentialStore
) : GmailTokenProvider {
    private val authClient by lazy { Identity.getAuthorizationClient(context.applicationContext) }

    private fun buildRequest(accountEmailHint: String?): AuthorizationRequest {
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(GMAIL_SEND_SCOPE)))
        if (!accountEmailHint.isNullOrBlank()) {
            builder.setAccount(Account(accountEmailHint.trim(), GOOGLE_ACCOUNT_TYPE))
        }
        return builder.build()
    }

    suspend fun requestAuthorizationForUi(accountEmailHint: String? = null): GmailAuthUiResult {
        return try {
            val result = authClient.authorize(buildRequest(accountEmailHint)).await()
            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                    ?: return GmailAuthUiResult.Error("Google authorization required, but no consent prompt was returned.")
                GmailAuthUiResult.NeedsConsent(pendingIntent.intentSender)
            } else {
                val token = result.accessToken
                if (token.isNullOrBlank()) {
                    GmailAuthUiResult.Error("Google authorization did not return an access token.")
                } else {
                    val email = result.toGoogleSignInAccount()?.email ?: accountEmailHint
                    credentialStore.saveOAuthToken(token)
                    if (!email.isNullOrBlank()) {
                        preferences.setGmailAccountEmail(email)
                    }
                    GmailAuthUiResult.Authorized(token, email)
                }
            }
        } catch (e: Exception) {
            GmailAuthUiResult.Error(
                e.localizedMessage ?: "Google sign-in failed. Verify Google Cloud OAuth setup."
            )
        }
    }

    suspend fun handleConsentResult(data: Intent?, fallbackEmail: String? = null): GmailAuthUiResult {
        return try {
            val result = authClient.getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (token.isNullOrBlank()) {
                GmailAuthUiResult.Error("Consent completed without an access token.")
            } else {
                val email = result.toGoogleSignInAccount()?.email ?: fallbackEmail
                credentialStore.saveOAuthToken(token)
                if (!email.isNullOrBlank()) {
                    preferences.setGmailAccountEmail(email)
                }
                GmailAuthUiResult.Authorized(token, email)
            }
        } catch (e: Exception) {
            GmailAuthUiResult.Error(
                e.localizedMessage ?: "Google sign-in was cancelled or failed."
            )
        }
    }

    /**
     * Retrieves a valid Gmail API access token silently for background sending (WorkManager).
     * Returns null if interactive user sign-in / consent is required.
     */
    override suspend fun getAccessTokenSilently(forceRefresh: Boolean): String? {
        if (!forceRefresh) {
            val cached = credentialStore.getOAuthToken()
            if (!cached.isNullOrBlank() && credentialStore.getOAuthTokenAgeMillis() < TOKEN_CACHE_MAX_AGE_MS) {
                return cached
            }
        }

        val savedAccount = preferences.getSettings().gmailAccountEmail
        return try {
            val result = authClient.authorize(buildRequest(savedAccount)).await()
            if (result.hasResolution()) {
                null
            } else {
                val token = result.accessToken?.takeIf { it.isNotBlank() } ?: return null
                credentialStore.saveOAuthToken(token)
                val email = result.toGoogleSignInAccount()?.email
                if (!email.isNullOrBlank() && email != savedAccount) {
                    preferences.setGmailAccountEmail(email)
                }
                token
            }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun invalidateToken(token: String) {
        credentialStore.clearOAuthToken()
        withContext(Dispatchers.IO) {
            try {
                GoogleAuthUtil.clearToken(context.applicationContext, token)
            } catch (_: Exception) {
                // Best-effort clear; next authorize() will request a fresh token.
            }
        }
    }

    suspend fun signOut() {
        val token = credentialStore.getOAuthToken()
        credentialStore.clearOAuthToken()
        preferences.setGmailAccountEmail(null)
        if (!token.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                try {
                    GoogleAuthUtil.clearToken(context.applicationContext, token)
                } catch (_: Exception) {
                    // Ignore clear errors on sign-out
                }
            }
        }
    }

    fun hasCachedToken(): Boolean = !credentialStore.getOAuthToken().isNullOrBlank()

    companion object {
        const val GMAIL_SEND_SCOPE = "https://www.googleapis.com/auth/gmail.send"
        private const val GOOGLE_ACCOUNT_TYPE = "com.google"
        private const val TOKEN_CACHE_MAX_AGE_MS = 45L * 60L * 1000L
    }
}

package com.jadefairbanks.tracktikhelper.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Encrypted local store for sensitive tokens and optional SMTP app password.
 * Backed by Android Keystore via EncryptedSharedPreferences (AES-256-GCM / AES-256-SIV).
 * Never stores secrets in plaintext.
 */
class SecureCredentialStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveOAuthToken(accessToken: String, obtainedAtMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString(KEY_OAUTH_ACCESS_TOKEN, accessToken)
            .putLong(KEY_OAUTH_OBTAINED_AT, obtainedAtMillis)
            .apply()
    }

    fun getOAuthToken(): String? = prefs.getString(KEY_OAUTH_ACCESS_TOKEN, null)

    fun getOAuthTokenAgeMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val obtainedAt = prefs.getLong(KEY_OAUTH_OBTAINED_AT, 0L)
        if (obtainedAt <= 0L) return Long.MAX_VALUE
        return (nowMillis - obtainedAt).coerceAtLeast(0L)
    }

    fun clearOAuthToken() {
        prefs.edit()
            .remove(KEY_OAUTH_ACCESS_TOKEN)
            .remove(KEY_OAUTH_OBTAINED_AT)
            .apply()
    }

    fun saveSmtpAppPassword(password: String) {
        prefs.edit()
            .putString(KEY_SMTP_APP_PASSWORD, password)
            .apply()
    }

    fun getSmtpAppPassword(): String? = prefs.getString(KEY_SMTP_APP_PASSWORD, null)

    fun hasSmtpAppPassword(): Boolean = !getSmtpAppPassword().isNullOrBlank()

    fun clearSmtpAppPassword() {
        prefs.edit().remove(KEY_SMTP_APP_PASSWORD).apply()
    }

    companion object {
        private const val PREFS_FILE_NAME = "tracktik_secure_credentials"
        private const val KEY_OAUTH_ACCESS_TOKEN = "oauth_access_token"
        private const val KEY_OAUTH_OBTAINED_AT = "oauth_obtained_at"
        private const val KEY_SMTP_APP_PASSWORD = "smtp_app_password"
    }
}

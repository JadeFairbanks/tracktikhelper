package com.jadefairbanks.tracktikhelper.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jadefairbanks.tracktikhelper.domain.EmailFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tracktik_forwarder_prefs"
)

enum class EmailTransport(val wireValue: String) {
    GMAIL_OAUTH("gmail_oauth"),
    SMTP_FALLBACK("smtp_fallback");

    companion object {
        fun fromWireValue(value: String?): EmailTransport {
            return entries.firstOrNull { it.wireValue == value } ?: GMAIL_OAUTH
        }
    }
}

data class ForwarderSettings(
    val forwardingEnabled: Boolean = true,
    val selectedPackageName: String? = null,
    val selectedAppName: String? = null,
    val destinationEmail: String = EmailFormatter.DEFAULT_DESTINATION_EMAIL,
    val onboardingCompleted: Boolean = false,
    val emailTransport: EmailTransport = EmailTransport.GMAIL_OAUTH,
    val gmailAccountEmail: String? = null,
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 465,
    val smtpUsername: String? = null
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val FORWARDING_ENABLED = booleanPreferencesKey("forwarding_enabled")
        val SELECTED_PACKAGE_NAME = stringPreferencesKey("selected_package_name")
        val SELECTED_APP_NAME = stringPreferencesKey("selected_app_name")
        val DESTINATION_EMAIL = stringPreferencesKey("destination_email")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val EMAIL_TRANSPORT = stringPreferencesKey("email_transport")
        val GMAIL_ACCOUNT_EMAIL = stringPreferencesKey("gmail_account_email")
        val SMTP_HOST = stringPreferencesKey("smtp_host")
        val SMTP_PORT = intPreferencesKey("smtp_port")
        val SMTP_USERNAME = stringPreferencesKey("smtp_username")
    }

    val settingsFlow: Flow<ForwarderSettings> = context.dataStore.data.map { prefs ->
        ForwarderSettings(
            forwardingEnabled = prefs[Keys.FORWARDING_ENABLED] ?: true,
            selectedPackageName = prefs[Keys.SELECTED_PACKAGE_NAME]?.takeIf { it.isNotBlank() },
            selectedAppName = prefs[Keys.SELECTED_APP_NAME]?.takeIf { it.isNotBlank() },
            destinationEmail = prefs[Keys.DESTINATION_EMAIL]?.takeIf { it.isNotBlank() }
                ?: EmailFormatter.DEFAULT_DESTINATION_EMAIL,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            emailTransport = EmailTransport.fromWireValue(prefs[Keys.EMAIL_TRANSPORT]),
            gmailAccountEmail = prefs[Keys.GMAIL_ACCOUNT_EMAIL]?.takeIf { it.isNotBlank() },
            smtpHost = prefs[Keys.SMTP_HOST]?.takeIf { it.isNotBlank() } ?: "smtp.gmail.com",
            smtpPort = prefs[Keys.SMTP_PORT] ?: 465,
            smtpUsername = prefs[Keys.SMTP_USERNAME]?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun getSettings(): ForwarderSettings = settingsFlow.first()

    suspend fun setForwardingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FORWARDING_ENABLED] = enabled }
    }

    suspend fun setSelectedApp(packageName: String, appName: String) {
        context.dataStore.edit {
            it[Keys.SELECTED_PACKAGE_NAME] = packageName.trim()
            it[Keys.SELECTED_APP_NAME] = appName.trim()
        }
    }

    suspend fun setDestinationEmail(email: String) {
        context.dataStore.edit { it[Keys.DESTINATION_EMAIL] = email.trim() }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setEmailTransport(transport: EmailTransport) {
        context.dataStore.edit { it[Keys.EMAIL_TRANSPORT] = transport.wireValue }
    }

    suspend fun setGmailAccountEmail(email: String?) {
        context.dataStore.edit { prefs ->
            if (email.isNullOrBlank()) {
                prefs.remove(Keys.GMAIL_ACCOUNT_EMAIL)
            } else {
                prefs[Keys.GMAIL_ACCOUNT_EMAIL] = email.trim()
            }
        }
    }

    suspend fun setSmtpConfig(host: String, port: Int, username: String) {
        context.dataStore.edit {
            it[Keys.SMTP_HOST] = host.trim().ifEmpty { "smtp.gmail.com" }
            it[Keys.SMTP_PORT] = port
            it[Keys.SMTP_USERNAME] = username.trim()
        }
    }
}

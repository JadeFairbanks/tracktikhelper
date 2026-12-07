package com.jadefairbanks.tracktikhelper

import android.app.Application
import com.jadefairbanks.tracktikhelper.data.db.AppDatabase
import com.jadefairbanks.tracktikhelper.data.prefs.AppPreferences
import com.jadefairbanks.tracktikhelper.data.prefs.SecureCredentialStore
import com.jadefairbanks.tracktikhelper.data.repo.ForwardRepository
import com.jadefairbanks.tracktikhelper.email.GmailApiEmailSender
import com.jadefairbanks.tracktikhelper.email.GmailAuthManager
import com.jadefairbanks.tracktikhelper.email.RoutingEmailSender
import com.jadefairbanks.tracktikhelper.email.SmtpEmailSender

class TrackTikForwarderApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferences: AppPreferences by lazy { AppPreferences(this) }
    val credentialStore: SecureCredentialStore by lazy { SecureCredentialStore(this) }
    val repository: ForwardRepository by lazy { ForwardRepository(database) }

    val gmailAuthManager: GmailAuthManager by lazy {
        GmailAuthManager(
            context = this,
            preferences = preferences,
            credentialStore = credentialStore
        )
    }

    private val gmailApiEmailSender: GmailApiEmailSender by lazy {
        GmailApiEmailSender(authManager = gmailAuthManager)
    }

    private val smtpEmailSender: SmtpEmailSender by lazy {
        SmtpEmailSender(
            preferences = preferences,
            credentialStore = credentialStore
        )
    }

    val emailSender: RoutingEmailSender by lazy {
        RoutingEmailSender(
            preferences = preferences,
            gmailApiSender = gmailApiEmailSender,
            smtpSender = smtpEmailSender
        )
    }
}

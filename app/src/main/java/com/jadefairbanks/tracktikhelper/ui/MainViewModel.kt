package com.jadefairbanks.tracktikhelper.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.util.Patterns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jadefairbanks.tracktikhelper.TrackTikForwarderApp
import com.jadefairbanks.tracktikhelper.data.db.ForwardRecordEntity
import com.jadefairbanks.tracktikhelper.data.prefs.EmailTransport
import com.jadefairbanks.tracktikhelper.data.prefs.ForwarderSettings
import com.jadefairbanks.tracktikhelper.data.repo.EnqueueResult
import com.jadefairbanks.tracktikhelper.domain.EmailFormatter
import com.jadefairbanks.tracktikhelper.domain.InstalledAppFinder
import com.jadefairbanks.tracktikhelper.domain.InstalledAppInfo
import com.jadefairbanks.tracktikhelper.email.EmailMessage
import com.jadefairbanks.tracktikhelper.email.GmailAuthUiResult
import com.jadefairbanks.tracktikhelper.email.SendResult
import com.jadefairbanks.tracktikhelper.service.ForwarderForegroundService
import com.jadefairbanks.tracktikhelper.service.ListenerDiagnostics
import com.jadefairbanks.tracktikhelper.service.NotificationAccessHelper
import com.jadefairbanks.tracktikhelper.service.TrackTikNotificationListenerService
import com.jadefairbanks.tracktikhelper.worker.ForwardWorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SystemStatusSnapshot(
    val notificationAccessGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val hasGmailToken: Boolean = false,
    val hasSmtpPassword: Boolean = false
)

data class TransientUiState(
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val isAuthorizingGmail: Boolean = false,
    val isSendingTest: Boolean = false,
    val lastTestResultMessage: String? = null,
    val lastTestSucceeded: Boolean? = null,
    val snackbarMessage: String? = null,
    val forceShowOnboarding: Boolean = false
)

data class MainUiState(
    val settings: ForwarderSettings = ForwarderSettings(),
    val recentHistory: List<ForwardRecordEntity> = emptyList(),
    val pendingCount: Int = 0,
    val lastSent: ForwardRecordEntity? = null,
    val isListenerConnected: Boolean = false,
    val isForegroundServiceRunning: Boolean = false,
    val foregroundServiceError: String? = null,
    val listenerDiagnostics: ListenerDiagnostics = ListenerDiagnostics(),
    val system: SystemStatusSnapshot = SystemStatusSnapshot(),
    val transient: TransientUiState = TransientUiState()
) {
    val showOnboarding: Boolean
        get() = !settings.onboardingCompleted || transient.forceShowOnboarding

    val isEmailConfigured: Boolean
        get() = when (settings.emailTransport) {
            EmailTransport.GMAIL_OAUTH -> system.hasGmailToken || !settings.gmailAccountEmail.isNullOrBlank()
            EmailTransport.SMTP_FALLBACK -> !settings.smtpUsername.isNullOrBlank() && system.hasSmtpPassword
        }

    val isEffectivelyActive: Boolean
        get() = settings.forwardingEnabled &&
            system.notificationAccessGranted &&
            !settings.selectedPackageName.isNullOrBlank() &&
            isEmailConfigured
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TrackTikForwarderApp
    private val preferences = app.preferences
    private val repository = app.repository
    private val authManager = app.gmailAuthManager
    private val credentialStore = app.credentialStore

    private val systemStatus = MutableStateFlow(readSystemStatus())
    private val transientState = MutableStateFlow(TransientUiState())

    private data class ServiceBundle(
        val connected: Boolean,
        val fgsRunning: Boolean,
        val fgsError: String?,
        val diagnostics: ListenerDiagnostics
    )

    private val serviceStateFlow = combine(
        TrackTikNotificationListenerService.isConnected,
        ForwarderForegroundService.isRunning,
        ForwarderForegroundService.lastStartError,
        TrackTikNotificationListenerService.diagnostics
    ) { connected, fgsRunning, fgsError, diagnostics ->
        ServiceBundle(connected, fgsRunning, fgsError, diagnostics)
    }

    private val dataStateFlow = combine(
        preferences.settingsFlow,
        repository.recentHistory,
        repository.pendingCount,
        repository.lastSent
    ) { settings, history, pending, lastSent ->
        DataBundle(settings, history, pending, lastSent)
    }

    val uiState: StateFlow<MainUiState> = combine(
        dataStateFlow,
        serviceStateFlow,
        systemStatus,
        transientState
    ) { data, svc, sys, trans ->
        MainUiState(
            settings = data.settings,
            recentHistory = data.history,
            pendingCount = data.pendingCount,
            lastSent = data.lastSent,
            isListenerConnected = svc.connected,
            isForegroundServiceRunning = svc.fgsRunning,
            foregroundServiceError = svc.fgsError,
            listenerDiagnostics = svc.diagnostics,
            system = sys,
            transient = trans
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(system = readSystemStatus())
    )

    private data class DataBundle(
        val settings: ForwarderSettings,
        val history: List<ForwardRecordEntity>,
        val pendingCount: Int,
        val lastSent: ForwardRecordEntity?
    )

    init {
        refreshInstalledApps()
        refreshSystemStatus()
    }

    private fun readSystemStatus(): SystemStatusSnapshot {
        val postNotificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return SystemStatusSnapshot(
            notificationAccessGranted = NotificationAccessHelper.isNotificationAccessGranted(app),
            batteryOptimizationIgnored = NotificationAccessHelper.isIgnoringBatteryOptimizations(app),
            postNotificationsGranted = postNotificationsGranted,
            hasGmailToken = authManager.hasCachedToken(),
            hasSmtpPassword = credentialStore.hasSmtpAppPassword()
        )
    }

    fun refreshSystemStatus() {
        val snapshot = readSystemStatus()
        systemStatus.value = snapshot

        viewModelScope.launch {
            val settings = preferences.getSettings()
            if (settings.forwardingEnabled && snapshot.notificationAccessGranted) {
                if (!TrackTikNotificationListenerService.isConnected.value) {
                    NotificationAccessHelper.requestListenerRebind(app)
                }
                ForwarderForegroundService.startIfEligible(app)
                ForwardWorkScheduler.scheduleWatchdog(app)
            } else if (!settings.forwardingEnabled) {
                ForwarderForegroundService.stop(app)
                ForwardWorkScheduler.cancelWatchdog(app)
            }
        }
    }

    fun reconnectListener() {
        if (!NotificationAccessHelper.isNotificationAccessGranted(app)) {
            showSnackbar("Grant Notification Access first")
            return
        }
        NotificationAccessHelper.forceRebindListener(app)
        ForwarderForegroundService.startIfEligible(app)
        ForwardWorkScheduler.scheduleWatchdog(app)
        showSnackbar("Requested listener rebind and started foreground service")
    }

    fun startForegroundServiceNow() {
        if (ForwarderForegroundService.startIfEligible(app)) {
            showSnackbar("Foreground service started")
        } else {
            showSnackbar(ForwarderForegroundService.lastStartError.value ?: "Could not start foreground service")
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            transientState.update { it.copy(isLoadingApps = true) }
            val apps = withContext(Dispatchers.IO) {
                InstalledAppFinder.findInstalledApps(app.packageManager, app.packageName)
            }
            transientState.update { it.copy(installedApps = apps, isLoadingApps = false) }
        }
    }

    fun setForwardingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setForwardingEnabled(enabled)
            if (enabled) {
                if (NotificationAccessHelper.isNotificationAccessGranted(app)) {
                    NotificationAccessHelper.requestListenerRebind(app)
                    ForwarderForegroundService.startIfEligible(app)
                    ForwardWorkScheduler.scheduleWatchdog(app)
                }
                showSnackbar("Forwarding enabled")
            } else {
                ForwarderForegroundService.stop(app)
                ForwardWorkScheduler.cancelWatchdog(app)
                showSnackbar("Forwarding paused")
            }
        }
    }

    fun selectApp(packageName: String, appName: String) {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return
        val cleanName = appName.trim().ifEmpty {
            InstalledAppFinder.resolveAppName(app.packageManager, cleanPkg)
        }
        viewModelScope.launch {
            preferences.setSelectedApp(cleanPkg, cleanName)
            showSnackbar("Monitoring $cleanName")
        }
    }

    fun updateDestinationEmail(email: String): Boolean {
        val trimmed = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
            showSnackbar("Please enter a valid email address")
            return false
        }
        viewModelScope.launch {
            preferences.setDestinationEmail(trimmed)
            showSnackbar("Destination updated to $trimmed")
        }
        return true
    }

    fun startGmailAuthorization(onNeedsConsent: (IntentSender) -> Unit) {
        viewModelScope.launch {
            transientState.update { it.copy(isAuthorizingGmail = true) }
            val settings = preferences.getSettings()
            val hint = settings.gmailAccountEmail ?: settings.destinationEmail
            when (val result = authManager.requestAuthorizationForUi(accountEmailHint = hint)) {
                is GmailAuthUiResult.Authorized -> {
                    preferences.setEmailTransport(EmailTransport.GMAIL_OAUTH)
                    systemStatus.value = readSystemStatus()
                    showSnackbar(
                        "Signed in to Gmail${result.accountEmail?.let { " as $it" }.orEmpty()}"
                    )
                }
                is GmailAuthUiResult.NeedsConsent -> {
                    onNeedsConsent(result.intentSender)
                }
                is GmailAuthUiResult.Error -> {
                    showSnackbar(result.message)
                }
            }
            transientState.update { it.copy(isAuthorizingGmail = false) }
        }
    }

    fun handleGmailConsentActivityResult(data: Intent?) {
        viewModelScope.launch {
            transientState.update { it.copy(isAuthorizingGmail = true) }
            val fallbackEmail = preferences.getSettings().destinationEmail
            when (val result = authManager.handleConsentResult(data, fallbackEmail = fallbackEmail)) {
                is GmailAuthUiResult.Authorized -> {
                    preferences.setEmailTransport(EmailTransport.GMAIL_OAUTH)
                    systemStatus.value = readSystemStatus()
                    showSnackbar(
                        "Gmail authorized${result.accountEmail?.let { " ($it)" }.orEmpty()}"
                    )
                }
                is GmailAuthUiResult.NeedsConsent -> {
                    showSnackbar("Additional consent is required. Please try signing in again.")
                }
                is GmailAuthUiResult.Error -> {
                    showSnackbar(result.message)
                }
            }
            transientState.update { it.copy(isAuthorizingGmail = false) }
        }
    }

    fun signOutGmail() {
        viewModelScope.launch {
            authManager.signOut()
            systemStatus.value = readSystemStatus()
            showSnackbar("Signed out of Google")
        }
    }

    fun configureSmtpFallback(host: String, port: Int, username: String, appPassword: String) {
        viewModelScope.launch {
            preferences.setSmtpConfig(host = host, port = port, username = username)
            if (appPassword.isNotBlank()) {
                credentialStore.saveSmtpAppPassword(appPassword.replace(" ", ""))
            }
            preferences.setEmailTransport(EmailTransport.SMTP_FALLBACK)
            systemStatus.value = readSystemStatus()
            showSnackbar("SMTP fallback saved")
        }
    }

    fun switchToGmailOAuth() {
        viewModelScope.launch {
            preferences.setEmailTransport(EmailTransport.GMAIL_OAUTH)
            showSnackbar("Switched to Gmail API (OAuth 2.0)")
        }
    }

    fun sendTestEmail() {
        viewModelScope.launch {
            transientState.update {
                it.copy(
                    isSendingTest = true,
                    lastTestResultMessage = null,
                    lastTestSucceeded = null
                )
            }

            val settings = preferences.getSettings()
            val testNotification = EmailFormatter.createTestNotification(
                nowMillis = System.currentTimeMillis(),
                selectedAppName = settings.selectedAppName,
                selectedPackageName = settings.selectedPackageName
            )

            val enqueueResult = repository.enqueueIfNew(
                captured = testNotification,
                destinationEmail = settings.destinationEmail
            )

            if (enqueueResult !is EnqueueResult.Enqueued) {
                transientState.update { it.copy(isSendingTest = false) }
                return@launch
            }

            val recordId = enqueueResult.recordId
            val record = repository.getById(recordId)
            if (record == null) {
                transientState.update { it.copy(isSendingTest = false) }
                return@launch
            }

            repository.markSending(recordId, attemptCount = 1)

            val fromAddress = when (settings.emailTransport) {
                EmailTransport.GMAIL_OAUTH -> settings.gmailAccountEmail
                EmailTransport.SMTP_FALLBACK -> settings.smtpUsername
            }

            val sendResult = app.emailSender.send(
                EmailMessage(
                    to = record.destinationEmail,
                    from = fromAddress,
                    subject = record.subject,
                    body = record.emailBody
                )
            )

            when (sendResult) {
                is SendResult.Success -> {
                    repository.markSent(recordId)
                    transientState.update {
                        it.copy(
                            isSendingTest = false,
                            lastTestSucceeded = true,
                            lastTestResultMessage = "Sent \"[TrackTik] Test\" to ${record.destinationEmail}"
                        )
                    }
                    showSnackbar("Test email sent to ${record.destinationEmail}")
                }
                is SendResult.TransientError -> {
                    repository.markRetryPending(recordId, attemptCount = 1, error = sendResult.message)
                    ForwardWorkScheduler.enqueueDrain(app, replaceExisting = true)
                    transientState.update {
                        it.copy(
                            isSendingTest = false,
                            lastTestSucceeded = false,
                            lastTestResultMessage = "Queued for retry when online: ${sendResult.message}"
                        )
                    }
                    showSnackbar("Offline — test email queued for automatic retry")
                }
                is SendResult.PermanentError -> {
                    repository.markFailed(recordId, attemptCount = 1, error = sendResult.message)
                    transientState.update {
                        it.copy(
                            isSendingTest = false,
                            lastTestSucceeded = false,
                            lastTestResultMessage = sendResult.message
                        )
                    }
                    showSnackbar("Test email failed: ${sendResult.message}")
                }
            }
        }
    }

    fun retryQueueNow() {
        ForwardWorkScheduler.enqueueDrain(app, replaceExisting = true)
        showSnackbar("Retrying pending queue…")
    }

    fun retryFailedRecord(recordId: Long) {
        viewModelScope.launch {
            repository.retryFailedRecord(recordId)
            ForwardWorkScheduler.enqueueDrain(app, replaceExisting = true)
            showSnackbar("Re-queued item for delivery")
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            preferences.setOnboardingCompleted(true)
            transientState.update { it.copy(forceShowOnboarding = false) }
            refreshSystemStatus()
        }
    }

    fun reopenOnboarding() {
        transientState.update { it.copy(forceShowOnboarding = true) }
    }

    fun clearSnackbar() {
        transientState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        transientState.update { it.copy(snackbarMessage = message) }
    }
}

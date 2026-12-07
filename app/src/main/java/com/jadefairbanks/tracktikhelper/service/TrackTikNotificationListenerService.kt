package com.jadefairbanks.tracktikhelper.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.jadefairbanks.tracktikhelper.TrackTikForwarderApp
import com.jadefairbanks.tracktikhelper.data.prefs.ForwarderSettings
import com.jadefairbanks.tracktikhelper.data.repo.EnqueueResult
import com.jadefairbanks.tracktikhelper.domain.ExtractionOutcome
import com.jadefairbanks.tracktikhelper.domain.InstalledAppFinder
import com.jadefairbanks.tracktikhelper.domain.NotificationExtractor
import com.jadefairbanks.tracktikhelper.worker.ForwardWorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

data class ListenerDiagnostics(
    val isConnected: Boolean = false,
    val lastConnectedAtMillis: Long? = null,
    val lastDisconnectedAtMillis: Long? = null,
    val lastMonitoredEventAtMillis: Long? = null,
    val totalSystemCallbacksSeen: Int = 0
)

/**
 * NotificationListenerService that strictly filters for the user-selected TrackTik package ONLY.
 *
 * Privacy guarantee (Section 4 & AC5): notifications from any other package are ignored
 * immediately on packageName comparison before reading any notification extras, title, or body.
 * Every notification from the monitored package is logged (either forwarded or skipped with an
 * explicit reason) so misses are always diagnosable in Recent History.
 */
class TrackTikNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedSettings: ForwarderSettings = ForwarderSettings()

    @Volatile
    private var settingsLoaded: Boolean = false

    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as TrackTikForwarderApp

        // Load persisted preferences synchronously on service creation so the very first
        // onNotificationPosted() after a cold start never sees selectedPackageName == null.
        try {
            cachedSettings = runBlocking(Dispatchers.IO) { app.preferences.getSettings() }
            settingsLoaded = true
            Log.i(
                TAG,
                "Listener onCreate: forwarding=${cachedSettings.forwardingEnabled}, monitoredPkg=${cachedSettings.selectedPackageName}"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed initial synchronous settings load: ${e.message}")
        }

        serviceScope.launch {
            app.preferences.settingsFlow.collect { settings ->
                cachedSettings = settings
                settingsLoaded = true
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val now = System.currentTimeMillis()
        _isConnected.value = true
        _diagnostics.update { it.copy(isConnected = true, lastConnectedAtMillis = now) }
        Log.i(TAG, "NotificationListenerService connected")

        val app = applicationContext as TrackTikForwarderApp
        serviceScope.launch {
            val settings = app.preferences.getSettings()
            cachedSettings = settings
            settingsLoaded = true

            if (settings.forwardingEnabled) {
                ForwarderForegroundService.startIfEligible(applicationContext)
                ForwardWorkScheduler.scheduleWatchdog(applicationContext)
            }

            // Catch any recent notification from the monitored package already sitting in the
            // shade (e.g. posted during a brief disconnect or right before boot rebind).
            // The 7-day Room dedupe store guarantees already-forwarded items are not re-sent.
            val selectedPkg = settings.selectedPackageName
            if (settings.forwardingEnabled && !selectedPkg.isNullOrBlank()) {
                val active = try {
                    activeNotifications?.toList().orEmpty()
                } catch (_: Exception) {
                    emptyList()
                }
                val cutoff = now - ACTIVE_CATCHUP_WINDOW_MS
                val matching = active.filter { it.packageName == selectedPkg && it.postTime >= cutoff }
                if (matching.isNotEmpty()) {
                    Log.i(TAG, "onListenerConnected: scanning ${matching.size} active notification(s) from $selectedPkg")
                    for (sbn in matching) {
                        processMonitoredNotification(sbn, settings, active, isCatchup = true)
                    }
                }
            }

            if (app.repository.getPendingRecords().isNotEmpty()) {
                ForwardWorkScheduler.enqueueDrain(applicationContext, replaceExisting = false)
            }
        }
    }

    override fun onListenerDisconnected() {
        val now = System.currentTimeMillis()
        _isConnected.value = false
        _diagnostics.update { it.copy(isConnected = false, lastDisconnectedAtMillis = now) }
        Log.w(TAG, "NotificationListenerService disconnected")
        super.onListenerDisconnected()

        if (cachedSettings.forwardingEnabled &&
            NotificationAccessHelper.isNotificationAccessGranted(applicationContext)
        ) {
            NotificationAccessHelper.requestListenerRebind(applicationContext)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        // Increment anonymous heartbeat counter (does NOT inspect or store other apps' data).
        _diagnostics.update { it.copy(totalSystemCallbacksSeen = it.totalSystemCallbacksSeen + 1) }

        val app = applicationContext as TrackTikForwarderApp
        if (!settingsLoaded) {
            try {
                cachedSettings = runBlocking(Dispatchers.IO) { app.preferences.getSettings() }
                settingsLoaded = true
            } catch (e: Exception) {
                Log.w(TAG, "Lazy settings load failed in onNotificationPosted: ${e.message}")
            }
        }

        // Fast privacy guard: never touch extras of any app other than the selected TrackTik app.
        val settings = cachedSettings
        val selectedPkg = settings.selectedPackageName
        if (selectedPkg.isNullOrBlank() || sbn.packageName != selectedPkg) {
            return
        }

        val now = System.currentTimeMillis()
        _diagnostics.update { it.copy(lastMonitoredEventAtMillis = now) }

        val activeSnapshot = try {
            activeNotifications?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        serviceScope.launch {
            val latestSettings = app.preferences.getSettings()
            cachedSettings = latestSettings
            settingsLoaded = true
            if (latestSettings.selectedPackageName != sbn.packageName) {
                return@launch
            }
            processMonitoredNotification(sbn, latestSettings, activeSnapshot, isCatchup = false)
        }
    }

    private suspend fun processMonitoredNotification(
        sbn: StatusBarNotification,
        settings: ForwarderSettings,
        activeSnapshot: List<StatusBarNotification>,
        isCatchup: Boolean
    ) {
        val app = applicationContext as TrackTikForwarderApp
        val appName = settings.selectedAppName
            ?: InstalledAppFinder.resolveAppName(packageManager, sbn.packageName)

        val hasNonSummarySibling = hasNonSummarySiblingInSameGroup(sbn, activeSnapshot)
        val outcome = NotificationExtractor.extract(
            sbn = sbn,
            appName = appName,
            hasNonSummarySiblingInSameGroup = hasNonSummarySibling
        )

        if (!settings.forwardingEnabled) {
            val (title, body, debug) = when (outcome) {
                is ExtractionOutcome.Captured -> Triple(outcome.notification.title, outcome.notification.body, outcome.debugSummary)
                is ExtractionOutcome.Skipped -> Triple(outcome.title, outcome.body, outcome.debugSummary)
            }
            Log.i(TAG, "Skipped notification from ${sbn.packageName}: forwarding paused ($debug)")
            app.repository.recordSkipped(
                notificationKey = sbn.key,
                title = title,
                body = body,
                postTimeMillis = sbn.postTime,
                packageName = sbn.packageName,
                appName = appName,
                destinationEmail = settings.destinationEmail,
                reason = "Forwarding is paused (toggle is off)",
                diagnosticInfo = debug
            )
            return
        }

        when (outcome) {
            is ExtractionOutcome.Skipped -> {
                if (isCatchup) {
                    // Don't clutter history on reconnect catchup with skipped ongoing/summary alerts.
                    Log.d(TAG, "Catchup skipped ${sbn.key}: ${outcome.reason} (${outcome.debugSummary})")
                    return
                }
                Log.i(TAG, "Skipped notification from ${sbn.packageName}: ${outcome.reason} (${outcome.debugSummary})")
                app.repository.recordSkipped(
                    notificationKey = sbn.key,
                    title = outcome.title,
                    body = outcome.body,
                    postTimeMillis = sbn.postTime,
                    packageName = sbn.packageName,
                    appName = appName,
                    destinationEmail = settings.destinationEmail,
                    reason = outcome.reason,
                    diagnosticInfo = outcome.debugSummary
                )
            }

            is ExtractionOutcome.Captured -> {
                val diagPrefix = if (isCatchup) "catchup " else ""
                val result = app.repository.enqueueIfNew(
                    captured = outcome.notification,
                    destinationEmail = settings.destinationEmail,
                    diagnosticInfo = "$diagPrefix${outcome.debugSummary}"
                )
                when (result) {
                    is EnqueueResult.Enqueued -> {
                        Log.i(
                            TAG,
                            "Enqueued notification #${result.recordId} from ${sbn.packageName}: title=\"${outcome.notification.title}\" (${outcome.debugSummary})"
                        )
                        ForwardWorkScheduler.enqueueDrain(applicationContext, replaceExisting = true)
                    }
                    is EnqueueResult.Duplicate -> {
                        Log.i(
                            TAG,
                            "Deduped notification from ${sbn.packageName}: ${result.reason} (${outcome.debugSummary})"
                        )
                    }
                }
            }
        }
    }

    private fun hasNonSummarySiblingInSameGroup(
        sbn: StatusBarNotification,
        activeSnapshot: List<StatusBarNotification>
    ): Boolean {
        val groupKey = sbn.groupKey ?: return false
        return activeSnapshot.any { other ->
            other.packageName == sbn.packageName &&
                other.key != sbn.key &&
                other.groupKey == groupKey &&
                ((other.notification?.flags ?: 0) and Notification.FLAG_GROUP_SUMMARY) == 0
        }
    }

    override fun onDestroy() {
        _isConnected.value = false
        _diagnostics.update { it.copy(isConnected = false) }
        serviceScope.cancel()
        Log.i(TAG, "NotificationListenerService destroyed")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TrackTikForwarder"
        private const val ACTIVE_CATCHUP_WINDOW_MS = 24L * 60L * 60L * 1000L

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _diagnostics = MutableStateFlow(ListenerDiagnostics())
        val diagnostics: StateFlow<ListenerDiagnostics> = _diagnostics.asStateFlow()
    }
}

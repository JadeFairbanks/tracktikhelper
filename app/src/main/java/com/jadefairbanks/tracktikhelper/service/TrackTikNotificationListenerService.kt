package com.jadefairbanks.tracktikhelper.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.jadefairbanks.tracktikhelper.TrackTikForwarderApp
import com.jadefairbanks.tracktikhelper.data.prefs.ForwarderSettings
import com.jadefairbanks.tracktikhelper.data.repo.EnqueueResult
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
import kotlinx.coroutines.launch

/**
 * NotificationListenerService that strictly filters for the user-selected TrackTik package ONLY.
 *
 * Privacy guarantee (Section 4 & AC5): notifications from any other package are ignored
 * immediately on packageName comparison before reading any notification extras, title, or body.
 */
class TrackTikNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedSettings: ForwarderSettings = ForwarderSettings()

    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as TrackTikForwarderApp
        serviceScope.launch {
            app.preferences.settingsFlow.collect { settings ->
                cachedSettings = settings
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        val app = applicationContext as TrackTikForwarderApp
        serviceScope.launch {
            val settings = app.preferences.getSettings()
            cachedSettings = settings
            if (settings.forwardingEnabled) {
                ForwarderForegroundService.startIfEligible(applicationContext)
            }
            if (app.repository.getPendingRecords().isNotEmpty()) {
                ForwardWorkScheduler.enqueueDrain(applicationContext, replaceExisting = false)
            }
        }
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        super.onListenerDisconnected()
        if (cachedSettings.forwardingEnabled &&
            NotificationAccessHelper.isNotificationAccessGranted(applicationContext)
        ) {
            NotificationAccessHelper.requestListenerRebind(applicationContext)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        // Fast privacy guard: never touch extras of any app other than the selected TrackTik app.
        val settings = cachedSettings
        val selectedPkg = settings.selectedPackageName
        if (!settings.forwardingEnabled || selectedPkg.isNullOrBlank()) {
            return
        }
        if (sbn.packageName != selectedPkg) {
            return
        }

        val appName = settings.selectedAppName
            ?: InstalledAppFinder.resolveAppName(packageManager, selectedPkg)

        val captured = NotificationExtractor.extract(sbn, appName) ?: return

        val app = applicationContext as TrackTikForwarderApp
        serviceScope.launch {
            val latestSettings = app.preferences.getSettings()
            if (!latestSettings.forwardingEnabled || latestSettings.selectedPackageName != captured.packageName) {
                return@launch
            }
            val result = app.repository.enqueueIfNew(
                captured = captured,
                destinationEmail = latestSettings.destinationEmail
            )
            if (result is EnqueueResult.Enqueued) {
                ForwardWorkScheduler.enqueueDrain(applicationContext, replaceExisting = true)
            }
        }
    }

    override fun onDestroy() {
        _isConnected.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}

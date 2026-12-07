package com.jadefairbanks.tracktikhelper.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.jadefairbanks.tracktikhelper.TrackTikForwarderApp
import com.jadefairbanks.tracktikhelper.service.ForwarderForegroundService
import com.jadefairbanks.tracktikhelper.service.NotificationAccessHelper
import com.jadefairbanks.tracktikhelper.service.TrackTikNotificationListenerService

/**
 * Periodic WorkManager watchdog (runs every 15 minutes) that verifies the NotificationListenerService
 * is bound and ForwarderForegroundService is running whenever forwarding is enabled, requesting a
 * rebind if Android killed or unbound the listener.
 */
class ListenerWatchdogWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as TrackTikForwarderApp
        val settings = app.preferences.getSettings()
        if (!settings.forwardingEnabled) {
            return Result.success()
        }

        if (NotificationAccessHelper.isNotificationAccessGranted(applicationContext)) {
            if (!TrackTikNotificationListenerService.isConnected.value) {
                Log.w(TAG, "Watchdog: listener not connected; requesting rebind")
                NotificationAccessHelper.requestListenerRebind(applicationContext)
            }
            if (!ForwarderForegroundService.isRunning.value) {
                Log.w(TAG, "Watchdog: foreground service not running; attempting start")
                ForwarderForegroundService.startIfEligible(applicationContext)
            }
        }

        if (app.repository.getPendingRecords().isNotEmpty()) {
            ForwardWorkScheduler.enqueueDrain(applicationContext, replaceExisting = false)
        }

        return Result.success()
    }

    companion object {
        private const val TAG = "TrackTikForwarder"
    }
}

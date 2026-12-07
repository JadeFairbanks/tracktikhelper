package com.jadefairbanks.tracktikhelper.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jadefairbanks.tracktikhelper.TrackTikForwarderApp
import com.jadefairbanks.tracktikhelper.worker.ForwardWorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restores listener binding, foreground service, periodic watchdog, and pending queue processing
 * after reboot or app update without requiring the user to open the app (FR8, AC4).
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val app = appContext as? TrackTikForwarderApp
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = app.preferences.getSettings()
                if (settings.forwardingEnabled &&
                    NotificationAccessHelper.isNotificationAccessGranted(appContext)
                ) {
                    if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                        NotificationAccessHelper.forceRebindListener(appContext)
                    } else {
                        NotificationAccessHelper.requestListenerRebind(appContext)
                    }
                    ForwarderForegroundService.startIfEligible(appContext)
                    ForwardWorkScheduler.scheduleWatchdog(appContext)
                }

                if (app.repository.getPendingRecords().isNotEmpty()) {
                    ForwardWorkScheduler.enqueueDrain(appContext, replaceExisting = false)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

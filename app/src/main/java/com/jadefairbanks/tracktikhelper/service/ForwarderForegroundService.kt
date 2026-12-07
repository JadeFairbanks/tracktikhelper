package com.jadefairbanks.tracktikhelper.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jadefairbanks.tracktikhelper.MainActivity
import com.jadefairbanks.tracktikhelper.R
import com.jadefairbanks.tracktikhelper.TrackTikForwarderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Low-priority foreground service (FR7) displaying "Forwarding TrackTik notifications"
 * so Android does not kill the listener process in the background. Also periodically checks
 * that TrackTikNotificationListenerService remains bound and requests rebind if disconnected.
 */
class ForwarderForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var heartbeatJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Log.i(TAG, "ForwarderForegroundService stopping on request")
            _isRunning.value = false
            _lastStartError.value = null
            heartbeatJob?.cancel()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            _isRunning.value = true
            _lastStartError.value = null
            Log.i(TAG, "ForwarderForegroundService started in foreground")
        } catch (e: Exception) {
            val msg = "Foreground service failed to start: ${e.javaClass.simpleName}: ${e.localizedMessage}"
            Log.e(TAG, msg, e)
            _isRunning.value = false
            _lastStartError.value = msg
            stopSelf()
            return START_NOT_STICKY
        }

        if (!TrackTikNotificationListenerService.isConnected.value &&
            NotificationAccessHelper.isNotificationAccessGranted(applicationContext)
        ) {
            NotificationAccessHelper.requestListenerRebind(applicationContext)
        }

        startListenerWatchdogLoop()
        return START_STICKY
    }

    private fun startListenerWatchdogLoop() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = serviceScope.launch {
            while (isActive) {
                delay(HEARTBEAT_INTERVAL_MS)
                val app = applicationContext as? TrackTikForwarderApp ?: continue
                val settings = app.preferences.getSettings()
                if (!settings.forwardingEnabled) {
                    stop(applicationContext)
                    break
                }
                if (NotificationAccessHelper.isNotificationAccessGranted(applicationContext) &&
                    !TrackTikNotificationListenerService.isConnected.value
                ) {
                    Log.w(TAG, "Foreground watchdog detected disconnected listener; requesting rebind")
                    NotificationAccessHelper.requestListenerRebind(applicationContext)
                }
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.i(TAG, "App task removed from Recents; keeping listener alive")
        if (NotificationAccessHelper.isNotificationAccessGranted(applicationContext) &&
            !TrackTikNotificationListenerService.isConnected.value
        ) {
            NotificationAccessHelper.requestListenerRebind(applicationContext)
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        heartbeatJob?.cancel()
        serviceScope.cancel()
        Log.i(TAG, "ForwarderForegroundService destroyed")
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.fgs_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.fgs_channel_description)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.fgs_notification_title))
            .setContentText(getString(R.string.fgs_notification_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val TAG = "TrackTikForwarder"
        private const val CHANNEL_ID = "tracktik_forwarder_service"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.jadefairbanks.tracktikhelper.action.STOP_FGS"
        private const val HEARTBEAT_INTERVAL_MS = 5L * 60L * 1000L

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lastStartError = MutableStateFlow<String?>(null)
        val lastStartError: StateFlow<String?> = _lastStartError.asStateFlow()

        fun startIfEligible(context: Context): Boolean {
            if (!NotificationAccessHelper.isNotificationAccessGranted(context)) {
                _lastStartError.value = "Notification Access not granted"
                return false
            }
            val intent = Intent(context.applicationContext, ForwarderForegroundService::class.java)
            return try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
                _lastStartError.value = null
                true
            } catch (e: Exception) {
                val msg = "Could not start foreground service: ${e.javaClass.simpleName}: ${e.localizedMessage}"
                Log.w(TAG, msg, e)
                _lastStartError.value = msg
                false
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, ForwarderForegroundService::class.java)
                .setAction(ACTION_STOP)
            try {
                context.applicationContext.stopService(intent)
            } catch (_: Exception) {
            }
            _isRunning.value = false
            _lastStartError.value = null
        }
    }
}

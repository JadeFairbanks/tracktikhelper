package com.jadefairbanks.tracktikhelper.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.app.NotificationManagerCompat

object NotificationAccessHelper {
    private const val TAG = "TrackTikForwarder"

    fun isNotificationAccessGranted(context: Context): Boolean {
        return NotificationManagerCompat
            .getEnabledListenerPackages(context.applicationContext)
            .contains(context.packageName)
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun buildNotificationAccessSettingsIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    fun buildBatteryOptimizationIntent(context: Context): Intent {
        val requestIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
        return if (requestIntent.resolveActivity(context.packageManager) != null) {
            requestIntent
        } else {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
    }

    fun requestListenerRebind(context: Context) {
        if (!isNotificationAccessGranted(context)) return
        try {
            val componentName = ComponentName(
                context.applicationContext,
                TrackTikNotificationListenerService::class.java
            )
            NotificationListenerService.requestRebind(componentName)
            Log.i(TAG, "Requested NotificationListenerService rebind")
        } catch (e: Exception) {
            Log.w(TAG, "requestRebind failed: ${e.message}")
        }
    }

    /**
     * Forces Android's NotificationManagerService to re-bind the listener by toggling the
     * service component disabled -> enabled, followed by requestRebind(). This recovers from
     * an AOSP/Pixel quirk where sideloaded APK installs leave the listener unbound until toggled.
     */
    fun forceRebindListener(context: Context) {
        if (!isNotificationAccessGranted(context)) return
        val appContext = context.applicationContext
        val componentName = ComponentName(appContext, TrackTikNotificationListenerService::class.java)
        try {
            val pm = appContext.packageManager
            pm.setComponentEnabledSetting(
                componentName,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                componentName,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            Log.i(TAG, "Toggled NotificationListenerService component to force rebind")
        } catch (e: Exception) {
            Log.w(TAG, "Component toggle failed: ${e.message}")
        }
        requestListenerRebind(appContext)
    }
}

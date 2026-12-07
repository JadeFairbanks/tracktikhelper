package com.jadefairbanks.tracktikhelper

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jadefairbanks.tracktikhelper.service.NotificationAccessHelper
import com.jadefairbanks.tracktikhelper.ui.MainViewModel
import com.jadefairbanks.tracktikhelper.ui.screens.MainScreen
import com.jadefairbanks.tracktikhelper.ui.screens.OnboardingScreen
import com.jadefairbanks.tracktikhelper.ui.theme.TrackTikForwarderTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            TrackTikForwarderTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                val gmailConsentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { activityResult ->
                    viewModel.handleGmailConsentActivityResult(activityResult.data)
                }

                val postNotificationsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {
                    viewModel.refreshSystemStatus()
                }

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshSystemStatus()
                }

                LaunchedEffect(uiState.transient.snackbarMessage) {
                    val message = uiState.transient.snackbarMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(message)
                    viewModel.clearSnackbar()
                }

                val openNotificationAccess: () -> Unit = {
                    startActivity(NotificationAccessHelper.buildNotificationAccessSettingsIntent())
                }

                val requestBatteryExemption: () -> Unit = {
                    startActivity(NotificationAccessHelper.buildBatteryOptimizationIntent(this))
                }

                val requestPostNotifications: () -> Unit = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        postNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                val triggerGmailSignIn: () -> Unit = {
                    viewModel.startGmailAuthorization { intentSender ->
                        gmailConsentLauncher.launch(
                            IntentSenderRequest.Builder(intentSender).build()
                        )
                    }
                }

                if (uiState.showOnboarding) {
                    OnboardingScreen(
                        uiState = uiState,
                        snackbarHostState = snackbarHostState,
                        onOpenNotificationAccess = openNotificationAccess,
                        onRequestPostNotifications = requestPostNotifications,
                        onRequestBatteryExemption = requestBatteryExemption,
                        onSelectApp = viewModel::selectApp,
                        onRefreshApps = viewModel::refreshInstalledApps,
                        onDestinationEmailChange = viewModel::updateDestinationEmail,
                        onSignInGmail = triggerGmailSignIn,
                        onSaveSmtpFallback = viewModel::configureSmtpFallback,
                        onSendTestEmail = viewModel::sendTestEmail,
                        onComplete = viewModel::completeOnboarding
                    )
                } else {
                    MainScreen(
                        uiState = uiState,
                        snackbarHostState = snackbarHostState,
                        onToggleForwarding = viewModel::setForwardingEnabled,
                        onOpenNotificationAccess = openNotificationAccess,
                        onRequestPostNotifications = requestPostNotifications,
                        onRequestBatteryExemption = requestBatteryExemption,
                        onReconnectListener = viewModel::reconnectListener,
                        onStartForegroundService = viewModel::startForegroundServiceNow,
                        onSelectApp = viewModel::selectApp,
                        onRefreshApps = viewModel::refreshInstalledApps,
                        onUpdateDestinationEmail = viewModel::updateDestinationEmail,
                        onSignInGmail = triggerGmailSignIn,
                        onSignOutGmail = viewModel::signOutGmail,
                        onSaveSmtpFallback = viewModel::configureSmtpFallback,
                        onSwitchToGmailOAuth = viewModel::switchToGmailOAuth,
                        onSendTestEmail = viewModel::sendTestEmail,
                        onRetryQueueNow = viewModel::retryQueueNow,
                        onRetryRecord = viewModel::retryFailedRecord,
                        onReopenOnboarding = viewModel::reopenOnboarding
                    )
                }
            }
        }
    }
}

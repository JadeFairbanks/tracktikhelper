package com.jadefairbanks.tracktikhelper.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jadefairbanks.tracktikhelper.data.db.ForwardRecordEntity
import com.jadefairbanks.tracktikhelper.data.db.ForwardStatus
import com.jadefairbanks.tracktikhelper.data.prefs.EmailTransport
import com.jadefairbanks.tracktikhelper.domain.EmailFormatter
import com.jadefairbanks.tracktikhelper.ui.MainUiState
import com.jadefairbanks.tracktikhelper.ui.components.AppPickerDialog
import com.jadefairbanks.tracktikhelper.ui.components.SmtpConfigDialog
import com.jadefairbanks.tracktikhelper.ui.theme.StatusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: MainUiState,
    snackbarHostState: SnackbarHostState,
    onToggleForwarding: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onReconnectListener: () -> Unit,
    onStartForegroundService: () -> Unit,
    onSelectApp: (packageName: String, appName: String) -> Unit,
    onRefreshApps: () -> Unit,
    onUpdateDestinationEmail: (String) -> Boolean,
    onSignInGmail: () -> Unit,
    onSignOutGmail: () -> Unit,
    onSaveSmtpFallback: (host: String, port: Int, username: String, appPassword: String) -> Unit,
    onSwitchToGmailOAuth: () -> Unit,
    onSendTestEmail: () -> Unit,
    onRetryQueueNow: () -> Unit,
    onRetryRecord: (Long) -> Unit,
    onReopenOnboarding: () -> Unit
) {
    var showAppPicker by remember { mutableStateOf(false) }
    var showEmailDialog by remember { mutableStateOf(false) }
    var showSmtpDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TrackTik Forwarder") },
                actions = {
                    IconButton(onClick = onReopenOnboarding) {
                        Icon(Icons.Default.Tune, contentDescription = "Run Setup Wizard")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                StatusControlCard(
                    uiState = uiState,
                    onToggleForwarding = onToggleForwarding,
                    onOpenNotificationAccess = onOpenNotificationAccess,
                    onRequestPostNotifications = onRequestPostNotifications,
                    onRequestBatteryExemption = onRequestBatteryExemption,
                    onReconnectListener = onReconnectListener,
                    onStartForegroundService = onStartForegroundService,
                    onRetryQueueNow = onRetryQueueNow
                )
            }

            item {
                MonitoredAppCard(
                    uiState = uiState,
                    onChangeApp = {
                        onRefreshApps()
                        showAppPicker = true
                    }
                )
            }

            item {
                EmailSettingsCard(
                    uiState = uiState,
                    onEditDestination = { showEmailDialog = true },
                    onSignInGmail = onSignInGmail,
                    onSignOutGmail = onSignOutGmail,
                    onOpenSmtpDialog = { showSmtpDialog = true },
                    onSwitchToGmailOAuth = onSwitchToGmailOAuth,
                    onSendTestEmail = onSendTestEmail
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent History & Listener Log",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Last ${uiState.recentHistory.size} of 30",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uiState.recentHistory.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No monitored notifications seen yet. Every notification posted by your selected TrackTik app (forwarded or skipped) will appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(uiState.recentHistory, key = { it.id }) { record ->
                    HistoryItemCard(
                        record = record,
                        onRetry = { onRetryRecord(record.id) }
                    )
                }
            }
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            installedApps = uiState.transient.installedApps,
            selectedPackageName = uiState.settings.selectedPackageName,
            onSelect = onSelectApp,
            onDismiss = { showAppPicker = false }
        )
    }

    if (showEmailDialog) {
        EditEmailDialog(
            currentEmail = uiState.settings.destinationEmail,
            onSave = { newEmail ->
                if (onUpdateDestinationEmail(newEmail)) {
                    showEmailDialog = false
                }
            },
            onDismiss = { showEmailDialog = false }
        )
    }

    if (showSmtpDialog) {
        SmtpConfigDialog(
            initialHost = uiState.settings.smtpHost,
            initialPort = uiState.settings.smtpPort,
            initialUsername = uiState.settings.smtpUsername ?: uiState.settings.destinationEmail,
            hasSavedPassword = uiState.system.hasSmtpPassword,
            onSave = onSaveSmtpFallback,
            onDismiss = { showSmtpDialog = false }
        )
    }
}

@Composable
private fun StatusControlCard(
    uiState: MainUiState,
    onToggleForwarding: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onReconnectListener: () -> Unit,
    onStartForegroundService: () -> Unit,
    onRetryQueueNow: () -> Unit
) {
    val (statusLabel, badgeBg, badgeFg) = when {
        !uiState.settings.forwardingEnabled ->
            Triple("Paused", StatusColors.NeutralBg, StatusColors.NeutralFg)
        !uiState.system.notificationAccessGranted ->
            Triple("Needs Notification Access", StatusColors.ErrorBg, StatusColors.ErrorFg)
        uiState.settings.selectedPackageName.isNullOrBlank() ->
            Triple("Select TrackTik App", StatusColors.WarningBg, StatusColors.WarningFg)
        !uiState.isEmailConfigured ->
            Triple("Sign In Required", StatusColors.WarningBg, StatusColors.WarningFg)
        uiState.isListenerConnected && uiState.isForegroundServiceRunning ->
            Triple("Listener Active", StatusColors.SuccessBg, StatusColors.SuccessFg)
        uiState.isListenerConnected ->
            Triple("Listener Bound (FGS Stopped)", StatusColors.WarningBg, StatusColors.WarningFg)
        else ->
            Triple("Listener Disconnected", StatusColors.ErrorBg, StatusColors.ErrorFg)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Forwarding Status",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill(label = statusLabel, bg = badgeBg, fg = badgeFg)
                }
                Switch(
                    checked = uiState.settings.forwardingEnabled,
                    onCheckedChange = onToggleForwarding
                )
            }

            HorizontalDivider()

            // Listener Service Binding row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (uiState.isListenerConnected) {
                            Icons.Default.CheckCircle
                        } else {
                            Icons.Default.ErrorOutline
                        },
                        contentDescription = null,
                        tint = if (uiState.isListenerConnected) StatusColors.SuccessFg else StatusColors.ErrorFg
                    )
                    Column {
                        Text(
                            text = "Notification Listener",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        val diag = uiState.listenerDiagnostics
                        val detail = if (uiState.isListenerConnected) {
                            val connectedAt = diag.lastConnectedAtMillis?.let { EmailFormatter.formatTimestamp(it) }
                            "Bound • ${diag.totalSystemCallbacksSeen} OS callback(s) since launch" +
                                (connectedAt?.let { "\nConnected: $it" }.orEmpty())
                        } else {
                            "Not bound by Android — tap Reconnect"
                        }
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = onReconnectListener) {
                    Text("Reconnect")
                }
            }

            // Foreground Service status row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (uiState.isForegroundServiceRunning) {
                            Icons.Default.NotificationsActive
                        } else {
                            Icons.Default.NotificationsOff
                        },
                        contentDescription = null,
                        tint = if (uiState.isForegroundServiceRunning) StatusColors.SuccessFg else StatusColors.WarningFg
                    )
                    Column {
                        Text(
                            text = "Background Keep-Alive Service",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        val fgsDetail = when {
                            uiState.isForegroundServiceRunning ->
                                "Running (\"Forwarding TrackTik notifications\")"
                            !uiState.foregroundServiceError.isNullOrBlank() ->
                                uiState.foregroundServiceError
                            else ->
                                "Not running — tap Start"
                        }
                        Text(
                            text = fgsDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!uiState.foregroundServiceError.isNullOrBlank()) {
                                StatusColors.ErrorFg
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                if (!uiState.isForegroundServiceRunning && uiState.settings.forwardingEnabled) {
                    TextButton(onClick = onStartForegroundService) {
                        Text("Start")
                    }
                }
            }

            // Notification Access row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (uiState.system.notificationAccessGranted) {
                            Icons.Default.CheckCircle
                        } else {
                            Icons.Default.NotificationsOff
                        },
                        contentDescription = null,
                        tint = if (uiState.system.notificationAccessGranted) {
                            StatusColors.SuccessFg
                        } else {
                            StatusColors.ErrorFg
                        }
                    )
                    Column {
                        Text(
                            text = "Notification Access",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (uiState.system.notificationAccessGranted) "Granted" else "Not granted — tap to enable",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = onOpenNotificationAccess) {
                    Text(if (uiState.system.notificationAccessGranted) "Settings" else "Grant")
                }
            }

            // POST_NOTIFICATIONS warning if denied on Android 13+
            if (!uiState.system.postNotificationsGranted) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsOff,
                            contentDescription = null,
                            tint = StatusColors.WarningFg
                        )
                        Column {
                            Text(
                                text = "Status Notification Permission",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Required on Android 13+ to show the persistent forwarding notification",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = onRequestPostNotifications) {
                        Text("Allow")
                    }
                }
            }

            // Battery optimization warning if not exempt
            if (!uiState.system.batteryOptimizationIgnored) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BatteryAlert,
                            contentDescription = null,
                            tint = StatusColors.WarningFg
                        )
                        Column {
                            Text(
                                text = "Battery Optimization",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Exempt this app so Android won't kill the listener",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = onRequestBatteryExemption) {
                        Text("Exempt")
                    }
                }
            }

            HorizontalDivider()

            // Last forwarded + pending count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Last forwarded",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val last = uiState.lastSent
                    if (last != null) {
                        Text(
                            text = last.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = EmailFormatter.formatTimestamp(last.sentAtMillis ?: last.postTimeMillis),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "None yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Pending queue",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = uiState.pendingCount.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (uiState.pendingCount > 0) StatusColors.WarningFg else MaterialTheme.colorScheme.onSurface
                    )
                    if (uiState.pendingCount > 0) {
                        TextButton(onClick = onRetryQueueNow, contentPadding = PaddingValues(0.dp)) {
                            Text("Retry now")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonitoredAppCard(
    uiState: MainUiState,
    onChangeApp: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.PhoneAndroid,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Monitored App",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = uiState.settings.selectedAppName ?: "Not selected",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = uiState.settings.selectedPackageName ?: "Tap Change to select TrackTik",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FilledTonalButton(onClick = onChangeApp) {
                Text("Change")
            }
        }
    }
}

@Composable
private fun EmailSettingsCard(
    uiState: MainUiState,
    onEditDestination: () -> Unit,
    onSignInGmail: () -> Unit,
    onSignOutGmail: () -> Unit,
    onOpenSmtpDialog: () -> Unit,
    onSwitchToGmailOAuth: () -> Unit,
    onSendTestEmail: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Email,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Destination Email",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = uiState.settings.destinationEmail,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                IconButton(onClick = onEditDestination) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit destination email")
                }
            }

            HorizontalDivider()

            val isSmtp = uiState.settings.emailTransport == EmailTransport.SMTP_FALLBACK
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isSmtp) "Sender: SMTP Fallback" else "Sender: Gmail API (OAuth 2.0)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when {
                        isSmtp -> "${uiState.settings.smtpUsername ?: "Not set"} (${uiState.settings.smtpHost}:${uiState.settings.smtpPort})"
                        !uiState.settings.gmailAccountEmail.isNullOrBlank() ->
                            "Signed in as ${uiState.settings.gmailAccountEmail}"
                        uiState.system.hasGmailToken ->
                            "Signed in with Google (gmail.send)"
                        else ->
                            "Not signed in — tap Sign in with Google"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isSmtp) {
                        OutlinedButton(
                            onClick = onSignInGmail,
                            enabled = !uiState.transient.isAuthorizingGmail
                        ) {
                            Text(if (uiState.isEmailConfigured) "Reconnect Google" else "Sign in with Google")
                        }
                        if (uiState.isEmailConfigured) {
                            TextButton(onClick = onSignOutGmail) {
                                Text("Sign out")
                            }
                        }
                    } else {
                        OutlinedButton(onClick = onOpenSmtpDialog) {
                            Text("Edit SMTP")
                        }
                        TextButton(onClick = onSwitchToGmailOAuth) {
                            Text("Use Gmail OAuth")
                        }
                    }
                }
                if (!isSmtp) {
                    TextButton(
                        onClick = onOpenSmtpDialog,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Configure SMTP fallback (Gmail App Password)")
                    }
                }
            }

            HorizontalDivider()

            Button(
                onClick = onSendTestEmail,
                enabled = !uiState.transient.isSendingTest,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (uiState.transient.isSendingTest) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Sending [TrackTik] Test…")
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Send Test Email ([TrackTik] Test)")
                }
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    record: ForwardRecordEntity,
    onRetry: () -> Unit
) {
    val isSkipped = record.status == ForwardStatus.SKIPPED
    val (label, bg, fg) = when (record.status) {
        ForwardStatus.SENT -> Triple("Sent", StatusColors.SuccessBg, StatusColors.SuccessFg)
        ForwardStatus.SENDING -> Triple("Sending", StatusColors.WarningBg, StatusColors.WarningFg)
        ForwardStatus.PENDING -> Triple(
            if (record.attemptCount > 0) "Queued (retry #${record.attemptCount})" else "Queued",
            StatusColors.WarningBg,
            StatusColors.WarningFg
        )
        ForwardStatus.SKIPPED -> Triple("Skipped", StatusColors.InfoBg, StatusColors.InfoFg)
        else -> Triple("Failed", StatusColors.ErrorBg, StatusColors.ErrorFg)
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSkipped) record.title else record.subject,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatusPill(label = label, bg = bg, fg = fg)
            }

            if (record.body.isNotBlank()) {
                Text(
                    text = record.body,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = EmailFormatter.formatTimestamp(record.postTimeMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!record.lastError.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isSkipped) Icons.Default.Info else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = if (isSkipped) StatusColors.InfoFg else StatusColors.ErrorFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isSkipped) "Skip reason: ${record.lastError}" else record.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSkipped) StatusColors.InfoFg else StatusColors.ErrorFg,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (!record.diagnosticInfo.isNullOrBlank()) {
                Text(
                    text = record.diagnosticInfo,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (record.status == ForwardStatus.FAILED) {
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, bg: Color, fg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun EditEmailDialog(
    currentEmail: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(currentEmail) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Destination Email") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("Forward notifications to") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

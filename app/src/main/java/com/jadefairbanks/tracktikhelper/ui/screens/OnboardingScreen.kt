package com.jadefairbanks.tracktikhelper.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jadefairbanks.tracktikhelper.data.prefs.EmailTransport
import com.jadefairbanks.tracktikhelper.ui.MainUiState
import com.jadefairbanks.tracktikhelper.ui.components.AppPickerDialog
import com.jadefairbanks.tracktikhelper.ui.components.SmtpConfigDialog
import com.jadefairbanks.tracktikhelper.ui.theme.StatusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    uiState: MainUiState,
    snackbarHostState: SnackbarHostState,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onSelectApp: (packageName: String, appName: String) -> Unit,
    onRefreshApps: () -> Unit,
    onDestinationEmailChange: (String) -> Boolean,
    onSignInGmail: () -> Unit,
    onSaveSmtpFallback: (host: String, port: Int, username: String, appPassword: String) -> Unit,
    onSendTestEmail: () -> Unit,
    onComplete: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showSmtpDialog by remember { mutableStateOf(false) }
    var emailDraft by rememberSaveable(uiState.settings.destinationEmail) {
        mutableStateOf(uiState.settings.destinationEmail)
    }

    val totalSteps = 4

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Setup TrackTik Forwarder") },
                actions = {
                    TextButton(onClick = onComplete) {
                        Text("Skip")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Step ${step + 1} of $totalSteps",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / totalSteps.toFloat() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (step) {
                    0 -> StepPermissions(
                        uiState = uiState,
                        onOpenNotificationAccess = onOpenNotificationAccess,
                        onRequestPostNotifications = onRequestPostNotifications,
                        onRequestBatteryExemption = onRequestBatteryExemption
                    )
                    1 -> StepConfirmTrackTikApp(
                        uiState = uiState,
                        onSelectApp = onSelectApp,
                        onOpenPicker = {
                            onRefreshApps()
                            showAppPicker = true
                        }
                    )
                    2 -> StepConnectEmail(
                        uiState = uiState,
                        emailDraft = emailDraft,
                        onEmailDraftChange = { emailDraft = it },
                        onSaveEmail = { onDestinationEmailChange(emailDraft) },
                        onSignInGmail = onSignInGmail,
                        onOpenSmtpDialog = { showSmtpDialog = true }
                    )
                    3 -> StepSendTest(
                        uiState = uiState,
                        onSendTestEmail = onSendTestEmail
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) {
                    OutlinedButton(onClick = { step -= 1 }) {
                        Text("Back")
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                if (step < totalSteps - 1) {
                    Button(
                        onClick = {
                            if (step == 2 && emailDraft.trim() != uiState.settings.destinationEmail) {
                                if (!onDestinationEmailChange(emailDraft)) return@Button
                            }
                            step += 1
                        }
                    ) {
                        Text("Next")
                    }
                } else {
                    Button(onClick = onComplete) {
                        Text("Finish Setup")
                    }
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
private fun StepPermissions(
    uiState: MainUiState,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBatteryExemption: () -> Unit
) {
    Text(
        text = "1. Grant Permissions",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )
    Text(
        text = "TrackTik Forwarder only reads notifications from the TrackTik app you select. No other app's notifications are ever read or stored.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    PermissionCard(
        icon = Icons.Default.NotificationsActive,
        title = "Notification Access (Required)",
        description = "Allows Android to deliver TrackTik notifications to this forwarder.",
        granted = uiState.system.notificationAccessGranted,
        actionLabel = if (uiState.system.notificationAccessGranted) "Granted" else "Open Notification Access",
        onClick = onOpenNotificationAccess
    )

    PermissionCard(
        icon = Icons.Default.BatteryChargingFull,
        title = "Battery Optimization Exemption (Recommended)",
        description = "Prevents Android from putting the listener to sleep so shift changes are forwarded reliably.",
        granted = uiState.system.batteryOptimizationIgnored,
        actionLabel = if (uiState.system.batteryOptimizationIgnored) "Exempt" else "Exempt from Battery Optimization",
        onClick = onRequestBatteryExemption
    )

    if (!uiState.system.postNotificationsGranted) {
        PermissionCard(
            icon = Icons.Default.NotificationsActive,
            title = "Foreground Status Notification",
            description = "Shows the low-priority \"Forwarding TrackTik notifications\" status indicator.",
            granted = uiState.system.postNotificationsGranted,
            actionLabel = "Allow Notification",
            onClick = onRequestPostNotifications
        )
    }
}

@Composable
private fun PermissionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (granted) Icons.Default.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) StatusColors.SuccessFg else MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!granted) {
                FilledTonalButton(onClick = onClick) {
                    Text(actionLabel)
                }
            } else {
                Surface(
                    color = StatusColors.SuccessBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = actionLabel,
                        color = StatusColors.SuccessFg,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StepConfirmTrackTikApp(
    uiState: MainUiState,
    onSelectApp: (packageName: String, appName: String) -> Unit,
    onOpenPicker: () -> Unit
) {
    val trackTikCandidates = remember(uiState.transient.installedApps) {
        uiState.transient.installedApps.filter { it.isTrackTikMatch }
    }

    Text(
        text = "2. Confirm the TrackTik App",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )
    Text(
        text = "Only notifications from the app selected below will be forwarded.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (uiState.transient.isLoadingApps) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text("Scanning installed apps for TrackTik…")
        }
    } else if (trackTikCandidates.isNotEmpty()) {
        Text(
            text = "Detected TrackTik app${if (trackTikCandidates.size > 1) "s" else ""}:",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        trackTikCandidates.forEach { candidate ->
            val selected = candidate.packageName == uiState.settings.selectedPackageName
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectApp(candidate.packageName, candidate.appName) },
                border = if (selected) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                } else {
                    CardDefaults.outlinedCardBorder()
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = candidate.appName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = candidate.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        TextButton(onClick = { onSelectApp(candidate.packageName, candidate.appName) }) {
                            Text("Select")
                        }
                    }
                }
            }
        }
    } else {
        Card(
            colors = CardDefaults.cardColors(containerColor = StatusColors.WarningBg),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "No installed app matched \"tracktik\"",
                    style = MaterialTheme.typography.titleSmall,
                    color = StatusColors.WarningFg,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pick an app from your installed apps list or enter the TrackTik package name manually.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusColors.WarningFg
                )
            }
        }
    }

    if (!uiState.settings.selectedPackageName.isNullOrBlank()) {
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.PhoneAndroid, contentDescription = null)
                Column {
                    Text(
                        text = "Selected: ${uiState.settings.selectedAppName ?: uiState.settings.selectedPackageName}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = uiState.settings.selectedPackageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    OutlinedButton(onClick = onOpenPicker, modifier = Modifier.fillMaxWidth()) {
        Text("Browse All Apps or Enter Package Manually")
    }
}

@Composable
private fun StepConnectEmail(
    uiState: MainUiState,
    emailDraft: String,
    onEmailDraftChange: (String) -> Unit,
    onSaveEmail: () -> Unit,
    onSignInGmail: () -> Unit,
    onOpenSmtpDialog: () -> Unit
) {
    Text(
        text = "3. Sign In with Google",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )
    Text(
        text = "Authorize Gmail send access so notifications can be forwarded directly from your Gmail account to Muse.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    OutlinedTextField(
        value = emailDraft,
        onValueChange = onEmailDraftChange,
        label = { Text("Destination email") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (emailDraft.trim() != uiState.settings.destinationEmail) {
        TextButton(onClick = onSaveEmail) {
            Text("Save destination email")
        }
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (uiState.isEmailConfigured) Icons.Default.CheckCircle else Icons.Default.Email,
                    contentDescription = null,
                    tint = if (uiState.isEmailConfigured) StatusColors.SuccessFg else MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            uiState.settings.emailTransport == EmailTransport.SMTP_FALLBACK && uiState.isEmailConfigured ->
                                "SMTP Fallback Configured"
                            uiState.isEmailConfigured ->
                                "Gmail Connected"
                            else ->
                                "Gmail API (OAuth 2.0 — gmail.send)"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val subtitle = when {
                        uiState.settings.emailTransport == EmailTransport.SMTP_FALLBACK ->
                            uiState.settings.smtpUsername ?: "Not configured"
                        !uiState.settings.gmailAccountEmail.isNullOrBlank() ->
                            uiState.settings.gmailAccountEmail
                        uiState.system.hasGmailToken ->
                            "Authorized via Google OAuth"
                        else ->
                            "Sign in with jadefairbanks98@gmail.com"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onSignInGmail,
                enabled = !uiState.transient.isAuthorizingGmail,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (uiState.transient.isAuthorizingGmail) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (uiState.system.hasGmailToken) "Re-authorize Google Account" else "Sign in with Google")
            }

            TextButton(
                onClick = onOpenSmtpDialog,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Use Gmail App Password (SMTP fallback)")
            }
        }
    }
}

@Composable
private fun StepSendTest(
    uiState: MainUiState,
    onSendTestEmail: () -> Unit
) {
    Text(
        text = "4. Send a Test Email",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )
    Text(
        text = "Verify end-to-end delivery by sending a test email with subject \"[TrackTik] Test\" to ${uiState.settings.destinationEmail}.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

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
            Text("Sending test email…")
        } else {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Send Test Email ([TrackTik] Test)")
        }
    }

    val message = uiState.transient.lastTestResultMessage
    if (message != null) {
        val succeeded = uiState.transient.lastTestSucceeded == true
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (succeeded) StatusColors.SuccessBg else StatusColors.ErrorBg
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = message,
                color = if (succeeded) StatusColors.SuccessFg else StatusColors.ErrorFg,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

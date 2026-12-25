package com.asapplock.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.asapplock.core.theme.DangerRose
import com.asapplock.core.theme.DeepPurple
import com.asapplock.core.theme.ElectricBlueBright
import com.asapplock.core.theme.SoftPurple
import com.asapplock.core.theme.SuccessEmerald
import com.asapplock.core.theme.WarningAmber
import com.asapplock.data.model.AppSettings
import com.asapplock.data.model.AutoLockMode
import com.asapplock.data.model.LockThemeStyle
import com.asapplock.data.model.PermissionHealth
import com.asapplock.data.model.ThemeMode
import com.asapplock.ui.components.AsAppLockTopBar
import com.asapplock.ui.components.GlassCard

@Composable
fun SettingsScreen(
    settings: AppSettings,
    permissionHealth: PermissionHealth,
    intruderCount: Int,
    onBack: () -> Unit,
    onNavigateChangePin: () -> Unit,
    onNavigatePermissions: () -> Unit,
    onNavigateIntruderLogs: () -> Unit,
    onNavigateAbout: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSelectAutoLockMode: (AutoLockMode) -> Unit,
    onToggleIntruderAlert: (Boolean) -> Unit,
    onToggleIntruderSelfie: (Boolean) -> Unit,
    onSelectIntruderThreshold: (Int) -> Unit,
    onToggleLockNewApps: (Boolean) -> Unit,
    onToggleHideNotifications: (Boolean) -> Unit,
    onSelectLockTheme: (LockThemeStyle) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleLockSelfApp: (Boolean) -> Unit,
    onRegenerateRecoveryCode: (onResult: (String) -> Unit) -> Unit,
    onSaveSecurityQuestion: (question: String, answer: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, cb -> cb(Result.success(Unit)) }
) {
    var showAutoLockDialog by remember { mutableStateOf(false) }
    var showLockThemeDialog by remember { mutableStateOf(false) }
    var showThemeModeDialog by remember { mutableStateOf(false) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    var showSecurityQuestionDialog by remember { mutableStateOf(false) }
    var generatedRecoveryCode by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AsAppLockTopBar(
            title = "Security Settings",
            subtitle = "Customize protection & privacy",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SectionLabel("Authentication") }
            item {
                GlassCard {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Rounded.Password,
                            accent = SoftPurple,
                            title = "Change PIN",
                            subtitle = "Current length: ${settings.pinLength} digits • PBKDF2 hashed",
                            onClick = onNavigateChangePin
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            icon = Icons.Rounded.Fingerprint,
                            accent = ElectricBlueBright,
                            title = "Fingerprint Authentication",
                            subtitle = if (permissionHealth.isBiometricAvailable) {
                                "Use BiometricPrompt to unlock apps"
                            } else {
                                "No strong biometric enrolled on device"
                            },
                            checked = settings.isBiometricEnabled && permissionHealth.isBiometricAvailable,
                            enabled = permissionHealth.isBiometricAvailable,
                            onCheckedChange = onToggleBiometric
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            icon = Icons.Rounded.Shield,
                            accent = SuccessEmerald,
                            title = "Lock AS App Lock",
                            subtitle = "Require PIN when opening this app",
                            checked = settings.lockSelfAppEnabled,
                            onCheckedChange = onToggleLockSelfApp
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.Key,
                            accent = WarningAmber,
                            title = "Recovery Key",
                            subtitle = if (settings.hasRecoveryCode) {
                                "Configured • Tap to generate a new key"
                            } else {
                                "Not set • Generate one for Forgot PIN recovery"
                            },
                            onClick = { onRegenerateRecoveryCode { generatedRecoveryCode = it } }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.Security,
                            accent = Color(0xFF38BDF8),
                            title = "Security Question",
                            subtitle = if (settings.hasSecurityQuestion) {
                                settings.securityQuestion
                            } else {
                                "Not configured • Tap to set question & answer"
                            },
                            onClick = { showSecurityQuestionDialog = true }
                        )
                    }
                }
            }

            item { SectionLabel("Lock Behavior") }
            item {
                GlassCard {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Rounded.Timer,
                            accent = ElectricBlueBright,
                            title = "Auto-Lock Timing",
                            subtitle = settings.autoLockMode.displayName,
                            onClick = { showAutoLockDialog = true }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            icon = Icons.Rounded.NewReleases,
                            accent = SoftPurple,
                            title = "Lock Newly Installed Apps",
                            subtitle = "Automatically protect apps right after installation",
                            checked = settings.lockNewAppsEnabled,
                            onCheckedChange = onToggleLockNewApps
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            icon = Icons.Rounded.NotificationsOff,
                            accent = Color(0xFF38BDF8),
                            title = "Hide Notification Previews",
                            subtitle = if (permissionHealth.isNotificationListenerEnabled) {
                                "Redacts previews for locked apps"
                            } else {
                                "Requires Notification Access permission"
                            },
                            checked = settings.hideNotificationPreviews,
                            onCheckedChange = onToggleHideNotifications
                        )
                    }
                }
            }

            item { SectionLabel("Intruder Detection") }
            item {
                GlassCard {
                    Column {
                        SettingsToggleRow(
                            icon = Icons.Rounded.WarningAmber,
                            accent = DangerRose,
                            title = "Intruder Alert",
                            subtitle = "Log failed attempts and notify you locally",
                            checked = settings.intruderAlertEnabled,
                            onCheckedChange = onToggleIntruderAlert
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.Security,
                            accent = WarningAmber,
                            title = "Alert Threshold",
                            subtitle = "Trigger after ${settings.intruderThreshold} wrong attempt(s)",
                            onClick = { showThresholdDialog = true }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            icon = Icons.Rounded.CameraAlt,
                            accent = SoftPurple,
                            title = "Intruder Selfie",
                            subtitle = if (permissionHealth.isCameraGranted) {
                                "Saves photo locally in app-private storage"
                            } else {
                                "Requires Camera permission when enabled"
                            },
                            checked = settings.intruderSelfieEnabled,
                            onCheckedChange = onToggleIntruderSelfie
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.WarningAmber,
                            accent = if (intruderCount > 0) DangerRose else MaterialTheme.colorScheme.onSurfaceVariant,
                            title = "View Intruder Log",
                            subtitle = "$intruderCount event(s) stored on device",
                            onClick = onNavigateIntruderLogs
                        )
                    }
                }
            }

            item { SectionLabel("Appearance & System") }
            item {
                GlassCard {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Rounded.Palette,
                            accent = SoftPurple,
                            title = "Lock Screen Theme",
                            subtitle = settings.lockScreenTheme.displayName,
                            onClick = { showLockThemeDialog = true }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.DarkMode,
                            accent = ElectricBlueBright,
                            title = "App Appearance",
                            subtitle = settings.themeMode.displayName,
                            onClick = { showThemeModeDialog = true }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.Security,
                            accent = if (permissionHealth.isMonitoringActive) SuccessEmerald else WarningAmber,
                            title = "Permissions Center",
                            subtitle = permissionHealth.activeMonitorLabel,
                            onClick = onNavigatePermissions
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Rounded.Info,
                            accent = Color(0xFF38BDF8),
                            title = "About AS App Lock",
                            subtitle = "Security architecture, privacy & version",
                            onClick = onNavigateAbout
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAutoLockDialog) {
        OptionPickerDialog(
            title = "Auto-Lock Timing",
            options = AutoLockMode.entries,
            selected = settings.autoLockMode,
            labelOf = { it.displayName },
            descriptionOf = { it.description },
            onSelect = {
                onSelectAutoLockMode(it)
                showAutoLockDialog = false
            },
            onDismiss = { showAutoLockDialog = false }
        )
    }

    if (showLockThemeDialog) {
        OptionPickerDialog(
            title = "Lock Screen Theme",
            options = LockThemeStyle.entries,
            selected = settings.lockScreenTheme,
            labelOf = { it.displayName },
            descriptionOf = { it.subtitle },
            onSelect = {
                onSelectLockTheme(it)
                showLockThemeDialog = false
            },
            onDismiss = { showLockThemeDialog = false }
        )
    }

    if (showThemeModeDialog) {
        OptionPickerDialog(
            title = "App Appearance",
            options = ThemeMode.entries,
            selected = settings.themeMode,
            labelOf = { it.displayName },
            descriptionOf = { null },
            onSelect = {
                onSelectThemeMode(it)
                showThemeModeDialog = false
            },
            onDismiss = { showThemeModeDialog = false }
        )
    }

    if (showThresholdDialog) {
        OptionPickerDialog(
            title = "Intruder Threshold",
            options = listOf(1, 2, 3, 5),
            selected = settings.intruderThreshold,
            labelOf = { "$it failed attempt${if (it == 1) "" else "s"}" },
            descriptionOf = { "Triggers alert & optional selfie" },
            onSelect = {
                onSelectIntruderThreshold(it)
                showThresholdDialog = false
            },
            onDismiss = { showThresholdDialog = false }
        )
    }

    generatedRecoveryCode?.let { code ->
        RecoveryKeyRevealDialog(
            code = code,
            onConfirmSaved = { generatedRecoveryCode = null }
        )
    }

    if (showSecurityQuestionDialog) {
        var question by remember { mutableStateOf(settings.securityQuestion.ifBlank { "What was the name of your first pet?" }) }
        var answer by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showSecurityQuestionDialog = false },
            title = { Text("Security Question", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your answer is salted and hashed with PBKDF2-SHA256 for Forgot PIN recovery.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it; error = null },
                        label = { Text("Security Question") },
                        singleLine = false
                    )
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { answer = it; error = null },
                        label = { Text("Answer") },
                        singleLine = true,
                        isError = error != null,
                        supportingText = error?.let { msg -> { Text(msg) } }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveSecurityQuestion(question, answer) { result ->
                        result.onSuccess {
                            showSecurityQuestionDialog = false
                        }.onFailure {
                            error = it.message ?: "Could not save security question"
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSecurityQuestionDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = SoftPurple,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    )
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.5f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun <T> OptionPickerDialog(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    descriptionOf: (T) -> String?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { option ->
                    val isSelected = option == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) DeepPurple else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelect(option) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelect(option) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = labelOf(option),
                                style = MaterialTheme.typography.titleMedium
                            )
                            descriptionOf(option)?.let { desc ->
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

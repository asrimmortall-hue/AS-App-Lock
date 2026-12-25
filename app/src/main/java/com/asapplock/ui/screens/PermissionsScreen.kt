package com.asapplock.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.asapplock.core.theme.DeepPurple
import com.asapplock.core.theme.ElectricBlueBright
import com.asapplock.core.theme.SoftPurple
import com.asapplock.core.theme.SuccessEmerald
import com.asapplock.core.theme.WarningAmber
import com.asapplock.data.model.PermissionHealth
import com.asapplock.ui.components.AsAppLockTopBar
import com.asapplock.ui.components.GlassCard
import com.asapplock.ui.components.GradientPrimaryButton
import com.asapplock.ui.components.PermissionBadge

@Composable
fun PermissionsScreen(
    permissionHealth: PermissionHealth,
    showContinueButton: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpenAccessibility: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenNotificationListener: () -> Unit,
    onRequestCamera: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onContinue: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AsAppLockTopBar(
            title = "Permissions",
            subtitle = if (permissionHealth.isMonitoringActive) {
                "Active: ${permissionHealth.activeMonitorLabel}"
            } else {
                "Enable at least one monitoring method"
            },
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "CORE MONITORING (ENABLE ONE)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = SoftPurple,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.AccessibilityNew,
                    accent = SoftPurple,
                    title = "Accessibility Service (Recommended)",
                    description = "Instant lock detection the moment a protected app opens. Privacy-locked: cannot read screen content or passwords.",
                    granted = permissionHealth.isAccessibilityEnabled,
                    actionLabel = if (permissionHealth.isAccessibilityEnabled) "Manage" else "Enable",
                    onClick = onOpenAccessibility
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.QueryStats,
                    accent = ElectricBlueBright,
                    title = "Usage Access (Fallback)",
                    description = "Alternative foreground app monitor if you prefer not to enable Accessibility Service. Uses a lightweight foreground service.",
                    granted = permissionHealth.isUsageStatsGranted,
                    actionLabel = if (permissionHealth.isUsageStatsGranted) "Manage" else "Enable",
                    onClick = onOpenUsageAccess
                )
            }

            item {
                GlassCard(
                    borderColor = WarningAmber.copy(alpha = 0.45f),
                    backgroundColor = WarningAmber.copy(alpha = 0.08f),
                    onClick = onOpenAppInfo
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Android 13–15 \"Restricted Setting\" tip",
                                style = MaterialTheme.typography.labelLarge,
                                color = WarningAmber
                            )
                            Text(
                                text = "If Accessibility is greyed out after sideloading, tap here → App Info → top-right menu (⋮) → Allow restricted settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "OPTIONAL SECURITY ENHANCEMENTS",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = ElectricBlueBright,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.NotificationsActive,
                    accent = Color(0xFF38BDF8),
                    title = "Notifications (Android 13+)",
                    description = "Shows intruder alerts, newly locked app confirmations, and fallback monitor status.",
                    granted = permissionHealth.isNotificationGranted,
                    actionLabel = if (permissionHealth.isNotificationGranted) "Enabled" else "Allow",
                    onClick = onRequestNotifications
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.NotificationsOff,
                    accent = SoftPurple,
                    title = "Notification Access",
                    description = "Needed only if you want AS App Lock to redact sensitive notification previews from locked apps.",
                    granted = permissionHealth.isNotificationListenerEnabled,
                    actionLabel = if (permissionHealth.isNotificationListenerEnabled) "Manage" else "Enable",
                    onClick = onOpenNotificationListener
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.CameraAlt,
                    accent = ElectricBlueBright,
                    title = "Camera (Intruder Selfie)",
                    description = "Used solely to take a local front-camera photo after repeated failed PIN attempts when Intruder Selfie is turned on.",
                    granted = permissionHealth.isCameraGranted,
                    actionLabel = if (permissionHealth.isCameraGranted) "Allowed" else "Allow",
                    onClick = onRequestCamera
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.BatteryChargingFull,
                    accent = SuccessEmerald,
                    title = "Unrestricted Battery",
                    description = "Prevents aggressive OEM battery killers from stopping app lock monitoring in the background.",
                    granted = permissionHealth.isBatteryOptimizationIgnored,
                    actionLabel = if (permissionHealth.isBatteryOptimizationIgnored) "Set" else "Configure",
                    onClick = onOpenBatterySettings
                )
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }

        if (showContinueButton) {
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                GradientPrimaryButton(
                    text = if (permissionHealth.isMonitoringActive) "Go to Dashboard" else "Continue to Dashboard",
                    onClick = onContinue
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    GlassCard(
        borderColor = if (granted) SuccessEmerald.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                PermissionBadge(granted = granted)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (granted) MaterialTheme.colorScheme.surfaceVariant else DeepPurple
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = if (granted) MaterialTheme.colorScheme.onSurface else Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

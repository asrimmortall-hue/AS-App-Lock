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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asapplock.core.theme.DangerRose
import com.asapplock.core.theme.DeepPurple
import com.asapplock.core.theme.ElectricBlue
import com.asapplock.core.theme.ElectricBlueBright
import com.asapplock.core.theme.SoftPurple
import com.asapplock.core.theme.SuccessEmerald
import com.asapplock.core.theme.WarningAmber
import com.asapplock.data.model.AppInfo
import com.asapplock.data.model.AppSettings
import com.asapplock.data.model.PermissionHealth
import com.asapplock.data.model.ProtectionState
import com.asapplock.ui.components.AppIconImage
import com.asapplock.ui.components.GlassCard
import com.asapplock.ui.components.StatusPill

@Composable
fun DashboardScreen(
    settings: AppSettings,
    permissionHealth: PermissionHealth,
    allApps: List<AppInfo>,
    intruderCount: Int,
    onToggleProtection: (Boolean) -> Unit,
    onNavigateAllApps: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigatePermissions: () -> Unit,
    onNavigateIntruderLogs: () -> Unit,
    onLaunchLockedApp: (String) -> Unit
) {
    val lockedApps = allApps.filter { it.isLocked }
    val protectionState = when {
        !settings.isProtectionEnabled -> ProtectionState.PAUSED
        !permissionHealth.isMonitoringActive -> ProtectionState.MONITORING_REQUIRED
        else -> ProtectionState.PROTECTED
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AS App Lock",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Security Command Center",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onNavigateSettings,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Honest Security Hero Card
        item {
            HeroProtectionCard(
                protectionState = protectionState,
                isProtectionEnabled = settings.isProtectionEnabled,
                activeMonitorLabel = permissionHealth.activeMonitorLabel,
                lockedCount = lockedApps.size,
                onToggleProtection = onToggleProtection,
                onFixMonitoring = onNavigatePermissions
            )
        }

        // Warning banner when protection is ON but monitoring permission isn't active
        if (protectionState == ProtectionState.MONITORING_REQUIRED) {
            item {
                GlassCard(
                    borderColor = WarningAmber.copy(alpha = 0.6f),
                    backgroundColor = WarningAmber.copy(alpha = 0.1f),
                    onClick = onNavigatePermissions
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Apps are NOT monitored yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = WarningAmber
                            )
                            Text(
                                text = "Tap to enable Accessibility Service or Usage Access so locking works reliably.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = WarningAmber
                        )
                    }
                }
            }
        }

        // Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    modifier = Modifier.weight(1f),
                    title = "Total Apps",
                    value = allApps.size.toString(),
                    icon = Icons.Rounded.Apps,
                    accent = ElectricBlueBright,
                    onClick = onNavigateAllApps
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    title = "Locked Apps",
                    value = lockedApps.size.toString(),
                    icon = Icons.Rounded.Lock,
                    accent = SoftPurple,
                    onClick = onNavigateAllApps
                )
            }
        }

        // Quick Access Locked Apps
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Quick Access Locked Apps",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Manage",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricBlueBright,
                    modifier = Modifier.clickable(onClick = onNavigateAllApps)
                )
            }
        }

        if (lockedApps.isEmpty()) {
            item {
                GlassCard(onClick = onNavigateAllApps) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(DeepPurple.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = SoftPurple
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "No apps locked yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tap here to select apps you want to protect with your PIN.",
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
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(lockedApps, key = { it.packageName }) { app ->
                        GlassCard(
                            modifier = Modifier.width(106.dp),
                            cornerRadius = 18.dp,
                            onClick = { onLaunchLockedApp(app.packageName) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    AppIconImage(
                                        drawable = app.icon,
                                        contentDescription = app.label,
                                        size = 48.dp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(DeepPurple),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Security Overview Actions
        item {
            Text(
                text = "Protection Controls",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item {
            QuickActionTile(
                icon = Icons.Rounded.Apps,
                accent = ElectricBlueBright,
                title = "All Applications",
                subtitle = "Search, filter, and lock or unlock apps",
                badge = "${lockedApps.size} locked",
                onClick = onNavigateAllApps
            )
        }
        item {
            QuickActionTile(
                icon = Icons.Rounded.Security,
                accent = if (permissionHealth.isMonitoringActive) SuccessEmerald else WarningAmber,
                title = "Permissions & Monitor",
                subtitle = "Monitor: ${permissionHealth.activeMonitorLabel}",
                badge = if (permissionHealth.isMonitoringActive) "Active" else "Action needed",
                onClick = onNavigatePermissions
            )
        }
        item {
            QuickActionTile(
                icon = Icons.Rounded.WarningAmber,
                accent = if (intruderCount > 0) DangerRose else SoftPurple,
                title = "Intruder Alerts",
                subtitle = if (intruderCount == 0) {
                    "No unauthorized unlock attempts recorded"
                } else {
                    "$intruderCount alert(s) recorded locally"
                },
                badge = if (intruderCount > 0) "$intruderCount" else "Clean",
                onClick = onNavigateIntruderLogs
            )
        }
        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HeroProtectionCard(
    protectionState: ProtectionState,
    isProtectionEnabled: Boolean,
    activeMonitorLabel: String,
    lockedCount: Int,
    onToggleProtection: (Boolean) -> Unit,
    onFixMonitoring: () -> Unit
) {
    val gradient = when (protectionState) {
        ProtectionState.PROTECTED -> listOf(DeepPurple, ElectricBlue)
        ProtectionState.PAUSED -> listOf(Color(0xFF1F2937), Color(0xFF334155))
        ProtectionState.MONITORING_REQUIRED -> listOf(Color(0xFF78350F), Color(0xFF4C1D95))
    }
    val statusColor = when (protectionState) {
        ProtectionState.PROTECTED -> SuccessEmerald
        ProtectionState.PAUSED -> Color(0xFF94A3B8)
        ProtectionState.MONITORING_REQUIRED -> WarningAmber
    }
    val statusTitle = when (protectionState) {
        ProtectionState.PROTECTED -> "Protected"
        ProtectionState.PAUSED -> "Protection Paused"
        ProtectionState.MONITORING_REQUIRED -> "Setup Required"
    }
    val statusSubtitle = when (protectionState) {
        ProtectionState.PROTECTED -> "$lockedCount app(s) guarded • $activeMonitorLabel"
        ProtectionState.PAUSED -> "App locking is temporarily turned off"
        ProtectionState.MONITORING_REQUIRED -> "Enable a monitoring service to activate protection"
    }
    val heroIcon = when (protectionState) {
        ProtectionState.PROTECTED -> Icons.Rounded.Shield
        ProtectionState.PAUSED -> Icons.Rounded.PauseCircle
        ProtectionState.MONITORING_REQUIRED -> Icons.Rounded.WarningAmber
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(gradient))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
            .clickable(enabled = protectionState == ProtectionState.MONITORING_REQUIRED) {
                onFixMonitoring()
            }
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = heroIcon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    StatusPill(text = statusTitle.uppercase(), color = statusColor)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.2f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isProtectionEnabled) "App Lock Protection ON" else "App Lock Protection OFF",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
                Switch(
                    checked = isProtectionEnabled,
                    onCheckedChange = onToggleProtection,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = SuccessEmerald
                    )
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = value,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    badge: String,
    onClick: () -> Unit
) {
    GlassCard(cornerRadius = 18.dp, onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(text = badge, color = accent)
        }
    }
}

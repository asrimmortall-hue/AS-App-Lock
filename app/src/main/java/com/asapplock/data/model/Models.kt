package com.asapplock.data.model

import android.graphics.drawable.Drawable

enum class AutoLockMode(val displayName: String, val description: String, val timeoutMillis: Long) {
    IMMEDIATE("Immediately", "Re-lock every time you leave the app", 0L),
    ON_SCREEN_OFF("When screen locks", "Stay unlocked until your screen turns off", -1L),
    AFTER_1_MIN("After 1 minute", "Grace period of 1 minute after leaving", 60_000L),
    AFTER_5_MIN("After 5 minutes", "Grace period of 5 minutes after leaving", 5 * 60_000L),
    AFTER_30_MIN("After 30 minutes", "Grace period of 30 minutes after leaving", 30 * 60_000L)
}

enum class LockThemeStyle(val displayName: String, val subtitle: String) {
    COSMIC_PURPLE("Cosmic Purple", "Deep navy with radiant violet glow"),
    ELECTRIC_CYBER("Electric Blue", "Neon cyan-blue precision shield"),
    MIDNIGHT_MINIMAL("Midnight Minimal", "Ultra-clean stealth obsidian"),
    FROSTED_AURORA("Frosted Aurora", "Dual-tone purple & blue aura")
}

enum class ThemeMode(val displayName: String) {
    DARK("Dark Navy"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class AppSettings(
    val isOnboardingComplete: Boolean = false,
    val isProtectionEnabled: Boolean = true,
    val pinLength: Int = 4,
    val isBiometricEnabled: Boolean = false,
    val autoLockMode: AutoLockMode = AutoLockMode.IMMEDIATE,
    val intruderAlertEnabled: Boolean = true,
    val intruderSelfieEnabled: Boolean = false,
    val intruderThreshold: Int = 3,
    val lockNewAppsEnabled: Boolean = false,
    val hideNotificationPreviews: Boolean = false,
    val lockScreenTheme: LockThemeStyle = LockThemeStyle.COSMIC_PURPLE,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val lockSelfAppEnabled: Boolean = true,
    val hasRecoveryCode: Boolean = false,
    val securityQuestion: String = "",
    val hasSecurityQuestion: Boolean = false
)

data class AppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable? = null,
    val isLocked: Boolean = false,
    val isSystemApp: Boolean = false,
    val installedAt: Long = 0L
)

data class PermissionHealth(
    val isAccessibilityEnabled: Boolean = false,
    val isUsageStatsGranted: Boolean = false,
    val isOverlayGranted: Boolean = false,
    val isNotificationGranted: Boolean = true,
    val isNotificationListenerEnabled: Boolean = false,
    val isCameraGranted: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
    val isBiometricAvailable: Boolean = false
) {
    /**
     * Truthful check: monitoring is active ONLY if an Android-supported
     * foreground detection mechanism is genuinely active.
     */
    val isMonitoringActive: Boolean
        get() = isAccessibilityEnabled || isUsageStatsGranted

    val activeMonitorLabel: String
        get() = when {
            isAccessibilityEnabled && isUsageStatsGranted -> "Accessibility + Usage Access"
            isAccessibilityEnabled -> "Accessibility Service (Instant)"
            isUsageStatsGranted -> "Usage Access (Fallback)"
            else -> "Not Active"
        }
}

enum class ProtectionState {
    PROTECTED,
    PAUSED,
    MONITORING_REQUIRED
}

data class SecuritySummary(
    val totalApps: Int = 0,
    val lockedAppsCount: Int = 0,
    val intruderCount: Int = 0,
    val protectionState: ProtectionState = ProtectionState.MONITORING_REQUIRED,
    val activeMonitorLabel: String = "Not Active"
)

data class IntruderEvent(
    val id: Long = 0,
    val targetPackage: String,
    val targetAppName: String,
    val timestamp: Long,
    val failedAttempts: Int,
    val photoPath: String? = null
)

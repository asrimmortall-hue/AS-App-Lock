package com.asapplock.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.asapplock.AsAppLockApp
import com.asapplock.ui.lock.LockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Primary, low-latency foreground app detector using Android AccessibilityService.
 *
 * Privacy guarantee:
 * - android:canRetrieveWindowContent="false" in accessibility_service_config.xml
 * - Listens ONLY to TYPE_WINDOW_STATE_CHANGED to inspect the foreground packageName.
 * - Never reads screen text, notifications, keystrokes, or window hierarchy.
 */
class AppLockAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var cachedLockedPackages: Set<String> = emptySet()

    @Volatile
    private var ignoredPackages: Set<String> = setOf("com.android.systemui", "android")

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as AsAppLockApp
        isRunning = true

        serviceScope.launch {
            val launchers = app.container.installedAppsRepository.getHomeLauncherPackages()
            ignoredPackages = setOf("com.android.systemui", "android") + launchers
        }

        serviceScope.launch {
            app.container.repository.lockedPackageNames.collectLatest { packages ->
                cachedLockedPackages = packages
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName.isBlank()) return

        val app = application as AsAppLockApp
        val settings = app.container.repository.settings.value
        if (!settings.isOnboardingComplete || !settings.isProtectionEnabled) return

        // Ignore IME / input method windows or permission controller overlays briefly
        if (packageName.contains("inputmethod", ignoreCase = true)) return

        val isLocked = packageName in cachedLockedPackages
        val shouldLock = app.container.sessionManager.onForegroundPackageChanged(
            newPackage = packageName,
            isPackageLocked = isLocked,
            autoLockMode = settings.autoLockMode,
            ownPackageName = this.packageName,
            ignoredPackages = ignoredPackages
        )

        if (shouldLock) {
            app.container.sessionManager.markLockScreenShowing(packageName)
            launchLockScreen(packageName)
        }
    }

    override fun onInterrupt() {
        // No continuous feedback to interrupt
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isRunning = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isRunning = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun launchLockScreen(targetPackage: String) {
        val intent = LockActivity.createIntent(this, targetPackage).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
        startActivity(intent)
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set
    }
}

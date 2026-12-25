package com.asapplock.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.asapplock.AsAppLockApp
import com.asapplock.core.security.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Optional NotificationListenerService that hides sensitive notification previews
 * from locked apps by cancelling the original notification and posting a privacy-redacted
 * summary from AS App Lock.
 *
 * Requires explicit user grant in Android Notification Access settings.
 */
class AppLockNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var lockedPackages: Set<String> = emptySet()

    override fun onListenerConnected() {
        super.onListenerConnected()
        val app = application as AsAppLockApp
        scope.launch {
            app.container.repository.lockedPackageNames.collectLatest {
                lockedPackages = it
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        val pkg = notification.packageName ?: return
        if (pkg == packageName || notification.isOngoing) return

        val app = application as AsAppLockApp
        val settings = app.container.repository.settings.value
        if (!settings.isProtectionEnabled || !settings.hideNotificationPreviews) return
        if (pkg !in lockedPackages) return

        // Cancel sensitive preview and show a clean redacted alert
        runCatching { cancelNotification(notification.key) }
        val appLabel = app.container.installedAppsRepository.getAppLabel(pkg)
        NotificationHelper.postRedactedNotification(this, appLabel, pkg)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

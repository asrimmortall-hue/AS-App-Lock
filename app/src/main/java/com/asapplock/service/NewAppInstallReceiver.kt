package com.asapplock.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.asapplock.AsAppLockApp
import com.asapplock.core.security.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Detects newly installed launchable apps and automatically locks them
 * if the user enabled "Lock newly installed apps" in Security Settings.
 */
class NewAppInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_PACKAGE_ADDED) return
        val isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
        if (isReplacing) return

        val packageName = intent.data?.schemeSpecificPart ?: return
        if (packageName == context.packageName) return

        val app = context.applicationContext as AsAppLockApp
        val settings = app.container.repository.settings.value
        if (!settings.isOnboardingComplete || !settings.lockNewAppsEnabled) return

        if (!app.container.installedAppsRepository.isLaunchableApp(packageName)) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appName = app.container.installedAppsRepository.getAppLabel(packageName)
                app.container.repository.setAppLocked(packageName, appName, true)
                NotificationHelper.postSecurityAlert(
                    context = context,
                    title = "New app locked",
                    message = "$appName was automatically protected by AS App Lock.",
                    idOffset = packageName.hashCode() and 0x0FF
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

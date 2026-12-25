package com.asapplock.service

import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.asapplock.AsAppLockApp
import com.asapplock.core.security.NotificationHelper
import com.asapplock.core.security.PermissionStatusChecker
import com.asapplock.ui.lock.LockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Fallback foreground app monitor using UsageStatsManager for users who prefer
 * Usage Access over Accessibility Service. Automatically pauses polling when
 * Accessibility Service is already active to save battery.
 */
class AppLockMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null

    @Volatile
    private var cachedLockedPackages: Set<String> = emptySet()

    @Volatile
    private var ignoredPackages: Set<String> = setOf("com.android.systemui", "android")

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        val notification = NotificationHelper.buildMonitorNotification(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.NOTIFICATION_MONITOR_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_MONITOR_ID, notification)
        }

        val app = application as AsAppLockApp
        serviceScope.launch {
            val launchers = app.container.installedAppsRepository.getHomeLauncherPackages()
            ignoredPackages = setOf("com.android.systemui", "android") + launchers
        }
        serviceScope.launch {
            app.container.repository.lockedPackageNames.collectLatest { packages ->
                cachedLockedPackages = packages
            }
        }
        startPolling(app)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startPolling(app: AsAppLockApp) {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val usageStats = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@launch

            while (isActive) {
                val settings = app.container.repository.settings.value
                val useFallback = settings.isOnboardingComplete &&
                    settings.isProtectionEnabled &&
                    !PermissionStatusChecker.isAccessibilityServiceEnabled(this@AppLockMonitorService) &&
                    PermissionStatusChecker.isUsageStatsGranted(this@AppLockMonitorService)

                if (useFallback) {
                    val topPackage = detectTopPackage(usageStats)
                    if (!topPackage.isNullOrBlank()) {
                        val shouldLock = app.container.sessionManager.onForegroundPackageChanged(
                            newPackage = topPackage,
                            isPackageLocked = topPackage in cachedLockedPackages,
                            autoLockMode = settings.autoLockMode,
                            ownPackageName = packageName,
                            ignoredPackages = ignoredPackages
                        )
                        if (shouldLock) {
                            app.container.sessionManager.markLockScreenShowing(topPackage)
                            val lockIntent = LockActivity.createIntent(
                                this@AppLockMonitorService,
                                topPackage
                            ).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                                )
                            }
                            startActivity(lockIntent)
                        }
                    }
                    delay(POLL_INTERVAL_MS)
                } else {
                    delay(IDLE_INTERVAL_MS)
                }
            }
        }
    }

    private fun detectTopPackage(usageStats: UsageStatsManager): String? {
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 3_000L
        var latestPackage: String? = null
        var latestTime = 0L

        val events = runCatching { usageStats.queryEvents(startTime, endTime) }.getOrNull()
            ?: return null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED &&
                event.timeStamp >= latestTime
            ) {
                latestTime = event.timeStamp
                latestPackage = event.packageName
            }
        }
        return latestPackage
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.asapplock.action.STOP_MONITOR"
        private const val POLL_INTERVAL_MS = 450L
        private const val IDLE_INTERVAL_MS = 2_000L

        fun startIfNeeded(context: Context) {
            val app = context.applicationContext as AsAppLockApp
            val settings = app.container.repository.settings.value
            val shouldRun = settings.isOnboardingComplete &&
                settings.isProtectionEnabled &&
                PermissionStatusChecker.isUsageStatsGranted(context) &&
                !PermissionStatusChecker.isAccessibilityServiceEnabled(context)

            if (shouldRun) {
                val intent = Intent(context, AppLockMonitorService::class.java)
                runCatching { ContextCompat.startForegroundService(context, intent) }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, AppLockMonitorService::class.java))
            }
        }
    }
}

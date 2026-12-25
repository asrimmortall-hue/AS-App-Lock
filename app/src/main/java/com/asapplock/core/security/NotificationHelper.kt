package com.asapplock.core.security

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.asapplock.MainActivity
import com.asapplock.R

object NotificationHelper {
    const val CHANNEL_MONITOR = "as_applock_monitor"
    const val CHANNEL_ALERTS = "as_applock_alerts"
    const val CHANNEL_PRIVACY = "as_applock_privacy"

    const val NOTIFICATION_MONITOR_ID = 1001
    private const val ALERT_ID_BASE = 2000
    private const val PRIVACY_ID_BASE = 3000

    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            context.getString(R.string.monitor_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.monitor_channel_desc)
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.alert_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.alert_channel_desc)
        }

        val privacyChannel = NotificationChannel(
            CHANNEL_PRIVACY,
            context.getString(R.string.privacy_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.privacy_channel_desc)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }

        manager.createNotificationChannels(listOf(monitorChannel, alertsChannel, privacyChannel))
    }

    fun buildMonitorNotification(context: Context) =
        NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle("AS App Lock is active")
            .setContentText("Protecting your locked applications")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(mainActivityPendingIntent(context))
            .build()

    fun postSecurityAlert(context: Context, title: String, message: String, idOffset: Int = 1) {
        if (!canPostNotifications(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(mainActivityPendingIntent(context))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(ALERT_ID_BASE + idOffset, notification)
        }
    }

    fun postRedactedNotification(context: Context, appLabel: String, packageName: String) {
        if (!canPostNotifications(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_PRIVACY)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle(appLabel)
            .setContentText("Content hidden by AS App Lock")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(mainActivityPendingIntent(context))
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(PRIVACY_ID_BASE + (packageName.hashCode() and 0x0FFF), notification)
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    private fun mainActivityPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

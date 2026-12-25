package com.asapplock

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.asapplock.core.security.AppLockSessionManager
import com.asapplock.core.security.NotificationHelper
import com.asapplock.data.local.AsAppLockDatabase
import com.asapplock.data.local.SecurePreferencesStore
import com.asapplock.data.repository.AppLockRepository
import com.asapplock.data.repository.InstalledAppsRepository

class AppContainer(context: Context) {
    val database: AsAppLockDatabase by lazy { AsAppLockDatabase.getInstance(context) }
    val securePreferences: SecurePreferencesStore by lazy { SecurePreferencesStore(context) }
    val repository: AppLockRepository by lazy { AppLockRepository(database, securePreferences) }
    val installedAppsRepository: InstalledAppsRepository by lazy { InstalledAppsRepository(context) }
    val sessionManager: AppLockSessionManager by lazy { AppLockSessionManager() }
}

class AsAppLockApp : Application() {

    lateinit var container: AppContainer
        private set

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                container.sessionManager.onScreenOff()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createChannels(this)
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }
}

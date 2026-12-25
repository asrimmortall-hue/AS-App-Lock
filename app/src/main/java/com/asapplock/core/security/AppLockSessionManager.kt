package com.asapplock.core.security

import com.asapplock.data.model.AutoLockMode
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates authorized foreground app sessions so users are NOT repeatedly prompted
 * while an authorized session remains active, while accurately re-locking on:
 * - Leaving the app (AutoLockMode.IMMEDIATE)
 * - Screen turning off (AutoLockMode.ON_SCREEN_OFF and all other modes)
 * - Timeout expiration (1m, 5m, 30m grace periods)
 */
class AppLockSessionManager(
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val unlockedTimestamps = ConcurrentHashMap<String, Long>()
    private val lastBackgroundedAt = ConcurrentHashMap<String, Long>()

    @Volatile
    private var currentForegroundPackage: String? = null

    @Volatile
    private var lockScreenShowingForPackage: String? = null

    @Volatile
    private var lastLockShownAtMillis: Long = 0L

    @Volatile
    var isSelfAppUnlocked: Boolean = false
        private set

    fun markAppUnlocked(packageName: String) {
        val now = clock()
        unlockedTimestamps[packageName] = now
        lastBackgroundedAt.remove(packageName)
        lockScreenShowingForPackage = null
        currentForegroundPackage = packageName
    }

    fun markSelfAppUnlocked(unlocked: Boolean) {
        isSelfAppUnlocked = unlocked
    }

    fun markLockScreenShowing(packageName: String) {
        lockScreenShowingForPackage = packageName
        lastLockShownAtMillis = clock()
    }

    fun markLockScreenDismissed() {
        lockScreenShowingForPackage = null
    }

    /**
     * Records a foreground app transition and returns true if the lock screen
     * should be launched for [newPackage].
     */
    fun onForegroundPackageChanged(
        newPackage: String,
        isPackageLocked: Boolean,
        autoLockMode: AutoLockMode,
        ownPackageName: String,
        ignoredPackages: Set<String>
    ): Boolean {
        val now = clock()
        val previousPackage = currentForegroundPackage

        if (newPackage == ownPackageName) {
            return false
        }

        if (newPackage in ignoredPackages) {
            // Do not immediately clear the session on transient SystemUI overlays (e.g. volume bar),
            // only track transitions when leaving to launcher/another real app.
            return false
        }

        if (previousPackage != null && previousPackage != newPackage) {
            if (autoLockMode == AutoLockMode.IMMEDIATE) {
                unlockedTimestamps.remove(previousPackage)
                lastBackgroundedAt.remove(previousPackage)
            } else if (unlockedTimestamps.containsKey(previousPackage)) {
                lastBackgroundedAt[previousPackage] = now
            }
        }

        currentForegroundPackage = newPackage

        if (!isPackageLocked) {
            return false
        }

        // Prevent duplicate rapid launches of the lock activity for the same app
        if (lockScreenShowingForPackage == newPackage && (now - lastLockShownAtMillis) < DUPLICATE_GUARD_MS) {
            return false
        }

        return shouldRequireAuth(newPackage, autoLockMode, now)
    }

    fun shouldRequireAuth(
        packageName: String,
        autoLockMode: AutoLockMode,
        now: Long = clock()
    ): Boolean {
        val unlockedAt = unlockedTimestamps[packageName] ?: return true

        return when (autoLockMode) {
            AutoLockMode.IMMEDIATE -> {
                // Active session stays unlocked only while it remains the current foreground app
                // or immediately after unlocking before returning to it.
                false.takeIf { currentForegroundPackage == packageName && unlockedAt > 0L } ?: true
            }
            AutoLockMode.ON_SCREEN_OFF -> false
            AutoLockMode.AFTER_1_MIN,
            AutoLockMode.AFTER_5_MIN,
            AutoLockMode.AFTER_30_MIN -> {
                val backgroundedAt = lastBackgroundedAt[packageName] ?: return false
                val elapsed = now - backgroundedAt
                if (elapsed >= autoLockMode.timeoutMillis) {
                    unlockedTimestamps.remove(packageName)
                    lastBackgroundedAt.remove(packageName)
                    true
                } else {
                    false
                }
            }
        }
    }

    fun onScreenOff() {
        unlockedTimestamps.clear()
        lastBackgroundedAt.clear()
        currentForegroundPackage = null
        lockScreenShowingForPackage = null
        isSelfAppUnlocked = false
    }

    fun clearSessionForPackage(packageName: String) {
        unlockedTimestamps.remove(packageName)
        lastBackgroundedAt.remove(packageName)
        if (lockScreenShowingForPackage == packageName) {
            lockScreenShowingForPackage = null
        }
    }

    fun clearAll() {
        onScreenOff()
    }

    companion object {
        private const val DUPLICATE_GUARD_MS = 1_200L
    }
}

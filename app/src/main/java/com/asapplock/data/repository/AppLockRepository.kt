package com.asapplock.data.repository

import com.asapplock.core.crypto.PinHasher
import com.asapplock.data.local.AsAppLockDatabase
import com.asapplock.data.local.IntruderEventEntity
import com.asapplock.data.local.LockedAppEntity
import com.asapplock.data.local.SecurePreferencesStore
import com.asapplock.data.model.AppSettings
import com.asapplock.data.model.AutoLockMode
import com.asapplock.data.model.IntruderEvent
import com.asapplock.data.model.LockThemeStyle
import com.asapplock.data.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class AppLockRepository(
    database: AsAppLockDatabase,
    private val prefs: SecurePreferencesStore
) {
    private val lockedAppDao = database.lockedAppDao()
    private val intruderEventDao = database.intruderEventDao()

    val settings: StateFlow<AppSettings> = prefs.settings

    val lockedPackageNames: Flow<Set<String>> =
        lockedAppDao.observePackageNames().map { it.toSet() }

    val lockedApps: Flow<List<LockedAppEntity>> = lockedAppDao.observeAll()

    val intruderEvents: Flow<List<IntruderEvent>> =
        intruderEventDao.observeAll().map { list ->
            list.map {
                IntruderEvent(
                    id = it.id,
                    targetPackage = it.targetPackage,
                    targetAppName = it.targetAppName,
                    timestamp = it.timestamp,
                    failedAttempts = it.failedAttempts,
                    photoPath = it.photoPath
                )
            }
        }

    val intruderCount: Flow<Int> = intruderEventDao.observeCount()

    fun hasPinConfigured(): Boolean = prefs.hasPinConfigured()

    suspend fun setPin(pin: String): Result<Unit> = withContext(Dispatchers.Default) {
        if (pin.length != 4 && pin.length != 6) {
            return@withContext Result.failure(IllegalArgumentException("PIN must be 4 or 6 digits"))
        }
        if (!pin.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException("PIN must contain digits only"))
        }
        val hashed = PinHasher.hashSecret(pin)
        prefs.savePinHash(hashed.hashBase64, hashed.saltBase64, pin.length)
        prefs.setFailedAttempts(0)
        prefs.setLockoutUntilMillis(0L)
        Result.success(Unit)
    }

    suspend fun verifyPin(pin: String): Boolean = withContext(Dispatchers.Default) {
        PinHasher.verifySecret(pin, prefs.getPinHash(), prefs.getPinSalt())
    }

    suspend fun generateAndStoreRecoveryCode(): String = withContext(Dispatchers.Default) {
        val code = PinHasher.generateRecoveryCode()
        val normalized = PinHasher.normalizeRecoveryCode(code)
        val hashed = PinHasher.hashSecret(normalized)
        prefs.saveRecoveryHash(hashed.hashBase64, hashed.saltBase64)
        code
    }

    suspend fun verifyRecoveryCode(input: String): Boolean = withContext(Dispatchers.Default) {
        val normalized = PinHasher.normalizeRecoveryCode(input)
        if (normalized.length < 6) return@withContext false
        PinHasher.verifySecret(normalized, prefs.getRecoveryHash(), prefs.getRecoverySalt())
    }

    suspend fun saveSecurityQuestion(question: String, answer: String): Result<Unit> =
        withContext(Dispatchers.Default) {
            val cleanQ = question.trim()
            val cleanA = normalizeSecurityAnswer(answer)
            if (cleanQ.length < 6) {
                return@withContext Result.failure(IllegalArgumentException("Enter a valid security question"))
            }
            if (cleanA.length < 2) {
                return@withContext Result.failure(IllegalArgumentException("Answer must be at least 2 characters"))
            }
            val hashed = PinHasher.hashSecret(cleanA)
            prefs.saveSecurityQuestion(cleanQ, hashed.hashBase64, hashed.saltBase64)
            Result.success(Unit)
        }

    suspend fun verifySecurityAnswer(answer: String): Boolean = withContext(Dispatchers.Default) {
        val cleanA = normalizeSecurityAnswer(answer)
        if (cleanA.isEmpty()) return@withContext false
        PinHasher.verifySecret(cleanA, prefs.getSecurityAnswerHash(), prefs.getSecurityAnswerSalt())
    }

    private fun normalizeSecurityAnswer(input: String): String =
        input.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    fun getLockoutRemainingMillis(): Long {
        val until = prefs.getLockoutUntilMillis()
        val remaining = until - System.currentTimeMillis()
        return if (remaining > 0L) remaining else 0L
    }

    fun recordFailedAttempt(): Int {
        val next = prefs.getFailedAttempts() + 1
        prefs.setFailedAttempts(next)
        // Progressive cooldown after 5 consecutive failures
        if (next >= 5) {
            val penaltySeconds = when {
                next >= 10 -> 120L
                next >= 8 -> 60L
                else -> 30L
            }
            prefs.setLockoutUntilMillis(System.currentTimeMillis() + penaltySeconds * 1_000L)
        }
        return next
    }

    fun resetFailedAttempts() {
        prefs.setFailedAttempts(0)
        prefs.setLockoutUntilMillis(0L)
    }

    suspend fun isAppLocked(packageName: String): Boolean = lockedAppDao.isLocked(packageName)

    suspend fun getAllLockedPackages(): Set<String> = lockedAppDao.getAllPackageNames().toSet()

    suspend fun setAppLocked(packageName: String, appName: String, locked: Boolean) {
        if (locked) {
            lockedAppDao.lockApp(LockedAppEntity(packageName = packageName, appName = appName))
        } else {
            lockedAppDao.unlockApp(packageName)
        }
    }

    suspend fun batchLockApps(apps: List<Pair<String, String>>) {
        if (apps.isEmpty()) return
        lockedAppDao.lockApps(
            apps.map { (pkg, name) -> LockedAppEntity(packageName = pkg, appName = name) }
        )
    }

    suspend fun batchUnlockApps(packageNames: List<String>) {
        if (packageNames.isEmpty()) return
        lockedAppDao.unlockApps(packageNames)
    }

    suspend fun logIntruderEvent(
        targetPackage: String,
        targetAppName: String,
        failedAttempts: Int,
        photoPath: String? = null
    ): Long {
        return intruderEventDao.insert(
            IntruderEventEntity(
                targetPackage = targetPackage,
                targetAppName = targetAppName,
                failedAttempts = failedAttempts,
                photoPath = photoPath
            )
        )
    }

    suspend fun deleteIntruderEvent(event: IntruderEvent) = withContext(Dispatchers.IO) {
        event.photoPath?.let { path ->
            runCatching { File(path).delete() }
        }
        intruderEventDao.deleteById(event.id)
    }

    suspend fun clearAllIntruderEvents(events: List<IntruderEvent>) = withContext(Dispatchers.IO) {
        events.forEach { event ->
            event.photoPath?.let { path ->
                runCatching { File(path).delete() }
            }
        }
        intruderEventDao.clearAll()
    }

    fun setOnboardingComplete(complete: Boolean) = prefs.setOnboardingComplete(complete)
    fun setProtectionEnabled(enabled: Boolean) = prefs.setProtectionEnabled(enabled)
    fun setBiometricEnabled(enabled: Boolean) = prefs.setBiometricEnabled(enabled)
    fun setAutoLockMode(mode: AutoLockMode) = prefs.setAutoLockMode(mode)
    fun setIntruderAlertEnabled(enabled: Boolean) = prefs.setIntruderAlertEnabled(enabled)
    fun setIntruderSelfieEnabled(enabled: Boolean) = prefs.setIntruderSelfieEnabled(enabled)
    fun setIntruderThreshold(threshold: Int) = prefs.setIntruderThreshold(threshold)
    fun setLockNewAppsEnabled(enabled: Boolean) = prefs.setLockNewAppsEnabled(enabled)
    fun setHideNotificationPreviews(enabled: Boolean) = prefs.setHideNotificationPreviews(enabled)
    fun setLockScreenTheme(style: LockThemeStyle) = prefs.setLockScreenTheme(style)
    fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    fun setLockSelfAppEnabled(enabled: Boolean) = prefs.setLockSelfAppEnabled(enabled)
}

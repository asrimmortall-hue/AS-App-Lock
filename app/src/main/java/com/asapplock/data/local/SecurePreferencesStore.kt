package com.asapplock.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.asapplock.data.model.AppSettings
import com.asapplock.data.model.AutoLockMode
import com.asapplock.data.model.LockThemeStyle
import com.asapplock.data.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hardware-backed encrypted preference store.
 *
 * Uses Android Keystore AES-256-GCM MasterKey with EncryptedSharedPreferences
 * so settings and salted credential hashes are encrypted at rest.
 * Plaintext PINs or recovery codes are NEVER stored here.
 */
class SecurePreferencesStore(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            buildEncryptedPrefs(context)
        } catch (_: Exception) {
            // If a device Keystore key was invalidated (e.g. after backup/restore or lock reset),
            // wipe only the unreadable preference file so the app can recover gracefully instead of crashing.
            context.deleteSharedPreferences(PREFS_NAME)
            buildEncryptedPrefs(context)
        }
    }

    private fun buildEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun readSettings(): AppSettings {
        val autoLockName = prefs.getString(KEY_AUTO_LOCK_MODE, AutoLockMode.IMMEDIATE.name)
        val lockThemeName = prefs.getString(KEY_LOCK_THEME, LockThemeStyle.COSMIC_PURPLE.name)
        val themeModeName = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)

        return AppSettings(
            isOnboardingComplete = prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false),
            isProtectionEnabled = prefs.getBoolean(KEY_PROTECTION_ENABLED, true),
            pinLength = prefs.getInt(KEY_PIN_LENGTH, 4).let { if (it == 6) 6 else 4 },
            isBiometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false),
            autoLockMode = AutoLockMode.entries.find { it.name == autoLockName } ?: AutoLockMode.IMMEDIATE,
            intruderAlertEnabled = prefs.getBoolean(KEY_INTRUDER_ALERT_ENABLED, true),
            intruderSelfieEnabled = prefs.getBoolean(KEY_INTRUDER_SELFIE_ENABLED, false),
            intruderThreshold = prefs.getInt(KEY_INTRUDER_THRESHOLD, 3).coerceIn(1, 10),
            lockNewAppsEnabled = prefs.getBoolean(KEY_LOCK_NEW_APPS, false),
            hideNotificationPreviews = prefs.getBoolean(KEY_HIDE_NOTIFICATIONS, false),
            lockScreenTheme = LockThemeStyle.entries.find { it.name == lockThemeName } ?: LockThemeStyle.COSMIC_PURPLE,
            themeMode = ThemeMode.entries.find { it.name == themeModeName } ?: ThemeMode.DARK,
            lockSelfAppEnabled = prefs.getBoolean(KEY_LOCK_SELF_APP, true),
            hasRecoveryCode = !prefs.getString(KEY_RECOVERY_HASH, null).isNullOrEmpty(),
            securityQuestion = prefs.getString(KEY_SECURITY_QUESTION, "").orEmpty(),
            hasSecurityQuestion = !prefs.getString(KEY_SECURITY_QUESTION, null).isNullOrBlank() &&
                !prefs.getString(KEY_SECURITY_ANSWER_HASH, null).isNullOrEmpty()
        )
    }

    fun hasPinConfigured(): Boolean =
        !prefs.getString(KEY_PIN_HASH, null).isNullOrEmpty() &&
            !prefs.getString(KEY_PIN_SALT, null).isNullOrEmpty()

    fun savePinHash(hashBase64: String, saltBase64: String, pinLength: Int) {
        prefs.edit()
            .putString(KEY_PIN_HASH, hashBase64)
            .putString(KEY_PIN_SALT, saltBase64)
            .putInt(KEY_PIN_LENGTH, if (pinLength == 6) 6 else 4)
            .apply()
        refresh()
    }

    fun getPinHash(): String = prefs.getString(KEY_PIN_HASH, "") ?: ""
    fun getPinSalt(): String = prefs.getString(KEY_PIN_SALT, "") ?: ""

    fun saveRecoveryHash(hashBase64: String, saltBase64: String) {
        prefs.edit()
            .putString(KEY_RECOVERY_HASH, hashBase64)
            .putString(KEY_RECOVERY_SALT, saltBase64)
            .apply()
        refresh()
    }

    fun getRecoveryHash(): String = prefs.getString(KEY_RECOVERY_HASH, "") ?: ""
    fun getRecoverySalt(): String = prefs.getString(KEY_RECOVERY_SALT, "") ?: ""

    fun saveSecurityQuestion(question: String, answerHashBase64: String, answerSaltBase64: String) {
        prefs.edit()
            .putString(KEY_SECURITY_QUESTION, question.trim())
            .putString(KEY_SECURITY_ANSWER_HASH, answerHashBase64)
            .putString(KEY_SECURITY_ANSWER_SALT, answerSaltBase64)
            .apply()
        refresh()
    }

    fun getSecurityAnswerHash(): String = prefs.getString(KEY_SECURITY_ANSWER_HASH, "") ?: ""
    fun getSecurityAnswerSalt(): String = prefs.getString(KEY_SECURITY_ANSWER_SALT, "") ?: ""

    fun getLockoutUntilMillis(): Long = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
    fun setLockoutUntilMillis(timestamp: Long) {
        prefs.edit().putLong(KEY_LOCKOUT_UNTIL, timestamp).apply()
    }

    fun getFailedAttempts(): Int = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
    fun setFailedAttempts(count: Int) {
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, count.coerceAtLeast(0)).apply()
    }

    fun setOnboardingComplete(complete: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, complete).apply()
        refresh()
    }

    fun setProtectionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PROTECTION_ENABLED, enabled).apply()
        refresh()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        refresh()
    }

    fun setAutoLockMode(mode: AutoLockMode) {
        prefs.edit().putString(KEY_AUTO_LOCK_MODE, mode.name).apply()
        refresh()
    }

    fun setIntruderAlertEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INTRUDER_ALERT_ENABLED, enabled).apply()
        refresh()
    }

    fun setIntruderSelfieEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INTRUDER_SELFIE_ENABLED, enabled).apply()
        refresh()
    }

    fun setIntruderThreshold(threshold: Int) {
        prefs.edit().putInt(KEY_INTRUDER_THRESHOLD, threshold.coerceIn(1, 10)).apply()
        refresh()
    }

    fun setLockNewAppsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_NEW_APPS, enabled).apply()
        refresh()
    }

    fun setHideNotificationPreviews(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_NOTIFICATIONS, enabled).apply()
        refresh()
    }

    fun setLockScreenTheme(style: LockThemeStyle) {
        prefs.edit().putString(KEY_LOCK_THEME, style.name).apply()
        refresh()
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        refresh()
    }

    fun setLockSelfAppEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_SELF_APP, enabled).apply()
        refresh()
    }

    private fun refresh() {
        _settings.value = readSettings()
    }

    companion object {
        private const val PREFS_NAME = "as_app_lock_secure_prefs"
        private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
        private const val KEY_PROTECTION_ENABLED = "protection_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_LENGTH = "pin_length"
        private const val KEY_RECOVERY_HASH = "recovery_hash"
        private const val KEY_RECOVERY_SALT = "recovery_salt"
        private const val KEY_SECURITY_QUESTION = "security_question"
        private const val KEY_SECURITY_ANSWER_HASH = "security_answer_hash"
        private const val KEY_SECURITY_ANSWER_SALT = "security_answer_salt"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_AUTO_LOCK_MODE = "auto_lock_mode"
        private const val KEY_INTRUDER_ALERT_ENABLED = "intruder_alert_enabled"
        private const val KEY_INTRUDER_SELFIE_ENABLED = "intruder_selfie_enabled"
        private const val KEY_INTRUDER_THRESHOLD = "intruder_threshold"
        private const val KEY_LOCK_NEW_APPS = "lock_new_apps"
        private const val KEY_HIDE_NOTIFICATIONS = "hide_notifications"
        private const val KEY_LOCK_THEME = "lock_theme"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LOCK_SELF_APP = "lock_self_app"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
    }
}

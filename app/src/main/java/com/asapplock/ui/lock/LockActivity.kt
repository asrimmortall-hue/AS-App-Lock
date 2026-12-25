package com.asapplock.ui.lock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.asapplock.AsAppLockApp
import com.asapplock.core.security.BiometricHelper
import com.asapplock.core.security.NotificationHelper
import com.asapplock.core.theme.AsAppLockTheme
import com.asapplock.data.repository.IntruderCameraHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Secure authentication screen launched immediately when a protected app opens.
 *
 * Security hardening:
 * - FLAG_SECURE prevents screenshots and hides content in Android Recents.
 * - Back navigation sends the user to Home launcher instead of bypassing the lock.
 * - Supports PIN (PBKDF2 constant-time check), BiometricPrompt, and Recovery Key.
 * - Automatically logs intruder events and optionally captures a front-camera selfie
 *   when failed attempts reach the configured threshold.
 */
class LockActivity : FragmentActivity() {

    private val app: AsAppLockApp
        get() = application as AsAppLockApp

    private var targetPackage: String = ""
    private var launchTargetOnUnlock: Boolean = false

    private var enteredPin by mutableStateOf("")
    private var errorMessage by mutableStateOf<String?>(null)
    private var errorShakeTrigger by mutableIntStateOf(0)
    private var lockoutSecondsRemaining by mutableIntStateOf(0)
    private var biometricPromptedOnce = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent screenshots, screen recording, and recents preview leakage
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()

        targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        launchTargetOnUnlock = intent.getBooleanExtra(EXTRA_LAUNCH_ON_UNLOCK, false)

        if (targetPackage.isEmpty()) {
            finish()
            return
        }

        // Prevent Back button from bypassing the lock screen
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                navigateToHome()
            }
        })

        val appLabel = app.container.installedAppsRepository.getAppLabel(targetPackage)
        val appIcon = app.container.installedAppsRepository.getAppIcon(targetPackage)

        updateLockoutCountdown()

        setContent {
            val settings by app.container.repository.settings.collectAsState()
            val canUseBiometric = settings.isBiometricEnabled &&
                BiometricHelper.isBiometricAvailable(this)

            LaunchedEffect(lockoutSecondsRemaining) {
                if (lockoutSecondsRemaining > 0) {
                    delay(1_000L)
                    updateLockoutCountdown()
                }
            }

            LaunchedEffect(canUseBiometric, lockoutSecondsRemaining) {
                if (canUseBiometric && lockoutSecondsRemaining == 0 && !biometricPromptedOnce) {
                    biometricPromptedOnce = true
                    triggerBiometricPrompt(appLabel)
                }
            }

            AsAppLockTheme(themeMode = settings.themeMode) {
                LockScreenContent(
                    appName = appLabel,
                    appIcon = appIcon,
                    pinLength = settings.pinLength,
                    enteredPin = enteredPin,
                    errorMessage = errorMessage,
                    lockoutSecondsRemaining = lockoutSecondsRemaining,
                    errorShakeTrigger = errorShakeTrigger,
                    biometricEnabled = canUseBiometric,
                    lockThemeStyle = settings.lockScreenTheme,
                    hasRecoveryCode = settings.hasRecoveryCode,
                    onDigit = { digit ->
                        if (lockoutSecondsRemaining > 0) return@LockScreenContent
                        errorMessage = null
                        if (enteredPin.length < settings.pinLength) {
                            enteredPin += digit
                            if (enteredPin.length == settings.pinLength) {
                                verifyPinInput(enteredPin, appLabel)
                            }
                        }
                    },
                    onBackspace = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                            errorMessage = null
                        }
                    },
                    onBiometricClick = { triggerBiometricPrompt(appLabel) },
                    onVerifyRecoveryCode = { code, onResult ->
                        lifecycleScope.launch {
                            val valid = app.container.repository.verifyRecoveryCode(code)
                            onResult(valid)
                            if (valid) {
                                completeUnlock()
                            }
                        }
                    },
                    securityQuestion = settings.securityQuestion,
                    hasSecurityQuestion = settings.hasSecurityQuestion,
                    onVerifySecurityAnswer = { answer, onResult ->
                        lifecycleScope.launch {
                            val valid = app.container.repository.verifySecurityAnswer(answer)
                            onResult(valid)
                            if (valid) {
                                completeUnlock()
                            }
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newPkg = intent.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        if (newPkg.isNotEmpty() && newPkg != targetPackage) {
            targetPackage = newPkg
            enteredPin = ""
            errorMessage = null
            biometricPromptedOnce = false
        }
    }

    override fun onDestroy() {
        app.container.sessionManager.markLockScreenDismissed()
        super.onDestroy()
    }

    private fun updateLockoutCountdown() {
        val remainingMs = app.container.repository.getLockoutRemainingMillis()
        lockoutSecondsRemaining = if (remainingMs > 0L) ((remainingMs + 999L) / 1_000L).toInt() else 0
    }

    private fun triggerBiometricPrompt(appLabel: String) {
        if (lockoutSecondsRemaining > 0) return
        BiometricHelper.showBiometricPrompt(
            activity = this,
            title = "Unlock $appLabel",
            subtitle = "Use your fingerprint to continue",
            onSuccess = { completeUnlock() },
            onError = { msg -> errorMessage = msg }
        )
    }

    private fun verifyPinInput(pin: String, appLabel: String) {
        lifecycleScope.launch {
            val isValid = app.container.repository.verifyPin(pin)
            if (isValid) {
                completeUnlock()
            } else {
                enteredPin = ""
                errorShakeTrigger += 1
                val failedCount = app.container.repository.recordFailedAttempt()
                errorMessage = "Incorrect PIN (Attempt $failedCount)"
                updateLockoutCountdown()
                handleIntruderIfNeeded(appLabel, failedCount)
            }
        }
    }

    private fun handleIntruderIfNeeded(appLabel: String, failedCount: Int) {
        val settings = app.container.repository.settings.value
        if (!settings.intruderAlertEnabled || failedCount < settings.intruderThreshold) return

        val recordEvent: (String?) -> Unit = { photoPath ->
            lifecycleScope.launch {
                app.container.repository.logIntruderEvent(
                    targetPackage = targetPackage,
                    targetAppName = appLabel,
                    failedAttempts = failedCount,
                    photoPath = photoPath
                )
            }
            NotificationHelper.postSecurityAlert(
                context = this,
                title = "Intruder alert",
                message = "$failedCount failed unlock attempts on $appLabel."
            )
        }

        if (settings.intruderSelfieEnabled) {
            IntruderCameraHelper.captureIntruderPhoto(
                context = this,
                lifecycleOwner = this,
                onCaptured = recordEvent
            )
        } else {
            recordEvent(null)
        }
    }

    private fun completeUnlock() {
        app.container.repository.resetFailedAttempts()
        app.container.sessionManager.markAppUnlocked(targetPackage)

        if (launchTargetOnUnlock) {
            val launchIntent = packageManager.getLaunchIntentForPackage(targetPackage)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launchIntent)
            }
        }
        finish()
    }

    private fun navigateToHome() {
        app.container.sessionManager.markLockScreenDismissed()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        const val EXTRA_LAUNCH_ON_UNLOCK = "extra_launch_on_unlock"

        fun createIntent(
            context: Context,
            targetPackage: String,
            launchOnUnlock: Boolean = false
        ): Intent = Intent(context, LockActivity::class.java).apply {
            putExtra(EXTRA_TARGET_PACKAGE, targetPackage)
            putExtra(EXTRA_LAUNCH_ON_UNLOCK, launchOnUnlock)
        }
    }
}

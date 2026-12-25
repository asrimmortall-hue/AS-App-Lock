package com.asapplock

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.asapplock.core.security.BiometricHelper
import com.asapplock.core.security.PermissionStatusChecker
import com.asapplock.core.theme.AsAppLockTheme
import com.asapplock.data.model.AppInfo
import com.asapplock.service.AppLockMonitorService
import com.asapplock.ui.lock.LockActivity
import com.asapplock.ui.lock.LockScreenContent
import com.asapplock.ui.navigation.NavRoutes
import com.asapplock.ui.screens.AboutScreen
import com.asapplock.ui.screens.AllAppsScreen
import com.asapplock.ui.screens.ChangePinScreen
import com.asapplock.ui.screens.ConfirmPinScreen
import com.asapplock.ui.screens.CreatePinScreen
import com.asapplock.ui.screens.DashboardScreen
import com.asapplock.ui.screens.IntruderLogScreen
import com.asapplock.ui.screens.PermissionsScreen
import com.asapplock.ui.screens.SettingsScreen
import com.asapplock.ui.screens.SplashScreen
import com.asapplock.ui.screens.WelcomeScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val app: AsAppLockApp
        get() = application as AsAppLockApp

    private var permissionRefreshTick by mutableIntStateOf(0)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRefreshTick++
        if (!granted) {
            Toast.makeText(
                this,
                "Notification permission denied. Security alerts will remain muted.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRefreshTick++
        if (granted) {
            app.container.repository.setIntruderSelfieEnabled(true)
        } else {
            app.container.repository.setIntruderSelfieEnabled(false)
            Toast.makeText(
                this,
                "Camera permission is required for Intruder Selfie.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val scope = rememberCoroutineScope()
            val navController = rememberNavController()
            val settings by app.container.repository.settings.collectAsState()
            val lockedPackages by app.container.repository.lockedPackageNames.collectAsState(initial = emptySet())
            val intruderEvents by app.container.repository.intruderEvents.collectAsState(initial = emptyList())
            val intruderCount by app.container.repository.intruderCount.collectAsState(initial = 0)

            var installedApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
            var isLoadingApps by remember { mutableStateOf(true) }
            var permissionHealth by remember { mutableStateOf(PermissionStatusChecker.checkAll(this)) }

            val latestLockedPackages by rememberUpdatedState(lockedPackages)
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        permissionHealth = PermissionStatusChecker.checkAll(this@MainActivity)
                        AppLockMonitorService.startIfNeeded(this@MainActivity)
                        scope.launch {
                            installedApps = app.container.installedAppsRepository.getLaunchableApps(latestLockedPackages)
                            isLoadingApps = false
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            LaunchedEffect(permissionRefreshTick) {
                permissionHealth = PermissionStatusChecker.checkAll(this@MainActivity)
            }

            LaunchedEffect(lockedPackages) {
                installedApps = app.container.installedAppsRepository.getLaunchableApps(lockedPackages)
                isLoadingApps = false
            }

            AsAppLockTheme(themeMode = settings.themeMode) {
                NavHost(
                    navController = navController,
                    startDestination = NavRoutes.SPLASH
                ) {
                    // 1. Splash Screen
                    composable(NavRoutes.SPLASH) {
                        SplashScreen(
                            onFinished = {
                                val nextRoute = when {
                                    !settings.isOnboardingComplete || !app.container.repository.hasPinConfigured() ->
                                        NavRoutes.WELCOME
                                    settings.lockSelfAppEnabled && !app.container.sessionManager.isSelfAppUnlocked ->
                                        NavRoutes.SELF_LOCK
                                    else -> NavRoutes.DASHBOARD
                                }
                                navController.navigate(nextRoute) {
                                    popUpTo(NavRoutes.SPLASH) { inclusive = true }
                                }
                            }
                        )
                    }

                    // 2. Welcome Screen
                    composable(NavRoutes.WELCOME) {
                        WelcomeScreen(
                            onGetStarted = { navController.navigate(NavRoutes.CREATE_PIN) }
                        )
                    }

                    // 3. Create PIN Screen
                    composable(NavRoutes.CREATE_PIN) {
                        CreatePinScreen(
                            onBack = { navController.popBackStack() },
                            onPinChosen = { pin, _ ->
                                navController.navigate(NavRoutes.confirmPin(pin))
                            }
                        )
                    }

                    // 4. Confirm PIN Screen
                    composable(
                        route = NavRoutes.CONFIRM_PIN,
                        arguments = listOf(navArgument("pin") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val expectedPin = backStackEntry.arguments?.getString("pin").orEmpty()
                        ConfirmPinScreen(
                            expectedPin = expectedPin,
                            biometricAvailable = permissionHealth.isBiometricAvailable,
                            onBack = { navController.popBackStack() },
                            onConfirmed = { pin, enableBiometric, onRecoveryReady ->
                                scope.launch {
                                    app.container.repository.setPin(pin)
                                    app.container.repository.setBiometricEnabled(enableBiometric)
                                    val code = app.container.repository.generateAndStoreRecoveryCode()
                                    app.container.repository.setOnboardingComplete(true)
                                    app.container.sessionManager.markSelfAppUnlocked(true)
                                    onRecoveryReady(code)
                                }
                            },
                            onOnboardingFinished = {
                                navController.navigate(NavRoutes.PERMISSIONS_ONBOARDING) {
                                    popUpTo(NavRoutes.WELCOME) { inclusive = true }
                                }
                            }
                        )
                    }

                    // Post-onboarding Permission Setup
                    composable(NavRoutes.PERMISSIONS_ONBOARDING) {
                        PermissionsScreen(
                            permissionHealth = permissionHealth,
                            showContinueButton = true,
                            onOpenAccessibility = { PermissionStatusChecker.openAccessibilitySettings(this@MainActivity) },
                            onOpenUsageAccess = { PermissionStatusChecker.openUsageAccessSettings(this@MainActivity) },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    PermissionStatusChecker.openAppDetailsSettings(this@MainActivity)
                                }
                            },
                            onOpenNotificationListener = { PermissionStatusChecker.openNotificationListenerSettings(this@MainActivity) },
                            onRequestCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            onOpenBatterySettings = { PermissionStatusChecker.openBatteryOptimizationSettings(this@MainActivity) },
                            onOpenAppInfo = { PermissionStatusChecker.openAppDetailsSettings(this@MainActivity) },
                            onContinue = {
                                AppLockMonitorService.startIfNeeded(this@MainActivity)
                                navController.navigate(NavRoutes.DASHBOARD) {
                                    popUpTo(NavRoutes.PERMISSIONS_ONBOARDING) { inclusive = true }
                                }
                            }
                        )
                    }

                    // In-app Lock Authentication for opening AS App Lock itself
                    composable(NavRoutes.SELF_LOCK) {
                        var enteredPin by remember { mutableStateOf("") }
                        var errorMessage by remember { mutableStateOf<String?>(null) }
                        var shakeTrigger by remember { mutableIntStateOf(0) }
                        var lockoutSec by remember {
                            mutableIntStateOf(
                                ((app.container.repository.getLockoutRemainingMillis() + 999L) / 1_000L).toInt()
                            )
                        }
                        var promptedBio by remember { mutableStateOf(false) }

                        val canBio = settings.isBiometricEnabled && permissionHealth.isBiometricAvailable

                        LaunchedEffect(lockoutSec) {
                            if (lockoutSec > 0) {
                                delay(1_000L)
                                val rem = app.container.repository.getLockoutRemainingMillis()
                                lockoutSec = if (rem > 0L) ((rem + 999L) / 1_000L).toInt() else 0
                            }
                        }

                        LaunchedEffect(canBio) {
                            if (canBio && lockoutSec == 0 && !promptedBio) {
                                promptedBio = true
                                BiometricHelper.showBiometricPrompt(
                                    activity = this@MainActivity,
                                    title = "Unlock AS App Lock",
                                    subtitle = "Confirm your identity to manage app locks",
                                    onSuccess = {
                                        app.container.repository.resetFailedAttempts()
                                        app.container.sessionManager.markSelfAppUnlocked(true)
                                        navController.navigate(NavRoutes.DASHBOARD) {
                                            popUpTo(NavRoutes.SELF_LOCK) { inclusive = true }
                                        }
                                    },
                                    onError = { errorMessage = it }
                                )
                            }
                        }

                        LockScreenContent(
                            appName = "AS App Lock",
                            appIcon = null,
                            pinLength = settings.pinLength,
                            enteredPin = enteredPin,
                            errorMessage = errorMessage,
                            lockoutSecondsRemaining = lockoutSec,
                            errorShakeTrigger = shakeTrigger,
                            biometricEnabled = canBio,
                            lockThemeStyle = settings.lockScreenTheme,
                            hasRecoveryCode = settings.hasRecoveryCode,
                            onDigit = { digit ->
                                if (lockoutSec > 0) return@LockScreenContent
                                errorMessage = null
                                if (enteredPin.length < settings.pinLength) {
                                    enteredPin += digit
                                    if (enteredPin.length == settings.pinLength) {
                                        val attempt = enteredPin
                                        scope.launch {
                                            if (app.container.repository.verifyPin(attempt)) {
                                                app.container.repository.resetFailedAttempts()
                                                app.container.sessionManager.markSelfAppUnlocked(true)
                                                navController.navigate(NavRoutes.DASHBOARD) {
                                                    popUpTo(NavRoutes.SELF_LOCK) { inclusive = true }
                                                }
                                            } else {
                                                enteredPin = ""
                                                shakeTrigger++
                                                val count = app.container.repository.recordFailedAttempt()
                                                errorMessage = "Incorrect PIN (Attempt $count)"
                                                val rem = app.container.repository.getLockoutRemainingMillis()
                                                lockoutSec = if (rem > 0L) ((rem + 999L) / 1_000L).toInt() else 0
                                            }
                                        }
                                    }
                                }
                            },
                            onBackspace = {
                                if (enteredPin.isNotEmpty()) {
                                    enteredPin = enteredPin.dropLast(1)
                                    errorMessage = null
                                }
                            },
                            onBiometricClick = {
                                BiometricHelper.showBiometricPrompt(
                                    activity = this@MainActivity,
                                    title = "Unlock AS App Lock",
                                    subtitle = "Confirm your identity to manage app locks",
                                    onSuccess = {
                                        app.container.repository.resetFailedAttempts()
                                        app.container.sessionManager.markSelfAppUnlocked(true)
                                        navController.navigate(NavRoutes.DASHBOARD) {
                                            popUpTo(NavRoutes.SELF_LOCK) { inclusive = true }
                                        }
                                    },
                                    onError = { errorMessage = it }
                                )
                            },
                            onVerifyRecoveryCode = { code, onResult ->
                                scope.launch {
                                    val valid = app.container.repository.verifyRecoveryCode(code)
                                    onResult(valid)
                                    if (valid) {
                                        app.container.repository.resetFailedAttempts()
                                        app.container.sessionManager.markSelfAppUnlocked(true)
                                        navController.navigate(NavRoutes.DASHBOARD) {
                                            popUpTo(NavRoutes.SELF_LOCK) { inclusive = true }
                                        }
                                        navController.navigate(NavRoutes.CHANGE_PIN)
                                    }
                                }
                            },
                            securityQuestion = settings.securityQuestion,
                            hasSecurityQuestion = settings.hasSecurityQuestion,
                            onVerifySecurityAnswer = { answer, onResult ->
                                scope.launch {
                                    val valid = app.container.repository.verifySecurityAnswer(answer)
                                    onResult(valid)
                                    if (valid) {
                                        app.container.repository.resetFailedAttempts()
                                        app.container.sessionManager.markSelfAppUnlocked(true)
                                        navController.navigate(NavRoutes.DASHBOARD) {
                                            popUpTo(NavRoutes.SELF_LOCK) { inclusive = true }
                                        }
                                        navController.navigate(NavRoutes.CHANGE_PIN)
                                    }
                                }
                            }
                        )
                    }

                    // 5. Home Dashboard
                    composable(NavRoutes.DASHBOARD) {
                        DashboardScreen(
                            settings = settings,
                            permissionHealth = permissionHealth,
                            allApps = installedApps,
                            intruderCount = intruderCount,
                            onToggleProtection = { enabled ->
                                app.container.repository.setProtectionEnabled(enabled)
                                if (enabled) {
                                    AppLockMonitorService.startIfNeeded(this@MainActivity)
                                } else {
                                    AppLockMonitorService.stop(this@MainActivity)
                                    app.container.sessionManager.clearAll()
                                }
                            },
                            onNavigateAllApps = { navController.navigate(NavRoutes.ALL_APPS) },
                            onNavigateSettings = { navController.navigate(NavRoutes.SETTINGS) },
                            onNavigatePermissions = { navController.navigate(NavRoutes.PERMISSIONS) },
                            onNavigateIntruderLogs = { navController.navigate(NavRoutes.INTRUDER_LOGS) },
                            onLaunchLockedApp = { pkg ->
                                startActivity(
                                    LockActivity.createIntent(
                                        context = this@MainActivity,
                                        targetPackage = pkg,
                                        launchOnUnlock = true
                                    )
                                )
                            }
                        )
                    }

                    // 6. All Apps Screen
                    composable(NavRoutes.ALL_APPS) {
                        AllAppsScreen(
                            apps = installedApps,
                            isLoading = isLoadingApps,
                            onBack = { navController.popBackStack() },
                            onToggleAppLock = { info, locked ->
                                scope.launch {
                                    app.container.repository.setAppLocked(info.packageName, info.label, locked)
                                    if (!locked) {
                                        app.container.sessionManager.clearSessionForPackage(info.packageName)
                                    }
                                }
                            },
                            onBatchLock = { list ->
                                scope.launch {
                                    app.container.repository.batchLockApps(list.map { it.packageName to it.label })
                                    Toast.makeText(
                                        this@MainActivity,
                                        "${list.size} app(s) locked",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onBatchUnlock = { list ->
                                scope.launch {
                                    app.container.repository.batchUnlockApps(list.map { it.packageName })
                                    list.forEach { app.container.sessionManager.clearSessionForPackage(it.packageName) }
                                    Toast.makeText(
                                        this@MainActivity,
                                        "${list.size} app(s) unlocked",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    }

                    // 8. Security Settings Screen
                    composable(NavRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            permissionHealth = permissionHealth,
                            intruderCount = intruderCount,
                            onBack = { navController.popBackStack() },
                            onNavigateChangePin = { navController.navigate(NavRoutes.CHANGE_PIN) },
                            onNavigatePermissions = { navController.navigate(NavRoutes.PERMISSIONS) },
                            onNavigateIntruderLogs = { navController.navigate(NavRoutes.INTRUDER_LOGS) },
                            onNavigateAbout = { navController.navigate(NavRoutes.ABOUT) },
                            onToggleBiometric = { app.container.repository.setBiometricEnabled(it) },
                            onSelectAutoLockMode = { app.container.repository.setAutoLockMode(it) },
                            onToggleIntruderAlert = { app.container.repository.setIntruderAlertEnabled(it) },
                            onToggleIntruderSelfie = { enable ->
                                if (enable && !permissionHealth.isCameraGranted) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                } else {
                                    app.container.repository.setIntruderSelfieEnabled(enable)
                                }
                            },
                            onSelectIntruderThreshold = { app.container.repository.setIntruderThreshold(it) },
                            onToggleLockNewApps = { app.container.repository.setLockNewAppsEnabled(it) },
                            onToggleHideNotifications = { enable ->
                                app.container.repository.setHideNotificationPreviews(enable)
                                if (enable && !permissionHealth.isNotificationListenerEnabled) {
                                    PermissionStatusChecker.openNotificationListenerSettings(this@MainActivity)
                                }
                            },
                            onSelectLockTheme = { app.container.repository.setLockScreenTheme(it) },
                            onSelectThemeMode = { app.container.repository.setThemeMode(it) },
                            onToggleLockSelfApp = { app.container.repository.setLockSelfAppEnabled(it) },
                            onRegenerateRecoveryCode = { onResult ->
                                scope.launch {
                                    val code = app.container.repository.generateAndStoreRecoveryCode()
                                    onResult(code)
                                }
                            },
                            onSaveSecurityQuestion = { question, answer, onResult ->
                                scope.launch {
                                    val result = app.container.repository.saveSecurityQuestion(question, answer)
                                    if (result.isSuccess) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Security question saved",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    onResult(result)
                                }
                            }
                        )
                    }

                    // 9. Change PIN Screen
                    composable(NavRoutes.CHANGE_PIN) {
                        ChangePinScreen(
                            currentPinLength = settings.pinLength,
                            hasRecoveryCode = settings.hasRecoveryCode,
                            onBack = { navController.popBackStack() },
                            onVerifyCurrentPin = { pin, onResult ->
                                scope.launch {
                                    onResult(app.container.repository.verifyPin(pin))
                                }
                            },
                            onVerifyRecoveryCode = { code, onResult ->
                                scope.launch {
                                    onResult(app.container.repository.verifyRecoveryCode(code))
                                }
                            },
                            onSaveNewPin = { newPin, onComplete ->
                                scope.launch {
                                    app.container.repository.setPin(newPin)
                                    Toast.makeText(
                                        this@MainActivity,
                                        "PIN updated securely",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onComplete()
                                }
                            }
                        )
                    }

                    // Permissions Center
                    composable(NavRoutes.PERMISSIONS) {
                        PermissionsScreen(
                            permissionHealth = permissionHealth,
                            onBack = { navController.popBackStack() },
                            onOpenAccessibility = { PermissionStatusChecker.openAccessibilitySettings(this@MainActivity) },
                            onOpenUsageAccess = { PermissionStatusChecker.openUsageAccessSettings(this@MainActivity) },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    PermissionStatusChecker.openAppDetailsSettings(this@MainActivity)
                                }
                            },
                            onOpenNotificationListener = { PermissionStatusChecker.openNotificationListenerSettings(this@MainActivity) },
                            onRequestCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            onOpenBatterySettings = { PermissionStatusChecker.openBatteryOptimizationSettings(this@MainActivity) },
                            onOpenAppInfo = { PermissionStatusChecker.openAppDetailsSettings(this@MainActivity) }
                        )
                    }

                    // Intruder Log Screen
                    composable(NavRoutes.INTRUDER_LOGS) {
                        IntruderLogScreen(
                            events = intruderEvents,
                            onBack = { navController.popBackStack() },
                            onDeleteEvent = { event ->
                                scope.launch { app.container.repository.deleteIntruderEvent(event) }
                            },
                            onClearAll = {
                                scope.launch { app.container.repository.clearAllIntruderEvents(intruderEvents) }
                            }
                        )
                    }

                    // 10. About Screen
                    composable(NavRoutes.ABOUT) {
                        AboutScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}

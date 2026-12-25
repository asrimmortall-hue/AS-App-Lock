package com.asapplock.ui.lock

import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.asapplock.core.theme.CyanGlow
import com.asapplock.core.theme.DangerRose
import com.asapplock.core.theme.DeepPurple
import com.asapplock.core.theme.ElectricBlue
import com.asapplock.core.theme.ElectricBlueBright
import com.asapplock.core.theme.SoftPurple
import com.asapplock.data.model.LockThemeStyle
import com.asapplock.ui.components.AppIconImage
import com.asapplock.ui.components.PinDotsIndicator
import com.asapplock.ui.components.PinKeypad
import kotlin.math.roundToInt

private data class LockStylePalette(
    val gradient: List<Color>,
    val accent: Color,
    val keyBg: Color
)

private fun LockThemeStyle.palette(): LockStylePalette = when (this) {
    LockThemeStyle.COSMIC_PURPLE -> LockStylePalette(
        gradient = listOf(Color(0xFF090D24), Color(0xFF23114D), Color(0xFF0E1B47)),
        accent = SoftPurple,
        keyBg = Color(0xFF1F2250).copy(alpha = 0.72f)
    )
    LockThemeStyle.ELECTRIC_CYBER -> LockStylePalette(
        gradient = listOf(Color(0xFF061024), Color(0xFF0B2A59), Color(0xFF091B3A)),
        accent = CyanGlow,
        keyBg = Color(0xFF11294E).copy(alpha = 0.75f)
    )
    LockThemeStyle.MIDNIGHT_MINIMAL -> LockStylePalette(
        gradient = listOf(Color(0xFF07090F), Color(0xFF0E121E), Color(0xFF07090F)),
        accent = Color(0xFFE2E8F0),
        keyBg = Color(0xFF1B2133).copy(alpha = 0.7f)
    )
    LockThemeStyle.FROSTED_AURORA -> LockStylePalette(
        gradient = listOf(Color(0xFF141136), Color(0xFF1B2A6B), Color(0xFF2E1065)),
        accent = ElectricBlueBright,
        keyBg = Color.White.copy(alpha = 0.14f)
    )
}

@Composable
fun LockScreenContent(
    appName: String,
    appIcon: Drawable?,
    pinLength: Int,
    enteredPin: String,
    errorMessage: String?,
    lockoutSecondsRemaining: Int,
    errorShakeTrigger: Int,
    biometricEnabled: Boolean,
    lockThemeStyle: LockThemeStyle,
    hasRecoveryCode: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onBiometricClick: () -> Unit,
    onVerifyRecoveryCode: (String, onResult: (Boolean) -> Unit) -> Unit,
    securityQuestion: String = "",
    hasSecurityQuestion: Boolean = false,
    onVerifySecurityAnswer: (String, onResult: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) }
) {
    val palette = remember(lockThemeStyle) { lockThemeStyle.palette() }
    val shakeOffset = remember { Animatable(0f) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var showSecurityQuestionDialog by remember { mutableStateOf(false) }

    LaunchedEffect(errorShakeTrigger) {
        if (errorShakeTrigger > 0) {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 360
                    (-18f) at 50
                    18f at 110
                    (-14f) at 170
                    14f at 230
                    (-8f) at 290
                    0f at 360
                }
            )
        }
    }

    val isLockedOut = lockoutSecondsRemaining > 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(palette.gradient))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Subtle ambient glow
        Box(
            modifier = Modifier
                .size(260.dp)
                .align(Alignment.TopCenter)
                .offset(y = (-40).dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(palette.accent.copy(alpha = 0.22f), Color.Transparent)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top badge
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 18.dp)
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    if (appIcon != null) {
                        AppIconImage(
                            drawable = appIcon,
                            contentDescription = appName,
                            size = 76.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Brush.linearGradient(listOf(DeepPurple, ElectricBlue))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = appName,
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .offset(x = 6.dp, y = 6.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .border(2.dp, Color(0xFF090D24), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color(0xFF090D24),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = appName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isLockedOut) {
                        "Too many attempts • Try again in ${lockoutSecondsRemaining}s"
                    } else {
                        "Enter your $pinLength-digit PIN to unlock"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isLockedOut) DangerRose else Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(26.dp))

                Box(
                    modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                ) {
                    PinDotsIndicator(
                        pinLength = pinLength,
                        filledCount = enteredPin.length,
                        isError = errorMessage != null && !isLockedOut,
                        accentColor = palette.accent,
                        errorColor = DangerRose
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedVisibility(visible = errorMessage != null || isLockedOut) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(DangerRose.copy(alpha = 0.16f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isLockedOut) {
                                "Security cooldown active (${lockoutSecondsRemaining}s)"
                            } else {
                                errorMessage.orEmpty()
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = DangerRose
                        )
                    }
                }
            }

            // Keypad section
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                PinKeypad(
                    onDigit = onDigit,
                    onBackspace = onBackspace,
                    showBiometric = biometricEnabled && !isLockedOut,
                    onBiometricClick = onBiometricClick,
                    enabled = !isLockedOut,
                    accentColor = palette.accent,
                    keyBackground = palette.keyBg,
                    keyTextColor = Color.White
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (hasSecurityQuestion || hasRecoveryCode) {
                    TextButton(onClick = {
                        if (hasSecurityQuestion) showSecurityQuestionDialog = true
                        else showRecoveryDialog = true
                    }) {
                        Text(
                            text = "Forgot PIN?",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent.copy(alpha = 0.9f)
                        )
                    }
                } else {
                    Text(
                        text = "Protected by AS App Lock",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                }
            }
        }
    }

    if (showRecoveryDialog) {
        RecoveryCodeDialog(
            onDismiss = { showRecoveryDialog = false },
            onVerify = onVerifyRecoveryCode
        )
    }

    if (showSecurityQuestionDialog) {
        SecurityQuestionVerifyDialog(
            question = securityQuestion,
            hasRecoveryCodeFallback = hasRecoveryCode,
            onSwitchToRecoveryKey = {
                showSecurityQuestionDialog = false
                showRecoveryDialog = true
            },
            onDismiss = { showSecurityQuestionDialog = false },
            onVerify = onVerifySecurityAnswer
        )
    }
}

@Composable
private fun SecurityQuestionVerifyDialog(
    question: String,
    hasRecoveryCodeFallback: Boolean,
    onSwitchToRecoveryKey: () -> Unit,
    onDismiss: () -> Unit,
    onVerify: (String, onResult: (Boolean) -> Unit) -> Unit
) {
    var answer by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = SoftPurple) },
        title = { Text("Security Question", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = question, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = answer,
                    onValueChange = {
                        answer = it
                        error = null
                    },
                    singleLine = true,
                    label = { Text("Your Answer") },
                    isError = error != null,
                    supportingText = error?.let { msg -> { Text(msg) } }
                )
                if (hasRecoveryCodeFallback) {
                    TextButton(onClick = onSwitchToRecoveryKey) {
                        Text("Use Recovery Key instead")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onVerify(answer) { ok ->
                    if (ok) onDismiss() else error = "Incorrect answer. Please try again."
                }
            }) { Text("Verify") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RecoveryCodeDialog(
    onDismiss: () -> Unit,
    onVerify: (String, onResult: (Boolean) -> Unit) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = SoftPurple
            )
        },
        title = {
            Text(
                text = "Recover with Key",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your 8-character recovery key (e.g. ABCD-EFGH) to unlock and reset access.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase().take(9)
                        error = null
                    },
                    singleLine = true,
                    label = { Text("Recovery Key") },
                    isError = error != null,
                    supportingText = error?.let { msg -> { Text(msg) } }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onVerify(code) { success ->
                        if (success) {
                            onDismiss()
                        } else {
                            error = "Invalid recovery key. Please try again."
                        }
                    }
                }
            ) {
                Text("Verify")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

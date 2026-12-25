package com.asapplock.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asapplock.core.theme.DeepPurple
import com.asapplock.core.theme.ElectricBlueBright
import com.asapplock.ui.components.AsAppLockTopBar
import com.asapplock.ui.components.PinDotsIndicator
import com.asapplock.ui.components.PinKeypad

private enum class ChangePinStep {
    VERIFY_CURRENT,
    ENTER_NEW,
    CONFIRM_NEW
}

@Composable
fun ChangePinScreen(
    currentPinLength: Int,
    hasRecoveryCode: Boolean,
    onBack: () -> Unit,
    onVerifyCurrentPin: (String, onResult: (Boolean) -> Unit) -> Unit,
    onVerifyRecoveryCode: (String, onResult: (Boolean) -> Unit) -> Unit,
    onSaveNewPin: (String, onComplete: () -> Unit) -> Unit
) {
    var step by remember { mutableStateOf(ChangePinStep.VERIFY_CURRENT) }
    var targetLength by remember { mutableIntStateOf(currentPinLength) }
    var enteredPin by remember { mutableStateOf("") }
    var pendingNewPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }

    val activePinLength = if (step == ChangePinStep.VERIFY_CURRENT) currentPinLength else targetLength

    val heading = when (step) {
        ChangePinStep.VERIFY_CURRENT -> "Enter current PIN"
        ChangePinStep.ENTER_NEW -> "Enter new $targetLength-digit PIN"
        ChangePinStep.CONFIRM_NEW -> "Confirm new $targetLength-digit PIN"
    }

    val subtitle = when (step) {
        ChangePinStep.VERIFY_CURRENT -> "Step 1 of 3 • Verify identity"
        ChangePinStep.ENTER_NEW -> "Step 2 of 3 • Choose new PIN"
        ChangePinStep.CONFIRM_NEW -> "Step 3 of 3 • Re-enter to confirm"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AsAppLockTopBar(
            title = "Change PIN",
            subtitle = subtitle,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (step == ChangePinStep.ENTER_NEW) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp)
                    ) {
                        listOf(4, 6).forEach { len ->
                            val selected = targetLength == len
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) DeepPurple else Color.Transparent)
                                    .clickable {
                                        targetLength = len
                                        enteredPin = ""
                                    }
                                    .padding(horizontal = 18.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "$len Digits",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = errorMessage ?: "Your PIN is hashed locally with PBKDF2-SHA256.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(28.dp))

                PinDotsIndicator(
                    pinLength = activePinLength,
                    filledCount = enteredPin.length,
                    isError = errorMessage != null
                )
            }

            Column(
                modifier = Modifier.padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PinKeypad(
                    onDigit = { digit ->
                        if (enteredPin.length < activePinLength) {
                            enteredPin += digit
                            errorMessage = null
                            if (enteredPin.length == activePinLength) {
                                val submitted = enteredPin
                                when (step) {
                                    ChangePinStep.VERIFY_CURRENT -> {
                                        onVerifyCurrentPin(submitted) { valid ->
                                            if (valid) {
                                                enteredPin = ""
                                                step = ChangePinStep.ENTER_NEW
                                            } else {
                                                enteredPin = ""
                                                errorMessage = "Incorrect current PIN."
                                            }
                                        }
                                    }
                                    ChangePinStep.ENTER_NEW -> {
                                        pendingNewPin = submitted
                                        enteredPin = ""
                                        step = ChangePinStep.CONFIRM_NEW
                                    }
                                    ChangePinStep.CONFIRM_NEW -> {
                                        if (submitted == pendingNewPin) {
                                            onSaveNewPin(submitted, onBack)
                                        } else {
                                            enteredPin = ""
                                            errorMessage = "PINs do not match. Try again."
                                        }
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
                    }
                )

                if (step == ChangePinStep.VERIFY_CURRENT && hasRecoveryCode) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(onClick = { showForgotDialog = true }) {
                        Text(
                            text = "Forgot current PIN? Use Recovery Key",
                            color = ElectricBlueBright
                        )
                    }
                }
            }
        }
    }

    if (showForgotDialog) {
        var code by remember { mutableStateOf("") }
        var recoveryError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text("Verify Recovery Key", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter your saved recovery key to set a new PIN.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = code,
                        onValueChange = {
                            code = it.uppercase().take(9)
                            recoveryError = null
                        },
                        singleLine = true,
                        label = { Text("Recovery Key") },
                        isError = recoveryError != null,
                        supportingText = recoveryError?.let { msg -> { Text(msg) } }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onVerifyRecoveryCode(code) { valid ->
                            if (valid) {
                                showForgotDialog = false
                                enteredPin = ""
                                step = ChangePinStep.ENTER_NEW
                            } else {
                                recoveryError = "Invalid recovery key."
                            }
                        }
                    }
                ) {
                    Text("Verify")
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text("Cancel") }
            }
        )
    }
}

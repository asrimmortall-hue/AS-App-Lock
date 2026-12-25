package com.asapplock.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asapplock.BuildConfig
import com.asapplock.core.theme.ElectricBlueBright
import com.asapplock.core.theme.SoftPurple
import com.asapplock.core.theme.SuccessEmerald
import com.asapplock.ui.components.AsAppLockTopBar
import com.asapplock.ui.components.BrandShieldLogo
import com.asapplock.ui.components.GlassCard

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AsAppLockTopBar(
            title = "About",
            subtitle = "AS App Lock",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BrandShieldLogo(size = 88.dp)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "AS App Lock",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "A privacy-first, modern Android app locker engineered with Jetpack Compose, Material 3, Android Keystore, and BiometricPrompt.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            item {
                AboutInfoCard(
                    icon = Icons.Rounded.Lock,
                    accent = SoftPurple,
                    title = "Cryptographic Security",
                    body = "Your PIN and recovery key are never stored in plain text. Each credential uses a unique 16-byte random salt hashed with PBKDF2WithHmacSHA256 (120,000 iterations) and constant-time comparison."
                )
            }
            item {
                AboutInfoCard(
                    icon = Icons.Rounded.Storage,
                    accent = ElectricBlueBright,
                    title = "Encrypted Local Storage",
                    body = "Preferences and credential hashes are encrypted at rest with Android Keystore AES-256-GCM MasterKey. Locked apps and intruder alerts live strictly in local storage with cloud backup disabled."
                )
            }
            item {
                AboutInfoCard(
                    icon = Icons.Rounded.Security,
                    accent = SuccessEmerald,
                    title = "Honest Monitoring & API Compliance",
                    body = "Accessibility Service runs with canRetrieveWindowContent=\"false\" so screen text is never read. An optional Usage Access foreground service fallback is also supported using official Android APIs only."
                )
            }
            item {
                AboutInfoCard(
                    icon = Icons.Rounded.PrivacyTip,
                    accent = Color(0xFF38BDF8),
                    title = "Your Privacy Guarantee",
                    body = "No analytics SDKs, no ads, no internet permission required, and zero data leaves your device. Optional features like Camera (intruder selfie) and Notification Access stay inactive unless you explicitly enable them."
                )
            }
            item {
                Text(
                    text = "Built with Kotlin • Jetpack Compose • Room • CameraX • BiometricPrompt",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun AboutInfoCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    body: String
) {
    GlassCard {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

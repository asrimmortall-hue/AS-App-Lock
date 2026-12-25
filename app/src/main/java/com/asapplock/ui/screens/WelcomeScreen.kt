package com.asapplock.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asapplock.core.theme.DeepPurple
import com.asapplock.core.theme.ElectricBlueBright
import com.asapplock.core.theme.SoftPurple
import com.asapplock.ui.components.BrandShieldLogo
import com.asapplock.ui.components.GlassCard
import com.asapplock.ui.components.GradientPrimaryButton

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(20.dp))
            BrandShieldLogo(size = 92.dp)
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = "Welcome to\nAS App Lock",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Keep your private apps, photos, and messages protected with hardware-backed encryption and instant biometric unlock.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            PermissionExplainRow(
                icon = Icons.Rounded.AccessibilityNew,
                accent = SoftPurple,
                title = "App Monitoring Permission",
                description = "Detects only the name of the app you open so the lock screen appears instantly. Screen content is never read."
            )
            Spacer(modifier = Modifier.height(12.dp))
            PermissionExplainRow(
                icon = Icons.Rounded.Fingerprint,
                accent = ElectricBlueBright,
                title = "Biometric & PIN Protection",
                description = "Your PIN is hashed with PBKDF2-SHA256 and stored securely via Android Keystore — never as plain text."
            )
            Spacer(modifier = Modifier.height(12.dp))
            PermissionExplainRow(
                icon = Icons.Rounded.NotificationsActive,
                accent = Color(0xFF38BDF8),
                title = "Alerts & Optional Privacy",
                description = "Notifications, Camera (intruder selfie), and Notification Access are optional and only used when you enable them."
            )
            Spacer(modifier = Modifier.height(12.dp))
            PermissionExplainRow(
                icon = Icons.Rounded.VerifiedUser,
                accent = Color(0xFF10B981),
                title = "Zero Cloud Uploads",
                description = "All locked app rules, security logs, and settings stay 100% locally on your phone."
            )
        }

        Column(modifier = Modifier.padding(top = 28.dp)) {
            GradientPrimaryButton(
                text = "Create Your PIN",
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                onClick = onGetStarted
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "You will review and enable permissions right after setup.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PermissionExplainRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    description: String
) {
    GlassCard(cornerRadius = 18.dp) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

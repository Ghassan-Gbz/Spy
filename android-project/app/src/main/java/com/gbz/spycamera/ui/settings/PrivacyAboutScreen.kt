package com.gbz.spycamera.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gbz.spycamera.domain.DeviceCapabilities
import com.gbz.spycamera.ui.components.GbzLogoMark
import com.gbz.spycamera.ui.components.GlassCard
import com.gbz.spycamera.ui.theme.GbzColors

@Composable
fun PrivacyAboutScreen(
    capabilities: DeviceCapabilities,
    onBack: () -> Unit
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Privacy & Developer Info", style = MaterialTheme.typography.titleLarge)
            }

            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GbzLogoMark(size = 52.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("GBZ Spy Camera — Ultimate Edition", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Developed by Ghassan Bin Zia", color = GbzColors.ElectricBlue, fontWeight = FontWeight.SemiBold)
                        Text("Package: com.gbz.spycamera", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            GlassCard {
                Text("Privacy & Consent Guarantees", style = MaterialTheme.typography.titleMedium)
                Text("• Explicit Owner Approval: Every viewer connection requires camera-owner verification via 6-digit PIN / QR token and an explicit approval prompt.", style = MaterialTheme.typography.bodySmall)
                Text("• Transparent Active Indicator: Live camera streaming always displays a high-visibility foreground notification and active-camera banner.", style = MaterialTheme.typography.bodySmall)
                Text("• Zero Hidden Capture: No background covert recording, no permission bypasses, and no automatic camera activation.", style = MaterialTheme.typography.bodySmall)
                Text("• 100% Local Encrypted Transport: Video and control packets use AES-256-GCM + HMAC-SHA256 strictly over Wi-Fi Direct or your local Wi-Fi/Hotspot.", style = MaterialTheme.typography.bodySmall)
                Text("• Zero Cloud Servers: No Firebase, no external streaming servers, no analytics, and no paid APIs.", style = MaterialTheme.typography.bodySmall)
            }

            GlassCard {
                Text("Hardware Capability Inspection", style = MaterialTheme.typography.titleMedium)
                Text("Rear Camera: ${if (capabilities.hasRearCamera) "Available" else "Missing"}")
                Text("Front Camera: ${if (capabilities.hasFrontCamera) "Available" else "Missing"}")
                Text("Hardware H.264 AVC: ${if (capabilities.supportsHardwareH264) "Supported" else "Software Fallback"}")
                Text("Wi-Fi Direct (P2P): ${if (capabilities.supportsWifiDirect) "Supported" else "Unsupported"}")
                Text("Bluetooth LE: ${if (capabilities.supportsBle) "Supported" else "Unsupported"}")
            }
        }
    }
}

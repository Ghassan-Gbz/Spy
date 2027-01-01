package com.gbz.spycamera.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gbz.spycamera.domain.ConnectionStatus
import com.gbz.spycamera.domain.DeviceCapabilities
import com.gbz.spycamera.domain.PairedDevice
import com.gbz.spycamera.ui.components.GbzLogoMark
import com.gbz.spycamera.ui.components.GlassCard
import com.gbz.spycamera.ui.components.TelemetryPill
import com.gbz.spycamera.ui.theme.GbzColors

@Composable
fun DashboardScreen(
    connectionStatus: ConnectionStatus,
    statusMessage: String,
    capabilities: DeviceCapabilities,
    pairedDevices: List<PairedDevice>,
    onSelectCameraMode: () -> Unit,
    onSelectViewerMode: () -> Unit,
    onQuickReconnect: (PairedDevice) -> Unit,
    onRemovePairedDevice: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPrivacyAbout: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Branding Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GbzLogoMark(size = 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "GBZ Spy Camera",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ULTIMATE LOCAL WIRELESS SYSTEM",
                            style = MaterialTheme.typography.labelMedium,
                            color = GbzColors.ElectricBlue
                        )
                    }
                }
                Row {
                    IconButton(onClick = onOpenPrivacyAbout) {
                        Icon(Icons.Default.Info, contentDescription = "Privacy & About")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            }

            // Connection & Security Status Card
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Wireless & Session Status", style = MaterialTheme.typography.titleMedium)
                    TelemetryPill(
                        label = "STATE",
                        value = connectionStatus.label,
                        accent = if (connectionStatus == ConnectionStatus.STREAMING) GbzColors.LiveGreen else GbzColors.ElectricBlue
                    )
                }
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryPill(
                        label = "P2P",
                        value = if (capabilities.supportsWifiDirect) "Ready" else "Unsupported",
                        accent = if (capabilities.supportsWifiDirect) GbzColors.LiveGreen else GbzColors.WarningAmber
                    )
                    TelemetryPill(
                        label = "BLE",
                        value = if (capabilities.supportsBle) "Ready" else "Off",
                        accent = if (capabilities.supportsBle) GbzColors.VioletAccent else GbzColors.TextSecondary
                    )
                    TelemetryPill(
                        label = "ENC",
                        value = "AES-256",
                        accent = GbzColors.CyanGlow
                    )
                }
            }

            // Primary Role Selectors
            Text(
                text = "Select Device Operating Mode",
                style = MaterialTheme.typography.titleMedium
            )

            // MODE A — CAMERA DEVICE
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            listOf(
                                GbzColors.ElectricBlue.copy(alpha = 0.22f),
                                GbzColors.CharcoalSurface
                            )
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Videocam,
                            contentDescription = null,
                            tint = GbzColors.ElectricBlue,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("MODE A — CAMERA DEVICE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Broadcast encrypted live H.264 camera video to an approved Viewer phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = onSelectCameraMode,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = GbzColors.ElectricBlue),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Activate Camera Device", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // MODE B — VIEWER DEVICE
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            listOf(
                                GbzColors.VioletAccent.copy(alpha = 0.22f),
                                GbzColors.CharcoalSurface
                            )
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.LiveTv,
                            contentDescription = null,
                            tint = GbzColors.VioletAccent,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("MODE B — VIEWER DEVICE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Discover paired GBZ cameras via Wi-Fi Direct, Hotspot, or QR and monitor live.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = onSelectViewerMode,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = GbzColors.VioletAccent),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Open Viewer Monitor", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Wireless Transport Priority Card
            GlassCard {
                Text("Free Local Wireless Architecture", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WifiTethering, null, tint = GbzColors.ElectricBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("1. Wi-Fi Direct (Zero router/internet)", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, null, tint = GbzColors.CyanGlow, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("2. Local Wi-Fi / Mobile Hotspot (mDNS + LAN)", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bluetooth, null, tint = GbzColors.VioletAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("3. BLE Discovery & Pairing Assistance", style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Previously Paired Devices
            GlassCard {
                Text("Previously Paired Devices", style = MaterialTheme.typography.titleMedium)
                if (pairedDevices.isEmpty()) {
                    Text(
                        "No saved devices yet. Pair a Camera and Viewer device to enable one-tap reconnection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    pairedDevices.forEach { dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.displayName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${dev.preferredMethod.label} • ${dev.lastIp}:${dev.lastPort}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                OutlinedButton(onClick = { onQuickReconnect(dev) }) {
                                    Text("Connect")
                                }
                                IconButton(onClick = { onRemovePairedDevice(dev.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Forget Device")
                                }
                            }
                        }
                    }
                }
            }

            // Footer actions & Developer credit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onOpenSettings, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Settings, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Settings")
                }
                OutlinedButton(onClick = onOpenPrivacyAbout, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Privacy & About")
                }
            }

            Text(
                text = "GBZ Spy Camera v1.0 Ultimate • Developed by Ghassan Bin Zia",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

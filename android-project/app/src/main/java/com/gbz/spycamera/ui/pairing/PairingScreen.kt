package com.gbz.spycamera.ui.pairing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.DeviceCapabilities
import com.gbz.spycamera.domain.DiscoveredPeer
import com.gbz.spycamera.domain.PairingPayload
import com.gbz.spycamera.security.SessionSecurityManager
import com.gbz.spycamera.streaming.StreamTransportProtocol
import com.gbz.spycamera.ui.components.GlassCard
import com.gbz.spycamera.ui.components.TelemetryPill
import com.gbz.spycamera.ui.theme.GbzColors

@Composable
fun PairingScreen(
    discoveredPeers: List<DiscoveredPeer>,
    capabilities: DeviceCapabilities,
    statusMessage: String,
    securityManager: SessionSecurityManager,
    onStartDiscovery: () -> Unit,
    onConnectWifiDirectPeer: (DiscoveredPeer) -> Unit,
    onConnectEndpoint: (host: String, port: Int, pin: String, token: String, label: String, method: ConnectionMethod) -> Unit,
    onConnectQrPayload: (PairingPayload) -> Unit,
    onBack: () -> Unit
) {
    var manualHost by remember { mutableStateOf("") }
    var manualPin by remember { mutableStateOf("") }
    var manualToken by remember { mutableStateOf("") }
    var qrRawInput by remember { mutableStateOf("") }
    var parseError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        onStartDiscovery()
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text("Discover & Pair Camera", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onStartDiscovery) {
                    Icon(Icons.Default.Refresh, contentDescription = "Rescan")
                }
            }

            if (capabilities.limitationNotes.isNotEmpty()) {
                GlassCard(borderColor = GbzColors.WarningAmber) {
                    Text("Device Compatibility Notes", style = MaterialTheme.typography.titleMedium)
                    capabilities.limitationNotes.forEach { note ->
                        Text("• $note", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            GlassCard {
                Text("Nearby GBZ Camera Devices", style = MaterialTheme.typography.titleMedium)
                Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (discoveredPeers.isEmpty()) {
                    Text(
                        "Searching Wi-Fi Direct, Local Wi-Fi (mDNS), and BLE beacons. Ensure both devices run GBZ Spy Camera.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    discoveredPeers.forEach { peer ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.name, fontWeight = FontWeight.SemiBold)
                                TelemetryPill(peer.method.label, if (peer.hostAddress.isNotBlank()) peer.hostAddress else "P2P", GbzColors.ElectricBlue)
                            }
                            Button(
                                onClick = {
                                    if (peer.method == ConnectionMethod.WIFI_DIRECT && peer.hostAddress.isBlank()) {
                                        onConnectWifiDirectPeer(peer)
                                    } else {
                                        manualHost = peer.hostAddress
                                    }
                                }
                            ) {
                                Text(if (peer.hostAddress.isBlank()) "Link P2P" else "Select")
                            }
                        }
                    }
                }
            }

            // 6-Digit Pairing Code + Local IP Connect
            GlassCard {
                Text("6-Digit PIN & Local Endpoint", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = manualHost,
                    onValueChange = { manualHost = it },
                    label = { Text("Camera IP (e.g. 192.168.43.1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = manualPin,
                    onValueChange = { if (it.length <= 6) manualPin = it.filter(Char::isDigit) },
                    label = { Text("6-Digit Pairing Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = manualToken,
                    onValueChange = { manualToken = it },
                    label = { Text("Session Token (from QR or Camera)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onConnectEndpoint(
                            manualHost.trim(),
                            StreamTransportProtocol.DEFAULT_PORT,
                            manualPin.trim(),
                            manualToken.trim(),
                            manualHost.trim(),
                            ConnectionMethod.LOCAL_WIFI
                        )
                    },
                    enabled = manualHost.isNotBlank() && manualPin.length == 6,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = GbzColors.ElectricBlue),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Connect & Request Approval")
                }
            }

            // QR Payload Quick-Connect
            GlassCard {
                Text("QR Payload Paste / Scan Import", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = qrRawInput,
                    onValueChange = { qrRawInput = it; parseError = null },
                    label = { Text("Paste scanned GBZ QR JSON payload") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (parseError != null) {
                    Text(parseError!!, color = GbzColors.ActiveCameraCrimson, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(
                    onClick = {
                        val parsed = securityManager.decodeQrPayload(qrRawInput.trim())
                        if (parsed != null) {
                            onConnectQrPayload(parsed)
                        } else {
                            parseError = "Invalid GBZ Spy Camera QR payload."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pair via QR Payload")
                }
            }

            // Troubleshooting Card
            GlassCard {
                Text("Connection Troubleshooting", style = MaterialTheme.typography.titleMedium)
                Text("• If Wi-Fi Direct fails on older OEMs, connect both phones to one phone's Mobile Hotspot.", style = MaterialTheme.typography.bodySmall)
                Text("• Keep Bluetooth & Wi-Fi enabled for fastest discovery.", style = MaterialTheme.typography.bodySmall)
                Text("• Camera owner must explicitly tap Approve on the incoming viewer prompt.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

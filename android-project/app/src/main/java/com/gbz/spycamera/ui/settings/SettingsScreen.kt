package com.gbz.spycamera.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gbz.spycamera.domain.AppSettings
import com.gbz.spycamera.domain.CameraLens
import com.gbz.spycamera.domain.ConnectionHistoryEntry
import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.ThemeMode
import com.gbz.spycamera.domain.VideoProfile
import com.gbz.spycamera.ui.components.GlassCard
import com.gbz.spycamera.ui.theme.GbzColors

@Composable
fun SettingsScreen(
    settings: AppSettings,
    history: List<ConnectionHistoryEntry>,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onClearHistory: () -> Unit,
    onOpenPrivacyAbout: () -> Unit,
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
                Text("Settings", style = MaterialTheme.typography.titleLarge)
            }

            GlassCard {
                Text("Default Camera & Video", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CameraLens.entries.forEach { lens ->
                        FilterChip(
                            selected = settings.defaultCamera == lens,
                            onClick = { onUpdateSettings { it.copy(defaultCamera = lens) } },
                            label = { Text(lens.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = settings.defaultProfile == profile,
                            onClick = { onUpdateSettings { it.copy(defaultProfile = profile) } },
                            label = { Text(profile.name) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20, 24, 30).forEach { fps ->
                        FilterChip(
                            selected = settings.defaultFps == fps,
                            onClick = { onUpdateSettings { it.copy(defaultFps = fps) } },
                            label = { Text("$fps FPS") }
                        )
                    }
                }
            }

            GlassCard {
                Text("Preferred Wireless Transport", style = MaterialTheme.typography.titleMedium)
                ConnectionMethod.entries.forEach { method ->
                    FilterChip(
                        selected = settings.preferredMethod == method,
                        onClick = { onUpdateSettings { it.copy(preferredMethod = method) } },
                        label = { Text(method.label) }
                    )
                }
            }

            GlassCard {
                Text("Performance, Power & Privacy", style = MaterialTheme.typography.titleMedium)
                SettingToggleRow("Automatic Reconnection", settings.autoReconnect) { v ->
                    onUpdateSettings { it.copy(autoReconnect = v) }
                }
                SettingToggleRow("Battery-Saving Mode", settings.batterySavingMode) { v ->
                    onUpdateSettings { it.copy(batterySavingMode = v) }
                }
                SettingToggleRow("Low-Bandwidth Adaptive Mode", settings.lowBandwidthMode) { v ->
                    onUpdateSettings { it.copy(lowBandwidthMode = v) }
                }
                SettingToggleRow("Allow Viewer Camera Switch", settings.allowRemoteCameraSwitch) { v ->
                    onUpdateSettings { it.copy(allowRemoteCameraSwitch = v) }
                }
                SettingToggleRow("Sound & Vibration Feedback", settings.soundAndVibration) { v ->
                    onUpdateSettings { it.copy(soundAndVibration = v) }
                }
            }

            GlassCard {
                Text("Appearance Theme", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            label = { Text(mode.name) }
                        )
                    }
                }
            }

            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Local Connection History (${history.size})", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = onClearHistory,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GbzColors.ActiveCameraCrimson)
                    ) {
                        Text("Clear")
                    }
                }
                history.take(5).forEach { entry ->
                    Text(
                        "${entry.peerName} (${entry.role.name}) • ${entry.durationSeconds}s • ${entry.outcome}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            GlassCard {
                Text("Application Information", style = MaterialTheme.typography.titleMedium)
                Text("GBZ Spy Camera — Ultimate Edition", fontWeight = FontWeight.SemiBold)
                Text("Package: com.gbz.spycamera")
                Text("Developed by Ghassan Bin Zia", color = GbzColors.ElectricBlue, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onOpenPrivacyAbout, modifier = Modifier.fillMaxWidth()) {
                    Text("View Privacy Guarantees & Architecture")
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

package com.gbz.spycamera.ui.camera

import android.graphics.Bitmap
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gbz.spycamera.camera.CameraHardwareState
import com.gbz.spycamera.domain.ConnectionStatus
import com.gbz.spycamera.domain.PairingPayload
import com.gbz.spycamera.domain.PendingApprovalRequest
import com.gbz.spycamera.domain.StreamTelemetry
import com.gbz.spycamera.domain.VideoProfile
import com.gbz.spycamera.security.SessionSecurityManager
import com.gbz.spycamera.ui.components.ActiveCameraIndicatorBanner
import com.gbz.spycamera.ui.components.GlassCard
import com.gbz.spycamera.ui.components.TelemetryPill
import com.gbz.spycamera.ui.components.ViewerApprovalDialog
import com.gbz.spycamera.ui.theme.GbzColors
import com.gbz.spycamera.utils.QrCodeUtils

@Composable
fun CameraScreen(
    isStreaming: Boolean,
    connectionStatus: ConnectionStatus,
    statusMessage: String,
    connectedViewerName: String?,
    activeProfile: VideoProfile,
    activeFps: Int,
    hardwareState: CameraHardwareState,
    telemetry: StreamTelemetry,
    pairingPayload: PairingPayload?,
    pendingApproval: PendingApprovalRequest?,
    securityManager: SessionSecurityManager,
    onPrepareCamera: (androidx.lifecycle.LifecycleOwner, PreviewView) -> Unit,
    onStartStreaming: () -> Unit,
    onStopStreaming: () -> Unit,
    onEndSession: () -> Unit,
    onSwitchLens: () -> Unit,
    onToggleFlash: (Boolean) -> Unit,
    onZoomChanged: (Float) -> Unit,
    onExposureChanged: (Int) -> Unit,
    onTapFocus: (Float, Float, Float, Float) -> Unit,
    onSelectProfile: (VideoProfile) -> Unit,
    onSelectFps: (Int) -> Unit,
    onApproveViewer: () -> Unit,
    onDeclineViewer: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    var showQrDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onPrepareCamera(lifecycleOwner, previewView)
    }

    DisposableEffect(Unit) {
        onDispose {
            // Session only stops when explicitly ended or lifecycle cleared
        }
    }

    if (pendingApproval != null) {
        ViewerApprovalDialog(
            request = pendingApproval,
            onApprove = onApproveViewer,
            onDecline = onDeclineViewer
        )
    }

    if (showQrDialog && pairingPayload != null) {
        val qrBitmap: Bitmap? = remember(pairingPayload) {
            QrCodeUtils.generateQrBitmap(securityManager.encodeQrPayload(pairingPayload), 512)
        }
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = { Text("Scan to Pair Viewer") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Pairing QR Code",
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    Text("6-Digit PIN: ${pairingPayload.pairingCode}", fontWeight = FontWeight.Bold)
                    Text(
                        "Endpoint: ${pairingPayload.host}:${pairingPayload.port}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showQrDialog = false }) { Text("Done") }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEndSession) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "End Session")
                    }
                    Column {
                        Text("Camera Device", style = MaterialTheme.typography.titleLarge)
                        Text(connectionStatus.label, style = MaterialTheme.typography.labelMedium, color = GbzColors.ElectricBlue)
                    }
                }
                Row {
                    IconButton(onClick = { showQrDialog = true }) {
                        Icon(Icons.Default.QrCode2, contentDescription = "Pairing QR")
                    }
                    IconButton(onClick = onSwitchLens) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = "Switch Front/Rear")
                    }
                }
            }

            // Unmistakable active-camera indicator
            ActiveCameraIndicatorBanner(isStreaming = isStreaming, viewerName = connectedViewerName)

            // Live CameraX Preview Surface with Tap-to-Focus
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            onTapFocus(
                                offset.x,
                                offset.y,
                                size.width.toFloat(),
                                size.height.toFloat()
                            )
                        }
                    }
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryPill("LENS", hardwareState.activeLens.label, GbzColors.CyanGlow)
                    if (isStreaming) {
                        TelemetryPill("FPS", "${telemetry.currentFps.toInt()}/${activeFps}", GbzColors.LiveGreen)
                        TelemetryPill("KBPS", "${telemetry.bitrateKbps}", GbzColors.VioletAccent)
                    }
                }
            }

            // Pairing Info & Connected Viewer
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (connectedViewerName != null) "Connected Viewer: $connectedViewerName" else "Pairing Code: ${pairingPayload?.pairingCode ?: "------"}",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { showQrDialog = true }) {
                        Text("QR Code")
                    }
                }
            }

            // Start / Stop Streaming Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartStreaming,
                    enabled = !isStreaming,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = GbzColors.LiveGreen),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Start Streaming")
                }
                Button(
                    onClick = onStopStreaming,
                    enabled = isStreaming,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = GbzColors.ActiveCameraCrimson),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Stop, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Streaming")
                }
            }

            // Hardware Controls: Flash, Zoom, Exposure
            GlassCard {
                Text("Camera Optics & Hardware", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onToggleFlash(!hardwareState.flashEnabled) },
                        enabled = hardwareState.hasFlashUnit
                    ) {
                        Icon(
                            if (hardwareState.flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (hardwareState.flashEnabled) "Flash ON" else "Flash OFF")
                    }
                    OutlinedButton(onClick = onSwitchLens) {
                        Icon(Icons.Default.Cameraswitch, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Switch Camera")
                    }
                }

                if (hardwareState.maxZoom > hardwareState.minZoom) {
                    Text("Zoom: ${"%.1f".format(hardwareState.zoomRatio)}x", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = hardwareState.zoomRatio,
                        onValueChange = onZoomChanged,
                        valueRange = hardwareState.minZoom..minOf(hardwareState.maxZoom, 6f)
                    )
                }

                if (hardwareState.exposureRange.last > hardwareState.exposureRange.first) {
                    Text("Exposure Compensation: ${hardwareState.exposureIndex}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = hardwareState.exposureIndex.toFloat(),
                        onValueChange = { onExposureChanged(it.toInt()) },
                        valueRange = hardwareState.exposureRange.first.toFloat()..hardwareState.exposureRange.last.toFloat()
                    )
                }
            }

            // Profile & FPS Selectors
            GlassCard {
                Text("H.264 Encoding Profile", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = activeProfile == profile,
                            onClick = { onSelectProfile(profile) },
                            label = { Text(profile.name) }
                        )
                    }
                }
                Text("Target Frame Rate", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20, 24, 30).forEach { fps ->
                        FilterChip(
                            selected = activeFps == fps,
                            onClick = { onSelectFps(fps) },
                            label = { Text("$fps FPS") }
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onEndSession,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("End Camera Session & Return")
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

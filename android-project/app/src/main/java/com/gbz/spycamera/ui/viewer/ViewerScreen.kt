package com.gbz.spycamera.ui.viewer

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gbz.spycamera.domain.ConnectionStatus
import com.gbz.spycamera.domain.StreamTelemetry
import com.gbz.spycamera.ui.components.GlassCard
import com.gbz.spycamera.ui.components.TelemetryPill
import com.gbz.spycamera.ui.theme.GbzColors

@Composable
fun ViewerScreen(
    connectedCameraName: String?,
    connectionStatus: ConnectionStatus,
    statusMessage: String,
    telemetry: StreamTelemetry,
    isFullscreen: Boolean,
    onBindSurface: (android.view.Surface?) -> Unit,
    onRequestSwitchCamera: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onDisconnect: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val videoBoxModifier = if (isFullscreen) {
        Modifier.fillMaxSize().background(Color.Black)
    } else {
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black)
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isFullscreen) androidx.compose.foundation.layout.PaddingValues(0.dp) else padding)
                .padding(if (isFullscreen) 0.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isFullscreen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(connectedCameraName ?: "Live Viewer", style = MaterialTheme.typography.titleLarge)
                        Text(connectionStatus.label, style = MaterialTheme.typography.labelMedium, color = GbzColors.LiveGreen)
                    }
                    Row {
                        IconButton(onClick = {
                            val current = activity?.requestedOrientation
                            activity?.requestedOrientation = if (current == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            }
                        }) {
                            Icon(Icons.Default.ScreenRotation, contentDescription = "Rotate Screen")
                        }
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen")
                        }
                    }
                }
            }

            // Live Decoded H.264 Video Surface
            Box(modifier = videoBoxModifier) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) {
                                    onBindSurface(holder.surface)
                                }
                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                    onBindSurface(holder.surface)
                                }
                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    onBindSurface(null)
                                }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Overlay telemetry strip
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TelemetryPill("RES", "${telemetry.width}×${telemetry.height}", GbzColors.CyanGlow)
                    TelemetryPill("FPS", "${telemetry.currentFps.toInt()}", GbzColors.LiveGreen)
                    TelemetryPill("RTT", "${telemetry.latencyMs}ms", if (telemetry.latencyMs < 90) GbzColors.ElectricBlue else GbzColors.WarningAmber)
                }

                if (isFullscreen) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onRequestSwitchCamera,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Default.Cameraswitch, null, tint = Color.White)
                        }
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Default.FullscreenExit, null, tint = Color.White)
                        }
                    }
                }
            }

            if (!isFullscreen) {
                GlassCard {
                    Text("Stream Quality & Link Telemetry", style = MaterialTheme.typography.titleMedium)
                    Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryPill("SIGNAL", "${telemetry.signalQuality}%", GbzColors.LiveGreen)
                        TelemetryPill("BITRATE", "${telemetry.bitrateKbps} kbps", GbzColors.VioletAccent)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRequestSwitchCamera,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Cameraswitch, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Switch Camera")
                    }
                    Button(
                        onClick = onDisconnect,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = GbzColors.ActiveCameraCrimson),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Close, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Disconnect", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

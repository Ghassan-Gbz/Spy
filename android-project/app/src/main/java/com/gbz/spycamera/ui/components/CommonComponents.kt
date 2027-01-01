package com.gbz.spycamera.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gbz.spycamera.domain.PendingApprovalRequest
import com.gbz.spycamera.ui.theme.GbzColors

@Composable
fun GbzLogoMark(modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Canvas(modifier = modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val center = Offset(radius, radius)

        drawCircle(
            brush = Brush.linearGradient(
                listOf(GbzColors.ElectricBlue, GbzColors.VioletAccent)
            ),
            radius = radius - 2f,
            center = center,
            style = Stroke(width = radius * 0.14f)
        )
        drawCircle(
            color = GbzColors.CharcoalElevated,
            radius = radius * 0.68f,
            center = center
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(GbzColors.CyanGlow, GbzColors.ElectricBlue),
                center = center,
                radius = radius * 0.4f
            ),
            radius = radius * 0.36f,
            center = center
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = radius * 0.1f,
            center = Offset(center.x + radius * 0.12f, center.y - radius * 0.12f)
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = GbzColors.GlassBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
fun ActiveCameraIndicatorBanner(
    isStreaming: Boolean,
    viewerName: String?
) {
    val transition = rememberInfiniteTransition(label = "cam_pulse")
    val pulseColor by transition.animateColor(
        initialValue = GbzColors.ActiveCameraCrimson,
        targetValue = Color(0xFF991B1B),
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulse"
    )

    val bg = if (isStreaming) pulseColor.copy(alpha = 0.22f) else GbzColors.CharcoalElevated
    val dot = if (isStreaming) pulseColor else GbzColors.WarningAmber
    val label = if (isStreaming) {
        "CAMERA ACTIVE — LIVE STREAMING TO ${viewerName ?: "PAIRED VIEWER"}"
    } else {
        "LOCAL PREVIEW ONLY — NOT TRANSMITTING"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dot)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isStreaming) Color(0xFFFCA5A5) else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun TelemetryPill(label: String, value: String, accent: Color = GbzColors.ElectricBlue) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$label ",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ViewerApprovalDialog(
    request: PendingApprovalRequest,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("Authorize Live Camera Viewer?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Device: ${request.peerName}", fontWeight = FontWeight.SemiBold)
                Text("Address: ${request.remoteAddress}")
                Text("Transport: ${request.method.label}")
                Text("Verified 6-digit PIN: ${request.presentedCode}")
                Text(
                    "Approving will start live encrypted H.264 camera streaming with an active-camera notification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onApprove,
                colors = ButtonDefaults.buttonColors(containerColor = GbzColors.LiveGreen)
            ) {
                Text("Approve & Stream")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDecline) {
                Text("Decline")
            }
        }
    )
}

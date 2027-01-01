package com.gbz.spycamera.domain

import java.util.UUID

enum class DeviceRole {
    UNSELECTED,
    CAMERA,
    VIEWER
}

enum class ConnectionMethod(val label: String, val priority: Int) {
    WIFI_DIRECT("Wi-Fi Direct (P2P)", 1),
    LOCAL_WIFI("Local Wi-Fi / Hotspot", 2),
    BLE_ASSISTED("BLE Pairing + Local IP", 3)
}

enum class VideoProfile(
    val label: String,
    val width: Int,
    val height: Int,
    val targetFps: Int,
    val targetBitrateBps: Int,
    val minBitrateBps: Int
) {
    LOW("Low (640×480)", 640, 480, 24, 900_000, 350_000),
    STANDARD("Standard (1280×720)", 1280, 720, 30, 2_200_000, 750_000),
    HIGH("High (1920×1080)", 1920, 1080, 30, 4_500_000, 1_400_000)
}

enum class CameraLens(val label: String) {
    REAR("Rear Camera"),
    FRONT("Front Camera")
}

enum class ThemeMode(val label: String) {
    DARK("Futuristic Dark"),
    LIGHT("Clean Light"),
    SYSTEM("Follow System")
}

enum class ConnectionStatus(val label: String) {
    IDLE("Ready"),
    DISCOVERING("Scanning Local Network"),
    PAIRING("Authenticating Peer"),
    AWAITING_APPROVAL("Awaiting Camera Owner Approval"),
    CONNECTED("Connected"),
    STREAMING("Live Streaming Active"),
    RECONNECTING("Reconnecting to Peer"),
    ERROR("Connection Interrupted")
}

data class StreamTelemetry(
    val width: Int = 1280,
    val height: Int = 720,
    val currentFps: Float = 0f,
    val targetFps: Int = 30,
    val bitrateKbps: Int = 0,
    val latencyMs: Long = 0L,
    val packetLossPercent: Float = 0f,
    val signalQuality: Int = 100, // 0..100
    val activeLens: CameraLens = CameraLens.REAR,
    val isAdaptiveThrottled: Boolean = false
)

data class DiscoveredPeer(
    val id: String,
    val name: String,
    val hostAddress: String,
    val port: Int,
    val method: ConnectionMethod,
    val deviceAddress: String = "", // MAC for Wi-Fi Direct or BLE
    val signalRssi: Int = -55,
    val supportsCameraSwitch: Boolean = true,
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class PairedDevice(
    val id: String,
    val displayName: String,
    val lastIp: String,
    val lastPort: Int,
    val deviceAddress: String,
    val preferredMethod: ConnectionMethod,
    val sharedKeyHex: String,
    val autoReconnect: Boolean = true,
    val lastConnectedEpochMs: Long = System.currentTimeMillis()
)

data class ConnectionHistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val peerName: String,
    val role: DeviceRole,
    val method: ConnectionMethod,
    val timestampMs: Long = System.currentTimeMillis(),
    val durationSeconds: Long = 0L,
    val averageLatencyMs: Long = 0L,
    val outcome: String = "Completed"
)

data class PairingPayload(
    val deviceName: String,
    val host: String,
    val port: Int,
    val pairingCode: String,
    val sessionToken: String,
    val method: ConnectionMethod,
    val timestampMs: Long = System.currentTimeMillis()
)

data class PendingApprovalRequest(
    val peerId: String,
    val peerName: String,
    val remoteAddress: String,
    val method: ConnectionMethod,
    val presentedCode: String
)

data class AppSettings(
    val defaultCamera: CameraLens = CameraLens.REAR,
    val defaultProfile: VideoProfile = VideoProfile.STANDARD,
    val defaultFps: Int = 30,
    val preferredMethod: ConnectionMethod = ConnectionMethod.WIFI_DIRECT,
    val autoReconnect: Boolean = true,
    val batterySavingMode: Boolean = false,
    val lowBandwidthMode: Boolean = false,
    val soundAndVibration: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val allowRemoteCameraSwitch: Boolean = true,
    val explicitLocalRecording: Boolean = false
)

data class DeviceCapabilities(
    val hasRearCamera: Boolean = true,
    val hasFrontCamera: Boolean = true,
    val hasFlash: Boolean = false,
    val supportsHardwareH264: Boolean = true,
    val supportsWifiDirect: Boolean = true,
    val supportsBle: Boolean = true,
    val maxSupportedWidth: Int = 1920,
    val maxSupportedHeight: Int = 1080,
    val limitationNotes: List<String> = emptyList()
)

enum class ControlCommandType(val code: Byte) {
    AUTH_CHALLENGE(0x01),
    AUTH_RESPONSE(0x02),
    AUTH_APPROVED(0x03),
    AUTH_REJECTED(0x04),
    START_STREAM(0x05),
    STOP_STREAM(0x06),
    SWITCH_CAMERA(0x07),
    SET_PROFILE(0x08),
    SET_FPS(0x09),
    HEARTBEAT_PING(0x0A),
    HEARTBEAT_PONG(0x0B),
    BITRATE_ADVISORY(0x0C),
    TELEMETRY_REPORT(0x0D),
    DISCONNECT(0x0E)
}

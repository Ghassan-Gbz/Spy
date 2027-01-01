package com.gbz.spycamera.ui

import android.app.Application
import android.os.Build
import android.view.Surface
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.gbz.spycamera.camera.CameraEngine
import com.gbz.spycamera.camera.CameraHardwareState
import com.gbz.spycamera.data.AppPreferencesRepository
import com.gbz.spycamera.domain.AppSettings
import com.gbz.spycamera.domain.CameraLens
import com.gbz.spycamera.domain.ConnectionHistoryEntry
import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.ConnectionStatus
import com.gbz.spycamera.domain.ControlCommandType
import com.gbz.spycamera.domain.DeviceCapabilities
import com.gbz.spycamera.domain.DeviceRole
import com.gbz.spycamera.domain.DiscoveredPeer
import com.gbz.spycamera.domain.PairedDevice
import com.gbz.spycamera.domain.PairingPayload
import com.gbz.spycamera.domain.PendingApprovalRequest
import com.gbz.spycamera.domain.StreamTelemetry
import com.gbz.spycamera.domain.VideoProfile
import com.gbz.spycamera.networking.ConnectionCoordinator
import com.gbz.spycamera.security.SessionSecurityManager
import com.gbz.spycamera.services.CameraStreamingForegroundService
import com.gbz.spycamera.streaming.H264VideoDecoder
import com.gbz.spycamera.streaming.H264VideoEncoder
import com.gbz.spycamera.streaming.StreamTransportProtocol
import com.gbz.spycamera.utils.CompatibilityChecker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val preferences = AppPreferencesRepository(appContext)
    val security = SessionSecurityManager()
    val cameraEngine = CameraEngine(appContext)
    val coordinator = ConnectionCoordinator(appContext, viewModelScope)
    val transport = StreamTransportProtocol(viewModelScope, security)

    val settings: StateFlow<AppSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val pairedDevices: StateFlow<List<PairedDevice>> = preferences.pairedDevicesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val history: StateFlow<List<ConnectionHistoryEntry>> = preferences.historyFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val discoveredPeers: StateFlow<List<DiscoveredPeer>> = coordinator.discoveredPeers
    val cameraHardwareState: StateFlow<CameraHardwareState> = cameraEngine.state

    private val _capabilities = MutableStateFlow(CompatibilityChecker.inspect(appContext))
    val capabilities: StateFlow<DeviceCapabilities> = _capabilities.asStateFlow()

    private val _activeRole = MutableStateFlow(DeviceRole.UNSELECTED)
    val activeRole: StateFlow<DeviceRole> = _activeRole.asStateFlow()

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.IDLE)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _statusMessage = MutableStateFlow("Ready for encrypted local pairing")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _activeProfile = MutableStateFlow(VideoProfile.STANDARD)
    val activeProfile: StateFlow<VideoProfile> = _activeProfile.asStateFlow()

    private val _activeFps = MutableStateFlow(30)
    val activeFps: StateFlow<Int> = _activeFps.asStateFlow()

    private val _activeLens = MutableStateFlow(CameraLens.REAR)
    val activeLens: StateFlow<CameraLens> = _activeLens.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _connectedPeerName = MutableStateFlow<String?>(null)
    val connectedPeerName: StateFlow<String?> = _connectedPeerName.asStateFlow()

    private val _pendingApproval = MutableStateFlow<PendingApprovalRequest?>(null)
    val pendingApproval: StateFlow<PendingApprovalRequest?> = _pendingApproval.asStateFlow()

    private val _pairingPayload = MutableStateFlow<PairingPayload?>(null)
    val pairingPayload: StateFlow<PairingPayload?> = _pairingPayload.asStateFlow()

    private val _telemetry = MutableStateFlow(StreamTelemetry())
    val telemetry: StateFlow<StreamTelemetry> = _telemetry.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private var encoder: H264VideoEncoder? = null
    private var decoder: H264VideoDecoder? = null
    private var viewerSurface: Surface? = null
    private var telemetryJob: Job? = null
    private var sessionStartMs: Long = 0L
    private val decodedFramesCounter = AtomicInteger(0)
    private var lastCameraLifecycleOwner: LifecycleOwner? = null

    init {
        viewModelScope.launch {
            settings.collectLatest { s ->
                if (!_isStreaming.value) {
                    _activeProfile.value = s.defaultProfile
                    _activeFps.value = if (s.batterySavingMode) minOf(24, s.defaultFps) else s.defaultFps
                    _activeLens.value = s.defaultCamera
                }
            }
        }
        viewModelScope.launch {
            CameraStreamingForegroundService.stopRequestedEvents.collect {
                stopCameraSession()
            }
        }
        // Watch Wi-Fi Direct Group Owner resolution
        viewModelScope.launch {
            coordinator.wifiDirect.connectionInfo.collect { info ->
                if (info != null && info.groupFormed && !info.isGroupOwner && _activeRole.value == DeviceRole.VIEWER) {
                    val hostIp = info.groupOwnerAddress?.hostAddress ?: return@collect
                    _statusMessage.value = "Wi-Fi Direct link established ($hostIp). Enter 6-digit PIN."
                }
            }
        }
    }

    fun refreshCapabilities() {
        _capabilities.value = CompatibilityChecker.inspect(appContext)
    }

    fun prepareCameraHosting(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView
    ) {
        _activeRole.value = DeviceRole.CAMERA
        lastCameraLifecycleOwner = lifecycleOwner

        val pin = security.generateSixDigitCode()
        val token = security.generateSessionTokenHex()
        val ip = coordinator.localWifi.getLocalIpv4Address()
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".take(22)

        _pairingPayload.value = PairingPayload(
            deviceName = deviceName,
            host = ip,
            port = StreamTransportProtocol.DEFAULT_PORT,
            pairingCode = pin,
            sessionToken = token,
            method = settings.value.preferredMethod
        )

        cameraEngine.bind(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lens = _activeLens.value,
            profile = _activeProfile.value,
            targetFps = _activeFps.value
        )

        coordinator.startCameraAdvertisement(settings.value.preferredMethod)
        _connectionStatus.value = ConnectionStatus.DISCOVERING
        _statusMessage.value = "Awaiting pairing via PIN $pin or QR code"

        transport.startCameraServer(
            port = StreamTransportProtocol.DEFAULT_PORT,
            expectedPairingCode = pin,
            sessionTokenHex = token,
            listener = object : StreamTransportProtocol.CameraHostListener {
                override fun onViewerHandshakeRequest(peerName: String, remoteIp: String, pairingCode: String) {
                    _connectionStatus.value = ConnectionStatus.AWAITING_APPROVAL
                    _pendingApproval.value = PendingApprovalRequest(
                        peerId = remoteIp,
                        peerName = peerName,
                        remoteAddress = remoteIp,
                        method = settings.value.preferredMethod,
                        presentedCode = pairingCode
                    )
                    CompatibilityChecker.triggerHaptic(appContext, settings.value.soundAndVibration, 60L)
                }

                override fun onViewerApprovedAndReady() {
                    _connectionStatus.value = ConnectionStatus.CONNECTED
                }

                override fun onViewerCommand(type: ControlCommandType, payloadJson: JSONObject) {
                    when (type) {
                        ControlCommandType.SWITCH_CAMERA -> {
                            if (settings.value.allowRemoteCameraSwitch) {
                                viewModelScope.launch { switchCameraLens() }
                            }
                        }
                        else -> Unit
                    }
                }

                override fun onAdaptiveBitrateAdvisory(suggestedScale: Float, rttMs: Long) {
                    val base = _activeProfile.value.targetBitrateBps
                    val min = _activeProfile.value.minBitrateBps
                    val scaled = (base * suggestedScale).toInt().coerceAtLeast(min)
                    encoder?.updateAdaptiveBitrate(scaled)
                    _telemetry.value = _telemetry.value.copy(
                        latencyMs = rttMs,
                        isAdaptiveThrottled = suggestedScale < 0.9f
                    )
                }

                override fun onPeerDisconnected(reason: String) {
                    viewModelScope.launch {
                        stopCameraStreamingOnly(reason)
                    }
                }
            }
        )
    }

    fun approveIncomingViewer(saveDevice: Boolean = true) {
        val pending = _pendingApproval.value ?: return
        _pendingApproval.value = null
        _connectedPeerName.value = pending.peerName
        _connectionStatus.value = ConnectionStatus.CONNECTED
        _statusMessage.value = "Approved ${pending.peerName}. Tap Start Streaming to transmit video."

        transport.approvePendingViewer(
            cameraName = "${Build.MANUFACTURER} ${Build.MODEL}",
            profile = _activeProfile.value,
            fps = _activeFps.value,
            activeLens = _activeLens.value
        )

        if (saveDevice) {
            val payload = _pairingPayload.value
            if (payload != null) {
                val keyHex = security.deriveSessionKey(payload.pairingCode, payload.sessionToken)
                    .encoded.joinToString("") { "%02x".format(it) }
                viewModelScope.launch {
                    preferences.savePairedDevice(
                        PairedDevice(
                            id = pending.peerId,
                            displayName = pending.peerName,
                            lastIp = pending.remoteAddress,
                            lastPort = StreamTransportProtocol.DEFAULT_PORT,
                            deviceAddress = "",
                            preferredMethod = pending.method,
                            sharedKeyHex = keyHex
                        )
                    )
                }
            }
        }
        startStreamingFromCamera()
    }

    fun declineIncomingViewer() {
        _pendingApproval.value = null
        transport.rejectPendingViewer("Camera owner declined request.")
        _connectionStatus.value = ConnectionStatus.DISCOVERING
        _statusMessage.value = "Viewer request declined"
    }

    fun startStreamingFromCamera() {
        val owner = lastCameraLifecycleOwner ?: return
        if (_isStreaming.value) return

        val currentProfile = _activeProfile.value
        val currentFps = _activeFps.value
        val s = settings.value

        val h264Encoder = H264VideoEncoder(
            scope = viewModelScope,
            onEncodedFrame = { data, isKey, isConfig, ptsUs ->
                transport.sendVideoFrame(data, ptsUs, isKey, isConfig)
            },
            onError = { msg ->
                _statusMessage.value = msg
            }
        )
        encoder = h264Encoder

        val inputSurface = h264Encoder.start(
            profile = currentProfile,
            targetFps = currentFps,
            lowBandwidth = s.lowBandwidthMode,
            batterySaver = s.batterySavingMode
        )

        if (inputSurface != null) {
            cameraEngine.attachEncoderSurface(owner, inputSurface)
            _isStreaming.value = true
            _connectionStatus.value = ConnectionStatus.STREAMING
            sessionStartMs = System.currentTimeMillis()
            _statusMessage.value = "Live H.264 stream active (${currentProfile.width}×${currentProfile.height} @ ${currentFps}fps)"
            CameraStreamingForegroundService.start(
                appContext,
                _connectedPeerName.value ?: "Paired Viewer",
                "${currentProfile.width}×${currentProfile.height}"
            )
            CompatibilityChecker.triggerHaptic(appContext, s.soundAndVibration, 40L)
            startCameraTelemetryLoop()
        }
    }

    fun stopCameraStreamingOnly(reason: String = "Streaming stopped by user") {
        if (!_isStreaming.value) return
        _isStreaming.value = false
        telemetryJob?.cancel()
        encoder?.stop()
        encoder = null
        lastCameraLifecycleOwner?.let { owner ->
            cameraEngine.attachEncoderSurface(owner, null)
        }
        CameraStreamingForegroundService.stop(appContext)

        val peer = _connectedPeerName.value
        if (peer != null && sessionStartMs > 0L) {
            val durSec = ((System.currentTimeMillis() - sessionStartMs) / 1000L).coerceAtLeast(1L)
            viewModelScope.launch {
                preferences.addHistoryEntry(
                    ConnectionHistoryEntry(
                        peerName = peer,
                        role = DeviceRole.CAMERA,
                        method = settings.value.preferredMethod,
                        durationSeconds = durSec,
                        averageLatencyMs = _telemetry.value.latencyMs,
                        outcome = reason
                    )
                )
            }
        }
        sessionStartMs = 0L
        _connectionStatus.value = if (peer != null) ConnectionStatus.CONNECTED else ConnectionStatus.DISCOVERING
        _statusMessage.value = reason
    }

    fun stopCameraSession() {
        stopCameraStreamingOnly("Camera session ended")
        viewModelScope.launch {
            transport.sendControlPacket(ControlCommandType.DISCONNECT, JSONObject())
            transport.stopAll()
        }
        coordinator.stopDiscoveryAndAds()
        cameraEngine.unbind()
        _connectedPeerName.value = null
        _pendingApproval.value = null
        _connectionStatus.value = ConnectionStatus.IDLE
        _activeRole.value = DeviceRole.UNSELECTED
    }

    fun switchCameraLens() {
        val next = if (_activeLens.value == CameraLens.REAR) CameraLens.FRONT else CameraLens.REAR
        _activeLens.value = next
        val owner = lastCameraLifecycleOwner ?: return
        val wasStreaming = _isStreaming.value
        if (wasStreaming) {
            encoder?.requestKeyFrame()
        }
        viewModelScope.launch {
            // Rebind CameraX with updated lens and existing encoder surface
            val surface = if (wasStreaming) {
                encoder?.stop()
                encoder?.start(
                    _activeProfile.value,
                    _activeFps.value,
                    settings.value.lowBandwidthMode,
                    settings.value.batterySavingMode
                )
            } else null

            cameraEngine.attachEncoderSurface(owner, surface)
        }
    }

    fun setVideoProfile(profile: VideoProfile) {
        _activeProfile.value = profile
        if (_isStreaming.value) {
            stopCameraStreamingOnly("Applying new video profile")
            startStreamingFromCamera()
        }
    }

    fun setTargetFps(fps: Int) {
        _activeFps.value = fps.coerceIn(15, 30)
        if (_isStreaming.value) {
            stopCameraStreamingOnly("Applying frame rate")
            startStreamingFromCamera()
        }
    }

    // =====================================================================
    // MODE B — VIEWER DEVICE
    // =====================================================================

    fun enterViewerDiscoveryMode() {
        _activeRole.value = DeviceRole.VIEWER
        _connectionStatus.value = ConnectionStatus.DISCOVERING
        _statusMessage.value = "Scanning Wi-Fi Direct, Local Wi-Fi, and BLE beacons..."
        coordinator.startViewerDiscovery()
    }

    fun bindViewerSurface(surface: Surface?) {
        viewerSurface = surface
        if (surface != null && _isStreaming.value) {
            decoder?.reconfigureIfNeeded(
                surface,
                _telemetry.value.width,
                _telemetry.value.height
            )
        }
    }

    fun connectViewerWithPayload(payload: PairingPayload) {
        connectViewerDirect(
            host = payload.host,
            port = payload.port,
            pairingCode = payload.pairingCode,
            sessionTokenHex = payload.sessionToken,
            peerLabel = payload.deviceName,
            method = payload.method
        )
    }

    fun connectViewerDirect(
        host: String,
        port: Int = StreamTransportProtocol.DEFAULT_PORT,
        pairingCode: String,
        sessionTokenHex: String,
        peerLabel: String = host,
        method: ConnectionMethod = ConnectionMethod.LOCAL_WIFI
    ) {
        _activeRole.value = DeviceRole.VIEWER
        _connectionStatus.value = ConnectionStatus.PAIRING
        _statusMessage.value = "Authenticating with $peerLabel..."

        val viewerName = "${Build.MANUFACTURER} ${Build.MODEL}".take(22)
        val videoDecoder = H264VideoDecoder(
            scope = viewModelScope,
            onDecodedFrame = { decodedFramesCounter.incrementAndGet() },
            onError = { err -> _statusMessage.value = err }
        )
        decoder = videoDecoder

        transport.connectAsViewer(
            host = host,
            port = port,
            viewerName = viewerName,
            pairingCode = pairingCode,
            sessionTokenHex = sessionTokenHex,
            listener = object : StreamTransportProtocol.ViewerClientListener {
                override fun onConnectedToCamera(cameraName: String, approved: Boolean, reason: String?) {
                    if (approved) {
                        _connectedPeerName.value = cameraName
                        _connectionStatus.value = ConnectionStatus.STREAMING
                        _isStreaming.value = true
                        sessionStartMs = System.currentTimeMillis()
                        _statusMessage.value = "Live encrypted stream from $cameraName"
                        viewerSurface?.let { s ->
                            videoDecoder.start(s, _telemetry.value.width, _telemetry.value.height)
                        }
                        startViewerTelemetryLoop()
                        CompatibilityChecker.triggerHaptic(appContext, settings.value.soundAndVibration, 45L)
                    } else {
                        _connectionStatus.value = ConnectionStatus.ERROR
                        _statusMessage.value = reason ?: "Camera owner declined connection"
                    }
                }

                override fun onVideoFrameReceived(data: ByteArray, ptsUs: Long, isKeyFrame: Boolean, isConfig: Boolean) {
                    val surface = viewerSurface
                    if (surface != null && surface.isValid) {
                        decoder?.reconfigureIfNeeded(surface, _telemetry.value.width, _telemetry.value.height)
                        decoder?.submitFrame(data, ptsUs, isConfig, isKeyFrame)
                    }
                }

                override fun onControlFromCamera(type: ControlCommandType, payloadJson: JSONObject) {
                    if (type == ControlCommandType.AUTH_APPROVED) {
                        val w = payloadJson.optInt("width", 1280)
                        val h = payloadJson.optInt("height", 720)
                        val fps = payloadJson.optInt("fps", 30)
                        _telemetry.value = _telemetry.value.copy(width = w, height = h, targetFps = fps)
                    }
                }

                override fun onTelemetryUpdated(latencyMs: Long, estimatedKbps: Int) {
                    val quality = when {
                        latencyMs < 50 -> 98
                        latencyMs < 110 -> 82
                        latencyMs < 200 -> 60
                        else -> 35
                    }
                    _telemetry.value = _telemetry.value.copy(
                        latencyMs = latencyMs,
                        bitrateKbps = estimatedKbps,
                        signalQuality = quality
                    )
                }

                override fun onDisconnected(reason: String) {
                    viewModelScope.launch {
                        disconnectViewer(reason)
                    }
                }
            }
        )
    }

    fun requestRemoteCameraSwitch() {
        viewModelScope.launch {
            transport.sendControlPacket(ControlCommandType.SWITCH_CAMERA, JSONObject())
        }
    }

    fun toggleFullscreen() {
        _isFullscreen.value = !_isFullscreen.value
    }

    fun disconnectViewer(reason: String = "Disconnected by user") {
        val peer = _connectedPeerName.value
        if (peer != null && sessionStartMs > 0L) {
            val durSec = ((System.currentTimeMillis() - sessionStartMs) / 1000L).coerceAtLeast(1L)
            viewModelScope.launch {
                preferences.addHistoryEntry(
                    ConnectionHistoryEntry(
                        peerName = peer,
                        role = DeviceRole.VIEWER,
                        method = settings.value.preferredMethod,
                        durationSeconds = durSec,
                        averageLatencyMs = _telemetry.value.latencyMs,
                        outcome = reason
                    )
                )
            }
        }
        sessionStartMs = 0L
        telemetryJob?.cancel()
        viewModelScope.launch {
            transport.sendControlPacket(ControlCommandType.DISCONNECT, JSONObject())
            transport.stopAll()
        }
        decoder?.stop()
        decoder = null
        coordinator.stopDiscoveryAndAds()
        _isStreaming.value = false
        _isFullscreen.value = false
        _connectedPeerName.value = null
        _connectionStatus.value = ConnectionStatus.IDLE
        _statusMessage.value = reason
        _activeRole.value = DeviceRole.UNSELECTED
    }

    private fun startCameraTelemetryLoop() {
        telemetryJob?.cancel()
        telemetryJob = viewModelScope.launch {
            while (_isStreaming.value) {
                delay(1000L)
                val (fps, kbps) = transport.consumeSentWindowStats()
                val rtt = transport.currentMeasuredLatencyMs()
                _telemetry.value = _telemetry.value.copy(
                    width = _activeProfile.value.width,
                    height = _activeProfile.value.height,
                    currentFps = fps.toFloat(),
                    targetFps = _activeFps.value,
                    bitrateKbps = kbps,
                    latencyMs = rtt,
                    activeLens = _activeLens.value,
                    signalQuality = if (rtt < 60) 96 else if (rtt < 140) 78 else 52
                )
            }
        }
    }

    private fun startViewerTelemetryLoop() {
        telemetryJob?.cancel()
        telemetryJob = viewModelScope.launch {
            while (_isStreaming.value) {
                delay(1000L)
                val decodedFps = decodedFramesCounter.getAndSet(0).toFloat()
                _telemetry.value = _telemetry.value.copy(
                    currentFps = decodedFps
                )
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { preferences.updateSettings(transform) }
    }

    fun removePairedDevice(id: String) {
        viewModelScope.launch { preferences.removePairedDevice(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { preferences.clearConnectionHistory() }
    }

    override fun onCleared() {
        super.onCleared()
        telemetryJob?.cancel()
        encoder?.stop()
        decoder?.stop()
        transport.stopAll()
        coordinator.releaseAll()
        cameraEngine.release()
    }
}

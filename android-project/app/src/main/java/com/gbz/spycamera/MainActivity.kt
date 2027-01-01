package com.gbz.spycamera

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.gbz.spycamera.navigation.GbzRoute
import com.gbz.spycamera.streaming.StreamTransportProtocol
import com.gbz.spycamera.ui.MainViewModel
import com.gbz.spycamera.ui.camera.CameraScreen
import com.gbz.spycamera.ui.dashboard.DashboardScreen
import com.gbz.spycamera.ui.pairing.PairingScreen
import com.gbz.spycamera.ui.settings.PrivacyAboutScreen
import com.gbz.spycamera.ui.settings.SettingsScreen
import com.gbz.spycamera.ui.theme.GbzSpyCameraTheme
import com.gbz.spycamera.ui.viewer.ViewerScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GbzRootApp()
        }
    }
}

@Composable
fun GbzRootApp(vm: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val connectionStatus by vm.connectionStatus.collectAsStateWithLifecycle()
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()
    val capabilities by vm.capabilities.collectAsStateWithLifecycle()
    val pairedDevices by vm.pairedDevices.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val discoveredPeers by vm.discoveredPeers.collectAsStateWithLifecycle()
    val isStreaming by vm.isStreaming.collectAsStateWithLifecycle()
    val connectedPeerName by vm.connectedPeerName.collectAsStateWithLifecycle()
    val activeProfile by vm.activeProfile.collectAsStateWithLifecycle()
    val activeFps by vm.activeFps.collectAsStateWithLifecycle()
    val hardwareState by vm.cameraHardwareState.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val pairingPayload by vm.pairingPayload.collectAsStateWithLifecycle()
    val pendingApproval by vm.pendingApproval.collectAsStateWithLifecycle()
    val isFullscreen by vm.isFullscreen.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    var permissionDeniedRationale by remember { mutableStateOf<String?>(null) }
    var pendingNavigationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val cameraNeeded = pendingNavigationAction != null
        val cameraGranted = results[Manifest.permission.CAMERA] ?: (
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
        if (cameraNeeded) {
            val action = pendingNavigationAction
            pendingNavigationAction = null
            if (cameraGranted || results.values.any { it }) {
                action?.invoke()
            } else {
                permissionDeniedRationale =
                    "Camera or local wireless permissions were declined. GBZ Spy Camera requires explicit user permission to stream camera video or discover nearby devices."
            }
        }
    }

    fun requestPermissionsAndNavigate(forCamera: Boolean, onGranted: () -> Unit) {
        val required = buildList {
            if (forCamera) add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                if (forCamera) add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
                if (forCamera) add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
        }

        val missing = required.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }

        val criticalMissing = if (forCamera) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        } else false

        if (missing.isEmpty()) {
            onGranted()
        } else if (!criticalMissing && !forCamera) {
            // Viewer can still connect over IP/QR even if optional BLE/nearby permissions are skipped
            pendingNavigationAction = onGranted
            permissionLauncher.launch(missing.toTypedArray())
        } else {
            pendingNavigationAction = onGranted
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    if (permissionDeniedRationale != null) {
        AlertDialog(
            onDismissRequest = { permissionDeniedRationale = null },
            title = { Text("Permission Required") },
            text = { Text(permissionDeniedRationale!!) },
            confirmButton = {
                Button(onClick = { permissionDeniedRationale = null }) { Text("OK") }
            }
        )
    }

    GbzSpyCameraTheme(themeMode = settings.themeMode) {
        NavHost(
            navController = navController,
            startDestination = GbzRoute.Dashboard.route
        ) {
            composable(GbzRoute.Dashboard.route) {
                DashboardScreen(
                    connectionStatus = connectionStatus,
                    statusMessage = statusMessage,
                    capabilities = capabilities,
                    pairedDevices = pairedDevices,
                    onSelectCameraMode = {
                        requestPermissionsAndNavigate(forCamera = true) {
                            navController.navigate(GbzRoute.Camera.route)
                        }
                    },
                    onSelectViewerMode = {
                        requestPermissionsAndNavigate(forCamera = false) {
                            navController.navigate(GbzRoute.Pairing.route)
                        }
                    },
                    onQuickReconnect = { dev ->
                        vm.connectViewerDirect(
                            host = dev.lastIp,
                            port = dev.lastPort,
                            pairingCode = "000000",
                            sessionTokenHex = dev.sharedKeyHex,
                            peerLabel = dev.displayName,
                            method = dev.preferredMethod
                        )
                        navController.navigate(GbzRoute.Viewer.route)
                    },
                    onRemovePairedDevice = vm::removePairedDevice,
                    onOpenSettings = { navController.navigate(GbzRoute.Settings.route) },
                    onOpenPrivacyAbout = { navController.navigate(GbzRoute.PrivacyAbout.route) }
                )
            }

            composable(GbzRoute.Camera.route) {
                CameraScreen(
                    isStreaming = isStreaming,
                    connectionStatus = connectionStatus,
                    statusMessage = statusMessage,
                    connectedViewerName = connectedPeerName,
                    activeProfile = activeProfile,
                    activeFps = activeFps,
                    hardwareState = hardwareState,
                    telemetry = telemetry,
                    pairingPayload = pairingPayload,
                    pendingApproval = pendingApproval,
                    securityManager = vm.security,
                    onPrepareCamera = vm::prepareCameraHosting,
                    onStartStreaming = vm::startStreamingFromCamera,
                    onStopStreaming = { vm.stopCameraStreamingOnly("Streaming paused by camera owner") },
                    onEndSession = {
                        vm.stopCameraSession()
                        navController.popBackStack(GbzRoute.Dashboard.route, inclusive = false)
                    },
                    onSwitchLens = vm::switchCameraLens,
                    onToggleFlash = vm.cameraEngine::setFlash,
                    onZoomChanged = vm.cameraEngine::setZoom,
                    onExposureChanged = vm.cameraEngine::setExposure,
                    onTapFocus = vm.cameraEngine::tapToFocus,
                    onSelectProfile = vm::setVideoProfile,
                    onSelectFps = vm::setTargetFps,
                    onApproveViewer = { vm.approveIncomingViewer(saveDevice = true) },
                    onDeclineViewer = vm::declineIncomingViewer
                )
            }

            composable(GbzRoute.Pairing.route) {
                PairingScreen(
                    discoveredPeers = discoveredPeers,
                    capabilities = capabilities,
                    statusMessage = statusMessage,
                    securityManager = vm.security,
                    onStartDiscovery = vm::enterViewerDiscoveryMode,
                    onConnectWifiDirectPeer = { peer ->
                        vm.coordinator.wifiDirect.connectToPeer(peer.deviceAddress) { _, msg ->
                            if (msg != null) {
                                // Status surfaced to user
                            }
                        }
                    },
                    onConnectEndpoint = { host, port, pin, token, label, method ->
                        vm.connectViewerDirect(host, port, pin, token, label, method)
                        navController.navigate(GbzRoute.Viewer.route)
                    },
                    onConnectQrPayload = { payload ->
                        vm.connectViewerWithPayload(payload)
                        navController.navigate(GbzRoute.Viewer.route)
                    },
                    onBack = {
                        vm.coordinator.stopDiscoveryAndAds()
                        navController.popBackStack()
                    }
                )
            }

            composable(GbzRoute.Viewer.route) {
                ViewerScreen(
                    connectedCameraName = connectedPeerName,
                    connectionStatus = connectionStatus,
                    statusMessage = statusMessage,
                    telemetry = telemetry,
                    isFullscreen = isFullscreen,
                    onBindSurface = vm::bindViewerSurface,
                    onRequestSwitchCamera = vm::requestRemoteCameraSwitch,
                    onToggleFullscreen = vm::toggleFullscreen,
                    onDisconnect = {
                        vm.disconnectViewer()
                        navController.popBackStack(GbzRoute.Dashboard.route, inclusive = false)
                    }
                )
            }

            composable(GbzRoute.Settings.route) {
                SettingsScreen(
                    settings = settings,
                    history = history,
                    onUpdateSettings = vm::updateSettings,
                    onClearHistory = vm::clearHistory,
                    onOpenPrivacyAbout = { navController.navigate(GbzRoute.PrivacyAbout.route) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(GbzRoute.PrivacyAbout.route) {
                PrivacyAboutScreen(
                    capabilities = capabilities,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

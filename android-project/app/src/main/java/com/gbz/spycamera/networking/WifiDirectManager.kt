package com.gbz.spycamera.networking

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.NetworkInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.DiscoveredPeer
import com.gbz.spycamera.streaming.StreamTransportProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Primary wireless transport discovery & P2P link manager using Android Wi-Fi Direct (Wi-Fi P2P).
 * Requires no internet or router. Handles peer discovery, DNS-SD service tagging,
 * group formation, and Group Owner IP resolution.
 */
class WifiDirectManager(private val context: Context) {

    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false

    private val _isSupported = MutableStateFlow(manager != null)
    val isSupported: StateFlow<Boolean> = _isSupported.asStateFlow()

    private val _isWifiP2pEnabled = MutableStateFlow(false)
    val isWifiP2pEnabled: StateFlow<Boolean> = _isWifiP2pEnabled.asStateFlow()

    private val _peers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
    val peers: StateFlow<List<DiscoveredPeer>> = _peers.asStateFlow()

    private val _connectionInfo = MutableStateFlow<WifiP2pInfo?>(null)
    val connectionInfo: StateFlow<WifiP2pInfo?> = _connectionInfo.asStateFlow()

    private val _statusNote = MutableStateFlow<String?>(null)
    val statusNote: StateFlow<String?> = _statusNote.asStateFlow()

    private val p2pReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    _isWifiP2pEnabled.value = (state == WifiP2pManager.WIFI_P2P_STATE_ENABLED)
                    if (!_isWifiP2pEnabled.value) {
                        _statusNote.value = "Wi-Fi is turned off. Enable Wi-Fi to use Wi-Fi Direct."
                    } else {
                        _statusNote.value = null
                    }
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    val ch = channel ?: return
                    runCatching {
                        manager?.requestPeers(ch) { list ->
                            val mapped = list.deviceList.map { dev -> dev.toDiscoveredPeer() }
                            _peers.value = mapped
                        }
                    }
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val ch = channel ?: return
                    @Suppress("DEPRECATION")
                    val networkInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)
                    } else {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
                    }
                    if (networkInfo?.isConnected == true) {
                        manager?.requestConnectionInfo(ch) { info ->
                            _connectionInfo.value = info
                        }
                    } else {
                        _connectionInfo.value = null
                    }
                }
            }
        }
    }

    fun initialize() {
        val mgr = manager ?: run {
            _isSupported.value = false
            _statusNote.value = "Wi-Fi Direct is not supported by this hardware. Use Local Wi-Fi / Hotspot instead."
            return
        }
        if (channel == null) {
            channel = mgr.initialize(context, Looper.getMainLooper(), null)
        }
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(
                context,
                p2pReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    @SuppressLint("MissingPermission")
    fun advertiseCameraService(deviceName: String, port: Int = StreamTransportProtocol.DEFAULT_PORT) {
        val mgr = manager ?: return
        val ch = channel ?: return
        val record = mapOf(
            "app" to "gbz_spy_cam",
            "name" to deviceName,
            "port" to port.toString()
        )
        val serviceInfo = WifiP2pDnsSdServiceInfo.newInstance("_gbzcam", "_tcp", record)
        mgr.clearLocalServices(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                mgr.addLocalService(ch, serviceInfo, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        _statusNote.value = "Wi-Fi Direct camera service active"
                    }
                    override fun onFailure(reason: Int) {
                        _statusNote.value = "Wi-Fi Direct service error ($reason); Local Wi-Fi remains active."
                    }
                })
            }
            override fun onFailure(reason: Int) {}
        })
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        val mgr = manager ?: return
        val ch = channel ?: return

        mgr.setDnsSdResponseListeners(
            ch,
            { _, _, srcDevice ->
                val current = _peers.value.toMutableList()
                if (current.none { it.deviceAddress == srcDevice.deviceAddress }) {
                    current.add(srcDevice.toDiscoveredPeer())
                    _peers.value = current
                }
            },
            { _, txtMap, srcDevice ->
                val customName = txtMap["name"] ?: srcDevice.deviceName
                val port = txtMap["port"]?.toIntOrNull() ?: StreamTransportProtocol.DEFAULT_PORT
                val updated = _peers.value.filterNot { it.deviceAddress == srcDevice.deviceAddress }.toMutableList()
                updated.add(
                    DiscoveredPeer(
                        id = "p2p_${srcDevice.deviceAddress}",
                        name = customName.ifBlank { "GBZ Camera (Wi-Fi Direct)" },
                        hostAddress = "",
                        port = port,
                        method = ConnectionMethod.WIFI_DIRECT,
                        deviceAddress = srcDevice.deviceAddress
                    )
                )
                _peers.value = updated
            }
        )

        val serviceRequest = WifiP2pDnsSdServiceRequest.newInstance()
        mgr.addServiceRequest(ch, serviceRequest, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                mgr.discoverServices(ch, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        _statusNote.value = "Scanning Wi-Fi Direct peers..."
                    }
                    override fun onFailure(reason: Int) {
                        mgr.discoverPeers(ch, null)
                    }
                })
            }
            override fun onFailure(reason: Int) {
                mgr.discoverPeers(ch, null)
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(deviceAddress: String, onInitiated: (Boolean, String?) -> Unit) {
        val mgr = manager ?: return onInitiated(false, "Wi-Fi Direct unavailable")
        val ch = channel ?: return onInitiated(false, "Wi-Fi Direct channel not initialized")
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
        }
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                onInitiated(true, null)
            }
            override fun onFailure(reason: Int) {
                onInitiated(false, "Wi-Fi Direct connect failed (code $reason). Try Local Wi-Fi / Hotspot.")
            }
        })
    }

    fun disconnectGroup() {
        val mgr = manager ?: return
        val ch = channel ?: return
        runCatching {
            mgr.removeGroup(ch, null)
            mgr.clearLocalServices(ch, null)
            mgr.clearServiceRequests(ch, null)
        }
        _connectionInfo.value = null
    }

    fun release() {
        disconnectGroup()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(p2pReceiver) }
            receiverRegistered = false
        }
    }

    private fun WifiP2pDevice.toDiscoveredPeer(): DiscoveredPeer {
        return DiscoveredPeer(
            id = "p2p_${deviceAddress}",
            name = deviceName.ifBlank { "Android Device" },
            hostAddress = "",
            port = StreamTransportProtocol.DEFAULT_PORT,
            method = ConnectionMethod.WIFI_DIRECT,
            deviceAddress = deviceAddress
        )
    }
}

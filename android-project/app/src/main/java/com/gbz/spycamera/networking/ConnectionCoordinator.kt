package com.gbz.spycamera.networking

import android.content.Context
import android.os.Build
import com.gbz.spycamera.bluetooth.BleDiscoveryManager
import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.DiscoveredPeer
import com.gbz.spycamera.streaming.StreamTransportProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Coordinates discovery & connection priority across:
 * 1. Wi-Fi Direct (P2P)
 * 2. Local Wi-Fi / Mobile Hotspot (mDNS/NSD)
 * 3. Bluetooth Low Energy (BLE-assisted endpoint discovery)
 */
class ConnectionCoordinator(
    context: Context,
    scope: CoroutineScope
) {
    val wifiDirect = WifiDirectManager(context)
    val localWifi = LocalWifiDiscoveryManager(context)
    val bleDiscovery = BleDiscoveryManager(context)

    val discoveredPeers: StateFlow<List<DiscoveredPeer>> = combine(
        wifiDirect.peers,
        localWifi.peers,
        bleDiscovery.peers
    ) { p2p, lan, ble ->
        (p2p + lan + ble).sortedBy { it.method.priority }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun startCameraAdvertisement(preferredMethod: ConnectionMethod, port: Int = StreamTransportProtocol.DEFAULT_PORT) {
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".take(24)
        wifiDirect.initialize()
        wifiDirect.advertiseCameraService(deviceName, port)
        localWifi.registerCameraService(deviceName, port)
        val ip = localWifi.getLocalIpv4Address()
        if (preferredMethod == ConnectionMethod.BLE_ASSISTED || bleDiscovery.isAvailable()) {
            bleDiscovery.startAdvertising(ip, port)
        }
    }

    fun startViewerDiscovery() {
        wifiDirect.initialize()
        wifiDirect.startDiscovery()
        localWifi.startDiscovery()
        bleDiscovery.startScanning()
    }

    fun stopDiscoveryAndAds() {
        localWifi.unregisterService()
        localWifi.stopDiscovery()
        bleDiscovery.stopAll()
    }

    fun releaseAll() {
        stopDiscoveryAndAds()
        wifiDirect.release()
    }
}

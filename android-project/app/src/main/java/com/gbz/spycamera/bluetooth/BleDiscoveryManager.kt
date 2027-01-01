package com.gbz.spycamera.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.DiscoveredPeer
import com.gbz.spycamera.streaming.StreamTransportProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.util.UUID

/**
 * Optional Bluetooth Low Energy (BLE) discovery & pairing assistant.
 * Broadcasts lightweight local IPv4 + port metadata inside manufacturer/service data
 * so a Viewer can discover nearby GBZ cameras and immediately transition to high-speed
 * Wi-Fi / Hotspot TCP video transport. Never used for high-resolution video transport.
 */
class BleDiscoveryManager(context: Context) {

    companion object {
        val GBZ_SERVICE_UUID: ParcelUuid =
            ParcelUuid(UUID.fromString("0000B201-0000-1000-8000-00805F9B34FB"))
    }

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private var advertiser: BluetoothLeAdvertiser? = null
    private var scanner: BluetoothLeScanner? = null

    private val _peers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
    val peers: StateFlow<List<DiscoveredPeer>> = _peers.asStateFlow()

    private val _status = MutableStateFlow("BLE idle")
    val status: StateFlow<String> = _status.asStateFlow()

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            _status.value = "BLE pairing beacon active"
        }
        override fun onStartFailure(errorCode: Int) {
            _status.value = "BLE advertising unavailable (code $errorCode)"
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val record = result.scanRecord ?: return
            val serviceBytes = record.getServiceData(GBZ_SERVICE_UUID) ?: return
            if (serviceBytes.size < 6) return

            val ipBytes = serviceBytes.copyOfRange(0, 4)
            val ip = ipBytes.joinToString(".") { (it.toInt() and 0xFF).toString() }
            val port = ByteBuffer.wrap(serviceBytes, 4, 2).short.toInt() and 0xFFFF
            val name = record.deviceName ?: result.device?.name ?: "GBZ BLE Peer"

            val peer = DiscoveredPeer(
                id = "ble_${result.device.address}",
                name = name,
                hostAddress = ip,
                port = if (port > 0) port else StreamTransportProtocol.DEFAULT_PORT,
                method = ConnectionMethod.BLE_ASSISTED,
                deviceAddress = result.device.address,
                signalRssi = result.rssi
            )
            _peers.value = _peers.value.filterNot { it.id == peer.id } + peer
        }
    }

    fun isAvailable(): Boolean = adapter != null && adapter.isEnabled

    @SuppressLint("MissingPermission")
    fun startAdvertising(ipv4: String, port: Int = StreamTransportProtocol.DEFAULT_PORT) {
        if (!isAvailable()) {
            _status.value = "Bluetooth is off; BLE beacon skipped"
            return
        }
        advertiser = adapter?.bluetoothLeAdvertiser ?: return
        val parts = ipv4.split(".").mapNotNull { it.toIntOrNull()?.toByte() }
        if (parts.size != 4) return

        val payload = ByteBuffer.allocate(6)
            .put(parts[0]).put(parts[1]).put(parts[2]).put(parts[3])
            .putShort(port.toShort())
            .array()

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(false)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .addServiceUuid(GBZ_SERVICE_UUID)
            .addServiceData(GBZ_SERVICE_UUID, payload)
            .build()

        runCatching { advertiser?.startAdvertising(settings, data, advertiseCallback) }
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        if (!isAvailable()) {
            _status.value = "Bluetooth disabled; scanning via Wi-Fi Direct & mDNS"
            return
        }
        scanner = adapter?.bluetoothLeScanner ?: return
        val filter = ScanFilter.Builder().setServiceUuid(GBZ_SERVICE_UUID).build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        _status.value = "Scanning BLE pairing beacons..."
        runCatching { scanner?.startScan(listOf(filter), settings, scanCallback) }
    }

    @SuppressLint("MissingPermission")
    fun stopAll() {
        runCatching { advertiser?.stopAdvertising(advertiseCallback) }
        runCatching { scanner?.stopScan(scanCallback) }
        _status.value = "BLE idle"
    }
}

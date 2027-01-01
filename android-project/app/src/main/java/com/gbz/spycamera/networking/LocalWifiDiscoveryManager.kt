package com.gbz.spycamera.networking

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.DiscoveredPeer
import com.gbz.spycamera.streaming.StreamTransportProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Secondary wireless discovery over existing Local Wi-Fi or Mobile Hotspot
 * using Android Network Service Discovery (mDNS / DNS-SD) `_gbzcam._tcp.`.
 */
class LocalWifiDiscoveryManager(context: Context) {

    companion object {
        private const val SERVICE_TYPE = "_gbzcam._tcp."
    }

    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val _peers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
    val peers: StateFlow<List<DiscoveredPeer>> = _peers.asStateFlow()

    fun registerCameraService(deviceName: String, port: Int = StreamTransportProtocol.DEFAULT_PORT) {
        unregisterService()
        val mgr = nsdManager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = "GBZCam-$deviceName"
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching { mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun startDiscovery() {
        stopDiscovery()
        val mgr = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_gbzcam")) return
                @Suppress("DEPRECATION")
                mgr.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = resolved.host?.hostAddress ?: return
                        val peer = DiscoveredPeer(
                            id = "lan_${host}_${resolved.port}",
                            name = resolved.serviceName.removePrefix("GBZCam-"),
                            hostAddress = host,
                            port = resolved.port,
                            method = ConnectionMethod.LOCAL_WIFI
                        )
                        val updated = _peers.value.filterNot { it.id == peer.id } + peer
                        _peers.value = updated
                    }
                })
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val targetName = serviceInfo.serviceName.removePrefix("GBZCam-")
                _peers.value = _peers.value.filterNot { it.name == targetName }
            }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { mgr.stopServiceDiscovery(this) }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { mgr.stopServiceDiscovery(this) }
            }
        }
        discoveryListener = listener
        runCatching { mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun unregisterService() {
        val mgr = nsdManager ?: return
        registrationListener?.let { listener ->
            runCatching { mgr.unregisterService(listener) }
        }
        registrationListener = null
    }

    fun stopDiscovery() {
        val mgr = nsdManager ?: return
        discoveryListener?.let { listener ->
            runCatching { mgr.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
    }

    fun getLocalIpv4Address(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress }
                ?.hostAddress ?: "192.168.43.1"
        }.getOrDefault("192.168.43.1")
    }
}

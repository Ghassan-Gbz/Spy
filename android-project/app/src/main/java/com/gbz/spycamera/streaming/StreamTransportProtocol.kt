package com.gbz.spycamera.streaming

import com.gbz.spycamera.domain.CameraLens
import com.gbz.spycamera.domain.ControlCommandType
import com.gbz.spycamera.domain.StreamTelemetry
import com.gbz.spycamera.domain.VideoProfile
import com.gbz.spycamera.security.SessionSecurityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.SecretKey

/**
 * GBZ Real-Time Encrypted Local Video Transport Protocol (GBZ-RTP/TCP v1)
 *
 * Frame Wire Format:
 * [2B MAGIC 0x47 0x5A ("GZ")]
 * [1B PACKET_TYPE: 0x01=CONTROL, 0x02=VIDEO_H264]
 * [1B FLAGS: bit0=KEYFRAME, bit1=CODEC_CONFIG, bit2=ENCRYPTED]
 * [4B SEQ_NUM (Int)]
 * [8B TIMESTAMP_US (Long)]
 * [4B PAYLOAD_LEN (Int)]
 * [8B HMAC_SHA256_TAG (truncated 8 bytes over header+ciphertext)]
 * [PAYLOAD_LEN bytes]
 */
class StreamTransportProtocol(
    private val scope: CoroutineScope,
    private val security: SessionSecurityManager
) {
    companion object {
        const val DEFAULT_PORT = 58220
        private const val MAGIC_0: Byte = 0x47 // 'G'
        private const val MAGIC_1: Byte = 0x5A // 'Z'
        private const val TYPE_CONTROL: Byte = 0x01
        private const val TYPE_VIDEO: Byte = 0x02

        private const val FLAG_KEYFRAME: Int = 1 shl 0
        private const val FLAG_CONFIG: Int = 1 shl 1
        private const val FLAG_ENCRYPTED: Int = 1 shl 2
        private const val MAX_PACKET_BYTES = 2 * 1024 * 1024
    }

    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private var outputStream: DataOutputStream? = null
    private var sessionKey: SecretKey? = null

    private val writeMutex = Mutex()
    private val seqGenerator = AtomicInteger(0)
    private val lastPingSentMs = AtomicLong(0L)
    private val measuredLatencyMs = AtomicLong(18L)
    private val bytesSentWindow = AtomicLong(0L)
    private val framesSentWindow = AtomicInteger(0)

    private var acceptJob: Job? = null
    private var readJob: Job? = null
    private var heartbeatJob: Job? = null

    interface CameraHostListener {
        fun onViewerHandshakeRequest(peerName: String, remoteIp: String, pairingCode: String)
        fun onViewerApprovedAndReady()
        fun onViewerCommand(type: ControlCommandType, payloadJson: JSONObject)
        fun onAdaptiveBitrateAdvisory(suggestedScale: Float, rttMs: Long)
        fun onPeerDisconnected(reason: String)
    }

    interface ViewerClientListener {
        fun onConnectedToCamera(cameraName: String, approved: Boolean, reason: String?)
        fun onVideoFrameReceived(data: ByteArray, ptsUs: Long, isKeyFrame: Boolean, isConfig: Boolean)
        fun onControlFromCamera(type: ControlCommandType, payloadJson: JSONObject)
        fun onTelemetryUpdated(latencyMs: Long, estimatedKbps: Int)
        fun onDisconnected(reason: String)
    }

    fun startCameraServer(
        port: Int = DEFAULT_PORT,
        expectedPairingCode: String,
        sessionTokenHex: String,
        listener: CameraHostListener
    ) {
        stopAll()
        sessionKey = security.deriveSessionKey(expectedPairingCode, sessionTokenHex)

        acceptJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val server = ServerSocket()
                server.reuseAddress = true
                server.bind(InetSocketAddress(port))
                serverSocket = server

                while (isActive) {
                    val socket = server.accept()
                    configureLowLatencySocket(socket)
                    clientSocket?.close()
                    clientSocket = socket
                    outputStream = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 65536))
                    handleIncomingPacketsAsCamera(socket, expectedPairingCode, listener)
                }
            }.onFailure { err ->
                if (isActive) {
                    listener.onPeerDisconnected("Server stopped: ${err.localizedMessage}")
                }
            }
        }
    }

    fun approvePendingViewer(cameraName: String, profile: VideoProfile, fps: Int, activeLens: CameraLens) {
        scope.launch(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("cameraName", cameraName)
                put("width", profile.width)
                put("height", profile.height)
                put("fps", fps)
                put("lens", activeLens.name)
            }
            sendControlPacket(ControlCommandType.AUTH_APPROVED, payload)
            startHeartbeatLoop { /* handled by read timeout */ }
        }
    }

    fun rejectPendingViewer(reason: String = "Camera owner declined connection.") {
        scope.launch(Dispatchers.IO) {
            sendControlPacket(
                ControlCommandType.AUTH_REJECTED,
                JSONObject().put("reason", reason)
            )
            delay(150)
            closeClientOnly()
        }
    }

    fun connectAsViewer(
        host: String,
        port: Int = DEFAULT_PORT,
        viewerName: String,
        pairingCode: String,
        sessionTokenHex: String,
        listener: ViewerClientListener
    ) {
        stopAll()
        sessionKey = security.deriveSessionKey(pairingCode, sessionTokenHex)

        readJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val socket = Socket()
                socket.connect(InetSocketAddress(host, port), 5000)
                configureLowLatencySocket(socket)
                clientSocket = socket
                outputStream = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 32768))

                // Send authenticated handshake request
                val authPayload = JSONObject().apply {
                    put("viewerName", viewerName)
                    put("code", pairingCode)
                }
                sendControlPacket(ControlCommandType.AUTH_RESPONSE, authPayload)

                startHeartbeatLoop {
                    listener.onDisconnected("Heartbeat timeout")
                }

                val input = DataInputStream(BufferedInputStream(socket.getInputStream(), 131072))
                var windowStartMs = System.currentTimeMillis()
                var bytesInWindow = 0L

                while (isActive && !socket.isClosed) {
                    val packet = readPacket(input) ?: break
                    bytesInWindow += packet.payload.size

                    val now = System.currentTimeMillis()
                    if (now - windowStartMs >= 1000L) {
                        val kbps = ((bytesInWindow * 8L) / (now - windowStartMs)).toInt()
                        listener.onTelemetryUpdated(measuredLatencyMs.get(), kbps)
                        bytesInWindow = 0L
                        windowStartMs = now
                    }

                    when (packet.type) {
                        TYPE_VIDEO -> {
                            val isKey = (packet.flags and FLAG_KEYFRAME) != 0
                            val isCfg = (packet.flags and FLAG_CONFIG) != 0
                            listener.onVideoFrameReceived(packet.payload, packet.timestampUs, isKey, isCfg)
                        }
                        TYPE_CONTROL -> {
                            val json = runCatching { JSONObject(String(packet.payload, Charsets.UTF_8)) }
                                .getOrDefault(JSONObject())
                            val cmdCode = json.optInt("cmd", -1).toByte()
                            val cmd = ControlCommandType.entries.firstOrNull { it.code == cmdCode } ?: continue
                            when (cmd) {
                                ControlCommandType.AUTH_APPROVED -> {
                                    listener.onConnectedToCamera(
                                        json.optString("cameraName", "GBZ Camera"),
                                        true,
                                        null
                                    )
                                }
                                ControlCommandType.AUTH_REJECTED -> {
                                    listener.onConnectedToCamera(
                                        "",
                                        false,
                                        json.optString("reason", "Connection declined")
                                    )
                                    break
                                }
                                ControlCommandType.HEARTBEAT_PING -> {
                                    sendControlPacket(ControlCommandType.HEARTBEAT_PONG, JSONObject().put("t", json.optLong("t")))
                                }
                                ControlCommandType.HEARTBEAT_PONG -> {
                                    val sent = json.optLong("t", lastPingSentMs.get())
                                    measuredLatencyMs.set((System.currentTimeMillis() - sent).coerceAtLeast(1L))
                                }
                                ControlCommandType.DISCONNECT -> {
                                    listener.onDisconnected("Camera ended session")
                                    break
                                }
                                else -> listener.onControlFromCamera(cmd, json)
                            }
                        }
                    }
                }
            }.onFailure { err ->
                if (isActive) {
                    listener.onDisconnected(err.localizedMessage ?: "Socket closed")
                }
            }
        }
    }

    private suspend fun handleIncomingPacketsAsCamera(
        socket: Socket,
        expectedCode: String,
        listener: CameraHostListener
    ) {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream(), 65536))
        var authenticated = false

        while (!socket.isClosed) {
            val packet = readPacket(input) ?: break
            if (packet.type != TYPE_CONTROL) continue
            val json = runCatching { JSONObject(String(packet.payload, Charsets.UTF_8)) }.getOrDefault(JSONObject())
            val cmdCode = json.optInt("cmd", -1).toByte()
            val cmd = ControlCommandType.entries.firstOrNull { it.code == cmdCode } ?: continue

            when (cmd) {
                ControlCommandType.AUTH_RESPONSE -> {
                    val code = json.optString("code", "")
                    val viewerName = json.optString("viewerName", "Viewer Device")
                    if (code == expectedCode) {
                        authenticated = true
                        listener.onViewerHandshakeRequest(
                            viewerName,
                            socket.inetAddress?.hostAddress ?: "local-peer",
                            code
                        )
                    } else {
                        rejectPendingViewer("Invalid 6-digit pairing code.")
                        break
                    }
                }
                ControlCommandType.HEARTBEAT_PING -> {
                    sendControlPacket(ControlCommandType.HEARTBEAT_PONG, JSONObject().put("t", json.optLong("t")))
                }
                ControlCommandType.HEARTBEAT_PONG -> {
                    val sent = json.optLong("t", lastPingSentMs.get())
                    val rtt = (System.currentTimeMillis() - sent).coerceAtLeast(1L)
                    measuredLatencyMs.set(rtt)
                    if (rtt > 240L) {
                        listener.onAdaptiveBitrateAdvisory(0.65f, rtt)
                    } else if (rtt < 45L) {
                        listener.onAdaptiveBitrateAdvisory(1.0f, rtt)
                    }
                }
                ControlCommandType.DISCONNECT -> {
                    listener.onPeerDisconnected("Viewer disconnected")
                    break
                }
                else -> {
                    if (authenticated) {
                        listener.onViewerCommand(cmd, json)
                    }
                }
            }
        }
        listener.onPeerDisconnected("Viewer link closed")
    }

    suspend fun sendVideoFrame(
        data: ByteArray,
        ptsUs: Long,
        isKeyFrame: Boolean,
        isConfig: Boolean
    ) {
        if (outputStream == null || clientSocket?.isClosed == true) return
        var flags = FLAG_ENCRYPTED
        if (isKeyFrame) flags = flags or FLAG_KEYFRAME
        if (isConfig) flags = flags or FLAG_CONFIG
        bytesSentWindow.addAndGet(data.size.toLong())
        framesSentWindow.incrementAndGet()
        writePacket(TYPE_VIDEO, flags, ptsUs, data)
    }

    suspend fun sendControlPacket(type: ControlCommandType, json: JSONObject) {
        if (outputStream == null || clientSocket?.isClosed == true) return
        json.put("cmd", type.code.toInt())
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        writePacket(TYPE_CONTROL, FLAG_ENCRYPTED, System.nanoTime() / 1000L, bytes)
    }

    private suspend fun writePacket(type: Byte, flags: Int, timestampUs: Long, rawPayload: ByteArray) {
        val key = sessionKey ?: return
        val out = outputStream ?: return
        val seq = seqGenerator.incrementAndGet()

        val payload = if ((flags and FLAG_ENCRYPTED) != 0) {
            security.encryptAesGcm(key, rawPayload, seq)
        } else {
            rawPayload
        }

        val header = ByteBuffer.allocate(20)
            .put(MAGIC_0)
            .put(MAGIC_1)
            .put(type)
            .put(flags.toByte())
            .putInt(seq)
            .putLong(timestampUs)
            .putInt(payload.size)
            .array()

        val macInput = ByteBuffer.allocate(20 + payload.size).put(header).put(payload).array()
        val hmac8 = security.computeHmacTag8(key, macInput)

        writeMutex.withLock {
            runCatching {
                out.write(header)
                out.write(hmac8)
                out.write(payload)
                if (type == TYPE_CONTROL || (flags and FLAG_KEYFRAME) != 0) {
                    out.flush()
                }
            }
        }
    }

    private data class DecodedPacket(
        val type: Byte,
        val flags: Int,
        val seq: Int,
        val timestampUs: Long,
        val payload: ByteArray
    )

    private fun readPacket(input: DataInputStream): DecodedPacket? {
        val key = sessionKey ?: return null
        return runCatching {
            val header = ByteArray(20)
            input.readFully(header)
            if (header[0] != MAGIC_0 || header[1] != MAGIC_1) return null

            val buf = ByteBuffer.wrap(header)
            buf.position(2)
            val type = buf.get()
            val flags = buf.get().toInt() and 0xFF
            val seq = buf.int
            val ptsUs = buf.long
            val len = buf.int
            if (len <= 0 || len > MAX_PACKET_BYTES) return null

            val hmac8 = ByteArray(8)
            input.readFully(hmac8)

            val payload = ByteArray(len)
            input.readFully(payload)

            val macInput = ByteBuffer.allocate(20 + len).put(header).put(payload).array()
            if (!security.verifyHmacTag8(key, macInput, hmac8)) return null

            val plain = if ((flags and FLAG_ENCRYPTED) != 0) {
                security.decryptAesGcm(key, payload, seq) ?: return null
            } else {
                payload
            }

            DecodedPacket(type, flags, seq, ptsUs, plain)
        }.getOrNull()
    }

    private fun startHeartbeatLoop(onTimeout: () -> Unit) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive && clientSocket?.isClosed == false) {
                val now = System.currentTimeMillis()
                lastPingSentMs.set(now)
                sendControlPacket(ControlCommandType.HEARTBEAT_PING, JSONObject().put("t", now))
                delay(2000L)
            }
            if (isActive) onTimeout()
        }
    }

    private fun configureLowLatencySocket(socket: Socket) {
        socket.tcpNoDelay = true
        socket.keepAlive = true
        socket.soTimeout = 10_000
    }

    fun currentMeasuredLatencyMs(): Long = measuredLatencyMs.get()

    fun consumeSentWindowStats(): Pair<Int, Int> {
        val frames = framesSentWindow.getAndSet(0)
        val kbps = ((bytesSentWindow.getAndSet(0L) * 8L) / 1000L).toInt()
        return frames to kbps
    }

    private fun closeClientOnly() {
        heartbeatJob?.cancel()
        runCatching { outputStream?.close() }
        runCatching { clientSocket?.close() }
        outputStream = null
        clientSocket = null
    }

    fun stopAll() {
        acceptJob?.cancel()
        readJob?.cancel()
        heartbeatJob?.cancel()
        closeClientOnly()
        runCatching { serverSocket?.close() }
        serverSocket = null
    }
}

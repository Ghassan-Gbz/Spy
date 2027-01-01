package com.gbz.spycamera.security

import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.PairingPayload
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic & session authentication engine for GBZ Spy Camera.
 * - Uses SecureRandom for 6-digit pairing PINs and 256-bit session tokens.
 * - Uses HMAC-SHA256 for frame/command integrity verification.
 * - Uses AES-256-GCM for encrypted local control & media payload envelopes.
 */
class SessionSecurityManager {

    private val secureRandom = SecureRandom()

    fun generateSixDigitCode(): String {
        val number = secureRandom.nextInt(900_000) + 100_000
        return number.toString()
    }

    fun generateSessionTokenHex(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun deriveSessionKey(pairingCode: String, sessionTokenHex: String): SecretKey {
        val digest = MessageDigest.getInstance("SHA-256")
        val material = "$pairingCode:$sessionTokenHex:GBZ_SPY_CAM_V1".toByteArray(Charsets.UTF_8)
        val keyBytes = digest.digest(material)
        return SecretKeySpec(keyBytes, "AES")
    }

    fun deriveKeyFromHex(hex: String): SecretKey {
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return SecretKeySpec(bytes.copyOf(32), "AES")
    }

    fun computeHmacTag8(key: SecretKey, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.encoded, "HmacSHA256"))
        val full = mac.doFinal(data)
        return full.copyOfRange(0, 8)
    }

    fun verifyHmacTag8(key: SecretKey, data: ByteArray, tag8: ByteArray): Boolean {
        if (tag8.size != 8) return false
        val expected = computeHmacTag8(key, data)
        return MessageDigest.isEqual(expected, tag8)
    }

    fun encryptAesGcm(key: SecretKey, plaintext: ByteArray, seq: Int): ByteArray {
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(ByteBuffer.allocate(4).putInt(seq).array())
        val encrypted = cipher.doFinal(plaintext)
        return ByteBuffer.allocate(12 + encrypted.size)
            .put(iv)
            .put(encrypted)
            .array()
    }

    fun decryptAesGcm(key: SecretKey, ivPlusCiphertext: ByteArray, seq: Int): ByteArray? {
        if (ivPlusCiphertext.size <= 12) return null
        return runCatching {
            val iv = ivPlusCiphertext.copyOfRange(0, 12)
            val ciphertext = ivPlusCiphertext.copyOfRange(12, ivPlusCiphertext.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.updateAAD(ByteBuffer.allocate(4).putInt(seq).array())
            cipher.doFinal(ciphertext)
        }.getOrNull()
    }

    fun encodeQrPayload(payload: PairingPayload): String {
        return JSONObject().apply {
            put("app", "com.gbz.spycamera")
            put("v", 1)
            put("name", payload.deviceName)
            put("host", payload.host)
            put("port", payload.port)
            put("pin", payload.pairingCode)
            put("token", payload.sessionToken)
            put("method", payload.method.name)
            put("ts", payload.timestampMs)
        }.toString()
    }

    fun decodeQrPayload(raw: String): PairingPayload? {
        return runCatching {
            val json = JSONObject(raw)
            if (json.optString("app") != "com.gbz.spycamera") return null
            PairingPayload(
                deviceName = json.getString("name"),
                host = json.getString("host"),
                port = json.getInt("port"),
                pairingCode = json.getString("pin"),
                sessionToken = json.getString("token"),
                method = runCatching {
                    ConnectionMethod.valueOf(json.getString("method"))
                }.getOrDefault(ConnectionMethod.LOCAL_WIFI),
                timestampMs = json.optLong("ts", System.currentTimeMillis())
            )
        }.getOrNull()
    }
}

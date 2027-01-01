package com.gbz.spycamera

import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.PairingPayload
import com.gbz.spycamera.security.SessionSecurityManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSecurityManagerTest {

    private val security = SessionSecurityManager()

    @Test
    fun `six digit pairing code has length 6 and only digits`() {
        repeat(20) {
            val code = security.generateSixDigitCode()
            assertEquals(6, code.length)
            assertTrue(code.all { it.isDigit() })
        }
    }

    @Test
    fun `aes gcm encrypt and decrypt round trip succeeds`() {
        val code = security.generateSixDigitCode()
        val token = security.generateSessionTokenHex()
        val key = security.deriveSessionKey(code, token)

        val original = "GBZ_H264_NAL_KEYFRAME_DATA".toByteArray()
        val encrypted = security.encryptAesGcm(key, original, seq = 42)
        val decrypted = security.decryptAesGcm(key, encrypted, seq = 42)

        assertNotNull(decrypted)
        assertArrayEquals(original, decrypted)
    }

    @Test
    fun `hmac verification rejects tampered payload`() {
        val key = security.deriveSessionKey("123456", security.generateSessionTokenHex())
        val payload = "HEADER+FRAME".toByteArray()
        val tag = security.computeHmacTag8(key, payload)

        assertTrue(security.verifyHmacTag8(key, payload, tag))

        val tampered = payload.clone().apply { this[0] = 'X'.code.toByte() }
        assertFalse(security.verifyHmacTag8(key, tampered, tag))
    }

    @Test
    fun `qr payload serialization round trip preserves fields`() {
        val payload = PairingPayload(
            deviceName = "Pixel 8 Pro",
            host = "192.168.43.1",
            port = 58220,
            pairingCode = "849201",
            sessionToken = "abcdef0123456789",
            method = ConnectionMethod.WIFI_DIRECT
        )
        val encoded = security.encodeQrPayload(payload)
        val decoded = security.decodeQrPayload(encoded)

        assertNotNull(decoded)
        assertEquals(payload.deviceName, decoded?.deviceName)
        assertEquals(payload.host, decoded?.host)
        assertEquals(payload.port, decoded?.port)
        assertEquals(payload.pairingCode, decoded?.pairingCode)
        assertEquals(payload.method, decoded?.method)
    }
}

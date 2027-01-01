package com.gbz.spycamera.utils

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.gbz.spycamera.domain.DeviceCapabilities

object CompatibilityChecker {

    fun inspect(context: Context): DeviceCapabilities {
        val pm = context.packageManager
        val notes = mutableListOf<String>()

        val supportsWifiDirect = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
        if (!supportsWifiDirect) {
            notes += "Wi-Fi Direct hardware is unavailable on this device. Local Wi-Fi / Hotspot will be used automatically."
        }

        val supportsBle = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        if (!supportsBle) {
            notes += "Bluetooth Low Energy is unavailable. Use Wi-Fi Direct, mDNS local discovery, or QR code pairing."
        }

        var hasRear = false
        var hasFront = false
        var hasFlash = false
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (cameraManager != null) {
            runCatching {
                for (id in cameraManager.cameraIdList) {
                    val chars = cameraManager.getCameraCharacteristics(id)
                    when (chars.get(CameraCharacteristics.LENS_FACING)) {
                        CameraCharacteristics.LENS_FACING_BACK -> hasRear = true
                        CameraCharacteristics.LENS_FACING_FRONT -> hasFront = true
                    }
                    if (chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) {
                        hasFlash = true
                    }
                }
            }
        }

        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val avcEncoders = codecList.codecInfos.filter {
            it.isEncoder && it.supportedTypes.any { t -> t.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
        }
        val hardwareH264 = avcEncoders.any {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) it.isHardwareAccelerated else !it.name.contains("google", ignoreCase = true)
        }
        if (!hardwareH264) {
            notes += "Hardware H.264 encoder was not detected; software AVC encoding will be used with thermal/FPS throttling."
        }

        return DeviceCapabilities(
            hasRearCamera = hasRear,
            hasFrontCamera = hasFront,
            hasFlash = hasFlash,
            supportsHardwareH264 = hardwareH264,
            supportsWifiDirect = supportsWifiDirect,
            supportsBle = supportsBle,
            maxSupportedWidth = if (hardwareH264) 1920 else 1280,
            maxSupportedHeight = if (hardwareH264) 1080 else 720,
            limitationNotes = notes
        )
    }

    fun triggerHaptic(context: Context, enabled: Boolean, durationMs: Long = 35L) {
        if (!enabled) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}

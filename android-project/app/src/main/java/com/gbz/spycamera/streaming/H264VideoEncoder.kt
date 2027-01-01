package com.gbz.spycamera.streaming

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.view.Surface
import com.gbz.spycamera.domain.VideoProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware-accelerated MediaCodec H.264 (AVC) low-latency live video encoder.
 * Outputs Annex-B H.264 NAL frames (including SPS/PPS codec config frames)
 * directly from a GPU input Surface supplied to CameraX.
 */
class H264VideoEncoder(
    private val scope: CoroutineScope,
    private val onEncodedFrame: suspend (data: ByteArray, isKeyFrame: Boolean, isConfig: Boolean, ptsUs: Long) -> Unit,
    private val onError: (String) -> Unit
) {
    private var codec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var drainJob: Job? = null
    private val running = AtomicBoolean(false)

    private var cachedSpsPps: ByteArray? = null
    private var currentBitrateBps: Int = VideoProfile.STANDARD.targetBitrateBps

    fun start(profile: VideoProfile, targetFps: Int, lowBandwidth: Boolean, batterySaver: Boolean): Surface? {
        stop()

        val effectiveBitrate = when {
            lowBandwidth -> (profile.targetBitrateBps * 0.55f).toInt().coerceAtLeast(profile.minBitrateBps)
            batterySaver -> (profile.targetBitrateBps * 0.75f).toInt().coerceAtLeast(profile.minBitrateBps)
            else -> profile.targetBitrateBps
        }
        currentBitrateBps = effectiveBitrate

        return runCatching {
            val format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                profile.width,
                profile.height
            ).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, effectiveBitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps.coerceIn(15, 30))
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1) // 1s keyframe interval for fast recovery
                setInteger(
                    MediaFormat.KEY_BITRATE_MODE,
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
                }
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = encoder.createInputSurface()
            encoder.start()

            codec = encoder
            inputSurface = surface
            running.set(true)
            startDrainLoop(encoder)
            surface
        }.onFailure { err ->
            onError("H.264 encoder initialization failed: ${err.localizedMessage}")
        }.getOrNull()
    }

    private fun startDrainLoop(encoder: MediaCodec) {
        drainJob = scope.launch(Dispatchers.Default) {
            val bufferInfo = MediaCodec.BufferInfo()
            while (isActive && running.get()) {
                val index = runCatching { encoder.dequeueOutputBuffer(bufferInfo, 12_000L) }.getOrDefault(-1)
                if (index >= 0) {
                    val outBuffer: ByteBuffer? = runCatching { encoder.getOutputBuffer(index) }.getOrNull()
                    if (outBuffer != null && bufferInfo.size > 0) {
                        outBuffer.position(bufferInfo.offset)
                        outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                        val bytes = ByteArray(bufferInfo.size)
                        outBuffer.get(bytes)

                        val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        val isKey = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0

                        if (isConfig) {
                            cachedSpsPps = bytes
                            onEncodedFrame(bytes, false, true, bufferInfo.presentationTimeUs)
                        } else {
                            if (isKey && cachedSpsPps != null) {
                                // Prepend SPS/PPS before IDR keyframe for seamless late-join & recovery
                                val combined = ByteArray(cachedSpsPps!!.size + bytes.size)
                                System.arraycopy(cachedSpsPps!!, 0, combined, 0, cachedSpsPps!!.size)
                                System.arraycopy(bytes, 0, combined, cachedSpsPps!!.size, bytes.size)
                                onEncodedFrame(combined, true, false, bufferInfo.presentationTimeUs)
                            } else {
                                onEncodedFrame(bytes, isKey, false, bufferInfo.presentationTimeUs)
                            }
                        }
                    }
                    runCatching { encoder.releaseOutputBuffer(index, false) }
                }
            }
        }
    }

    fun updateAdaptiveBitrate(newBitrateBps: Int) {
        val encoder = codec ?: return
        if (!running.get()) return
        currentBitrateBps = newBitrateBps
        runCatching {
            val params = Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, newBitrateBps)
            }
            encoder.setParameters(params)
        }
    }

    fun requestKeyFrame() {
        val encoder = codec ?: return
        if (!running.get()) return
        runCatching {
            val params = Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
            }
            encoder.setParameters(params)
        }
    }

    fun stop() {
        running.set(false)
        drainJob?.cancel()
        drainJob = null
        runCatching {
            codec?.stop()
            codec?.release()
        }
        runCatching { inputSurface?.release() }
        codec = null
        inputSurface = null
        cachedSpsPps = null
    }
}

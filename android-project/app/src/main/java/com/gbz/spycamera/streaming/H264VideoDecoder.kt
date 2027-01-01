package com.gbz.spycamera.streaming

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware-accelerated MediaCodec H.264 low-latency decoder rendering directly
 * onto a SurfaceView Surface with bounded jitter-buffer frame dropping to
 * prevent latency buildup on weak Wi-Fi.
 */
class H264VideoDecoder(
    private val scope: CoroutineScope,
    private val onDecodedFrame: () -> Unit,
    private val onError: (String) -> Unit
) {
    private data class QueuedFrame(
        val data: ByteArray,
        val ptsUs: Long,
        val isConfig: Boolean,
        val isKeyFrame: Boolean
    )

    private var codec: MediaCodec? = null
    private var outputSurface: Surface? = null
    private var decodeJob: Job? = null
    private val running = AtomicBoolean(false)

    // Bounded queue ensures minimal latency under network jitter
    private val frameQueue = ArrayBlockingQueue<QueuedFrame>(16)

    private var configuredWidth = 1280
    private var configuredHeight = 720
    private var awaitingKeyFrame = true

    fun start(surface: Surface, width: Int, height: Int) {
        stop()
        this.outputSurface = surface
        this.configuredWidth = width
        this.configuredHeight = height
        this.awaitingKeyFrame = true

        runCatching {
            val format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                width,
                height
            ).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
                }
            }

            val decoder = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            decoder.configure(format, surface, null, 0)
            decoder.start()

            codec = decoder
            running.set(true)
            startDecodeLoop(decoder)
        }.onFailure { err ->
            onError("H.264 decoder failed: ${err.localizedMessage}")
        }
    }

    fun submitFrame(data: ByteArray, ptsUs: Long, isConfig: Boolean, isKeyFrame: Boolean) {
        if (!running.get()) return
        // If queue is backing up, drop non-keyframe P-frames so viewer stays real-time
        if (frameQueue.remainingCapacity() == 0) {
            if (!isKeyFrame && !isConfig) return
            frameQueue.poll()
        }
        frameQueue.offer(QueuedFrame(data, ptsUs, isConfig, isKeyFrame))
    }

    private fun startDecodeLoop(decoder: MediaCodec) {
        decodeJob = scope.launch(Dispatchers.Default) {
            val bufferInfo = MediaCodec.BufferInfo()
            while (isActive && running.get()) {
                val frame = frameQueue.poll(10, TimeUnit.MILLISECONDS)
                if (frame != null) {
                    if (awaitingKeyFrame && !frame.isConfig && !frame.isKeyFrame) {
                        continue
                    }
                    if (frame.isKeyFrame) {
                        awaitingKeyFrame = false
                    }

                    val inIndex = runCatching { decoder.dequeueInputBuffer(10_000L) }.getOrDefault(-1)
                    if (inIndex >= 0) {
                        val inBuf = runCatching { decoder.getInputBuffer(inIndex) }.getOrNull()
                        if (inBuf != null) {
                            inBuf.clear()
                            if (frame.data.size <= inBuf.capacity()) {
                                inBuf.put(frame.data)
                                val flags = if (frame.isConfig) MediaCodec.BUFFER_FLAG_CODEC_CONFIG else 0
                                runCatching {
                                    decoder.queueInputBuffer(inIndex, 0, frame.data.size, frame.ptsUs, flags)
                                }
                            } else {
                                runCatching { decoder.queueInputBuffer(inIndex, 0, 0, 0, 0) }
                            }
                        }
                    }
                }

                var outIndex = runCatching { decoder.dequeueOutputBuffer(bufferInfo, 2_000L) }.getOrDefault(-1)
                while (outIndex >= 0) {
                    runCatching { decoder.releaseOutputBuffer(outIndex, true) }
                    onDecodedFrame()
                    outIndex = runCatching { decoder.dequeueOutputBuffer(bufferInfo, 0L) }.getOrDefault(-1)
                }
            }
        }
    }

    fun reconfigureIfNeeded(surface: Surface, width: Int, height: Int) {
        if (configuredWidth != width || configuredHeight != height || outputSurface != surface) {
            start(surface, width, height)
        }
    }

    fun stop() {
        running.set(false)
        decodeJob?.cancel()
        decodeJob = null
        frameQueue.clear()
        runCatching {
            codec?.stop()
            codec?.release()
        }
        codec = null
        outputSurface = null
    }
}

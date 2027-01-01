package com.gbz.spycamera.camera

import android.content.Context
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.gbz.spycamera.domain.CameraLens
import com.gbz.spycamera.domain.VideoProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class CameraHardwareState(
    val activeLens: CameraLens = CameraLens.REAR,
    val flashEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val zoomRatio: Float = 1.0f,
    val minZoom: Float = 1.0f,
    val maxZoom: Float = 1.0f,
    val exposureIndex: Int = 0,
    val exposureRange: IntRange = 0..0,
    val isBound: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Production CameraX engine supporting:
 * - Local PreviewView rendering
 * - Zero-copy GPU Surface feeding MediaCodec H.264 hardware encoder
 * - Front/Rear camera switching
 * - Flash/Torch, Zoom, Tap-to-focus, Exposure compensation
 * - Dynamic FPS range & resolution profile selection
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraEngine(private val context: Context) {

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var localPreviewView: PreviewView? = null
    private var encoderSurface: Surface? = null

    private val _state = MutableStateFlow(CameraHardwareState())
    val state: StateFlow<CameraHardwareState> = _state.asStateFlow()

    private var currentLens = CameraLens.REAR
    private var currentProfile = VideoProfile.STANDARD
    private var currentFps = 30

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lens: CameraLens,
        profile: VideoProfile,
        targetFps: Int,
        encoderInputSurface: Surface? = encoderSurface
    ) {
        this.localPreviewView = previewView
        this.currentLens = lens
        this.currentProfile = profile
        this.currentFps = targetFps
        this.encoderSurface = encoderInputSurface

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                bindUseCases(lifecycleOwner, provider)
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isBound = false,
                    errorMessage = err.localizedMessage ?: "Failed to initialize CameraX"
                )
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun attachEncoderSurface(lifecycleOwner: LifecycleOwner, surface: Surface?) {
        this.encoderSurface = surface
        val provider = cameraProvider ?: return
        ContextCompat.getMainExecutor(context).execute {
            runCatching { bindUseCases(lifecycleOwner, provider) }
        }
    }

    private fun bindUseCases(lifecycleOwner: LifecycleOwner, provider: ProcessCameraProvider) {
        val previewView = localPreviewView ?: return
        provider.unbindAll()

        val selector = if (currentLens == CameraLens.FRONT) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        val resolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(currentProfile.width, currentProfile.height),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                )
            )
            .build()

        val uiPreviewBuilder = Preview.Builder()
            .setResolutionSelector(resolutionSelector)

        Camera2Interop.Extender(uiPreviewBuilder).apply {
            val fps = currentFps.coerceIn(15, 30)
            setCaptureRequestOption(
                android.hardware.camera2.CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                Range(minOf(15, fps), fps)
            )
        }

        val uiPreview = uiPreviewBuilder.build().also {
            it.surfaceProvider = previewView.surfaceProvider
        }

        val useCases = mutableListOf<androidx.camera.core.UseCase>(uiPreview)

        val surface = encoderSurface
        if (surface != null && surface.isValid) {
            val encoderPreviewBuilder = Preview.Builder()
                .setResolutionSelector(resolutionSelector)

            Camera2Interop.Extender(encoderPreviewBuilder).apply {
                val fps = currentFps.coerceIn(15, 30)
                setCaptureRequestOption(
                    android.hardware.camera2.CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(minOf(15, fps), fps)
                )
            }

            val encoderPreview = encoderPreviewBuilder.build()
            encoderPreview.setSurfaceProvider(cameraExecutor) { request ->
                if (surface.isValid) {
                    request.provideSurface(surface, cameraExecutor) {
                        // Surface lifecycle managed by H264VideoEncoder
                    }
                } else {
                    request.willNotProvideSurface()
                }
            }
            useCases.add(encoderPreview)
        }

        val camera = provider.bindToLifecycle(
            lifecycleOwner,
            selector,
            *useCases.toTypedArray()
        )
        boundCamera = camera

        val info = camera.cameraInfo
        val zoomState = info.zoomState.value
        val expRange = info.exposureState.exposureCompensationRange

        _state.value = CameraHardwareState(
            activeLens = currentLens,
            flashEnabled = false,
            hasFlashUnit = info.hasFlashUnit() && currentLens == CameraLens.REAR,
            zoomRatio = zoomState?.zoomRatio ?: 1.0f,
            minZoom = zoomState?.minZoomRatio ?: 1.0f,
            maxZoom = zoomState?.maxZoomRatio ?: 1.0f,
            exposureIndex = info.exposureState.exposureCompensationIndex,
            exposureRange = expRange.lower..expRange.upper,
            isBound = true,
            errorMessage = null
        )
    }

    fun setFlash(enabled: Boolean) {
        val cam = boundCamera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) return
        cam.cameraControl.enableTorch(enabled)
        _state.value = _state.value.copy(flashEnabled = enabled)
    }

    fun setZoom(ratio: Float) {
        val cam = boundCamera ?: return
        val clamped = ratio.coerceIn(_state.value.minZoom, _state.value.maxZoom)
        cam.cameraControl.setZoomRatio(clamped)
        _state.value = _state.value.copy(zoomRatio = clamped)
    }

    fun setExposure(index: Int) {
        val cam = boundCamera ?: return
        val range = _state.value.exposureRange
        val clamped = index.coerceIn(range.first, range.last)
        cam.cameraControl.setExposureCompensationIndex(clamped)
        _state.value = _state.value.copy(exposureIndex = clamped)
    }

    fun tapToFocus(x: Float, y: Float, width: Float, height: Float) {
        val cam = boundCamera ?: return
        if (width <= 0f || height <= 0f) return
        val factory = SurfaceOrientedMeteringPointFactory(width, height)
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    fun unbind() {
        runCatching {
            boundCamera?.cameraControl?.enableTorch(false)
            cameraProvider?.unbindAll()
        }
        boundCamera = null
        _state.value = _state.value.copy(isBound = false, flashEnabled = false)
    }

    fun release() {
        unbind()
        cameraExecutor.shutdown()
    }
}

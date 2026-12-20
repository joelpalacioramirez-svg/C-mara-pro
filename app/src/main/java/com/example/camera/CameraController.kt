package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.RggbChannelVector
import android.media.MediaActionSound
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Rational
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import com.example.data.StorageManager
import com.example.model.DeviceCapabilities
import com.example.model.FlashModeOption
import com.example.model.HistogramData
import com.example.model.ManualSettings
import com.example.model.QrScanResult
import com.example.model.StorageLocation
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.atan2

class CameraController(
    private val context: Context,
    private val storageManager: StorageManager
) {
    companion object {
        private const val TAG = "CameraController"
    }

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var previewUseCase: Preview? = null
    private var imageCaptureUseCase: ImageCapture? = null
    private var imageAnalysisUseCase: ImageAnalysis? = null
    private var videoCaptureUseCase: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var currentPreviewView: PreviewView? = null

    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val qrAnalyzer = QrScannerAnalyzer()
    private val mediaSound = MediaActionSound().apply {
        load(MediaActionSound.SHUTTER_CLICK)
        load(MediaActionSound.START_VIDEO_RECORDING)
        load(MediaActionSound.STOP_VIDEO_RECORDING)
    }

    private var sensorManager: SensorManager? = null
    private var sensorListener: SensorEventListener? = null

    @Volatile
    private var qrScanningEnabled: Boolean = false
    @Volatile
    private var histogramEnabled: Boolean = true
    private var lastHistogramTimeMs: Long = 0L
    private var lastQrTimeMs: Long = 0L

    var onHistogramUpdated: ((HistogramData) -> Unit)? = null
    var onQrDetected: ((QrScanResult) -> Unit)? = null
    var onHorizonUpdated: ((Float) -> Unit)? = null
    var onCapabilitiesUpdated: ((DeviceCapabilities) -> Unit)? = null
    var onVideoSaved: ((Uri, String, Long) -> Unit)? = null
    var onVideoError: ((String) -> Unit)? = null

    fun setAnalysisFlags(qrEnabled: Boolean, histogramEnabled: Boolean) {
        this.qrScanningEnabled = qrEnabled
        this.histogramEnabled = histogramEnabled
    }

    fun startSensors() {
        if (sensorManager != null) return
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        sensorManager = sm
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val listener = object : SensorEventListener {
            private var smoothedRoll = 0f
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val roll = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                    smoothedRoll = smoothedRoll * 0.85f + roll * 0.15f
                    onHorizonUpdated?.invoke(smoothedRoll)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorListener = listener
        sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
    }

    fun stopSensors() {
        sensorListener?.let { sensorManager?.unregisterListener(it) }
        sensorListener = null
        sensorManager = null
    }

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        isFrontCamera: Boolean,
        flashMode: FlashModeOption,
        preferredAspectRatio: Int = AspectRatio.RATIO_4_3,
        onError: (String) -> Unit
    ) {
        currentPreviewView = previewView
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val selector = if (isFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                val capabilities = CameraCapabilitiesHelper.inspect(context, isFrontCamera)
                onCapabilitiesUpdated?.invoke(capabilities)

                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        if (preferredAspectRatio == AspectRatio.RATIO_16_9) {
                            AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                        } else {
                            AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                        }
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setResolutionSelector(resolutionSelector)
                    .setFlashMode(mapFlashMode(flashMode))
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .apply {
                        setAnalyzer(analysisExecutor) { imageProxy ->
                            try {
                                val now = System.currentTimeMillis()
                                if (histogramEnabled && now - lastHistogramTimeMs >= 160L) {
                                    lastHistogramTimeMs = now
                                    val hist = ImageProcessingEngine.computeHistogram(imageProxy)
                                    onHistogramUpdated?.invoke(hist)
                                }
                                if (qrScanningEnabled && now - lastQrTimeMs >= 260L) {
                                    lastQrTimeMs = now
                                    val qr = qrAnalyzer.analyze(imageProxy)
                                    if (qr != null) {
                                        onQrDetected?.invoke(qr)
                                    }
                                }
                            } finally {
                                imageProxy.close()
                            }
                        }
                    }

                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.fromOrderedList(
                            listOf(Quality.FHD, Quality.HD, Quality.SD),
                            FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                        )
                    )
                    .build()
                val videoCapture = VideoCapture.withOutput(recorder)

                provider.unbindAll()

                // Try binding Preview + ImageCapture + ImageAnalysis + VideoCapture together.
                // Some entry-level Camera2 LIMITED devices (like Moto E14) may reject 4 simultaneous streams;
                // fall back gracefully to 3 streams (Preview + ImageCapture + VideoCapture) if needed.
                val camera = try {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageCapture,
                        analysis,
                        videoCapture
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "4-stream bind failed, retrying without ImageAnalysis", e)
                    try {
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imageCapture,
                            videoCapture
                        )
                    } catch (e2: Exception) {
                        Log.w(TAG, "3-stream video bind failed, falling back to Photo + Analysis", e2)
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imageCapture,
                            analysis
                        )
                    }
                }

                activeCamera = camera
                previewUseCase = preview
                imageCaptureUseCase = imageCapture
                imageAnalysisUseCase = analysis
                videoCaptureUseCase = videoCapture

                applyFlashMode(flashMode)
            } catch (e: Exception) {
                Log.e(TAG, "Camera bind failed", e)
                onError("No se pudo iniciar la cámara: ${e.localizedMessage ?: "error de hardware"}")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun applyFlashMode(option: FlashModeOption) {
        imageCaptureUseCase?.flashMode = mapFlashMode(option)
        activeCamera?.cameraControl?.enableTorch(option == FlashModeOption.TORCH)
    }

    fun setZoomRatio(ratio: Float) {
        val cam = activeCamera ?: return
        val state = cam.cameraInfo.zoomState.value
        val minZ = state?.minZoomRatio ?: 1f
        val maxZ = state?.maxZoomRatio ?: 4f
        cam.cameraControl.setZoomRatio(ratio.coerceIn(minZ, maxZ))
    }

    fun setExposureCompensation(index: Int) {
        val cam = activeCamera ?: return
        val range = cam.cameraInfo.exposureState.exposureCompensationRange
        val clamped = index.coerceIn(range.lower, range.upper)
        cam.cameraControl.setExposureCompensationIndex(clamped)
    }

    fun focusAtPoint(x: Float, y: Float, lockAeAf: Boolean) {
        val pv = currentPreviewView ?: return
        val cam = activeCamera ?: return
        val point = pv.meteringPointFactory.createPoint(x, y)
        val builder = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
        )
        if (lockAeAf) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(4, TimeUnit.SECONDS)
        }
        cam.cameraControl.startFocusAndMetering(builder.build())
    }

    fun clearFocusLock() {
        activeCamera?.cameraControl?.cancelFocusAndMetering()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyManualSettings(manual: ManualSettings, capabilities: DeviceCapabilities) {
        val cam = activeCamera ?: return
        val c2Control = Camera2CameraControl.from(cam.cameraControl)
        val builder = CaptureRequestOptions.Builder()

        val wantsManualExposure = manual.isManualExposure && (!manual.isoAuto || !manual.shutterAuto)
        if (wantsManualExposure && capabilities.supportsManualSensor) {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_OFF
            )
            builder.setCaptureRequestOption(
                CaptureRequest.SENSOR_SENSITIVITY,
                manual.iso.coerceIn(capabilities.minIso, capabilities.maxIso)
            )
            builder.setCaptureRequestOption(
                CaptureRequest.SENSOR_EXPOSURE_TIME,
                manual.shutterNs.coerceIn(capabilities.minExposureNs, capabilities.maxExposureNs)
            )
        } else {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_ON
            )
            setExposureCompensation(manual.evCompensation)
        }

        if (!manual.focusAuto && capabilities.supportsManualFocus) {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_OFF
            )
            builder.setCaptureRequestOption(
                CaptureRequest.LENS_FOCUS_DISTANCE,
                manual.focusDiopters.coerceIn(0f, capabilities.minFocusDistance)
            )
        } else {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            )
        }

        if (manual.wbPreset != com.example.model.WhiteBalancePreset.AUTO && capabilities.supportsManualWb) {
            val (rGain, gGain, bGain) = ColorProfileProcessor.kelvinAndTintToGains(
                manual.wbKelvin,
                manual.wbTint
            )
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AWB_MODE,
                CaptureRequest.CONTROL_AWB_MODE_OFF
            )
            builder.setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_MODE,
                CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
            )
            builder.setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_GAINS,
                RggbChannelVector(rGain, gGain, gGain, bGain)
            )
            builder.setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_TRANSFORM,
                ColorSpaceTransform(
                    arrayOf(
                        Rational(1, 1), Rational(0, 1), Rational(0, 1),
                        Rational(0, 1), Rational(1, 1), Rational(0, 1),
                        Rational(0, 1), Rational(0, 1), Rational(1, 1)
                    )
                )
            )
        } else {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AWB_MODE,
                CaptureRequest.CONTROL_AWB_MODE_AUTO
            )
        }

        if (manual.aeAfLocked) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true)
        } else {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, false)
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, false)
        }

        c2Control.setCaptureRequestOptions(builder.build())
    }

    suspend fun captureBitmapFrame(playSound: Boolean): Pair<Bitmap, Int> {
        val capture = imageCaptureUseCase
            ?: throw IllegalStateException("La cámara aún no está lista")
        if (playSound) playShutterSound()

        return suspendCancellableCoroutine { cont ->
            capture.takePicture(
                analysisExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val rotation = image.imageInfo.rotationDegrees
                            val bitmap = imageProxyToBitmap(image)
                            if (cont.isActive) cont.resume(bitmap to rotation)
                        } catch (e: Exception) {
                            if (cont.isActive) cont.resumeWithException(e)
                        } finally {
                            image.close()
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                }
            )
        }
    }

    /**
     * Captures a multi-exposure bracket (e.g., EV -2, 0, +2 for HDR+ or repeated dark frames for Night).
     */
    suspend fun captureBracketFrames(
        evOffsets: List<Int>,
        playSound: Boolean,
        onFrameProgress: (Int, Int) -> Unit
    ): Pair<List<Bitmap>, Int> {
        val frames = mutableListOf<Bitmap>()
        var rotation = 0
        val originalEv = activeCamera?.cameraInfo?.exposureState?.exposureCompensationIndex ?: 0
        val range = activeCamera?.cameraInfo?.exposureState?.exposureCompensationRange

        try {
            evOffsets.forEachIndexed { idx, offset ->
                if (range != null) {
                    val target = (originalEv + offset).coerceIn(range.lower, range.upper)
                    activeCamera?.cameraControl?.setExposureCompensationIndex(target)
                    kotlinx.coroutines.delay(140L)
                }
                val (bmp, rot) = captureBitmapFrame(playSound = playSound && idx == 0)
                rotation = rot
                // Rotate early so all frames share orientation during fusion
                val upright = if (rot != 0) {
                    val m = android.graphics.Matrix().apply { postRotate(rot.toFloat()) }
                    Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also { bmp.recycle() }
                } else bmp
                frames.add(upright)
                onFrameProgress(idx + 1, evOffsets.size)
            }
        } finally {
            activeCamera?.cameraControl?.setExposureCompensationIndex(originalEv)
        }
        return frames to 0
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        hasAudioPermission: Boolean,
        playSound: Boolean,
        preferredStorage: StorageLocation
    ): Boolean {
        val vc = videoCaptureUseCase ?: run {
            onVideoError?.invoke("El modo vídeo no está disponible en este dispositivo.")
            return false
        }
        if (activeRecording != null) return false

        val (_, values) = storageManager.buildVideoContentValues("VID")
        val (collection, storageLabel) = storageManager.createVideoCollectionForStorage(preferredStorage)

        val outputOptions = MediaStoreOutputOptions.Builder(context.contentResolver, collection)
            .setContentValues(values)
            .build()

        if (playSound) playVideoStartSound()

        var pending = vc.output.prepareRecording(context, outputOptions)
        if (hasAudioPermission) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (playSound) playVideoStopSound()
                    if (!event.hasError()) {
                        val uri = event.outputResults.outputUri
                        val size = storageManager.querySize(uri)
                        onVideoSaved?.invoke(uri, storageLabel, size)
                    } else {
                        Log.e(TAG, "Video recording error: ${event.error}")
                        onVideoError?.invoke("Error al grabar vídeo (código ${event.error}).")
                    }
                }
                else -> Unit
            }
        }
        return true
    }

    fun stopVideoRecording() {
        activeRecording?.stop()
        activeRecording = null
    }

    fun playShutterSound() {
        runCatching { mediaSound.play(MediaActionSound.SHUTTER_CLICK) }
    }

    private fun playVideoStartSound() {
        runCatching { mediaSound.play(MediaActionSound.START_VIDEO_RECORDING) }
    }

    private fun playVideoStopSound() {
        runCatching { mediaSound.play(MediaActionSound.STOP_VIDEO_RECORDING) }
    }

    fun release() {
        stopSensors()
        activeRecording?.stop()
        activeRecording = null
        cameraProvider?.unbindAll()
        analysisExecutor.shutdown()
        runCatching { mediaSound.release() }
    }

    private fun mapFlashMode(option: FlashModeOption): Int = when (option) {
        FlashModeOption.OFF, FlashModeOption.TORCH -> ImageCapture.FLASH_MODE_OFF
        FlashModeOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashModeOption.ON -> ImageCapture.FLASH_MODE_ON
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap {
        val buffer = image.planes[0].buffer
        buffer.rewind()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        if (rawBitmap != null) {
            return rawBitmap
        }
        // Fallback if JPEG decoding returns null
        return image.toBitmap()
    }
}

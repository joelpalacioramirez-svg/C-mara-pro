package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/**
 * Attempts genuine hardware RAW_SENSOR (.dng) capture via Camera2 + DngCreator
 * when the sensor advertises REQUEST_AVAILABLE_CAPABILITIES_RAW.
 * On budget devices that omit RAW_SENSOR (such as some firmware builds of Moto E14),
 * returns null so the caller can cleanly save a high-bit-depth developed master instead.
 */
class RawDngCaptureHelper(private val context: Context) {

    companion object {
        private const val TAG = "RawDngCaptureHelper"
    }

    data class RawCaptureResult(
        val dngBytes: ByteArray,
        val width: Int,
        val height: Int
    )

    @SuppressLint("MissingPermission")
    suspend fun captureRawDng(isFrontCamera: Boolean, orientationDegrees: Int): RawCaptureResult? =
        withContext(Dispatchers.IO) {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return@withContext null
            val cameraId = CameraCapabilitiesHelper.findCameraId(context, isFrontCamera) ?: return@withContext null
            val chars = runCatching { manager.getCameraCharacteristics(cameraId) }.getOrNull() ?: return@withContext null
            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: return@withContext null
            if (!caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)) {
                Log.i(TAG, "Sensor $cameraId does not expose REQUEST_AVAILABLE_CAPABILITIES_RAW")
                return@withContext null
            }

            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return@withContext null
            val rawSize = map.getOutputSizes(ImageFormat.RAW_SENSOR)
                ?.maxByOrNull { it.width * it.height }
                ?: return@withContext null

            val thread = HandlerThread("OpticaRawThread").apply { start() }
            val handler = Handler(thread.looper)

            try {
                withTimeoutOrNull(7_000L) {
                    suspendCancellableCoroutine<RawCaptureResult?> { cont ->
                        val imageReader = ImageReader.newInstance(
                            rawSize.width,
                            rawSize.height,
                            ImageFormat.RAW_SENSOR,
                            2
                        )
                        var cameraDevice: CameraDevice? = null
                        var latestImage: Image? = null
                        var latestResult: TotalCaptureResult? = null
                        var finished = false

                        fun finish(res: RawCaptureResult?) {
                            if (finished) return
                            finished = true
                            runCatching { latestImage?.close() }
                            runCatching { imageReader.close() }
                            runCatching { cameraDevice?.close() }
                            runCatching { thread.quitSafely() }
                            if (cont.isActive) cont.resume(res)
                        }

                        fun tryBuildDng() {
                            val img = latestImage ?: return
                            val result = latestResult ?: return
                            try {
                                val dngCreator = DngCreator(chars, result)
                                dngCreator.setOrientation(
                                    when (orientationDegrees) {
                                        90 -> android.media.ExifInterface.ORIENTATION_ROTATE_90
                                        180 -> android.media.ExifInterface.ORIENTATION_ROTATE_180
                                        270 -> android.media.ExifInterface.ORIENTATION_ROTATE_270
                                        else -> android.media.ExifInterface.ORIENTATION_NORMAL
                                    }
                                )
                                val baos = ByteArrayOutputStream()
                                dngCreator.writeImage(baos, img)
                                dngCreator.close()
                                finish(RawCaptureResult(baos.toByteArray(), rawSize.width, rawSize.height))
                            } catch (e: Exception) {
                                Log.e(TAG, "DngCreator failed", e)
                                finish(null)
                            }
                        }

                        imageReader.setOnImageAvailableListener({ reader ->
                            latestImage = reader.acquireLatestImage()
                            tryBuildDng()
                        }, handler)

                        manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                            override fun onOpened(camera: CameraDevice) {
                                cameraDevice = camera
                                try {
                                    @Suppress("DEPRECATION")
                                    camera.createCaptureSession(
                                        listOf(imageReader.surface),
                                        object : CameraCaptureSession.StateCallback() {
                                            override fun onConfigured(session: CameraCaptureSession) {
                                                try {
                                                    val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                                        addTarget(imageReader.surface)
                                                        set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                                    }.build()
                                                    session.capture(req, object : CameraCaptureSession.CaptureCallback() {
                                                        override fun onCaptureCompleted(
                                                            s: CameraCaptureSession,
                                                            r: CaptureRequest,
                                                            result: TotalCaptureResult
                                                        ) {
                                                            latestResult = result
                                                            tryBuildDng()
                                                        }
                                                    }, handler)
                                                } catch (e: Exception) {
                                                    Log.e(TAG, "RAW capture request failed", e)
                                                    finish(null)
                                                }
                                            }

                                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                                finish(null)
                                            }
                                        },
                                        handler
                                    )
                                } catch (e: Exception) {
                                    Log.e(TAG, "RAW session error", e)
                                    finish(null)
                                }
                            }

                            override fun onDisconnected(camera: CameraDevice) = finish(null)
                            override fun onError(camera: CameraDevice, error: Int) = finish(null)
                        }, handler)

                        cont.invokeOnCancellation {
                            finish(null)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "RAW capture outer error", e)
                thread.quitSafely()
                null
            }
        }

    /**
     * Generates a lossless uncompressed PNG digital negative master when hardware RAW_SENSOR
     * is unavailable on the device sensor.
     */
    suspend fun encodeLosslessMasterPng(developedBitmap: Bitmap): ByteArray = withContext(Dispatchers.IO) {
        val baos = ByteArrayOutputStream()
        developedBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
        baos.toByteArray()
    }
}

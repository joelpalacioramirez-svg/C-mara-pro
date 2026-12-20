package com.example.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Log
import com.example.model.DeviceCapabilities
import com.example.model.PhotoSizeOption
import kotlin.math.abs

object CameraCapabilitiesHelper {
    private const val TAG = "CameraCapabilities"

    fun inspect(context: Context, isFrontCamera: Boolean): DeviceCapabilities {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return DeviceCapabilities(hardwareLevelLabel = "Estándar (Fallback)")

        return runCatching {
            val desiredFacing = if (isFrontCamera) {
                CameraCharacteristics.LENS_FACING_FRONT
            } else {
                CameraCharacteristics.LENS_FACING_BACK
            }
            val cameraId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == desiredFacing
            } ?: manager.cameraIdList.firstOrNull()
                ?: return DeviceCapabilities(hardwareLevelLabel = "Sin cámara detectada")

            val chars = manager.getCameraCharacteristics(cameraId)
            val hwLevel = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            val hwLabel = when (hwLevel) {
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL 3 (Pro completo)"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL (Manual real)"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED (Híbrido)"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY (Básico)"
                else -> "Estándar"
            }

            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            val supportsManualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
            val supportsManualPost = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING)
            val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)

            val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val minFocusDist = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            val aeCompRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
            val aeCompStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 0.5f
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
            val maxZoom = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 4.0f

            val sizes = extractPhotoSizes(chars)

            DeviceCapabilities(
                hardwareLevelLabel = hwLabel,
                supportsManualSensor = supportsManualSensor,
                supportsRawDng = supportsRaw,
                supportsManualFocus = minFocusDist > 0f,
                supportsManualWb = supportsManualPost,
                minIso = isoRange?.lower ?: 100,
                maxIso = (isoRange?.upper ?: 3200).coerceAtLeast(400),
                minExposureNs = expRange?.lower ?: 125_000L,
                maxExposureNs = (expRange?.upper ?: 500_000_000L).coerceAtLeast(100_000_000L),
                minFocusDistance = if (minFocusDist > 0f) minFocusDist else 10f,
                evMinIndex = aeCompRange?.lower ?: -6,
                evMaxIndex = aeCompRange?.upper ?: 6,
                evStep = aeCompStep,
                hasFlash = hasFlash,
                maxZoomRatio = maxZoom.coerceIn(1f, 8f),
                supportedPhotoSizes = sizes
            )
        }.onFailure {
            Log.w(TAG, "Unable to inspect camera characteristics", it)
        }.getOrDefault(DeviceCapabilities(hardwareLevelLabel = "Compatible (Modo seguro)"))
    }

    fun findCameraId(context: Context, isFrontCamera: Boolean): String? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        val desiredFacing = if (isFrontCamera) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        return runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == desiredFacing
            }
        }.getOrNull()
    }

    private fun extractPhotoSizes(chars: CameraCharacteristics): List<PhotoSizeOption> {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return PhotoSizeOption.defaults
        val jpegSizes = map.getOutputSizes(ImageFormat.JPEG)
            ?.sortedByDescending { it.width * it.height }
            ?: return PhotoSizeOption.defaults

        if (jpegSizes.isEmpty()) return PhotoSizeOption.defaults

        val picked = mutableListOf<PhotoSizeOption>()
        val seenKeys = mutableSetOf<String>()

        fun addSize(w: Int, h: Int, tag: String) {
            val ratio = w.toFloat() / h.toFloat().coerceAtLeast(1f)
            val (rw, rh, aspect) = when {
                abs(ratio - (4f / 3f)) < 0.08f -> Triple(4, 3, "4:3")
                abs(ratio - (16f / 9f)) < 0.12f -> Triple(16, 9, "16:9")
                abs(ratio - 1f) < 0.08f -> Triple(1, 1, "1:1")
                else -> Triple(4, 3, "${String.format(java.util.Locale.US, "%.1f", ratio)}:1")
            }
            val mp = (w * h) / 1_000_000f
            val mpLabel = if (mp >= 1f) {
                "${String.format(java.util.Locale.US, "%.0f", mp)}MP"
            } else {
                "${(w * h) / 1000}K"
            }
            val key = "${aspect}_${mpLabel}"
            if (seenKeys.add(key)) {
                picked.add(
                    PhotoSizeOption(
                        id = "${w}x${h}",
                        label = "$aspect $tag ($mpLabel)",
                        aspectLabel = aspect,
                        ratioWidth = rw,
                        ratioHeight = rh,
                        targetWidth = w,
                        targetHeight = h
                    )
                )
            }
        }

        // Largest 4:3
        jpegSizes.firstOrNull { abs((it.width.toFloat() / it.height) - (4f / 3f)) < 0.08f }
            ?.let { addSize(it.width, it.height, "Máx") }
        // Largest 16:9
        jpegSizes.firstOrNull { abs((it.width.toFloat() / it.height) - (16f / 9f)) < 0.12f }
            ?.let { addSize(it.width, it.height, "Alta") }
        // Mid 4:3
        jpegSizes.firstOrNull {
            val mp = (it.width * it.height) / 1_000_000f
            abs((it.width.toFloat() / it.height) - (4f / 3f)) < 0.08f && mp in 5f..10f
        }?.let { addSize(it.width, it.height, "Media") }
        // 16:9 FHD
        jpegSizes.firstOrNull { it.width == 1920 && it.height == 1080 }
            ?.let { addSize(it.width, it.height, "FHD") }
        // 1:1 crop option based on largest square
        val maxSide = jpegSizes.first().height.coerceAtMost(jpegSizes.first().width)
        addSize(maxSide, maxSide, "Cuadrado")
        // Compact 4:3
        jpegSizes.firstOrNull {
            val mp = (it.width * it.height) / 1_000_000f
            abs((it.width.toFloat() / it.height) - (4f / 3f)) < 0.08f && mp in 2f..5.5f
        }?.let { addSize(it.width, it.height, "Ligera") }

        return if (picked.size >= 2) picked else PhotoSizeOption.defaults
    }
}

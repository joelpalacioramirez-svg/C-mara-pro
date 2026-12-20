package com.example.camera

import android.util.Patterns
import androidx.camera.core.ImageProxy
import com.example.model.QrScanResult
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

class QrScannerAnalyzer {

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.QR_CODE,
                    BarcodeFormat.AZTEC,
                    BarcodeFormat.DATA_MATRIX,
                    BarcodeFormat.EAN_13,
                    BarcodeFormat.EAN_8,
                    BarcodeFormat.UPC_A,
                    BarcodeFormat.CODE_128,
                    BarcodeFormat.CODE_39
                ),
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    fun analyze(image: ImageProxy): QrScanResult? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        buffer.rewind()
        val data = ByteArray(buffer.remaining())
        buffer.get(data)

        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride

        // Crop center square for fast reliable scanning on budget CPUs like Moto E14
        val cropSize = (minOf(width, height) * 0.72f).toInt().coerceAtLeast(100)
        val left = ((width - cropSize) / 2).coerceAtLeast(0)
        val top = ((height - cropSize) / 2).coerceAtLeast(0)

        return try {
            val source = PlanarYUVLuminanceSource(
                data,
                rowStride,
                height,
                left,
                top,
                cropSize.coerceAtMost(rowStride - left),
                cropSize.coerceAtMost(height - top),
                false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val result = reader.decodeWithState(bitmap)
            val text = result.text?.trim().orEmpty()
            if (text.isEmpty()) return null
            val isUrl = Patterns.WEB_URL.matcher(text).matches() ||
                text.startsWith("http://", true) ||
                text.startsWith("https://", true)
            QrScanResult(
                rawText = text,
                formatName = result.barcodeFormat.name.replace("_", " "),
                isUrl = isUrl
            )
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }
}

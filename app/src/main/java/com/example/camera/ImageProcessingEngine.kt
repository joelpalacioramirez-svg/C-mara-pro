package com.example.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.camera.core.ImageProxy
import com.example.model.ColorProfile
import com.example.model.CustomColorConfig
import com.example.model.HistogramData
import com.example.model.PhotoSizeOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object ImageProcessingEngine {

    /**
     * Computes a fast 64-bin Luma + RGB histogram from a CameraX YUV_420_888 ImageProxy.
     * Stride-sampled so it runs comfortably under 4ms on entry-level CPUs like the Moto E14.
     */
    fun computeHistogram(image: ImageProxy): HistogramData {
        val planes = image.planes
        if (planes.isEmpty()) return HistogramData()

        val yPlane = planes[0]
        val yBuf = yPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val w = image.width
        val h = image.height

        val uPlane = planes.getOrNull(1)
        val vPlane = planes.getOrNull(2)
        val uBuf = uPlane?.buffer
        val vBuf = vPlane?.buffer

        val lumaBins = IntArray(64)
        val rBins = IntArray(64)
        val gBins = IntArray(64)
        val bBins = IntArray(64)

        var totalSamples = 0
        var clippedHigh = 0
        var clippedLow = 0

        val stepX = max(1, w / 64)
        val stepY = max(1, h / 48)

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val yIdx = y * yRowStride + x * yPixelStride
                if (yIdx >= yBuf.limit()) break
                val luma = yBuf.get(yIdx).toInt() and 0xFF
                val bin = (luma shr 2).coerceIn(0, 63)
                lumaBins[bin]++

                if (luma >= 250) clippedHigh++
                if (luma <= 5) clippedLow++

                if (uPlane != null && vPlane != null && uBuf != null && vBuf != null) {
                    val uvX = x / 2
                    val uvY = y / 2
                    val uIdx = uvY * uPlane.rowStride + uvX * uPlane.pixelStride
                    val vIdx = uvY * vPlane.rowStride + uvX * vPlane.pixelStride
                    if (uIdx < uBuf.limit() && vIdx < vBuf.limit()) {
                        val u = (uBuf.get(uIdx).toInt() and 0xFF) - 128
                        val v = (vBuf.get(vIdx).toInt() and 0xFF) - 128
                        val r = (luma + 1.402f * v).toInt().coerceIn(0, 255)
                        val g = (luma - 0.344136f * u - 0.714136f * v).toInt().coerceIn(0, 255)
                        val b = (luma + 1.772f * u).toInt().coerceIn(0, 255)
                        rBins[(r shr 2).coerceIn(0, 63)]++
                        gBins[(g shr 2).coerceIn(0, 63)]++
                        bBins[(b shr 2).coerceIn(0, 63)]++
                    } else {
                        rBins[bin]++
                        gBins[bin]++
                        bBins[bin]++
                    }
                } else {
                    rBins[bin]++
                    gBins[bin]++
                    bBins[bin]++
                }
                totalSamples++
                x += stepX
            }
            y += stepY
        }

        if (totalSamples == 0) return HistogramData()
        val maxL = (lumaBins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
        val maxC = maxOf(
            rBins.maxOrNull() ?: 1,
            gBins.maxOrNull() ?: 1,
            bBins.maxOrNull() ?: 1
        ).coerceAtLeast(1).toFloat()

        return HistogramData(
            luma = FloatArray(64) { lumaBins[it] / maxL },
            red = FloatArray(64) { rBins[it] / maxC },
            green = FloatArray(64) { gBins[it] / maxC },
            blue = FloatArray(64) { bBins[it] / maxC },
            clippedHighlightsPercent = (clippedHigh * 100f) / totalSamples,
            clippedShadowsPercent = (clippedLow * 100f) / totalSamples
        )
    }

    /**
     * Crops a bitmap to match the chosen PhotoSizeOption aspect ratio, rotates if needed,
     * mirrors front camera selfie if configured, applies ColorProfile + WB offset + vignette + optional date stamp.
     */
    suspend fun processFinalPhoto(
        source: Bitmap,
        rotationDegrees: Int,
        mirrorHorizontal: Boolean,
        targetSize: PhotoSizeOption,
        colorProfile: ColorProfile,
        customColor: CustomColorConfig,
        wbKelvin: Int,
        wbTint: Float,
        applyWbMatrix: Boolean,
        dateWatermark: Boolean
    ): Bitmap = withContext(Dispatchers.Default) {
        val transformed = rotateAndMirror(source, rotationDegrees, mirrorHorizontal)
        val cropped = cropToAspectRatio(transformed, targetSize.ratioWidth, targetSize.ratioHeight)

        // Cap output dimensions safely if targetSize is smaller than captured frame
        val maxEdge = max(targetSize.targetWidth, targetSize.targetHeight).coerceAtLeast(720)
        val scaled = scaleDownIfNeeded(cropped, maxEdge)

        val output = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                ColorProfileProcessor.buildAndroidColorMatrix(
                    profile = colorProfile,
                    custom = customColor,
                    wbKelvin = wbKelvin,
                    wbTint = wbTint,
                    applyWbOffset = applyWbMatrix
                )
            )
        }
        canvas.drawBitmap(scaled, 0f, 0f, paint)

        // Apply subtle artistic vignette for Cine or Custom profile
        val vignetteAmount = when (colorProfile) {
            ColorProfile.CINEMA -> 0.28f
            ColorProfile.MONOCHROME -> 0.22f
            ColorProfile.SEPIA -> 0.34f
            ColorProfile.CUSTOM -> customColor.vignette
            else -> 0f
        }
        if (vignetteAmount > 0.02f) {
            drawVignette(canvas, output.width.toFloat(), output.height.toFloat(), vignetteAmount)
        }

        if (dateWatermark) {
            drawDateStamp(canvas, output.width, output.height)
        }

        if (transformed !== source) transformed.recycle()
        if (cropped !== transformed && cropped !== scaled) cropped.recycle()
        if (scaled !== cropped && scaled !== output) scaled.recycle()

        output
    }

    /**
     * Multi-frame exposure fusion for HDR+: blends bracketed exposures giving highest weight
     * to well-exposed midtones (Gaussian around 0.5 luminance) while lifting shadows & protecting highlights.
     */
    suspend fun fuseHdrPlusFrames(frames: List<Bitmap>): Bitmap = withContext(Dispatchers.Default) {
        require(frames.isNotEmpty()) { "At least one frame required for HDR+" }
        val base = if (frames.size == 1) {
            applySingleFrameHdrToneMap(frames.first())
        } else {
            val ref = frames.first()
            val w = ref.width
            val h = ref.height
            val normalized = frames.map {
                if (it.width == w && it.height == h) it else Bitmap.createScaledBitmap(it, w, h, true)
            }
            val outPixels = IntArray(w * h)
            val allPixels = normalized.map { bmp ->
                IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
            }

            // Precompute Gaussian exposure weight table for 0..255 luminance
            val weightLut = FloatArray(256) { lum ->
                val norm = lum / 255f
                val diff = norm - 0.52f
                exp(-(diff * diff) / (2f * 0.24f * 0.24f)).coerceAtLeast(0.05f)
            }

            val count = allPixels.size
            for (i in 0 until w * h) {
                var rAcc = 0f
                var gAcc = 0f
                var bAcc = 0f
                var wAcc = 0f
                for (f in 0 until count) {
                    val p = allPixels[f][i]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    val luma = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
                    val wt = weightLut[luma]
                    rAcc += r * wt
                    gAcc += g * wt
                    bAcc += b * wt
                    wAcc += wt
                }
                val rOut = liftShadowsAndCompress((rAcc / wAcc) / 255f)
                val gOut = liftShadowsAndCompress((gAcc / wAcc) / 255f)
                val bOut = liftShadowsAndCompress((bAcc / wAcc) / 255f)
                outPixels[i] = Color.rgb(
                    (rOut * 255f).toInt().coerceIn(0, 255),
                    (gOut * 255f).toInt().coerceIn(0, 255),
                    (bOut * 255f).toInt().coerceIn(0, 255)
                )
            }

            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(outPixels, 0, w, 0, 0, w, h)
            normalized.forEach { if (it !in frames) it.recycle() }
            out
        }
        base
    }

    /**
     * Multi-frame Night Mode exposure fusion: averages frames to reduce sensor noise
     * and applies adaptive luminance gain to illuminate dark scenes cleanly.
     */
    suspend fun fuseNightFrames(frames: List<Bitmap>): Bitmap = withContext(Dispatchers.Default) {
        require(frames.isNotEmpty()) { "At least one frame required for Night Mode" }
        val ref = frames.first()
        val w = ref.width
        val h = ref.height
        val normalized = frames.map {
            if (it.width == w && it.height == h) it else Bitmap.createScaledBitmap(it, w, h, true)
        }
        val allPixels = normalized.map { bmp ->
            IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        }
        val count = allPixels.size
        val outPixels = IntArray(w * h)

        // First compute mean scene brightness to pick safe night boost gain
        var lumaSum = 0L
        val sampleStep = max(1, (w * h) / 2000)
        var sampleCount = 0
        var s = 0
        while (s < w * h) {
            val p = allPixels[0][s]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            lumaSum += (r * 77 + g * 150 + b * 29) shr 8
            sampleCount++
            s += sampleStep
        }
        val avgLuma = if (sampleCount > 0) lumaSum.toFloat() / sampleCount else 90f
        val gamma = when {
            avgLuma < 45f -> 0.62f
            avgLuma < 85f -> 0.72f
            else -> 0.85f
        }
        val lut = IntArray(256) { v ->
            val boosted = (v / 255f).pow(gamma)
            // Soft highlight roll-off
            val mapped = boosted / (1f + boosted * 0.14f) * 1.12f
            (mapped * 255f).toInt().coerceIn(0, 255)
        }

        for (i in 0 until w * h) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (f in 0 until count) {
                val p = allPixels[f][i]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            val r = lut[(rSum / count).coerceIn(0, 255)]
            val g = lut[(gSum / count).coerceIn(0, 255)]
            val b = lut[(bSum / count).coerceIn(0, 255)]
            outPixels[i] = Color.rgb(r, g, b)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        normalized.forEach { if (it !in frames) it.recycle() }
        out
    }

    /**
     * Portrait Mode bokeh pass: creates a fast downscaled blurred copy and blends it outside
     * a soft elliptical subject mask according to the selected aperture strength.
     */
    suspend fun applyPortraitBokeh(source: Bitmap, blurStrength: Float): Bitmap =
        withContext(Dispatchers.Default) {
            val w = source.width
            val h = source.height
            val strength = blurStrength.coerceIn(0.1f, 1.0f)

            // Memory-efficient fast blur via downscale + 3-pass box blur + smooth upscale
            val downFactor = (4 + (strength * 10)).toInt().coerceIn(4, 14)
            val smallW = (w / downFactor).coerceAtLeast(32)
            val smallH = (h / downFactor).coerceAtLeast(32)
            val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
            val blurredSmall = boxBlur(small, radius = (2 + (strength * 3)).toInt().coerceIn(2, 5))
            val blurredFull = Bitmap.createScaledBitmap(blurredSmall, w, h, true)
            small.recycle()
            blurredSmall.recycle()

            // Create sharp center mask (oval subject area)
            val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val maskCanvas = Canvas(mask)
            val cx = w * 0.5f
            val cy = h * 0.44f
            val radius = min(w, h) * (0.58f - strength * 0.14f)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    intArrayOf(
                        Color.argb(255, 255, 255, 255),
                        Color.argb(245, 255, 255, 255),
                        Color.argb(90, 255, 255, 255),
                        Color.argb(0, 255, 255, 255)
                    ),
                    floatArrayOf(0f, 0.42f, 0.72f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            maskCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)

            // Mask sharp foreground
            val sharpCutout = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val fgCanvas = Canvas(sharpCutout)
            fgCanvas.drawBitmap(source, 0f, 0f, null)
            val xferPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            fgCanvas.drawBitmap(mask, 0f, 0f, xferPaint)

            // Composite blurred background + sharp foreground
            val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val outCanvas = Canvas(result)
            outCanvas.drawBitmap(blurredFull, 0f, 0f, null)
            outCanvas.drawBitmap(sharpCutout, 0f, 0f, null)

            blurredFull.recycle()
            mask.recycle()
            sharpCutout.recycle()
            result
        }

    /**
     * Stitches multiple overlapping frames horizontally with feather alpha blending
     * to produce a smooth wide panorama JPEG.
     */
    suspend fun stitchPanoramaFrames(frames: List<Bitmap>): Bitmap = withContext(Dispatchers.Default) {
        require(frames.isNotEmpty()) { "At least one frame required for Panorama" }
        if (frames.size == 1) return@withContext frames.first().copy(Bitmap.Config.ARGB_8888, false)

        // Scale frames to a consistent comfortable height to avoid OOM on Moto E14
        val targetHeight = min(1080, frames.minOf { it.height }).coerceAtLeast(480)
        val scaledFrames = frames.map { bmp ->
            val ratio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
            val targetW = (targetHeight * ratio).toInt().coerceAtLeast(320)
            Bitmap.createScaledBitmap(bmp, targetW, targetHeight, true)
        }

        val overlapFraction = 0.28f
        val overlapPx = (scaledFrames.first().width * overlapFraction).toInt().coerceAtLeast(32)
        val totalWidth = scaledFrames.sumOf { it.width } - overlapPx * (scaledFrames.size - 1)
        val safeTotalWidth = totalWidth.coerceAtMost(8192)

        val result = Bitmap.createBitmap(safeTotalWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        var xOffset = 0
        scaledFrames.forEachIndexed { index, frame ->
            if (index == 0) {
                canvas.drawBitmap(frame, 0f, 0f, null)
                xOffset = frame.width - overlapPx
            } else {
                // Feather left edge of subsequent frame for seamless blend
                val feathered = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
                val fCanvas = Canvas(feathered)
                fCanvas.drawBitmap(frame, 0f, 0f, null)
                val alphaMask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    shader = LinearGradient(
                        0f,
                        0f,
                        overlapPx.toFloat(),
                        0f,
                        intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK),
                        floatArrayOf(0f, 0.95f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                fCanvas.drawRect(0f, 0f, frame.width.toFloat(), frame.height.toFloat(), alphaMask)
                canvas.drawBitmap(feathered, xOffset.toFloat(), 0f, null)
                feathered.recycle()
                xOffset += frame.width - overlapPx
            }
        }

        scaledFrames.forEach { it.recycle() }
        result
    }

    /**
     * Automatic RAW/DNG develop curve: auto levels stretch, highlight roll-off, gentle contrast.
     */
    suspend fun autoDevelopRawPreview(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val hist = IntArray(256)
        val step = max(1, (w * h) / 10000)
        var i = 0
        var samples = 0
        while (i < pixels.size) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val luma = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
            hist[luma]++
            samples++
            i += step
        }

        // Find 1% black point and 99% white point for gentle auto-levels
        val lowTarget = (samples * 0.01f).toInt()
        val highTarget = (samples * 0.99f).toInt()
        var acc = 0
        var blackPt = 0
        var whitePt = 255
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= lowTarget) {
                blackPt = v.coerceAtMost(35)
                break
            }
        }
        acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= highTarget) {
                whitePt = v.coerceAtLeast(200)
                break
            }
        }
        val span = (whitePt - blackPt).coerceAtLeast(100).toFloat()
        val lut = IntArray(256) { v ->
            val norm = ((v - blackPt) / span).coerceIn(0f, 1f)
            // Subtle S-curve for rich RAW develop look
            val sCurve = norm * norm * (3f - 2f * norm)
            val blended = norm * 0.55f + sCurve * 0.45f
            (blended * 255f).toInt().coerceIn(0, 255)
        }

        for (idx in pixels.indices) {
            val p = pixels[idx]
            val r = lut[(p shr 16) and 0xFF]
            val g = lut[(p shr 8) and 0xFF]
            val b = lut[p and 0xFF]
            pixels[idx] = Color.rgb(r, g, b)
        }

        val developed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        developed.setPixels(pixels, 0, w, 0, 0, w, h)
        developed
    }

    private fun applySingleFrameHdrToneMap(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val lut = IntArray(256) { v ->
            (liftShadowsAndCompress(v / 255f) * 255f).toInt().coerceIn(0, 255)
        }
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = lut[(p shr 16) and 0xFF]
            val g = lut[(p shr 8) and 0xFF]
            val b = lut[p and 0xFF]
            pixels[i] = Color.rgb(r, g, b)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun liftShadowsAndCompress(x: Float): Float {
        // Gentle S-tone HDR curve lifting dark shadows without clipping bright sky
        val lifted = x.pow(0.86f)
        val highlightProtect = lifted / (0.88f + lifted * 0.16f)
        return highlightProtect.coerceIn(0f, 1f)
    }

    private fun rotateAndMirror(source: Bitmap, rotationDegrees: Int, mirrorHorizontal: Boolean): Bitmap {
        if (rotationDegrees == 0 && !mirrorHorizontal) return source
        val matrix = Matrix()
        if (rotationDegrees != 0) matrix.postRotate(rotationDegrees.toFloat())
        if (mirrorHorizontal) matrix.postScale(-1f, 1f)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun cropToAspectRatio(source: Bitmap, ratioW: Int, ratioH: Int): Bitmap {
        val w = source.width
        val h = source.height
        val isPortrait = h >= w
        val targetRatio = if (isPortrait) {
            ratioH.toFloat() / ratioW.toFloat()
        } else {
            ratioW.toFloat() / ratioH.toFloat()
        }
        val currentRatio = w.toFloat() / h.toFloat()
        if (abs(currentRatio - targetRatio) < 0.04f) return source

        val cropW: Int
        val cropH: Int
        if (currentRatio > targetRatio) {
            cropH = h
            cropW = (h * targetRatio).toInt().coerceIn(1, w)
        } else {
            cropW = w
            cropH = (w / targetRatio).toInt().coerceIn(1, h)
        }
        val left = ((w - cropW) / 2).coerceAtLeast(0)
        val top = ((h - cropH) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(source, left, top, cropW, cropH)
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxEdge: Int): Bitmap {
        val currentMax = max(source.width, source.height)
        if (currentMax <= maxEdge) return source
        val scale = maxEdge.toFloat() / currentMax.toFloat()
        val newW = (source.width * scale).toInt().coerceAtLeast(1)
        val newH = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }

    private fun drawVignette(canvas: Canvas, w: Float, h: Float, strength: Float) {
        val cx = w / 2f
        val cy = h / 2f
        val radius = max(w, h) * 0.72f
        val alpha = (strength.coerceIn(0f, 0.8f) * 185).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawDateStamp(canvas: Canvas, w: Int, h: Int) {
        val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date())
        val textSize = (min(w, h) * 0.028f).coerceIn(22f, 64f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 245, 166, 35)
            this.textSize = textSize
            typeface = Typeface.MONOSPACE
            setShadowLayer(4f, 2f, 2f, Color.argb(190, 0, 0, 0))
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(stamp, w - textSize * 1.1f, h - textSize * 1.1f, paint)
    }

    private fun boxBlur(source: Bitmap, radius: Int): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        val window = radius * 2 + 1
        // Horizontal pass
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                for (dx in -radius..radius) {
                    val px = (x + dx).coerceIn(0, w - 1)
                    val c = src[rowOffset + px]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                dst[rowOffset + x] = Color.rgb(r / window, g / window, b / window)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in -radius..radius) {
                    val py = (y + dy).coerceIn(0, h - 1)
                    val c = dst[py * w + x]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                src[y * w + x] = Color.rgb(r / window, g / window, b / window)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(src, 0, w, 0, 0, w, h)
        return out
    }
}

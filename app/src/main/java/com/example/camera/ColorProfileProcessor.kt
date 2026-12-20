package com.example.camera

import android.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import com.example.model.ColorProfile
import com.example.model.CustomColorConfig
import kotlin.math.ln

object ColorProfileProcessor {

    /**
     * Builds an Android ColorMatrix combining the active ColorProfile,
     * optional fine White Balance (Kelvin + Tint), and custom sliders.
     */
    fun buildAndroidColorMatrix(
        profile: ColorProfile,
        custom: CustomColorConfig,
        wbKelvin: Int = 5500,
        wbTint: Float = 0f,
        applyWbOffset: Boolean = false
    ): ColorMatrix {
        val result = ColorMatrix()

        when (profile) {
            ColorProfile.NATURAL -> {
                // Balanced optical rendering with subtle micro-contrast
                applyContrastAndBrightness(result, 1.03f, 0f)
            }
            ColorProfile.VIVID -> {
                val sat = ColorMatrix().apply { setSaturation(1.38f) }
                result.postConcat(sat)
                applyContrastAndBrightness(result, 1.12f, 2f)
            }
            ColorProfile.CINEMA -> {
                // Cinematic teal-shadow / warm-highlight film curve
                val sat = ColorMatrix().apply { setSaturation(0.88f) }
                result.postConcat(sat)
                val cine = ColorMatrix(
                    floatArrayOf(
                        1.08f, 0.02f, -0.04f, 0f, 8f,
                        -0.01f, 1.02f, 0.03f, 0f, 2f,
                        -0.06f, 0.04f, 1.10f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                result.postConcat(cine)
                applyContrastAndBrightness(result, 1.14f, -4f)
            }
            ColorProfile.PORTRAIT -> {
                // Gentle flattering skin tones with soft highlight lift
                val sat = ColorMatrix().apply { setSaturation(1.06f) }
                result.postConcat(sat)
                val warmSkin = ColorMatrix(
                    floatArrayOf(
                        1.04f, 0.01f, 0f, 0f, 5f,
                        0f, 1.01f, 0f, 0f, 3f,
                        0f, 0f, 0.96f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                result.postConcat(warmSkin)
                applyContrastAndBrightness(result, 1.02f, 4f)
            }
            ColorProfile.MONOCHROME -> {
                // Classic silver-gelatin B&W with red-channel boost
                val bw = ColorMatrix(
                    floatArrayOf(
                        0.36f, 0.52f, 0.12f, 0f, 0f,
                        0.36f, 0.52f, 0.12f, 0f, 0f,
                        0.36f, 0.52f, 0.12f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                result.postConcat(bw)
                applyContrastAndBrightness(result, 1.18f, -2f)
            }
            ColorProfile.SEPIA -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                result.postConcat(gray)
                val sepia = ColorMatrix(
                    floatArrayOf(
                        1.18f, 0.0f, 0.0f, 0f, 18f,
                        0.0f, 0.96f, 0.0f, 0f, 8f,
                        0.0f, 0.0f, 0.68f, 0f, -12f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                result.postConcat(sepia)
                applyContrastAndBrightness(result, 1.06f, 2f)
            }
            ColorProfile.CUSTOM -> {
                val sat = ColorMatrix().apply { setSaturation(custom.saturation.coerceIn(0f, 2f)) }
                result.postConcat(sat)
                val w = custom.warmth.coerceIn(-0.5f, 0.5f)
                val warmMatrix = ColorMatrix(
                    floatArrayOf(
                        1f + w * 0.28f, 0f, 0f, 0f, w * 18f,
                        0f, 1f + w * 0.04f, 0f, 0f, 0f,
                        0f, 0f, 1f - w * 0.28f, 0f, -w * 18f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                result.postConcat(warmMatrix)
                applyContrastAndBrightness(
                    result,
                    custom.contrast.coerceIn(0.6f, 1.6f),
                    custom.brightness.coerceIn(-0.3f, 0.3f) * 80f
                )
            }
        }

        if (applyWbOffset) {
            val (rGain, gGain, bGain) = kelvinAndTintToGains(wbKelvin, wbTint)
            val wbMatrix = ColorMatrix(
                floatArrayOf(
                    rGain, 0f, 0f, 0f, 0f,
                    0f, gGain, 0f, 0f, 0f,
                    0f, 0f, bGain, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(wbMatrix)
        }

        return result
    }

    fun buildComposeColorMatrix(
        profile: ColorProfile,
        custom: CustomColorConfig,
        wbKelvin: Int = 5500,
        wbTint: Float = 0f,
        applyWbOffset: Boolean = false
    ): ComposeColorMatrix {
        return ComposeColorMatrix(
            buildAndroidColorMatrix(profile, custom, wbKelvin, wbTint, applyWbOffset).array
        )
    }

    /**
     * Converts color temperature (2500K–8500K) and green/magenta tint (-50..+50)
     * into normalized RGB channel multipliers suitable for both ColorMatrix and Camera2 RggbChannelVector.
     */
    fun kelvinAndTintToGains(kelvin: Int, tint: Float): Triple<Float, Float, Float> {
        val temp = (kelvin.coerceIn(2500, 8500)) / 100.0
        val r: Double
        val g: Double
        val b: Double

        if (temp <= 66.0) {
            r = 255.0
            g = (99.4708025861 * ln(temp) - 161.1195681661).coerceIn(0.0, 255.0)
            b = if (temp <= 19.0) 0.0 else (138.5177312231 * ln(temp - 10.0) - 305.0447927307).coerceIn(0.0, 255.0)
        } else {
            r = (329.698727446 * Math.pow(temp - 60.0, -0.1332047592)).coerceIn(0.0, 255.0)
            g = (288.1221695283 * Math.pow(temp - 60.0, -0.0755148492)).coerceIn(0.0, 255.0)
            b = 255.0
        }

        // Normalize around neutral 5500K so 5500K gives ~1.0, 1.0, 1.0
        val neutralR = 255.0
        val neutralG = 237.5
        val neutralB = 224.0

        val normR = (neutralR / r.coerceAtLeast(100.0)).toFloat().coerceIn(0.75f, 1.35f)
        val normG = (neutralG / g.coerceAtLeast(100.0)).toFloat().coerceIn(0.85f, 1.25f)
        val normB = (neutralB / b.coerceAtLeast(100.0)).toFloat().coerceIn(0.75f, 1.45f)

        // Tint: negative shifts green, positive shifts magenta (boosts R+B, lowers G)
        val t = (tint.coerceIn(-50f, 50f) / 50f) * 0.16f
        val rFinal = (normR + t * 0.5f).coerceIn(0.65f, 1.55f)
        val gFinal = (normG - t).coerceIn(0.65f, 1.55f)
        val bFinal = (normB + t * 0.5f).coerceIn(0.65f, 1.55f)

        return Triple(rFinal, gFinal, bFinal)
    }

    private fun applyContrastAndBrightness(matrix: ColorMatrix, contrast: Float, brightness: Float) {
        val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
        val cb = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(cb)
    }
}

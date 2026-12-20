package com.example.data

import android.graphics.Bitmap
import com.example.model.TranslationResult
import com.example.model.TranslatorLanguage
import kotlinx.coroutines.delay

/**
 * Single interface for visual/text translation requests.
 * Live Gemini multimodal translation requires Firebase AI Logic, which was declined during setup.
 */
interface TranslatorRepository {
    val isCloudAiConnected: Boolean
    suspend fun translateText(text: String, target: TranslatorLanguage): TranslationResult
    suspend fun translateImage(bitmap: Bitmap, target: TranslatorLanguage): TranslationResult
}

/**
 * Clearly labeled placeholder implementation used while Firebase AI Logic is disabled.
 */
class PlaceholderTranslatorRepository : TranslatorRepository {
    override val isCloudAiConnected: Boolean = false

    override suspend fun translateText(text: String, target: TranslatorLanguage): TranslationResult {
        delay(450L)
        val trimmed = text.trim()
        val sampleDetected = trimmed.ifEmpty { "EXIT — Emergency Door / Keep Clear" }
        val sampleTranslation = when (target) {
            TranslatorLanguage.SPANISH -> "SALIDA — Puerta de emergencia / Mantener despejado"
            TranslatorLanguage.ENGLISH -> "EXIT — Emergency Door / Keep Clear"
            TranslatorLanguage.FRENCH -> "SORTIE — Porte de secours / Garder dégagé"
            TranslatorLanguage.PORTUGUESE -> "SAÍDA — Porta de emergência / Manter livre"
            TranslatorLanguage.ITALIAN -> "USCITA — Porta di emergenza / Tenere libero"
            TranslatorLanguage.GERMAN -> "AUSGANG — Notausgang / Freihalten"
            TranslatorLanguage.JAPANESE -> "出口 — 非常口 / 通路を確保してください"
        }
        val rendered = if (trimmed.isNotEmpty()) {
            "[Ejemplo local → ${target.label}]: \"$trimmed\" (activa Firebase AI Logic para traducción real)"
        } else {
            "[Ejemplo local → ${target.label}]: $sampleTranslation"
        }
        return TranslationResult(
            detectedText = sampleDetected,
            translatedText = rendered,
            sourceLanguage = "Detección automática (Demo)",
            targetLanguage = target.label,
            isDemoPlaceholder = true
        )
    }

    override suspend fun translateImage(bitmap: Bitmap, target: TranslatorLanguage): TranslationResult {
        delay(650L)
        val sampleTranslation = when (target) {
            TranslatorLanguage.SPANISH -> "Menú del día: Café espresso, pan artesanal y jugo natural."
            TranslatorLanguage.ENGLISH -> "Daily Menu: Espresso coffee, artisan bread and fresh juice."
            TranslatorLanguage.FRENCH -> "Menu du jour : Café expresso, pain artisanal et jus frais."
            TranslatorLanguage.PORTUGUESE -> "Menu do dia: Café expresso, pão artesanal e suco natural."
            TranslatorLanguage.ITALIAN -> "Menu del giorno: Caffè espresso, pane artigianale e succo fresco."
            TranslatorLanguage.GERMAN -> "Tagesmenü: Espresso, Handwerksbrot und frischer Saft."
            TranslatorLanguage.JAPANESE -> "本日のメニュー：エスプレッソ、手作りパン、フレッシュジュース。"
        }
        return TranslationResult(
            detectedText = "Cuadro capturado (${bitmap.width}×${bitmap.height} px) — texto de ejemplo",
            translatedText = "[Modo demostración] $sampleTranslation",
            sourceLanguage = "Imagen (Demo sin IA en la nube)",
            targetLanguage = target.label,
            isDemoPlaceholder = true
        )
    }
}

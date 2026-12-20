package com.example.model

import android.net.Uri
import android.util.Size

enum class CameraMode(val label: String, val shortLabel: String) {
    PANORAMA("PANORÁMICA", "PANO"),
    NIGHT("NOCHE", "NOCHE"),
    PORTRAIT("RETRATO", "RETRATO"),
    PHOTO("FOTO", "FOTO"),
    PRO("PRO MANUAL", "PRO"),
    TIMELAPSE("CÁMARA RÁPIDA", "LAPSE"),
    QR("ESCÁNER QR", "QR"),
    TRANSLATOR("TRADUCTOR", "TRADUCIR")
}

enum class FlashModeOption(val label: String) {
    OFF("Apagado"),
    AUTO("Auto"),
    ON("Encendido"),
    TORCH("Linterna")
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "OFF"),
    THREE(3, "3s"),
    FIVE(5, "5s"),
    TEN(10, "10s")
}

enum class GridOption(val label: String) {
    OFF("Desactivada"),
    THIRDS("Regla 3×3"),
    GOLDEN("Proporción áurea"),
    DIAGONAL("Diagonal"),
    CROSSHAIR("Cruz central")
}

enum class RawFormatOption(val label: String, val badge: String) {
    JPG("Solo JPG", "JPG"),
    RAW("RAW/DNG", "RAW"),
    RAW_PLUS_JPG("RAW + Revelado JPG", "R+J")
}

enum class ColorProfile(val label: String, val badge: String) {
    NATURAL("Natural", "NAT"),
    VIVID("Vívido", "VÍV"),
    CINEMA("Cine", "CINE"),
    PORTRAIT("Retrato", "RET"),
    MONOCHROME("Monocromo", "B/N"),
    SEPIA("Sepia", "SEP"),
    CUSTOM("Personalizado", "CUST")
}

data class CustomColorConfig(
    val contrast: Float = 1.08f,     // 0.6 .. 1.6
    val saturation: Float = 1.05f,   // 0.0 .. 2.0
    val warmth: Float = 0.0f,        // -0.5 .. 0.5
    val brightness: Float = 0.0f,    // -0.3 .. 0.3
    val vignette: Float = 0.15f      // 0.0 .. 0.8
)

enum class WhiteBalancePreset(val label: String, val kelvin: Int, val tint: Float) {
    AUTO("AWB", 5500, 0f),
    SUNLIGHT("Sol", 5600, 0f),
    CLOUDY("Nublado", 6500, 4f),
    SHADE("Sombra", 7500, 6f),
    TUNGSTEN("Tungsteno", 3200, -4f),
    FLUORESCENT("Fluorescente", 4200, 14f)
}

enum class StorageLocation(val label: String) {
    INTERNAL("Memoria interna"),
    SD_CARD("Tarjeta SD")
}

enum class TimelapseInterval(val seconds: Int, val label: String) {
    ONE(1, "1s"),
    TWO(2, "2s"),
    FIVE(5, "5s"),
    TEN(10, "10s")
}

enum class TranslatorLanguage(val code: String, val label: String) {
    SPANISH("es", "Español"),
    ENGLISH("en", "Inglés"),
    FRENCH("fr", "Francés"),
    PORTUGUESE("pt", "Portugués"),
    ITALIAN("it", "Italiano"),
    GERMAN("de", "Alemán"),
    JAPANESE("ja", "Japonés")
}

data class PhotoSizeOption(
    val id: String,
    val label: String,
    val aspectLabel: String,
    val ratioWidth: Int,
    val ratioHeight: Int,
    val targetWidth: Int,
    val targetHeight: Int
) {
    val size: Size get() = Size(targetWidth, targetHeight)

    companion object {
        val defaults: List<PhotoSizeOption> = listOf(
            PhotoSizeOption("4_3_max", "4:3 Máx", "4:3", 4, 3, 4096, 3072),
            PhotoSizeOption("16_9_hd", "16:9 Alta", "16:9", 16, 9, 3840, 2160),
            PhotoSizeOption("4_3_8mp", "4:3 8MP", "4:3", 4, 3, 3264, 2448),
            PhotoSizeOption("16_9_fhd", "16:9 FHD", "16:9", 16, 9, 1920, 1080),
            PhotoSizeOption("1_1_sq", "1:1 Cuadrado", "1:1", 1, 1, 2448, 2448),
            PhotoSizeOption("4_3_5mp", "4:3 5MP", "4:3", 4, 3, 2592, 1944)
        )
    }
}

data class ManualSettings(
    val isManualExposure: Boolean = false,
    val isoAuto: Boolean = true,
    val iso: Int = 100,
    val shutterAuto: Boolean = true,
    val shutterNs: Long = 8_333_333L, // 1/120s
    val focusAuto: Boolean = true,
    val focusDiopters: Float = 0f,    // 0 = infinity, max = macro
    val wbPreset: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val wbKelvin: Int = 5500,
    val wbTint: Float = 0f,           // -50 (green) .. +50 (magenta)
    val evCompensation: Int = 0,      // index step
    val aeAfLocked: Boolean = false,
    val focusPeaking: Boolean = false
)

data class DeviceCapabilities(
    val hardwareLevelLabel: String = "Detectando...",
    val supportsManualSensor: Boolean = false,
    val supportsRawDng: Boolean = false,
    val supportsManualFocus: Boolean = false,
    val supportsManualWb: Boolean = false,
    val minIso: Int = 50,
    val maxIso: Int = 3200,
    val minExposureNs: Long = 100_000L,     // 1/10000s
    val maxExposureNs: Long = 1_000_000_000L, // 1s
    val minFocusDistance: Float = 10.0f,    // diopters
    val evMinIndex: Int = -6,
    val evMaxIndex: Int = 6,
    val evStep: Float = 0.5f,
    val hasFlash: Boolean = true,
    val maxZoomRatio: Float = 4.0f,
    val supportedPhotoSizes: List<PhotoSizeOption> = PhotoSizeOption.defaults
)

data class HistogramData(
    val luma: FloatArray = FloatArray(64),
    val red: FloatArray = FloatArray(64),
    val green: FloatArray = FloatArray(64),
    val blue: FloatArray = FloatArray(64),
    val clippedHighlightsPercent: Float = 0f,
    val clippedShadowsPercent: Float = 0f
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HistogramData) return false
        return luma.contentEquals(other.luma) &&
            clippedHighlightsPercent == other.clippedHighlightsPercent &&
            clippedShadowsPercent == other.clippedShadowsPercent
    }

    override fun hashCode(): Int = luma.contentHashCode()
}

data class CameraSettings(
    val mirrorSelfie: Boolean = true,
    val gridOption: GridOption = GridOption.THIRDS,
    val shutterSoundEnabled: Boolean = true,
    val storageLocation: StorageLocation = StorageLocation.INTERNAL,
    val sdCardTreeUri: String? = null,
    val showHistogram: Boolean = true,
    val showHorizonLevel: Boolean = true,
    val rawAutoDevelop: Boolean = true,
    val jpegQuality: Int = 95,
    val dateWatermark: Boolean = false,
    val customColorConfig: CustomColorConfig = CustomColorConfig()
)

data class StorageInfo(
    val internalFreeMb: Long = 0L,
    val internalTotalMb: Long = 0L,
    val sdAvailable: Boolean = false,
    val sdFreeMb: Long = 0L,
    val sdTotalMb: Long = 0L,
    val sdLabel: String = "No detectada",
    val hasSafFolder: Boolean = false
)

data class QrScanResult(
    val rawText: String,
    val formatName: String,
    val isUrl: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TranslationResult(
    val detectedText: String,
    val translatedText: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val isDemoPlaceholder: Boolean = true
)

data class CapturedMedia(
    val id: String,
    val uri: Uri,
    val secondaryRawUri: Uri? = null,
    val displayName: String,
    val isVideo: Boolean,
    val timestampMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val modeLabel: String = "FOTO",
    val colorProfileLabel: String = "Natural",
    val rawBadge: String? = null,
    val isoLabel: String? = null,
    val shutterLabel: String? = null,
    val wbLabel: String? = null,
    val storageLabel: String = "Interna",
    val processingNote: String? = null
)

enum class ManualTab(val label: String) {
    ISO("ISO"),
    SHUTTER("VEL"),
    FOCUS("ENF"),
    WB("WB"),
    EV("EV"),
    COLOR("COLOR")
}

data class CameraUiState(
    val mode: CameraMode = CameraMode.PHOTO,
    val isFrontCamera: Boolean = false,
    val flashMode: FlashModeOption = FlashModeOption.AUTO,
    val timerOption: TimerOption = TimerOption.OFF,
    val hdrPlusEnabled: Boolean = true,
    val rawFormat: RawFormatOption = RawFormatOption.JPG,
    val selectedSizeIndex: Int = 0,
    val colorProfile: ColorProfile = ColorProfile.NATURAL,
    val portraitBlurStrength: Float = 0.55f, // 0.1 .. 1.0 (f/8 .. f/1.4)
    val zoomRatio: Float = 1.0f,
    val manual: ManualSettings = ManualSettings(),
    val activeManualTab: ManualTab? = null,
    val showRgbHistogram: Boolean = false,
    val histogram: HistogramData = HistogramData(),
    val horizonRollDegrees: Float = 0f,
    val isCapturing: Boolean = false,
    val captureProgressLabel: String? = null,
    val captureProgressFraction: Float = 0f,
    val countdownSecondsLeft: Int = 0,
    val isRecordingVideo: Boolean = false,
    val videoDurationSeconds: Long = 0L,
    // Timelapse
    val isTimelapseActive: Boolean = false,
    val timelapseInterval: TimelapseInterval = TimelapseInterval.TWO,
    val timelapseFramesCaptured: Int = 0,
    val timelapseElapsedSeconds: Long = 0L,
    // Panorama
    val isPanoramaActive: Boolean = false,
    val panoramaFramesCaptured: Int = 0,
    val panoramaTargetFrames: Int = 5,
    val panoramaProgressAngle: Float = 0f,
    // QR
    val qrResult: QrScanResult? = null,
    // Translator
    val translatorTargetLanguage: TranslatorLanguage = TranslatorLanguage.SPANISH,
    val translatorInputText: String = "",
    val translatorLoading: Boolean = false,
    val translatorResult: TranslationResult? = null,
    // Focus reticle
    val focusPointX: Float? = null,
    val focusPointY: Float? = null,
    val focusReticleVisible: Boolean = false,
    // Screen flash
    val shutterFlashPulse: Boolean = false,
    // Capabilities & Storage & Settings
    val capabilities: DeviceCapabilities = DeviceCapabilities(),
    val settings: CameraSettings = CameraSettings(),
    val storageInfo: StorageInfo = StorageInfo(),
    val capturedItems: List<CapturedMedia> = emptyList(),
    val showSettingsSheet: Boolean = false,
    val showGalleryScreen: Boolean = false,
    val showCustomColorSheet: Boolean = false,
    val showResolutionSheet: Boolean = false,
    val toastMessage: String? = null
) {
    val selectedPhotoSize: PhotoSizeOption
        get() = capabilities.supportedPhotoSizes.getOrElse(selectedSizeIndex) {
            PhotoSizeOption.defaults.first()
        }

    val portraitFStopLabel: String
        get() {
            val fStop = 8.0f - (portraitBlurStrength * 6.6f)
            return String.format(java.util.Locale.US, "f/%.1f", fStop.coerceIn(1.4f, 8.0f))
        }
}

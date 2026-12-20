package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.camera.CameraController
import com.example.camera.ImageProcessingEngine
import com.example.camera.RawDngCaptureHelper
import com.example.data.GalleryRepository
import com.example.data.PlaceholderTranslatorRepository
import com.example.data.SettingsRepository
import com.example.data.StorageManager
import com.example.data.TranslatorRepository
import com.example.model.CameraMode
import com.example.model.CameraUiState
import com.example.model.CapturedMedia
import com.example.model.ColorProfile
import com.example.model.CustomColorConfig
import com.example.model.FlashModeOption
import com.example.model.GridOption
import com.example.model.ManualTab
import com.example.model.RawFormatOption
import com.example.model.StorageLocation
import com.example.model.TimelapseInterval
import com.example.model.TimerOption
import com.example.model.TranslatorLanguage
import com.example.model.WhiteBalancePreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "CameraViewModel"
    }

    private val settingsRepo = SettingsRepository(application)
    val storageManager = StorageManager(application)
    private val galleryRepo = GalleryRepository(application)
    private val rawHelper = RawDngCaptureHelper(application)
    private val translatorRepo: TranslatorRepository = PlaceholderTranslatorRepository()
    val cameraController = CameraController(application, storageManager)

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var videoTickerJob: Job? = null
    private var timelapseJob: Job? = null
    private var toastClearJob: Job? = null
    private val panoramaFrames = mutableListOf<Bitmap>()

    val isCloudTranslatorConnected: Boolean
        get() = translatorRepo.isCloudAiConnected

    init {
        wireCameraCallbacks()
        observeSettings()
        refreshStorageInfo()
        refreshGallery()
        cameraController.startSensors()
    }

    private fun wireCameraCallbacks() {
        cameraController.onHistogramUpdated = { hist ->
            _uiState.update { it.copy(histogram = hist) }
        }
        cameraController.onQrDetected = { qr ->
            if (_uiState.value.mode == CameraMode.QR) {
                val prev = _uiState.value.qrResult
                if (prev == null || prev.rawText != qr.rawText) {
                    _uiState.update { it.copy(qrResult = qr) }
                }
            }
        }
        cameraController.onHorizonUpdated = { roll ->
            _uiState.update { it.copy(horizonRollDegrees = roll) }
        }
        cameraController.onCapabilitiesUpdated = { caps ->
            _uiState.update { state ->
                val clampedIso = state.manual.iso.coerceIn(caps.minIso, caps.maxIso)
                val clampedShutter = state.manual.shutterNs.coerceIn(caps.minExposureNs, caps.maxExposureNs)
                val safeSizeIdx = state.selectedSizeIndex.coerceIn(0, (caps.supportedPhotoSizes.size - 1).coerceAtLeast(0))
                state.copy(
                    capabilities = caps,
                    selectedSizeIndex = safeSizeIdx,
                    manual = state.manual.copy(iso = clampedIso, shutterNs = clampedShutter)
                )
            }
        }
        cameraController.onVideoSaved = { uri, storageLabel, sizeBytes ->
            val media = CapturedMedia(
                id = UUID.randomUUID().toString(),
                uri = uri,
                displayName = "VID_${System.currentTimeMillis()}.mp4",
                isVideo = true,
                timestampMs = System.currentTimeMillis(),
                sizeBytes = sizeBytes,
                modeLabel = "VÍDEO",
                rawBadge = "MP4",
                storageLabel = storageLabel
            )
            _uiState.update {
                it.copy(
                    isRecordingVideo = false,
                    videoDurationSeconds = 0L,
                    capturedItems = listOf(media) + it.capturedItems
                )
            }
            showToast("Vídeo guardado en $storageLabel")
            refreshStorageInfo()
        }
        cameraController.onVideoError = { msg ->
            _uiState.update { it.copy(isRecordingVideo = false, videoDurationSeconds = 0L) }
            showToast(msg)
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                _uiState.update { it.copy(settings = s) }
                cameraController.setAnalysisFlags(
                    qrEnabled = _uiState.value.mode == CameraMode.QR,
                    histogramEnabled = s.showHistogram || _uiState.value.mode == CameraMode.PRO
                )
                refreshStorageInfo(s.sdCardTreeUri)
            }
        }
    }

    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        val state = _uiState.value
        val aspect = if (state.selectedPhotoSize.aspectLabel == "16:9") {
            androidx.camera.core.AspectRatio.RATIO_16_9
        } else {
            androidx.camera.core.AspectRatio.RATIO_4_3
        }
        cameraController.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            isFrontCamera = state.isFrontCamera,
            flashMode = state.flashMode,
            preferredAspectRatio = aspect,
            onError = { showToast(it) }
        )
    }

    fun refreshStorageInfo(treeUri: String? = _uiState.value.settings.sdCardTreeUri) {
        val info = storageManager.inspectStorage(treeUri)
        _uiState.update { it.copy(storageInfo = info) }
    }

    fun refreshGallery() {
        viewModelScope.launch {
            val loaded = galleryRepo.loadOpticaProMedia()
            _uiState.update { state ->
                // Preserve any freshly captured in-memory items not yet indexed
                val existingIds = loaded.map { it.uri.toString() }.toSet()
                val unsynced = state.capturedItems.filter { it.uri.toString() !in existingIds }
                state.copy(capturedItems = (unsynced + loaded).take(80))
            }
        }
    }

    fun selectMode(mode: CameraMode) {
        if (_uiState.value.isRecordingVideo) {
            showToast("Detén el vídeo antes de cambiar de modo")
            return
        }
        if (_uiState.value.isTimelapseActive) stopTimelapse()
        if (_uiState.value.isPanoramaActive && mode != CameraMode.PANORAMA) cancelPanorama()

        val autoManualTab = if (mode == CameraMode.PRO) ManualTab.ISO else null
        _uiState.update {
            it.copy(
                mode = mode,
                activeManualTab = autoManualTab,
                qrResult = if (mode != CameraMode.QR) null else it.qrResult,
                manual = if (mode == CameraMode.PRO) it.manual.copy(isManualExposure = true) else it.manual.copy(isManualExposure = false)
            )
        }
        cameraController.setAnalysisFlags(
            qrEnabled = mode == CameraMode.QR,
            histogramEnabled = _uiState.value.settings.showHistogram || mode == CameraMode.PRO
        )
        if (mode == CameraMode.PRO) {
            cameraController.applyManualSettings(_uiState.value.manual, _uiState.value.capabilities)
        } else {
            cameraController.applyManualSettings(
                _uiState.value.manual.copy(isManualExposure = false),
                _uiState.value.capabilities
            )
        }
    }

    fun switchCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        if (_uiState.value.isRecordingVideo) return
        val nextFront = !_uiState.value.isFrontCamera
        _uiState.update {
            it.copy(
                isFrontCamera = nextFront,
                zoomRatio = 1.0f,
                manual = it.manual.copy(aeAfLocked = false)
            )
        }
        bindCamera(lifecycleOwner, previewView)
    }

    fun cycleFlash() {
        val all = FlashModeOption.entries
        val next = all[(all.indexOf(_uiState.value.flashMode) + 1) % all.size]
        _uiState.update { it.copy(flashMode = next) }
        cameraController.applyFlashMode(next)
        showToast("Flash: ${next.label}")
    }

    fun cycleTimer() {
        val all = TimerOption.entries
        val next = all[(all.indexOf(_uiState.value.timerOption) + 1) % all.size]
        _uiState.update { it.copy(timerOption = next) }
        showToast("Temporizador: ${next.label}")
    }

    fun toggleHdrPlus() {
        val next = !_uiState.value.hdrPlusEnabled
        _uiState.update { it.copy(hdrPlusEnabled = next) }
        showToast(if (next) "HDR+ activado" else "HDR+ desactivado")
    }

    fun cycleRawFormat() {
        val all = RawFormatOption.entries
        val next = all[(all.indexOf(_uiState.value.rawFormat) + 1) % all.size]
        _uiState.update { it.copy(rawFormat = next) }
        val hwNote = if (next != RawFormatOption.JPG && !_uiState.value.capabilities.supportsRawDng) {
            " (máster sin pérdida en este sensor)"
        } else ""
        showToast("Formato: ${next.label}$hwNote")
    }

    fun selectPhotoSize(index: Int, lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        _uiState.update { it.copy(selectedSizeIndex = index, showResolutionSheet = false) }
        bindCamera(lifecycleOwner, previewView)
        showToast("Tamaño: ${_uiState.value.selectedPhotoSize.label}")
    }

    fun selectColorProfile(profile: ColorProfile) {
        _uiState.update { it.copy(colorProfile = profile) }
        if (profile == ColorProfile.CUSTOM) {
            _uiState.update { it.copy(showCustomColorSheet = true) }
        }
    }

    fun updateCustomColorConfig(config: CustomColorConfig) {
        _uiState.update { it.copy(settings = it.settings.copy(customColorConfig = config)) }
        viewModelScope.launch { settingsRepo.setCustomColorConfig(config) }
    }

    fun setPortraitBlur(strength: Float) {
        _uiState.update { it.copy(portraitBlurStrength = strength.coerceIn(0.1f, 1.0f)) }
    }

    fun setZoomRatio(ratio: Float) {
        val maxZ = _uiState.value.capabilities.maxZoomRatio
        val clamped = ratio.coerceIn(1f, maxZ)
        _uiState.update { it.copy(zoomRatio = clamped) }
        cameraController.setZoomRatio(clamped)
    }

    fun setActiveManualTab(tab: ManualTab?) {
        _uiState.update { it.copy(activeManualTab = if (it.activeManualTab == tab) null else tab) }
    }

    fun toggleHistogramMode() {
        _uiState.update { it.copy(showRgbHistogram = !it.showRgbHistogram) }
    }

    fun setIsoAuto() {
        val updated = _uiState.value.manual.copy(isoAuto = true)
        _uiState.update { it.copy(manual = updated) }
        cameraController.applyManualSettings(updated, _uiState.value.capabilities)
    }

    fun setIso(iso: Int) {
        val caps = _uiState.value.capabilities
        val updated = _uiState.value.manual.copy(
            isManualExposure = true,
            isoAuto = false,
            iso = iso.coerceIn(caps.minIso, caps.maxIso)
        )
        _uiState.update { it.copy(manual = updated) }
        cameraController.applyManualSettings(updated, caps)
    }

    fun setShutterAuto() {
        val updated = _uiState.value.manual.copy(shutterAuto = true)
        _uiState.update { it.copy(manual = updated) }
        cameraController.applyManualSettings(updated, _uiState.value.capabilities)
    }

    fun setShutterNs(ns: Long) {
        val caps = _uiState.value.capabilities
        val updated = _uiState.value.manual.copy(
            isManualExposure = true,
            shutterAuto = false,
            shutterNs = ns.coerceIn(caps.minExposureNs, caps.maxExposureNs)
        )
        _uiState.update { it.copy(manual = updated) }
        cameraController.applyManualSettings(updated, caps)
    }

    fun setFocusAuto() {
        val updated = _uiState.value.manual.copy(focusAuto = true, aeAfLocked = false)
        _uiState.update { it.copy(manual = updated) }
        cameraController.clearFocusLock()
        cameraController.applyManualSettings(updated, _uiState.value.capabilities)
    }

    fun setManualFocus(diopters: Float) {
        val caps = _uiState.value.capabilities
        val updated = _uiState.value.manual.copy(
            focusAuto = false,
            focusDiopters = diopters.coerceIn(0f, caps.minFocusDistance)
        )
        _uiState.update { it.copy(manual = updated) }
        cameraController.applyManualSettings(updated, caps)
    }

    fun toggleFocusPeaking() {
        _uiState.update { it.copy(manual = it.manual.copy(focusPeaking = !it.manual.focusPeaking)) }
    }

    fun selectWhiteBalancePreset(preset: WhiteBalancePreset) {
        val updated = _uiState.value.manual.copy(
            wbPreset = preset,
            wbKelvin = preset.kelvin,
            wbTint = preset.tint
        )
        _uiState.update { it.copy(manual = updated) }
        cameraController.applyManualSettings(updated, _uiState.value.capabilities)
    }

    fun setWbKelvin(kelvin: Int) {
        val updated = _uiState.value.manual.copy(
            wbPreset = WhiteBalancePreset.SUNLIGHT, // non-auto marker for fine control
            wbKelvin = kelvin.coerceIn(2500, 8500)
        )
        _uiState.update { it.copy(manual = updated) }
        cameraController.applyManualSettings(updated, _uiState.value.capabilities)
    }

    fun setWbTint(tint: Float) {
        val updated = _uiState.value.manual.copy(
            wbPreset = WhiteBalancePreset.SUNLIGHT,
            wbTint = tint.coerceIn(-50f, 50f)
        )
        _uiState.update { it.copy(manual = updated) }
        cameraController.applyManualSettings(updated, _uiState.value.capabilities)
    }

    fun setEvCompensation(index: Int) {
        val caps = _uiState.value.capabilities
        val clamped = index.coerceIn(caps.evMinIndex, caps.evMaxIndex)
        val updated = _uiState.value.manual.copy(evCompensation = clamped)
        _uiState.update { it.copy(manual = updated) }
        cameraController.setExposureCompensation(clamped)
    }

    fun handleTapToFocus(x: Float, y: Float) {
        val locked = _uiState.value.manual.aeAfLocked
        cameraController.focusAtPoint(x, y, lockAeAf = locked)
        _uiState.update {
            it.copy(focusPointX = x, focusPointY = y, focusReticleVisible = true)
        }
        viewModelScope.launch {
            delay(if (locked) 2800L else 1800L)
            if (!_uiState.value.manual.aeAfLocked) {
                _uiState.update { it.copy(focusReticleVisible = false) }
            }
        }
    }

    fun toggleAeAfLock() {
        val next = !_uiState.value.manual.aeAfLocked
        val updated = _uiState.value.manual.copy(aeAfLocked = next)
        _uiState.update { it.copy(manual = updated, focusReticleVisible = next) }
        cameraController.applyManualSettings(updated, _uiState.value.capabilities)
        if (!next) {
            cameraController.clearFocusLock()
        }
        showToast(if (next) "Enfoque y exposición bloqueados (AE/AF-L)" else "AE/AF desbloqueado")
    }

    // ---- SEPARATE PHOTO SHUTTER ----
    fun onPhotoShutterPressed() {
        val state = _uiState.value
        if (state.isCapturing || state.countdownSecondsLeft > 0) return

        when (state.mode) {
            CameraMode.TIMELAPSE -> {
                if (state.isTimelapseActive) stopTimelapse() else startTimelapse()
                return
            }
            CameraMode.PANORAMA -> {
                capturePanoramaFrame()
                return
            }
            CameraMode.TRANSLATOR -> {
                captureAndTranslateFrame()
                return
            }
            CameraMode.QR -> {
                showToast("Apunta al código QR dentro del recuadro")
                return
            }
            else -> Unit
        }

        val delaySec = state.timerOption.seconds
        if (delaySec > 0) {
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                for (sec in delaySec downTo 1) {
                    _uiState.update { it.copy(countdownSecondsLeft = sec) }
                    delay(1000L)
                }
                _uiState.update { it.copy(countdownSecondsLeft = 0) }
                executePhotoCapture()
            }
        } else {
            executePhotoCapture()
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        _uiState.update { it.copy(countdownSecondsLeft = 0) }
    }

    private fun executePhotoCapture() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCapturing = true,
                    captureProgressLabel = when (state.mode) {
                        CameraMode.NIGHT -> "Capturando fusión nocturna..."
                        CameraMode.PORTRAIT -> "Procesando retrato bokeh..."
                        else -> if (state.hdrPlusEnabled) "Capturando HDR+..." else "Capturando..."
                    },
                    captureProgressFraction = 0.1f
                )
            }
            triggerFlashPulse()

            try {
                val playSound = state.settings.shutterSoundEnabled
                val mirror = state.isFrontCamera && state.settings.mirrorSelfie
                val applyWbMatrix = state.manual.wbPreset != WhiteBalancePreset.AUTO &&
                    !state.capabilities.supportsManualWb

                val (rawFrame, rotation, prefix, processingNote) = when {
                    state.mode == CameraMode.NIGHT -> {
                        val (frames, rot) = cameraController.captureBracketFrames(
                            evOffsets = listOf(-1, 0, 1, 2),
                            playSound = playSound
                        ) { done, total ->
                            _uiState.update {
                                it.copy(
                                    captureProgressLabel = "Exposición $done/$total...",
                                    captureProgressFraction = 0.1f + 0.5f * (done.toFloat() / total)
                                )
                            }
                        }
                        _uiState.update {
                            it.copy(captureProgressLabel = "Fusionando exposiciones...", captureProgressFraction = 0.72f)
                        }
                        val fused = ImageProcessingEngine.fuseNightFrames(frames)
                        frames.forEach { it.recycle() }
                        QuadResult(fused, rot, "NIGHT", "Fusión 4 exposiciones")
                    }
                    state.mode == CameraMode.PORTRAIT -> {
                        val (bmp, rot) = cameraController.captureBitmapFrame(playSound)
                        val upright = rotateBitmapIfNeeded(bmp, rot)
                        _uiState.update {
                            it.copy(captureProgressLabel = "Aplicando bokeh ${state.portraitFStopLabel}...", captureProgressFraction = 0.65f)
                        }
                        val portrait = ImageProcessingEngine.applyPortraitBokeh(upright, state.portraitBlurStrength)
                        if (upright !== portrait) upright.recycle()
                        QuadResult(portrait, 0, "PORT", "Bokeh ${state.portraitFStopLabel}")
                    }
                    state.hdrPlusEnabled && state.mode != CameraMode.PRO -> {
                        val (frames, rot) = cameraController.captureBracketFrames(
                            evOffsets = listOf(-2, 0, 2),
                            playSound = playSound
                        ) { done, total ->
                            _uiState.update {
                                it.copy(
                                    captureProgressLabel = "HDR+ toma $done/$total...",
                                    captureProgressFraction = 0.1f + 0.5f * (done.toFloat() / total)
                                )
                            }
                        }
                        _uiState.update {
                            it.copy(captureProgressLabel = "Fusionando rango dinámico...", captureProgressFraction = 0.75f)
                        }
                        val fused = ImageProcessingEngine.fuseHdrPlusFrames(frames)
                        frames.forEach { it.recycle() }
                        QuadResult(fused, rot, "HDR", "HDR+ 3 exposiciones")
                    }
                    else -> {
                        val (bmp, rot) = cameraController.captureBitmapFrame(playSound)
                        QuadResult(bmp, rot, if (state.mode == CameraMode.PRO) "PRO" else "IMG", null)
                    }
                }

                // Auto-develop if RAW mode enabled and auto-develop toggle is on
                val preProcessed = if (state.rawFormat != RawFormatOption.JPG && state.settings.rawAutoDevelop) {
                    _uiState.update {
                        it.copy(captureProgressLabel = "Revelado automático RAW...", captureProgressFraction = 0.82f)
                    }
                    ImageProcessingEngine.autoDevelopRawPreview(rawFrame).also {
                        if (it !== rawFrame) rawFrame.recycle()
                    }
                } else {
                    rawFrame
                }

                val finalBitmap = ImageProcessingEngine.processFinalPhoto(
                    source = preProcessed,
                    rotationDegrees = rotation,
                    mirrorHorizontal = mirror,
                    targetSize = state.selectedPhotoSize,
                    colorProfile = state.colorProfile,
                    customColor = state.settings.customColorConfig,
                    wbKelvin = state.manual.wbKelvin,
                    wbTint = state.manual.wbTint,
                    applyWbMatrix = applyWbMatrix,
                    dateWatermark = state.settings.dateWatermark
                )
                if (preProcessed !== finalBitmap) preProcessed.recycle()

                // Save RAW/DNG if requested
                var rawSavedUri: Uri? = null
                var rawBadge: String? = when {
                    state.mode == CameraMode.NIGHT -> "NOCHE"
                    state.mode == CameraMode.PORTRAIT -> "RETRATO"
                    state.hdrPlusEnabled && state.mode != CameraMode.PRO -> "HDR+"
                    else -> null
                }
                var finalNote = processingNote

                if (state.rawFormat == RawFormatOption.RAW || state.rawFormat == RawFormatOption.RAW_PLUS_JPG) {
                    _uiState.update {
                        it.copy(captureProgressLabel = "Guardando RAW/DNG...", captureProgressFraction = 0.9f)
                    }
                    val dngResult = if (state.capabilities.supportsRawDng) {
                        rawHelper.captureRawDng(state.isFrontCamera, rotation)
                    } else null

                    if (dngResult != null) {
                        val savedRaw = storageManager.saveBinaryFile(
                            bytes = dngResult.dngBytes,
                            prefix = "RAW",
                            extension = "dng",
                            mimeType = "image/x-adobe-dng",
                            isRaw = true,
                            preferredStorage = state.settings.storageLocation,
                            safTreeUri = state.settings.sdCardTreeUri
                        )
                        rawSavedUri = savedRaw.uri
                        rawBadge = "DNG"
                        finalNote = if (state.settings.rawAutoDevelop) "DNG real + revelado JPG" else "RAW/DNG real"
                    } else {
                        // Graceful lossless master PNG when sensor doesn't advertise RAW_SENSOR
                        val masterBytes = rawHelper.encodeLosslessMasterPng(finalBitmap)
                        val savedMaster = storageManager.saveBinaryFile(
                            bytes = masterBytes,
                            prefix = "RAW_MASTER",
                            extension = "png",
                            mimeType = "image/png",
                            isRaw = true,
                            preferredStorage = state.settings.storageLocation,
                            safTreeUri = state.settings.sdCardTreeUri
                        )
                        rawSavedUri = savedMaster.uri
                        rawBadge = "RAW*"
                        finalNote = "Sensor sin DNG nativo: máster PNG sin pérdida guardado"
                    }
                }

                // Always save developed JPEG preview (for gallery/RAW+JPG or JPG)
                val savedJpg = storageManager.saveBitmapJpeg(
                    bitmap = finalBitmap,
                    quality = state.settings.jpegQuality,
                    prefix = prefix,
                    preferredStorage = state.settings.storageLocation,
                    safTreeUri = state.settings.sdCardTreeUri
                )

                val media = CapturedMedia(
                    id = UUID.randomUUID().toString(),
                    uri = savedJpg.uri,
                    secondaryRawUri = rawSavedUri,
                    displayName = savedJpg.displayName,
                    isVideo = false,
                    timestampMs = System.currentTimeMillis(),
                    width = finalBitmap.width,
                    height = finalBitmap.height,
                    sizeBytes = savedJpg.sizeBytes,
                    modeLabel = state.mode.shortLabel,
                    colorProfileLabel = state.colorProfile.label,
                    rawBadge = rawBadge,
                    isoLabel = if (!state.manual.isoAuto) "ISO ${state.manual.iso}" else "ISO Auto",
                    shutterLabel = if (!state.manual.shutterAuto) formatShutter(state.manual.shutterNs) else "Auto",
                    wbLabel = "${state.manual.wbKelvin}K",
                    storageLabel = savedJpg.storageLabel,
                    processingNote = finalNote
                )
                finalBitmap.recycle()

                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        captureProgressLabel = null,
                        captureProgressFraction = 0f,
                        capturedItems = listOf(media) + it.capturedItems
                    )
                }

                val fallbackMsg = if (savedJpg.usedFallbackInternal) " (SD no montada, guardada en interna)" else ""
                val msg = if (rawSavedUri != null && !state.capabilities.supportsRawDng) {
                    "Guardada + máster sin pérdida en ${savedJpg.storageLabel}$fallbackMsg"
                } else if (rawSavedUri != null) {
                    "Guardada DNG + JPG en ${savedJpg.storageLabel}$fallbackMsg"
                } else {
                    "Foto guardada en ${savedJpg.storageLabel}$fallbackMsg"
                }
                showToast(msg)
                refreshStorageInfo()
            } catch (e: Exception) {
                Log.e(TAG, "Photo capture failed", e)
                _uiState.update {
                    it.copy(isCapturing = false, captureProgressLabel = null, captureProgressFraction = 0f)
                }
                showToast("Error al capturar: ${e.localizedMessage ?: "intenta de nuevo"}")
            }
        }
    }

    // ---- SEPARATE VIDEO BUTTON ----
    fun onVideoButtonPressed(hasAudioPermission: Boolean) {
        val state = _uiState.value
        if (state.isRecordingVideo) {
            cameraController.stopVideoRecording()
            videoTickerJob?.cancel()
            _uiState.update { it.copy(isRecordingVideo = false, videoDurationSeconds = 0L) }
        } else {
            if (state.isCapturing) return
            val started = cameraController.startVideoRecording(
                hasAudioPermission = hasAudioPermission,
                playSound = state.settings.shutterSoundEnabled,
                preferredStorage = state.settings.storageLocation
            )
            if (started) {
                _uiState.update { it.copy(isRecordingVideo = true, videoDurationSeconds = 0L) }
                videoTickerJob?.cancel()
                videoTickerJob = viewModelScope.launch {
                    while (isActive) {
                        delay(1000L)
                        _uiState.update { it.copy(videoDurationSeconds = it.videoDurationSeconds + 1L) }
                    }
                }
            }
        }
    }

    // ---- TIMELAPSE ----
    fun setTimelapseInterval(interval: TimelapseInterval) {
        _uiState.update { it.copy(timelapseInterval = interval) }
    }

    private fun startTimelapse() {
        _uiState.update {
            it.copy(isTimelapseActive = true, timelapseFramesCaptured = 0, timelapseElapsedSeconds = 0L)
        }
        timelapseJob?.cancel()
        timelapseJob = viewModelScope.launch {
            val intervalMs = _uiState.value.timelapseInterval.seconds * 1000L
            val startTime = System.currentTimeMillis()
            while (isActive && _uiState.value.isTimelapseActive) {
                try {
                    val (bmp, rot) = cameraController.captureBitmapFrame(playSound = false)
                    val s = _uiState.value
                    val processed = ImageProcessingEngine.processFinalPhoto(
                        source = bmp,
                        rotationDegrees = rot,
                        mirrorHorizontal = s.isFrontCamera && s.settings.mirrorSelfie,
                        targetSize = s.selectedPhotoSize,
                        colorProfile = s.colorProfile,
                        customColor = s.settings.customColorConfig,
                        wbKelvin = s.manual.wbKelvin,
                        wbTint = s.manual.wbTint,
                        applyWbMatrix = false,
                        dateWatermark = s.settings.dateWatermark
                    )
                    bmp.recycle()
                    val saved = storageManager.saveBitmapJpeg(
                        bitmap = processed,
                        quality = 90,
                        prefix = "LAPSE",
                        preferredStorage = s.settings.storageLocation,
                        safTreeUri = s.settings.sdCardTreeUri
                    )
                    val media = CapturedMedia(
                        id = UUID.randomUUID().toString(),
                        uri = saved.uri,
                        displayName = saved.displayName,
                        isVideo = false,
                        timestampMs = System.currentTimeMillis(),
                        width = processed.width,
                        height = processed.height,
                        sizeBytes = saved.sizeBytes,
                        modeLabel = "LAPSE",
                        rawBadge = "TL",
                        storageLabel = saved.storageLabel
                    )
                    processed.recycle()
                    val elapsed = (System.currentTimeMillis() - startTime) / 1000L
                    _uiState.update {
                        it.copy(
                            timelapseFramesCaptured = it.timelapseFramesCaptured + 1,
                            timelapseElapsedSeconds = elapsed,
                            capturedItems = listOf(media) + it.capturedItems
                        )
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Timelapse frame error", e)
                }
                delay(intervalMs)
            }
        }
        showToast("Cámara rápida iniciada (${_uiState.value.timelapseInterval.label})")
    }

    fun stopTimelapse() {
        timelapseJob?.cancel()
        val count = _uiState.value.timelapseFramesCaptured
        _uiState.update { it.copy(isTimelapseActive = false) }
        showToast("Cámara rápida detenida ($count fotogramas guardados)")
    }

    // ---- PANORAMA ----
    private fun capturePanoramaFrame() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCapturing = true,
                    isPanoramaActive = true,
                    captureProgressLabel = "Toma panorámica ${panoramaFrames.size + 1}/${state.panoramaTargetFrames}..."
                )
            }
            triggerFlashPulse()
            try {
                val (bmp, rot) = cameraController.captureBitmapFrame(state.settings.shutterSoundEnabled)
                val upright = rotateBitmapIfNeeded(bmp, rot)
                panoramaFrames.add(upright)
                val count = panoramaFrames.size
                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        captureProgressLabel = null,
                        panoramaFramesCaptured = count,
                        panoramaProgressAngle = count.toFloat() / it.panoramaTargetFrames
                    )
                }
                if (count >= state.panoramaTargetFrames) {
                    finishPanorama()
                } else {
                    showToast("Toma $count/${state.panoramaTargetFrames} — gira suavemente a la derecha")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Panorama frame failed", e)
                _uiState.update { it.copy(isCapturing = false, captureProgressLabel = null) }
                showToast("Error en toma panorámica")
            }
        }
    }

    fun finishPanorama() {
        if (panoramaFrames.isEmpty()) return
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(isCapturing = true, captureProgressLabel = "Uniendo panorámica...", captureProgressFraction = 0.8f)
            }
            try {
                val snapshot = panoramaFrames.toList()
                val stitched = ImageProcessingEngine.stitchPanoramaFrames(snapshot)
                val saved = storageManager.saveBitmapJpeg(
                    bitmap = stitched,
                    quality = state.settings.jpegQuality,
                    prefix = "PANO",
                    preferredStorage = state.settings.storageLocation,
                    safTreeUri = state.settings.sdCardTreeUri
                )
                val media = CapturedMedia(
                    id = UUID.randomUUID().toString(),
                    uri = saved.uri,
                    displayName = saved.displayName,
                    isVideo = false,
                    timestampMs = System.currentTimeMillis(),
                    width = stitched.width,
                    height = stitched.height,
                    sizeBytes = saved.sizeBytes,
                    modeLabel = "PANO",
                    rawBadge = "${snapshot.size}F",
                    colorProfileLabel = state.colorProfile.label,
                    storageLabel = saved.storageLabel,
                    processingNote = "Panorámica de ${snapshot.size} tomas fusionadas"
                )
                stitched.recycle()
                panoramaFrames.forEach { it.recycle() }
                panoramaFrames.clear()
                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        isPanoramaActive = false,
                        panoramaFramesCaptured = 0,
                        panoramaProgressAngle = 0f,
                        captureProgressLabel = null,
                        captureProgressFraction = 0f,
                        capturedItems = listOf(media) + it.capturedItems
                    )
                }
                showToast("Panorámica guardada en ${saved.storageLabel}")
                refreshStorageInfo()
            } catch (e: Exception) {
                Log.e(TAG, "Panorama stitch error", e)
                _uiState.update { it.copy(isCapturing = false, captureProgressLabel = null) }
                showToast("No se pudo unir la panorámica")
            }
        }
    }

    fun cancelPanorama() {
        panoramaFrames.forEach { it.recycle() }
        panoramaFrames.clear()
        _uiState.update {
            it.copy(isPanoramaActive = false, panoramaFramesCaptured = 0, panoramaProgressAngle = 0f)
        }
    }

    // ---- QR ----
    fun dismissQrResult() {
        _uiState.update { it.copy(qrResult = null) }
    }

    // ---- TRANSLATOR (routed via TranslatorRepository) ----
    fun setTranslatorTargetLanguage(lang: TranslatorLanguage) {
        _uiState.update { it.copy(translatorTargetLanguage = lang) }
    }

    fun updateTranslatorInput(text: String) {
        _uiState.update { it.copy(translatorInputText = text) }
    }

    fun translateTypedText() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(translatorLoading = true) }
            val result = translatorRepo.translateText(state.translatorInputText, state.translatorTargetLanguage)
            _uiState.update { it.copy(translatorLoading = false, translatorResult = result) }
        }
    }

    fun captureAndTranslateFrame() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(translatorLoading = true) }
            try {
                val (bmp, rot) = cameraController.captureBitmapFrame(playSound = false)
                val upright = rotateBitmapIfNeeded(bmp, rot)
                val result = translatorRepo.translateImage(upright, state.translatorTargetLanguage)
                upright.recycle()
                _uiState.update { it.copy(translatorLoading = false, translatorResult = result) }
            } catch (e: Exception) {
                val fallback = translatorRepo.translateText(state.translatorInputText, state.translatorTargetLanguage)
                _uiState.update { it.copy(translatorLoading = false, translatorResult = fallback) }
            }
        }
    }

    fun clearTranslatorResult() {
        _uiState.update { it.copy(translatorResult = null) }
    }

    // ---- SETTINGS ----
    fun setMirrorSelfie(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setMirrorSelfie(enabled) }
    }

    fun setGridOption(option: GridOption) {
        viewModelScope.launch { settingsRepo.setGridOption(option) }
    }

    fun setShutterSound(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setShutterSound(enabled) }
    }

    fun setStorageLocation(location: StorageLocation) {
        viewModelScope.launch { settingsRepo.setStorageLocation(location) }
        refreshStorageInfo()
    }

    fun setSdCardTreeUri(uriString: String?) {
        viewModelScope.launch { settingsRepo.setSdCardTreeUri(uriString) }
        refreshStorageInfo(uriString)
        if (uriString != null) showToast("Carpeta SD vinculada")
    }

    fun setShowHistogram(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setShowHistogram(enabled) }
    }

    fun setShowHorizonLevel(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setShowHorizonLevel(enabled) }
    }

    fun setRawAutoDevelop(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setRawAutoDevelop(enabled) }
    }

    fun setJpegQuality(quality: Int) {
        viewModelScope.launch { settingsRepo.setJpegQuality(quality) }
    }

    fun setDateWatermark(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDateWatermark(enabled) }
    }

    // ---- SHEET TOGGLES ----
    fun setShowSettingsSheet(show: Boolean) {
        if (show) refreshStorageInfo()
        _uiState.update { it.copy(showSettingsSheet = show) }
    }

    fun setShowGalleryScreen(show: Boolean) {
        if (show) refreshGallery()
        _uiState.update { it.copy(showGalleryScreen = show) }
    }

    fun setShowCustomColorSheet(show: Boolean) {
        _uiState.update { it.copy(showCustomColorSheet = show) }
    }

    fun setShowResolutionSheet(show: Boolean) {
        _uiState.update { it.copy(showResolutionSheet = show) }
    }

    fun showToast(message: String) {
        toastClearJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastClearJob = viewModelScope.launch {
            delay(2600L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    private fun triggerFlashPulse() {
        viewModelScope.launch {
            _uiState.update { it.copy(shutterFlashPulse = true) }
            delay(110L)
            _uiState.update { it.copy(shutterFlashPulse = false) }
        }
    }

    private fun rotateBitmapIfNeeded(bmp: Bitmap, rotation: Int): Bitmap {
        if (rotation == 0) return bmp
        val m = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also { bmp.recycle() }
    }

    fun formatShutter(ns: Long): String {
        return if (ns >= 1_000_000_000L) {
            String.format(Locale.US, "%.1fs", ns / 1_000_000_000f)
        } else {
            val denom = (1_000_000_000.0 / ns.coerceAtLeast(1L)).toInt().coerceAtLeast(1)
            "1/$denom"
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        videoTickerJob?.cancel()
        timelapseJob?.cancel()
        panoramaFrames.forEach { it.recycle() }
        panoramaFrames.clear()
        cameraController.release()
    }

    private data class QuadResult(
        val bitmap: Bitmap,
        val rotation: Int,
        val prefix: String,
        val note: String?
    )
}

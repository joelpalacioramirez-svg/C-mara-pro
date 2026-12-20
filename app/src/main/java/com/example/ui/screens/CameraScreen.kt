package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.ColorProfileProcessor
import com.example.model.CameraMode
import com.example.model.ColorProfile
import com.example.model.TimelapseInterval
import com.example.model.WhiteBalancePreset
import com.example.ui.components.AeAfLockChip
import com.example.ui.components.BottomCaptureDeck
import com.example.ui.components.CustomColorProfileDialog
import com.example.ui.components.FocusReticleOverlay
import com.example.ui.components.FramingGridOverlay
import com.example.ui.components.HistogramWidget
import com.example.ui.components.HorizonLevelOverlay
import com.example.ui.components.ManualControlPanel
import com.example.ui.components.PanoramaGuideOverlay
import com.example.ui.components.PortraitAperturePill
import com.example.ui.components.QrResultCard
import com.example.ui.components.QrTargetingOverlay
import com.example.ui.components.TopControlBar
import com.example.ui.components.TranslatorPanel
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.ShutterAmber
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CameraViewModel
import java.util.Locale

@Composable
fun CameraScreen(
    viewModel: CameraViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    if (state.showGalleryScreen) {
        GalleryScreen(
            items = state.capturedItems,
            onBack = { viewModel.setShowGalleryScreen(false) }
        )
        return
    }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(hasCameraPermission) {
        if (hasCameraPermission) {
            viewModel.bindCamera(lifecycleOwner, previewView)
        }
    }

    // Live color filter tint for viewfinder preview
    val liveFilterTint = remember(
        state.colorProfile,
        state.settings.customColorConfig,
        state.manual.wbKelvin,
        state.manual.wbTint,
        state.manual.wbPreset
    ) {
        val applyWb = state.manual.wbPreset != WhiteBalancePreset.AUTO
        val matrix = ColorProfileProcessor.buildAndroidColorMatrix(
            profile = state.colorProfile,
            custom = state.settings.customColorConfig,
            wbKelvin = state.manual.wbKelvin,
            wbTint = state.manual.wbTint,
            applyWbOffset = applyWb
        )
        matrix.array
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        if (!hasCameraPermission) {
            PermissionGateContent(
                onRequestPermissions = {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                    )
                }
            )
        } else {
            // Live Camera Viewfinder
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(state.zoomRatio) {
                        detectTransformGestures { _, _, zoom, _ ->
                            if (zoom != 1f) {
                                viewModel.setZoomRatio(state.zoomRatio * zoom)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            viewModel.handleTapToFocus(offset.x, offset.y)
                        }
                    }
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize(),
                    update = { pv ->
                        // Apply subtle live preview tint via RenderEffect on API 31+ when available
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            val needsFilter = state.colorProfile != ColorProfile.NATURAL ||
                                state.manual.wbPreset != WhiteBalancePreset.AUTO
                            if (needsFilter) {
                                val cm = android.graphics.ColorMatrix(liveFilterTint)
                                pv.setRenderEffect(
                                    android.graphics.RenderEffect.createColorFilterEffect(
                                        android.graphics.ColorMatrixColorFilter(cm)
                                    )
                                )
                            } else {
                                pv.setRenderEffect(null)
                            }
                        }
                    }
                )

                // Soft visual tint scrim fallback for Android < 12 when previewing profiles (Monochrome/Sepia/Cine/etc.)
                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
                    val overlayColor = when (state.colorProfile) {
                        ColorProfile.VIVID -> Color(0x14FFAA00)
                        ColorProfile.CINEMA -> Color(0x22004D66)
                        ColorProfile.PORTRAIT -> Color(0x14FFD5B5)
                        ColorProfile.MONOCHROME -> Color(0x66121212)
                        ColorProfile.SEPIA -> Color(0x44704214)
                        ColorProfile.CUSTOM -> Color(0x18FFFFFF)
                        ColorProfile.NATURAL -> Color.Transparent
                    }
                    if (overlayColor != Color.Transparent) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(overlayColor)
                        )
                    }
                }

                // Framing Grid
                FramingGridOverlay(gridOption = state.settings.gridOption)

                // Electronic Horizon Level
                if (state.settings.showHorizonLevel && state.mode != CameraMode.QR && state.mode != CameraMode.TRANSLATOR) {
                    HorizonLevelOverlay(rollDegrees = state.horizonRollDegrees)
                }

                // Focus Peaking badge when active
                if (state.manual.focusPeaking && state.mode == CameraMode.PRO) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(2.dp, OpticalCyan.copy(alpha = 0.55f))
                    )
                }

                // QR Targeting overlay
                if (state.mode == CameraMode.QR) {
                    QrTargetingOverlay()
                }

                // Tap-to-focus reticle
                FocusReticleOverlay(
                    visible = state.focusReticleVisible,
                    x = state.focusPointX,
                    y = state.focusPointY,
                    locked = state.manual.aeAfLocked
                )

                // Shutter flash visual feedback
                AnimatedVisibility(
                    visible = state.shutterFlashPulse,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.55f))
                    )
                }
            }

            // TOP BAR + HUD
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .align(Alignment.TopCenter)
            ) {
                TopControlBar(
                    flashMode = state.flashMode,
                    timerOption = state.timerOption,
                    hdrPlusEnabled = state.hdrPlusEnabled,
                    rawFormat = state.rawFormat,
                    aspectLabel = state.selectedPhotoSize.aspectLabel,
                    isRecordingVideo = state.isRecordingVideo,
                    onFlashClick = viewModel::cycleFlash,
                    onTimerClick = viewModel::cycleTimer,
                    onHdrClick = viewModel::toggleHdrPlus,
                    onRawClick = viewModel::cycleRawFormat,
                    onResolutionClick = { viewModel.setShowResolutionSheet(true) },
                    onSettingsClick = { viewModel.setShowSettingsSheet(true) }
                )

                // Second telemetry row: Recording tally / Histogram / AE-AF Lock / Zoom badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    if (state.settings.showHistogram || state.mode == CameraMode.PRO) {
                        HistogramWidget(
                            data = state.histogram,
                            showRgb = state.showRgbHistogram,
                            onToggleRgb = viewModel::toggleHistogramMode
                        )
                    } else {
                        Spacer(Modifier.size(1.dp))
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Video Recording Timer Tally
                        if (state.isRecordingVideo) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(CinemaRed.copy(alpha = 0.88f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FiberManualRecord,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = formatDuration(state.videoDurationSeconds),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // AE/AF Lock Chip
                        AeAfLockChip(
                            locked = state.manual.aeAfLocked,
                            onClick = viewModel::toggleAeAfLock
                        )

                        // Quick Zoom pill
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(GlassScrim)
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(1.0f, 2.0f).forEach { z ->
                                val active = kotlin.math.abs(state.zoomRatio - z) < 0.25f
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) ShutterAmber.copy(alpha = 0.26f) else Color.Transparent)
                                        .clickable { viewModel.setZoomRatio(z) }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${z.toInt()}×",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) ShutterAmber else TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Active toast feedback banner
                AnimatedVisibility(visible = state.toastMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.toastMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = ShutterAmber,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(GlassScrim)
                                .border(1.dp, ShutterAmber.copy(alpha = 0.45f), CircleShape)
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // CENTER TIMER COUNTDOWN
            AnimatedVisibility(
                visible = state.countdownSecondsLeft > 0,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { viewModel.cancelTimer() }
                ) {
                    Text(
                        text = state.countdownSecondsLeft.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        color = ShutterAmber
                    )
                    Text(
                        text = "Toca para cancelar",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(GlassScrim)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            // CENTER CAPTURE / FUSION PROGRESS
            AnimatedVisibility(
                visible = state.isCapturing && state.captureProgressLabel != null,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(GlassScrim)
                        .border(1.dp, OpticalCyan.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    CircularProgressIndicator(
                        color = OpticalCyan,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = state.captureProgressLabel.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    if (state.captureProgressFraction > 0f) {
                        LinearProgressIndicator(
                            progress = { state.captureProgressFraction },
                            color = OpticalCyan,
                            trackColor = Color.White.copy(alpha = 0.15f),
                            modifier = Modifier.size(width = 160.dp, height = 4.dp)
                        )
                    }
                }
            }

            // BOTTOM STACK: Mode-specific overlays + Manual/Color strip + BottomCaptureDeck
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // QR Decoded Result Card
                if (state.mode == CameraMode.QR && state.qrResult != null) {
                    QrResultCard(
                        result = state.qrResult!!,
                        onDismiss = viewModel::dismissQrResult,
                        onCopied = { viewModel.showToast(it) }
                    )
                }

                // Translator Panel
                if (state.mode == CameraMode.TRANSLATOR) {
                    TranslatorPanel(
                        targetLanguage = state.translatorTargetLanguage,
                        inputText = state.translatorInputText,
                        isLoading = state.translatorLoading,
                        result = state.translatorResult,
                        isCloudConnected = viewModel.isCloudTranslatorConnected,
                        onLanguageSelected = viewModel::setTranslatorTargetLanguage,
                        onInputChange = viewModel::updateTranslatorInput,
                        onTranslateText = viewModel::translateTypedText,
                        onCaptureFrameTranslate = viewModel::captureAndTranslateFrame,
                        onClearResult = viewModel::clearTranslatorResult
                    )
                }

                // Panorama Guide Overlay
                if (state.mode == CameraMode.PANORAMA) {
                    PanoramaGuideOverlay(
                        capturedFrames = state.panoramaFramesCaptured,
                        targetFrames = state.panoramaTargetFrames,
                        onFinishClick = viewModel::finishPanorama,
                        onCancelClick = viewModel::cancelPanorama
                    )
                }

                // Portrait Bokeh Strength Bar
                if (state.mode == CameraMode.PORTRAIT) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(GlassScrim)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PortraitAperturePill(fStopLabel = state.portraitFStopLabel)
                        Slider(
                            value = state.portraitBlurStrength,
                            onValueChange = viewModel::setPortraitBlur,
                            valueRange = 0.1f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = ShutterAmber,
                                activeTrackColor = ShutterAmber
                            )
                        )
                    }
                }

                // Timelapse Controls
                if (state.mode == CameraMode.TIMELAPSE) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(GlassScrim)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Timelapse, contentDescription = null, tint = ShutterAmber, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (state.isTimelapseActive) {
                                    "GRABANDO: ${state.timelapseFramesCaptured} fotos (${formatDuration(state.timelapseElapsedSeconds)})"
                                } else {
                                    "Intervalo de cámara rápida"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.isTimelapseActive) ShutterAmber else TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!state.isTimelapseActive) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TimelapseInterval.entries.forEach { interval ->
                                    val selected = state.timelapseInterval == interval
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) ShutterAmber.copy(alpha = 0.25f) else SurfaceCard)
                                            .border(1.dp, if (selected) ShutterAmber else HairlineBorder, RoundedCornerShape(8.dp))
                                            .clickable { viewModel.setTimelapseInterval(interval) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = interval.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) ShutterAmber else TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Manual Pro controls or Quick Color Profile bar
                if (state.mode != CameraMode.QR && state.mode != CameraMode.TRANSLATOR) {
                    ManualControlPanel(
                        manual = state.manual,
                        capabilities = state.capabilities,
                        activeTab = state.activeManualTab,
                        colorProfile = state.colorProfile,
                        isProMode = state.mode == CameraMode.PRO,
                        formatShutter = viewModel::formatShutter,
                        onSelectTab = viewModel::setActiveManualTab,
                        onIsoAuto = viewModel::setIsoAuto,
                        onIsoSelected = viewModel::setIso,
                        onShutterAuto = viewModel::setShutterAuto,
                        onShutterSelected = viewModel::setShutterNs,
                        onFocusAuto = viewModel::setFocusAuto,
                        onFocusDiopters = viewModel::setManualFocus,
                        onToggleFocusPeaking = viewModel::toggleFocusPeaking,
                        onWbPreset = viewModel::selectWhiteBalancePreset,
                        onWbKelvin = viewModel::setWbKelvin,
                        onWbTint = viewModel::setWbTint,
                        onEvChange = viewModel::setEvCompensation,
                        onColorProfileSelected = viewModel::selectColorProfile
                    )
                }

                // Primary Capture Deck (Mode Carousel + Separate Photo & Video buttons)
                BottomCaptureDeck(
                    currentMode = state.mode,
                    latestMedia = state.capturedItems.firstOrNull(),
                    isRecordingVideo = state.isRecordingVideo,
                    isCapturing = state.isCapturing,
                    isTimelapseActive = state.isTimelapseActive,
                    isPanoramaActive = state.isPanoramaActive,
                    onModeSelected = viewModel::selectMode,
                    onPhotoShutterClick = viewModel::onPhotoShutterPressed,
                    onVideoButtonClick = { viewModel.onVideoButtonPressed(hasAudioPermission) },
                    onSwitchCameraClick = { viewModel.switchCamera(lifecycleOwner, previewView) },
                    onGalleryClick = { viewModel.setShowGalleryScreen(true) }
                )
            }
        }
    }

    // Resolution / Photo Size Dialog
    if (state.showResolutionSheet) {
        AlertDialog(
            onDismissRequest = { viewModel.setShowResolutionSheet(false) },
            containerColor = SurfaceElevated,
            title = {
                Text("Tamaño de foto", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.capabilities.supportedPhotoSizes.forEachIndexed { idx, opt ->
                        val selected = idx == state.selectedSizeIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) ShutterAmber.copy(alpha = 0.18f) else SurfaceCard)
                                .border(1.dp, if (selected) ShutterAmber else HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable { viewModel.selectPhotoSize(idx, lifecycleOwner, previewView) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(opt.label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                                Text(
                                    "${opt.targetWidth} × ${opt.targetHeight} px",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = ShutterAmber)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.setShowResolutionSheet(false) }) {
                    Text("Cerrar", color = ShutterAmber)
                }
            }
        )
    }

    // Custom Color Profile Editor
    if (state.showCustomColorSheet) {
        CustomColorProfileDialog(
            config = state.settings.customColorConfig,
            onConfigChange = viewModel::updateCustomColorConfig,
            onDismiss = { viewModel.setShowCustomColorSheet(false) }
        )
    }

    // Settings Modal Sheet
    if (state.showSettingsSheet) {
        SettingsSheet(
            settings = state.settings,
            storageInfo = state.storageInfo,
            capabilities = state.capabilities,
            onMirrorSelfieChange = viewModel::setMirrorSelfie,
            onGridChange = viewModel::setGridOption,
            onShutterSoundChange = viewModel::setShutterSound,
            onStorageLocationChange = viewModel::setStorageLocation,
            onSdTreeUriSelected = viewModel::setSdCardTreeUri,
            onShowHistogramChange = viewModel::setShowHistogram,
            onShowHorizonChange = viewModel::setShowHorizonLevel,
            onRawAutoDevelopChange = viewModel::setRawAutoDevelop,
            onJpegQualityChange = viewModel::setJpegQuality,
            onDateWatermarkChange = viewModel::setDateWatermark,
            onDismiss = { viewModel.setShowSettingsSheet(false) }
        )
    }
}

@Composable
private fun PermissionGateContent(
    onRequestPermissions: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(ShutterAmber.copy(alpha = 0.16f))
                .border(2.dp, ShutterAmber, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.CameraAlt,
                contentDescription = null,
                tint = ShutterAmber,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.permission_title),
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.permission_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onRequestPermissions,
            colors = ButtonDefaults.buttonColors(
                containerColor = ShutterAmber,
                contentColor = ObsidianBlack
            )
        ) {
            Text(
                text = stringResource(R.string.permission_grant),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val m = seconds / 60L
    val s = seconds % 60L
    return String.format(Locale.US, "%02d:%02d", m, s)
}

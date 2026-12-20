package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ColorProfile
import com.example.model.CustomColorConfig
import com.example.model.DeviceCapabilities
import com.example.model.ManualSettings
import com.example.model.ManualTab
import com.example.model.WhiteBalancePreset
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.ShutterAmber
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

private val ISO_STEPS = listOf(50, 100, 160, 200, 320, 400, 640, 800, 1250, 1600, 2400, 3200, 6400)
private val SHUTTER_STEPS_NS = listOf(
    250_000L,       // 1/4000
    500_000L,       // 1/2000
    1_000_000L,     // 1/1000
    2_000_000L,     // 1/500
    4_000_000L,     // 1/250
    8_333_333L,     // 1/120
    16_666_667L,    // 1/60
    33_333_333L,    // 1/30
    66_666_667L,    // 1/15
    125_000_000L,   // 1/8
    250_000_000L,   // 1/4
    500_000_000L,   // 1/2
    1_000_000_000L  // 1s
)

@Composable
fun ManualControlPanel(
    manual: ManualSettings,
    capabilities: DeviceCapabilities,
    activeTab: ManualTab?,
    colorProfile: ColorProfile,
    isProMode: Boolean,
    formatShutter: (Long) -> String,
    onSelectTab: (ManualTab) -> Unit,
    onIsoAuto: () -> Unit,
    onIsoSelected: (Int) -> Unit,
    onShutterAuto: () -> Unit,
    onShutterSelected: (Long) -> Unit,
    onFocusAuto: () -> Unit,
    onFocusDiopters: (Float) -> Unit,
    onToggleFocusPeaking: () -> Unit,
    onWbPreset: (WhiteBalancePreset) -> Unit,
    onWbKelvin: (Int) -> Unit,
    onWbTint: (Float) -> Unit,
    onEvChange: (Int) -> Unit,
    onColorProfileSelected: (ColorProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(GlassScrim)
            .padding(top = 6.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Active dial slider drawer
        AnimatedVisibility(visible = activeTab != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceElevated.copy(alpha = 0.92f))
                    .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                when (activeTab) {
                    ManualTab.ISO -> {
                        val validIsos = ISO_STEPS.filter { it in capabilities.minIso..capabilities.maxIso }
                            .ifEmpty { listOf(100, 200, 400, 800, 1600) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ISO ${if (manual.isoAuto) "AUTO" else manual.iso}",
                                style = MaterialTheme.typography.labelLarge,
                                color = ShutterAmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (capabilities.supportsManualSensor) "Sensor manual real" else "Control híbrido EV",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (capabilities.supportsManualSensor) OpticalCyan else TextSecondary
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                DialChip(
                                    label = "AUTO",
                                    selected = manual.isoAuto,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onIsoAuto()
                                    }
                                )
                            }
                            items(validIsos) { iso ->
                                DialChip(
                                    label = iso.toString(),
                                    selected = !manual.isoAuto && manual.iso == iso,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onIsoSelected(iso)
                                    }
                                )
                            }
                        }
                    }

                    ManualTab.SHUTTER -> {
                        val validShutters = SHUTTER_STEPS_NS.filter {
                            it in capabilities.minExposureNs..capabilities.maxExposureNs
                        }.ifEmpty { listOf(1_000_000L, 4_000_000L, 8_333_333L, 16_666_667L, 33_333_333L) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "VEL ${if (manual.shutterAuto) "AUTO" else formatShutter(manual.shutterNs)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = ShutterAmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (capabilities.supportsManualSensor) "Obturador real" else "Rango auto",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (capabilities.supportsManualSensor) OpticalCyan else TextSecondary
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                DialChip(
                                    label = "AUTO",
                                    selected = manual.shutterAuto,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onShutterAuto()
                                    }
                                )
                            }
                            items(validShutters) { ns ->
                                DialChip(
                                    label = formatShutter(ns),
                                    selected = !manual.shutterAuto && manual.shutterNs == ns,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onShutterSelected(ns)
                                    }
                                )
                            }
                        }
                    }

                    ManualTab.FOCUS -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val distLabel = when {
                                manual.focusAuto -> "AF AUTO"
                                manual.focusDiopters <= 0.1f -> "∞ Infinito"
                                else -> String.format(Locale.US, "%.2f m", 1f / manual.focusDiopters)
                            }
                            Text(
                                text = "ENFOQUE: $distLabel",
                                style = MaterialTheme.typography.labelLarge,
                                color = ShutterAmber,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DialChip(
                                    label = "AF",
                                    selected = manual.focusAuto,
                                    onClick = onFocusAuto
                                )
                                DialChip(
                                    label = "PEAK",
                                    selected = manual.focusPeaking,
                                    accent = OpticalCyan,
                                    onClick = onToggleFocusPeaking
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("∞", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Slider(
                                value = manual.focusDiopters,
                                onValueChange = onFocusDiopters,
                                valueRange = 0f..capabilities.minFocusDistance.coerceAtLeast(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = ShutterAmber,
                                    activeTrackColor = ShutterAmber
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            Text("MACRO", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }

                    ManualTab.WB -> {
                        Text(
                            text = "WB ${manual.wbKelvin}K  |  MATIZ ${if (manual.wbTint >= 0) "+" else ""}${manual.wbTint.toInt()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ShutterAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(WhiteBalancePreset.entries) { preset ->
                                DialChip(
                                    label = preset.label,
                                    selected = manual.wbPreset == preset,
                                    onClick = { onWbPreset(preset) }
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("2500K", style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                            Slider(
                                value = manual.wbKelvin.toFloat(),
                                onValueChange = { onWbKelvin(it.toInt()) },
                                valueRange = 2500f..8500f,
                                colors = SliderDefaults.colors(
                                    thumbColor = ShutterAmber,
                                    activeTrackColor = ShutterAmber
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            )
                            Text("8500K", style = MaterialTheme.typography.labelSmall, color = ShutterAmber)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("VERDE", style = MaterialTheme.typography.labelSmall, color = Color(0xFF4ADE80))
                            Slider(
                                value = manual.wbTint,
                                onValueChange = onWbTint,
                                valueRange = -50f..50f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFF472B6),
                                    activeTrackColor = Color(0xFFF472B6)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            )
                            Text("MAG", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF472B6))
                        }
                    }

                    ManualTab.EV -> {
                        val evValue = manual.evCompensation * capabilities.evStep
                        Text(
                            text = String.format(Locale.US, "EXPOSICIÓN: %+.1f EV", evValue),
                            style = MaterialTheme.typography.labelLarge,
                            color = ShutterAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = manual.evCompensation.toFloat(),
                            onValueChange = { onEvChange(it.toInt()) },
                            valueRange = capabilities.evMinIndex.toFloat()..capabilities.evMaxIndex.toFloat(),
                            steps = (capabilities.evMaxIndex - capabilities.evMinIndex - 1).coerceAtLeast(0),
                            colors = SliderDefaults.colors(
                                thumbColor = ShutterAmber,
                                activeTrackColor = ShutterAmber
                            )
                        )
                    }

                    ManualTab.COLOR -> {
                        Text(
                            text = "PERFIL DE COLOR: ${colorProfile.label.uppercase(Locale.US)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ShutterAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = 6.dp)
                        ) {
                            items(ColorProfile.entries) { profile ->
                                DialChip(
                                    label = profile.label,
                                    selected = colorProfile == profile,
                                    onClick = { onColorProfileSelected(profile) }
                                )
                            }
                        }
                    }

                    null -> Unit
                }
            }
        }

        // Compact readout strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isProMode) {
                ManualReadoutChip(
                    title = "ISO",
                    value = if (manual.isoAuto) "AUTO" else "${manual.iso}",
                    selected = activeTab == ManualTab.ISO,
                    onClick = { onSelectTab(ManualTab.ISO) },
                    modifier = Modifier.weight(1f)
                )
                ManualReadoutChip(
                    title = "VEL",
                    value = if (manual.shutterAuto) "AUTO" else formatShutter(manual.shutterNs),
                    selected = activeTab == ManualTab.SHUTTER,
                    onClick = { onSelectTab(ManualTab.SHUTTER) },
                    modifier = Modifier.weight(1f)
                )
                ManualReadoutChip(
                    title = "ENF",
                    value = if (manual.focusAuto) "AF" else "MF",
                    selected = activeTab == ManualTab.FOCUS,
                    onClick = { onSelectTab(ManualTab.FOCUS) },
                    modifier = Modifier.weight(1f)
                )
                ManualReadoutChip(
                    title = "WB",
                    value = if (manual.wbPreset == WhiteBalancePreset.AUTO) "AWB" else "${manual.wbKelvin / 100}K",
                    selected = activeTab == ManualTab.WB,
                    onClick = { onSelectTab(ManualTab.WB) },
                    modifier = Modifier.weight(1f)
                )
                ManualReadoutChip(
                    title = "EV",
                    value = String.format(Locale.US, "%+.1f", manual.evCompensation * capabilities.evStep),
                    selected = activeTab == ManualTab.EV,
                    onClick = { onSelectTab(ManualTab.EV) },
                    modifier = Modifier.weight(1f)
                )
                ManualReadoutChip(
                    title = "COL",
                    value = colorProfile.badge,
                    selected = activeTab == ManualTab.COLOR,
                    onClick = { onSelectTab(ManualTab.COLOR) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                // Quick color profile strip in non-Pro modes
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    items(ColorProfile.entries) { profile ->
                        DialChip(
                            label = profile.label,
                            selected = colorProfile == profile,
                            onClick = { onColorProfileSelected(profile) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualReadoutChip(
    title: String,
    value: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) ShutterAmber.copy(alpha = 0.2f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) ShutterAmber else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) ShutterAmber else TextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) ShutterAmber else TextPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DialChip(
    label: String,
    selected: Boolean,
    accent: Color = ShutterAmber,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else SurfaceCard)
            .border(
                1.dp,
                if (selected) accent else HairlineBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) accent else TextPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun CustomColorProfileDialog(
    config: CustomColorConfig,
    onConfigChange: (CustomColorConfig) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Text(
                text = "Perfil de color personalizado",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SliderParamRow("Contraste", config.contrast, 0.6f..1.6f) {
                    onConfigChange(config.copy(contrast = it))
                }
                SliderParamRow("Saturación", config.saturation, 0f..2f) {
                    onConfigChange(config.copy(saturation = it))
                }
                SliderParamRow("Calidez", config.warmth, -0.5f..0.5f) {
                    onConfigChange(config.copy(warmth = it))
                }
                SliderParamRow("Brillo", config.brightness, -0.3f..0.3f) {
                    onConfigChange(config.copy(brightness = it))
                }
                SliderParamRow("Viñeta", config.vignette, 0f..0.8f) {
                    onConfigChange(config.copy(vignette = it))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = ShutterAmber)
            }
        },
        dismissButton = {
            TextButton(onClick = { onConfigChange(CustomColorConfig()) }) {
                Text("Restablecer", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun SliderParamRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(
                String.format(Locale.US, "%.2f", value),
                style = MaterialTheme.typography.labelMedium,
                color = ShutterAmber
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ShutterAmber,
                activeTrackColor = ShutterAmber
            )
        )
    }
}

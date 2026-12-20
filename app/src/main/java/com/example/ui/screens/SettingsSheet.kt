package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RawOn
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CameraSettings
import com.example.model.DeviceCapabilities
import com.example.model.GridOption
import com.example.model.StorageInfo
import com.example.model.StorageLocation
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.ShutterAmber
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: CameraSettings,
    storageInfo: StorageInfo,
    capabilities: DeviceCapabilities,
    onMirrorSelfieChange: (Boolean) -> Unit,
    onGridChange: (GridOption) -> Unit,
    onShutterSoundChange: (Boolean) -> Unit,
    onStorageLocationChange: (StorageLocation) -> Unit,
    onSdTreeUriSelected: (String) -> Unit,
    onShowHistogramChange: (Boolean) -> Unit,
    onShowHorizonChange: (Boolean) -> Unit,
    onRawAutoDevelopChange: (Boolean) -> Unit,
    onJpegQualityChange: (Int) -> Unit,
    onDateWatermarkChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onSdTreeUriSelected(uri.toString())
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDark
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Configuración de ÓpticaPro",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )

            // Capture & Ergonomics
            SectionHeader("Captura")
            ToggleSettingRow(
                icon = Icons.Filled.FlipCameraAndroid,
                title = "Selfie invertida (Espejo)",
                subtitle = "Guarda las fotos frontales tal como se ven en el visor",
                checked = settings.mirrorSelfie,
                onCheckedChange = onMirrorSelfieChange
            )
            ToggleSettingRow(
                icon = Icons.Filled.VolumeUp,
                title = "Sonido de obturador",
                subtitle = "Reproduce clic acústico al tomar fotos o vídeos",
                checked = settings.shutterSoundEnabled,
                onCheckedChange = onShutterSoundChange
            )
            ToggleSettingRow(
                icon = Icons.Filled.RawOn,
                title = "Revelado automático RAW",
                subtitle = "Aplica balance y curva automática al JPG junto al DNG",
                checked = settings.rawAutoDevelop,
                onCheckedChange = onRawAutoDevelopChange
            )
            ToggleSettingRow(
                icon = Icons.Filled.CalendarToday,
                title = "Marca de fecha y hora",
                subtitle = "Estampa la fecha en la esquina inferior derecha",
                checked = settings.dateWatermark,
                onCheckedChange = onDateWatermarkChange
            )

            // Grid selector
            SectionHeader("Cuadrícula de encuadre")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.GridOn, contentDescription = null, tint = ShutterAmber, modifier = Modifier.size(18.dp))
                Text(settings.gridOption.label, style = MaterialTheme.typography.bodyMedium, color = ShutterAmber)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = GridOption.entries.chunked(3)
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { option ->
                            val selected = option == settings.gridOption
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) ShutterAmber.copy(alpha = 0.2f) else SurfaceCard)
                                    .border(
                                        1.dp,
                                        if (selected) ShutterAmber else HairlineBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onGridChange(option) }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = option.label.replace("Proporción ", ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) ShutterAmber else TextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // Viewfinder Tools
            SectionHeader("Ayudas en el visor")
            ToggleSettingRow(
                icon = Icons.Filled.BarChart,
                title = "Histograma en vivo",
                subtitle = "Muestra curva de luminancia o RGB en tiempo real",
                checked = settings.showHistogram,
                onCheckedChange = onShowHistogramChange
            )
            ToggleSettingRow(
                icon = Icons.Filled.Straighten,
                title = "Nivel electrónico",
                subtitle = "Línea de horizonte basada en acelerómetro",
                checked = settings.showHorizonLevel,
                onCheckedChange = onShowHorizonChange
            )

            // JPEG Quality
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Calidad JPEG", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                    Text(
                        "${settings.jpegQuality}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = ShutterAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = settings.jpegQuality.toFloat(),
                    onValueChange = { onJpegQualityChange(it.toInt()) },
                    valueRange = 75f..100f,
                    colors = SliderDefaults.colors(thumbColor = ShutterAmber, activeTrackColor = ShutterAmber)
                )
            }

            HorizontalDivider(color = HairlineBorder)

            // Storage Selection: Internal vs SD Card
            SectionHeader("Ubicación de guardado")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StorageCard(
                    icon = Icons.Filled.PhoneAndroid,
                    title = "Memoria interna",
                    detail = formatSpace(storageInfo.internalFreeMb, storageInfo.internalTotalMb),
                    selected = settings.storageLocation == StorageLocation.INTERNAL,
                    onClick = { onStorageLocationChange(StorageLocation.INTERNAL) },
                    modifier = Modifier.weight(1f)
                )
                StorageCard(
                    icon = Icons.Filled.SdStorage,
                    title = "Tarjeta SD",
                    detail = if (storageInfo.sdFreeMb > 0L) {
                        formatSpace(storageInfo.sdFreeMb, storageInfo.sdTotalMb)
                    } else {
                        storageInfo.sdLabel
                    },
                    selected = settings.storageLocation == StorageLocation.SD_CARD,
                    onClick = { onStorageLocationChange(StorageLocation.SD_CARD) },
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedButton(
                onClick = { safLauncher.launch(null) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Elegir carpeta en Tarjeta SD (SAF)")
            }

            HorizontalDivider(color = HairlineBorder)

            // Device Camera Hardware Report (great for Moto E14 users!)
            SectionHeader("Diagnóstico del sensor")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceCard)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CapabilityRow(Icons.Filled.Memory, "Nivel Camera2", capabilities.hardwareLevelLabel)
                CapabilityRow(
                    Icons.Filled.RawOn,
                    "RAW / DNG nativo",
                    if (capabilities.supportsRawDng) "Compatible" else "No expuesto (máster PNG)"
                )
                CapabilityRow(
                    Icons.Filled.CameraAlt,
                    "Control manual ISO/VEL",
                    if (capabilities.supportsManualSensor) "Real (${capabilities.minIso}–${capabilities.maxIso})" else "Híbrido EV"
                )
                CapabilityRow(
                    Icons.Filled.Straighten,
                    "Enfoque manual",
                    if (capabilities.supportsManualFocus) "Disponible" else "Fijo / Auto"
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(Locale.US),
        style = MaterialTheme.typography.labelMedium,
        color = OpticalCyan,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun ToggleSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceCard)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = ShutterAmber, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SurfaceDark,
                checkedTrackColor = ShutterAmber
            )
        )
    }
}

@Composable
private fun StorageCard(
    icon: ImageVector,
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) ShutterAmber.copy(alpha = 0.16f) else SurfaceCard)
            .border(1.5.dp, if (selected) ShutterAmber else HairlineBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (selected) ShutterAmber else TextSecondary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) ShutterAmber else TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun CapabilityRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun formatSpace(freeMb: Long, totalMb: Long): String {
    if (totalMb <= 0L) return "Disponible"
    val freeGb = freeMb / 1024f
    val totalGb = totalMb / 1024f
    return String.format(Locale.US, "%.1f GB libres de %.0f GB", freeGb, totalGb)
}

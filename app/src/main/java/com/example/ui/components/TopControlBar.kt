package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.HdrOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FlashModeOption
import com.example.model.RawFormatOption
import com.example.model.TimerOption
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.ShutterAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TopControlBar(
    flashMode: FlashModeOption,
    timerOption: TimerOption,
    hdrPlusEnabled: Boolean,
    rawFormat: RawFormatOption,
    aspectLabel: String,
    isRecordingVideo: Boolean,
    onFlashClick: () -> Unit,
    onTimerClick: () -> Unit,
    onHdrClick: () -> Unit,
    onRawClick: () -> Unit,
    onResolutionClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(GlassScrim, Color.Transparent)
                )
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Flash
        IconButton(
            onClick = onFlashClick,
            enabled = !isRecordingVideo,
            modifier = Modifier.testTag("flash_button")
        ) {
            val icon = when (flashMode) {
                FlashModeOption.OFF -> Icons.Filled.FlashOff
                FlashModeOption.AUTO -> Icons.Filled.FlashAuto
                FlashModeOption.ON -> Icons.Filled.FlashOn
                FlashModeOption.TORCH -> Icons.Filled.FlashlightOn
            }
            val tint = if (flashMode == FlashModeOption.ON || flashMode == FlashModeOption.TORCH) {
                ShutterAmber
            } else {
                TextPrimary
            }
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.cd_flash),
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }

        // Timer
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = !isRecordingVideo, onClick = onTimerClick)
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag("timer_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (timerOption == TimerOption.OFF) Icons.Filled.TimerOff else Icons.Filled.Timer,
                    contentDescription = stringResource(R.string.cd_timer),
                    tint = if (timerOption != TimerOption.OFF) ShutterAmber else TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
                if (timerOption != TimerOption.OFF) {
                    Text(
                        text = timerOption.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = ShutterAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // HDR+ toggle pill
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = 32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (hdrPlusEnabled) OpticalCyan.copy(alpha = 0.22f) else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (hdrPlusEnabled) OpticalCyan else TextSecondary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(8.dp)
                )
                .clickable(enabled = !isRecordingVideo, onClick = onHdrClick)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("hdr_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = if (hdrPlusEnabled) Icons.Filled.HdrOn else Icons.Outlined.HdrOff,
                    contentDescription = stringResource(R.string.cd_hdr),
                    tint = if (hdrPlusEnabled) OpticalCyan else TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (hdrPlusEnabled) "HDR+" else "HDR",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hdrPlusEnabled) OpticalCyan else TextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // RAW / R+J / JPG format chip
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = 32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (rawFormat != RawFormatOption.JPG) ShutterAmber.copy(alpha = 0.22f) else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (rawFormat != RawFormatOption.JPG) ShutterAmber else TextSecondary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(8.dp)
                )
                .clickable(enabled = !isRecordingVideo, onClick = onRawClick)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("raw_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rawFormat.badge,
                style = MaterialTheme.typography.labelSmall,
                color = if (rawFormat != RawFormatOption.JPG) ShutterAmber else TextPrimary,
                fontWeight = FontWeight.Bold
            )
        }

        // Resolution / Aspect Ratio
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = 32.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = !isRecordingVideo, onClick = onResolutionClick)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("resolution_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AspectRatio,
                    contentDescription = stringResource(R.string.cd_resolution),
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = aspectLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Settings
        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.testTag("settings_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.cd_open_settings),
                tint = TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

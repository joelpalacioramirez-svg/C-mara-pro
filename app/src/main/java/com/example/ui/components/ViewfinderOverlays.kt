package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.GridOption
import com.example.model.HistogramData
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.ShutterAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FramingGridOverlay(
    gridOption: GridOption,
    modifier: Modifier = Modifier
) {
    if (gridOption == GridOption.OFF) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val lineColor = Color.White.copy(alpha = 0.28f)
        val stroke = 1.dp.toPx()

        when (gridOption) {
            GridOption.THIRDS -> {
                drawLine(lineColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
                drawLine(lineColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), stroke)
                drawLine(lineColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
                drawLine(lineColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), stroke)
            }
            GridOption.GOLDEN -> {
                val phi1 = 0.382f
                val phi2 = 0.618f
                drawLine(lineColor, Offset(w * phi1, 0f), Offset(w * phi1, h), stroke)
                drawLine(lineColor, Offset(w * phi2, 0f), Offset(w * phi2, h), stroke)
                drawLine(lineColor, Offset(0f, h * phi1), Offset(w, h * phi1), stroke)
                drawLine(lineColor, Offset(0f, h * phi2), Offset(w, h * phi2), stroke)
            }
            GridOption.DIAGONAL -> {
                drawLine(lineColor, Offset(0f, 0f), Offset(w, h), stroke)
                drawLine(lineColor, Offset(w, 0f), Offset(0f, h), stroke)
            }
            GridOption.CROSSHAIR -> {
                val cx = w / 2f
                val cy = h / 2f
                val arm = 24.dp.toPx()
                drawLine(lineColor, Offset(cx - arm, cy), Offset(cx + arm, cy), stroke * 1.4f)
                drawLine(lineColor, Offset(cx, cy - arm), Offset(cx, cy + arm), stroke * 1.4f)
                drawCircle(lineColor, radius = 8.dp.toPx(), center = Offset(cx, cy), style = Stroke(stroke))
            }
            GridOption.OFF -> Unit
        }
    }
}

@Composable
fun HorizonLevelOverlay(
    rollDegrees: Float,
    modifier: Modifier = Modifier
) {
    val smoothed by animateFloatAsState(targetValue = rollDegrees, label = "horizonRoll")
    val isLevel = abs(smoothed) <= 1.8f
    val color = if (isLevel) EmeraldFocus else Color.White.copy(alpha = 0.55f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val halfSpan = 56.dp.toPx()
        val gap = 14.dp.toPx()

        // Fixed reference ticks
        drawLine(color.copy(alpha = 0.45f), Offset(cx - halfSpan - 12.dp.toPx(), cy), Offset(cx - halfSpan, cy), 2.dp.toPx())
        drawLine(color.copy(alpha = 0.45f), Offset(cx + halfSpan, cy), Offset(cx + halfSpan + 12.dp.toPx(), cy), 2.dp.toPx())

        rotate(degrees = -smoothed.coerceIn(-45f, 45f), pivot = Offset(cx, cy)) {
            drawLine(color, Offset(cx - halfSpan, cy), Offset(cx - gap, cy), 2.dp.toPx())
            drawLine(color, Offset(cx + gap, cy), Offset(cx + halfSpan, cy), 2.dp.toPx())
            if (isLevel) {
                drawCircle(EmeraldFocus, radius = 3.dp.toPx(), center = Offset(cx, cy))
            }
        }
    }
}

@Composable
fun HistogramWidget(
    data: HistogramData,
    showRgb: Boolean,
    onToggleRgb: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(126.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(GlassScrim)
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .clickable(onClick = onToggleRgb)
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (showRgb) "HIST RGB" else "HIST LUMA",
                style = MaterialTheme.typography.labelSmall,
                color = if (showRgb) OpticalCyan else TextSecondary,
                fontWeight = FontWeight.Bold
            )
            if (data.clippedHighlightsPercent > 8f) {
                Text(
                    text = "▲",
                    style = MaterialTheme.typography.labelSmall,
                    color = CinemaRed
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .padding(top = 3.dp)
        ) {
            val w = size.width
            val h = size.height
            val n = data.luma.size
            if (n < 2) return@Canvas
            val step = w / (n - 1).toFloat()

            fun drawSeries(values: FloatArray, fillColor: Color, strokeColor: Color) {
                val path = Path().apply {
                    moveTo(0f, h)
                    values.forEachIndexed { idx, v ->
                        val x = idx * step
                        val y = h - (v.coerceIn(0f, 1f) * (h - 2f))
                        lineTo(x, y)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(path, fillColor)
                val linePath = Path().apply {
                    values.forEachIndexed { idx, v ->
                        val x = idx * step
                        val y = h - (v.coerceIn(0f, 1f) * (h - 2f))
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(linePath, strokeColor, style = Stroke(1.2.dp.toPx()))
            }

            if (showRgb) {
                drawSeries(data.red, Color(0x44EF4444), Color(0xCCEF4444))
                drawSeries(data.green, Color(0x4422C55E), Color(0xCC22C55E))
                drawSeries(data.blue, Color(0x4438BDF8), Color(0xCC38BDF8))
            } else {
                drawSeries(data.luma, Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.9f))
            }
        }
    }
}

@Composable
fun FocusReticleOverlay(
    visible: Boolean,
    x: Float?,
    y: Float?,
    locked: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && x != null && y != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val color = if (locked) ShutterAmber else EmeraldFocus
        val px = (x ?: 0f).roundToInt()
        val py = (y ?: 0f).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(px - 76, py - 76) }
                .size(64.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 4.dp.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset(pad, pad),
                    size = Size(size.width - pad * 2, size.height - pad * 2),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
            if (locked) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "AE/AF bloqueado",
                    tint = ShutterAmber,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun AeAfLockChip(
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (locked) ShutterAmber.copy(alpha = 0.25f) else GlassScrim)
            .border(
                1.dp,
                if (locked) ShutterAmber else Color.White.copy(alpha = 0.18f),
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
            contentDescription = "Bloquear enfoque y exposición",
            tint = if (locked) ShutterAmber else TextPrimary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = if (locked) "AE/AF-L" else "AE/AF",
            style = MaterialTheme.typography.labelSmall,
            color = if (locked) ShutterAmber else TextPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun PanoramaGuideOverlay(
    capturedFrames: Int,
    targetFrames: Int,
    onFinishClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(GlassScrim)
            .border(1.dp, ShutterAmber.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "PANORÁMICA $capturedFrames/$targetFrames — Gira suavemente →",
            style = MaterialTheme.typography.labelMedium,
            color = ShutterAmber,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (i in 0 until targetFrames) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (i < capturedFrames) ShutterAmber else Color.White.copy(alpha = 0.2f)
                        )
                )
            }
        }
        if (capturedFrames > 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onCancelClick)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("Cancelar", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ShutterAmber)
                        .clickable(onClick = onFinishClick)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        "Unir ahora",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun PortraitAperturePill(
    fStopLabel: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(GlassScrim)
            .border(1.dp, ShutterAmber.copy(alpha = 0.5f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "BOKEH",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Text(
            text = fStopLabel,
            style = MaterialTheme.typography.labelLarge,
            color = ShutterAmber,
            fontWeight = FontWeight.Bold
        )
    }
}

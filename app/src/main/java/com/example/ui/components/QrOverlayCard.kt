package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.QrScanResult
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.ShutterAmber
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun QrTargetingOverlay(
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(220.dp)) {
            val w = size.width
            val h = size.height
            val len = 34.dp.toPx()
            val stroke = 3.5.dp.toPx()
            val c = OpticalCyan

            // Top-left
            drawLine(c, Offset(0f, 0f), Offset(len, 0f), stroke, StrokeCap.Round)
            drawLine(c, Offset(0f, 0f), Offset(0f, len), stroke, StrokeCap.Round)
            // Top-right
            drawLine(c, Offset(w, 0f), Offset(w - len, 0f), stroke, StrokeCap.Round)
            drawLine(c, Offset(w, 0f), Offset(w, len), stroke, StrokeCap.Round)
            // Bottom-left
            drawLine(c, Offset(0f, h), Offset(len, h), stroke, StrokeCap.Round)
            drawLine(c, Offset(0f, h), Offset(0f, h - len), stroke, StrokeCap.Round)
            // Bottom-right
            drawLine(c, Offset(w, h), Offset(w - len, h), stroke, StrokeCap.Round)
            drawLine(c, Offset(w, h), Offset(w, h - len), stroke, StrokeCap.Round)
        }
    }
}

@Composable
fun QrResultCard(
    result: QrScanResult,
    onDismiss: () -> Unit,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceElevated.copy(alpha = 0.96f))
            .border(1.dp, OpticalCyan.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = "Código QR detectado",
                    tint = OpticalCyan,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "${result.formatName} detectado",
                    style = MaterialTheme.typography.titleSmall,
                    color = OpticalCyan,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "Cerrar resultado", tint = TextSecondary)
            }
        }

        Text(
            text = result.rawText,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("QR", result.rawText))
                    onCopied("Contenido copiado")
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(" Copiar", style = MaterialTheme.typography.labelMedium)
            }

            if (result.isUrl) {
                Button(
                    onClick = {
                        val url = if (result.rawText.startsWith("http", true)) result.rawText
                        else "https://${result.rawText}"
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShutterAmber, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Abrir", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, result.rawText)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(send, "Compartir código"))
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Compartir", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

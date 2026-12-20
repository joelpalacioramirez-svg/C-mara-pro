package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CameraMode
import com.example.model.CapturedMedia
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ShutterAmber
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BottomCaptureDeck(
    currentMode: CameraMode,
    latestMedia: CapturedMedia?,
    isRecordingVideo: Boolean,
    isCapturing: Boolean,
    isTimelapseActive: Boolean,
    isPanoramaActive: Boolean,
    onModeSelected: (CameraMode) -> Unit,
    onPhotoShutterClick: () -> Unit,
    onVideoButtonClick: () -> Unit,
    onSwitchCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val modes = CameraMode.entries

    LaunchedEffect(currentMode) {
        val idx = modes.indexOf(currentMode).coerceAtLeast(0)
        listState.animateScrollToItem((idx - 1).coerceAtLeast(0))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianBlack.copy(alpha = 0.94f))
            .padding(top = 6.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Horizontal Mode Carousel
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            items(modes, key = { it.name }) { mode ->
                val selected = mode == currentMode
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) ShutterAmber.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable(enabled = !isRecordingVideo) { onModeSelected(mode) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.shortLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) ShutterAmber else TextSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Primary Shutter Dock: Gallery | SEPARATE Photo Shutter | SEPARATE Video Button | Flip Camera
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Gallery Thumbnail
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceElevated)
                    .border(1.5.dp, HairlineBorder, RoundedCornerShape(14.dp))
                    .clickable(onClick = onGalleryClick)
                    .testTag("gallery_button"),
                contentAlignment = Alignment.Center
            ) {
                if (latestMedia != null) {
                    AsyncImage(
                        model = latestMedia.uri,
                        contentDescription = stringResource(R.string.cd_open_gallery),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = stringResource(R.string.cd_open_gallery),
                        tint = TextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Center pair: Dedicated PHOTO Shutter & Dedicated VIDEO Record button side-by-side
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                // Dedicated PHOTO Shutter Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val shutterOuterColor by animateColorAsState(
                        targetValue = when {
                            isTimelapseActive || isPanoramaActive -> ShutterAmber
                            currentMode == CameraMode.NIGHT -> Color(0xFF38BDF8)
                            else -> TextPrimary
                        },
                        label = "shutterOuter"
                    )
                    val innerSize by animateDpAsState(
                        targetValue = when {
                            isCapturing -> 46.dp
                            isTimelapseActive -> 28.dp
                            else -> 58.dp
                        },
                        animationSpec = spring(),
                        label = "innerShutter"
                    )
                    val innerCorner by animateDpAsState(
                        targetValue = if (isTimelapseActive) 6.dp else 32.dp,
                        animationSpec = spring(),
                        label = "innerCorner"
                    )

                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .border(3.5.dp, shutterOuterColor, CircleShape)
                            .clickable(
                                enabled = !isRecordingVideo && !isCapturing,
                                onClick = onPhotoShutterClick
                            )
                            .testTag("photo_shutter_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(innerSize)
                                .clip(RoundedCornerShape(innerCorner))
                                .background(
                                    when {
                                        isTimelapseActive -> ShutterAmber
                                        isCapturing -> TextSecondary
                                        isPanoramaActive -> ShutterAmber
                                        currentMode == CameraMode.PRO -> ShutterAmber
                                        else -> TextPrimary
                                    }
                                )
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = when {
                            isTimelapseActive -> "PARAR"
                            isPanoramaActive -> "TOMA"
                            currentMode == CameraMode.TRANSLATOR -> "TRADUCIR"
                            else -> "FOTO"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                // Dedicated SEPARATE VIDEO Record Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val recSize by animateDpAsState(
                        targetValue = if (isRecordingVideo) 24.dp else 32.dp,
                        animationSpec = spring(),
                        label = "videoInner"
                    )
                    val recCorner by animateDpAsState(
                        targetValue = if (isRecordingVideo) 6.dp else 20.dp,
                        animationSpec = spring(),
                        label = "videoCorner"
                    )

                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(CinemaRed.copy(alpha = if (isRecordingVideo) 0.25f else 0.14f))
                            .border(
                                width = 2.5.dp,
                                color = if (isRecordingVideo) CinemaRed else CinemaRed.copy(alpha = 0.85f),
                                shape = CircleShape
                            )
                            .clickable(enabled = !isCapturing, onClick = onVideoButtonClick)
                            .testTag("video_record_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isRecordingVideo) {
                            Box(
                                modifier = Modifier
                                    .size(recSize)
                                    .clip(RoundedCornerShape(recCorner))
                                    .background(CinemaRed)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(recSize)
                                    .clip(RoundedCornerShape(recCorner))
                                    .background(CinemaRed),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Videocam,
                                    contentDescription = stringResource(R.string.cd_shutter_video_start),
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (isRecordingVideo) "DETENER" else "VÍDEO",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRecordingVideo) CinemaRed else TextSecondary,
                        fontWeight = if (isRecordingVideo) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            // Switch Front/Rear Camera
            IconButton(
                onClick = onSwitchCameraClick,
                enabled = !isRecordingVideo,
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(SurfaceElevated)
                    .border(1.dp, HairlineBorder, CircleShape)
                    .testTag("switch_camera_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Cameraswitch,
                    contentDescription = stringResource(R.string.cd_switch_camera),
                    tint = TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

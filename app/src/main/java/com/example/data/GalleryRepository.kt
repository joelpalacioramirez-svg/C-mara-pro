package com.example.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.example.model.CapturedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GalleryRepository(private val context: Context) {

    suspend fun loadOpticaProMedia(limit: Int = 60): List<CapturedMedia> = withContext(Dispatchers.IO) {
        val items = mutableListOf<CapturedMedia>()

        // Load images from DCIM/OpticaPro
        val imgCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val imgProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Images.Media.RELATIVE_PATH
            else MediaStore.Images.Media.DATA
        )
        runCatching {
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            } else {
                "${MediaStore.Images.Media.DATA} LIKE ?"
            }
            val args = arrayOf("%OpticaPro%")
            context.contentResolver.query(
                imgCollection,
                imgProjection,
                selection,
                args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "IMG.jpg"
                    val uri = ContentUris.withAppendedId(imgCollection, id)
                    val rawBadge = when {
                        name.endsWith(".dng", true) -> "RAW"
                        name.startsWith("HDR_", true) -> "HDR+"
                        name.startsWith("NIGHT_", true) -> "NOCHE"
                        name.startsWith("PANO_", true) -> "PANO"
                        name.startsWith("PORT_", true) -> "RETRATO"
                        name.startsWith("RAW_", true) -> "MASTER"
                        else -> null
                    }
                    items.add(
                        CapturedMedia(
                            id = "img_$id",
                            uri = uri,
                            displayName = name,
                            isVideo = false,
                            timestampMs = cursor.getLong(dateCol) * 1000L,
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            modeLabel = rawBadge ?: "FOTO",
                            rawBadge = if (name.endsWith(".dng", true)) "DNG" else rawBadge
                        )
                    )
                    count++
                }
            }
        }

        // Load videos from Movies/OpticaPro
        val vidCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val vidProjection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE
        )
        runCatching {
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
            } else {
                "${MediaStore.Video.Media.DATA} LIKE ?"
            }
            val args = arrayOf("%OpticaPro%")
            context.contentResolver.query(
                vidCollection,
                vidProjection,
                selection,
                args,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                var count = 0
                while (cursor.moveToNext() && count < 20) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "VID.mp4"
                    val uri = ContentUris.withAppendedId(vidCollection, id)
                    items.add(
                        CapturedMedia(
                            id = "vid_$id",
                            uri = uri,
                            displayName = name,
                            isVideo = true,
                            timestampMs = cursor.getLong(dateCol) * 1000L,
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            modeLabel = "VÍDEO",
                            rawBadge = "MP4"
                        )
                    )
                    count++
                }
            }
        }

        items.sortedByDescending { it.timestampMs }
    }
}

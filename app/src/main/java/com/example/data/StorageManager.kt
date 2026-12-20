package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.example.model.StorageInfo
import com.example.model.StorageLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StorageManager(private val context: Context) {

    companion object {
        private const val TAG = "StorageManager"
        private const val PHOTO_ALBUM = "DCIM/OpticaPro"
        private const val RAW_ALBUM = "DCIM/OpticaPro/RAW"
        private const val VIDEO_ALBUM = "Movies/OpticaPro"
    }

    data class SavedFileResult(
        val uri: Uri,
        val displayName: String,
        val sizeBytes: Long,
        val storageLabel: String,
        val usedFallbackInternal: Boolean = false
    )

    private fun getRemovableVolumeName(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val volumes = MediaStore.getExternalVolumeNames(context)
            return volumes.firstOrNull { it != MediaStore.VOLUME_EXTERNAL_PRIMARY }
        }
        return null
    }

    private fun getRemovableExternalDir(): File? {
        val dirs = context.getExternalFilesDirs(Environment.DIRECTORY_PICTURES)
        return dirs.drop(1).firstOrNull { it != null && Environment.isExternalStorageRemovable(it) }
    }

    fun inspectStorage(safTreeUri: String?): StorageInfo {
        val internalPath = Environment.getDataDirectory().path
        val internalStat = runCatching { StatFs(internalPath) }.getOrNull()
        val internalFreeMb = internalStat?.let { it.availableBytes / (1024L * 1024L) } ?: 0L
        val internalTotalMb = internalStat?.let { it.totalBytes / (1024L * 1024L) } ?: 0L

        val sdDir = getRemovableExternalDir()
        val sdVolName = getRemovableVolumeName()
        val hasSaf = !safTreeUri.isNullOrBlank()
        val sdAvailable = sdDir != null || sdVolName != null || hasSaf

        val sdStat = sdDir?.let { runCatching { StatFs(it.path) }.getOrNull() }
        val sdFreeMb = sdStat?.let { it.availableBytes / (1024L * 1024L) } ?: 0L
        val sdTotalMb = sdStat?.let { it.totalBytes / (1024L * 1024L) } ?: 0L

        val sdLabel = when {
            sdVolName != null -> "SD externa (${sdVolName.uppercase(Locale.US)})"
            hasSaf -> "Carpeta SD personalizada"
            sdDir != null -> "Tarjeta SD detectada"
            else -> "No detectada (puedes elegir carpeta SAF)"
        }

        return StorageInfo(
            internalFreeMb = internalFreeMb,
            internalTotalMb = internalTotalMb,
            sdAvailable = sdAvailable,
            sdFreeMb = sdFreeMb,
            sdTotalMb = sdTotalMb,
            sdLabel = sdLabel,
            hasSafFolder = hasSaf
        )
    }

    fun generateFileName(prefix: String, extension: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return "${prefix}_${stamp}.${extension}"
    }

    suspend fun saveBitmapJpeg(
        bitmap: Bitmap,
        quality: Int,
        prefix: String,
        preferredStorage: StorageLocation,
        safTreeUri: String?
    ): SavedFileResult = withContext(Dispatchers.IO) {
        val fileName = generateFileName(prefix, "jpg")

        // 1. Try SAF SD card folder if user explicitly selected SD and linked a folder
        if (preferredStorage == StorageLocation.SD_CARD && !safTreeUri.isNullOrBlank()) {
            val safResult = tryWriteBytesViaSaf(
                treeUri = Uri.parse(safTreeUri),
                fileName = fileName,
                mimeType = "image/jpeg"
            ) { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(75, 100), out)
            }
            if (safResult != null) {
                return@withContext SavedFileResult(
                    uri = safResult.first,
                    displayName = fileName,
                    sizeBytes = safResult.second,
                    storageLabel = "Tarjeta SD"
                )
            }
        }

        // 2. Try MediaStore (removable SD volume first if selected, else primary)
        val wantsSd = preferredStorage == StorageLocation.SD_CARD
        val sdVol = if (wantsSd) getRemovableVolumeName() else null
        val targetVolume = sdVol ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.VOLUME_EXTERNAL_PRIMARY
        } else {
            "external"
        }
        val usedFallback = wantsSd && sdVol == null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Images.Media.getContentUri(targetVolume)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, PHOTO_ALBUM)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values)
            if (uri != null) {
                var size = 0L
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(75, 100), out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    size = querySize(uri)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed writing JPEG to MediaStore", e)
                    resolver.delete(uri, null, null)
                    throw e
                }
                return@withContext SavedFileResult(
                    uri = uri,
                    displayName = fileName,
                    sizeBytes = size,
                    storageLabel = if (sdVol != null) "Tarjeta SD" else "Interna",
                    usedFallbackInternal = usedFallback
                )
            }
        }

        // Legacy fallback (API < 29)
        val targetDir = (if (wantsSd) getRemovableExternalDir() else null)
            ?: File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "OpticaPro")
        if (!targetDir.exists()) targetDir.mkdirs()
        val file = File(targetDir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(75, 100), out)
        }
        SavedFileResult(
            uri = Uri.fromFile(file),
            displayName = fileName,
            sizeBytes = file.length(),
            storageLabel = if (wantsSd && getRemovableExternalDir() != null) "Tarjeta SD" else "Interna",
            usedFallbackInternal = usedFallback && getRemovableExternalDir() == null
        )
    }

    suspend fun saveBinaryFile(
        bytes: ByteArray,
        prefix: String,
        extension: String,
        mimeType: String,
        isRaw: Boolean,
        preferredStorage: StorageLocation,
        safTreeUri: String?
    ): SavedFileResult = withContext(Dispatchers.IO) {
        val fileName = generateFileName(prefix, extension)

        if (preferredStorage == StorageLocation.SD_CARD && !safTreeUri.isNullOrBlank()) {
            val safResult = tryWriteBytesViaSaf(Uri.parse(safTreeUri), fileName, mimeType) { out ->
                out.write(bytes)
            }
            if (safResult != null) {
                return@withContext SavedFileResult(
                    uri = safResult.first,
                    displayName = fileName,
                    sizeBytes = safResult.second,
                    storageLabel = "Tarjeta SD"
                )
            }
        }

        val wantsSd = preferredStorage == StorageLocation.SD_CARD
        val sdVol = if (wantsSd) getRemovableVolumeName() else null
        val targetVolume = sdVol ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.VOLUME_EXTERNAL_PRIMARY
        } else {
            "external"
        }
        val usedFallback = wantsSd && sdVol == null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (mimeType.startsWith("image/")) {
                MediaStore.Images.Media.getContentUri(targetVolume)
            } else {
                MediaStore.Files.getContentUri(targetVolume)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, if (isRaw) RAW_ALBUM else PHOTO_ALBUM)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return@withContext SavedFileResult(
                    uri = uri,
                    displayName = fileName,
                    sizeBytes = bytes.size.toLong(),
                    storageLabel = if (sdVol != null) "Tarjeta SD" else "Interna",
                    usedFallbackInternal = usedFallback
                )
            }
        }

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val file = File(dir, fileName)
        FileOutputStream(file).use { it.write(bytes) }
        SavedFileResult(
            uri = Uri.fromFile(file),
            displayName = fileName,
            sizeBytes = file.length(),
            storageLabel = "Interna",
            usedFallbackInternal = usedFallback
        )
    }

    fun buildVideoContentValues(prefix: String = "VID"): Pair<Uri, ContentValues> {
        val fileName = generateFileName(prefix, "mp4")
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, VIDEO_ALBUM)
            }
        }
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        return collection to contentValues
    }

    fun createVideoCollectionForStorage(preferredStorage: StorageLocation): Pair<Uri, String> {
        if (preferredStorage == StorageLocation.SD_CARD && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val sdVol = getRemovableVolumeName()
            if (sdVol != null) {
                return MediaStore.Video.Media.getContentUri(sdVol) to "Tarjeta SD"
            }
        }
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        return uri to "Interna"
    }

    fun querySize(uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun tryWriteBytesViaSaf(
        treeUri: Uri,
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit
    ): Pair<Uri, Long>? {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                fileName
            ) ?: return null
            context.contentResolver.openOutputStream(createdUri)?.use { out ->
                writer(out)
            } ?: return null
            val size = querySize(createdUri)
            createdUri to size
        }.onFailure {
            Log.w(TAG, "SAF write failed, falling back to MediaStore", it)
        }.getOrNull()
    }
}

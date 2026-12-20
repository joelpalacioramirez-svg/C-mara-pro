package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CameraSettings
import com.example.model.CustomColorConfig
import com.example.model.GridOption
import com.example.model.StorageLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.opticaDataStore by preferencesDataStore(name = "opticapro_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MIRROR_SELFIE = booleanPreferencesKey("mirror_selfie")
        val GRID_OPTION = stringPreferencesKey("grid_option")
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val STORAGE_LOCATION = stringPreferencesKey("storage_location")
        val SD_TREE_URI = stringPreferencesKey("sd_tree_uri")
        val SHOW_HISTOGRAM = booleanPreferencesKey("show_histogram")
        val SHOW_HORIZON_LEVEL = booleanPreferencesKey("show_horizon_level")
        val RAW_AUTO_DEVELOP = booleanPreferencesKey("raw_auto_develop")
        val JPEG_QUALITY = intPreferencesKey("jpeg_quality")
        val DATE_WATERMARK = booleanPreferencesKey("date_watermark")
        val CUSTOM_CONTRAST = floatPreferencesKey("custom_contrast")
        val CUSTOM_SATURATION = floatPreferencesKey("custom_saturation")
        val CUSTOM_WARMTH = floatPreferencesKey("custom_warmth")
        val CUSTOM_BRIGHTNESS = floatPreferencesKey("custom_brightness")
        val CUSTOM_VIGNETTE = floatPreferencesKey("custom_vignette")
    }

    val settingsFlow: Flow<CameraSettings> = context.opticaDataStore.data.map { prefs ->
        val gridName = prefs[Keys.GRID_OPTION] ?: GridOption.THIRDS.name
        val storageName = prefs[Keys.STORAGE_LOCATION] ?: StorageLocation.INTERNAL.name
        CameraSettings(
            mirrorSelfie = prefs[Keys.MIRROR_SELFIE] ?: true,
            gridOption = runCatching { GridOption.valueOf(gridName) }.getOrDefault(GridOption.THIRDS),
            shutterSoundEnabled = prefs[Keys.SHUTTER_SOUND] ?: true,
            storageLocation = runCatching { StorageLocation.valueOf(storageName) }
                .getOrDefault(StorageLocation.INTERNAL),
            sdCardTreeUri = prefs[Keys.SD_TREE_URI],
            showHistogram = prefs[Keys.SHOW_HISTOGRAM] ?: true,
            showHorizonLevel = prefs[Keys.SHOW_HORIZON_LEVEL] ?: true,
            rawAutoDevelop = prefs[Keys.RAW_AUTO_DEVELOP] ?: true,
            jpegQuality = prefs[Keys.JPEG_QUALITY] ?: 95,
            dateWatermark = prefs[Keys.DATE_WATERMARK] ?: false,
            customColorConfig = CustomColorConfig(
                contrast = prefs[Keys.CUSTOM_CONTRAST] ?: 1.08f,
                saturation = prefs[Keys.CUSTOM_SATURATION] ?: 1.05f,
                warmth = prefs[Keys.CUSTOM_WARMTH] ?: 0.0f,
                brightness = prefs[Keys.CUSTOM_BRIGHTNESS] ?: 0.0f,
                vignette = prefs[Keys.CUSTOM_VIGNETTE] ?: 0.15f
            )
        )
    }

    suspend fun setMirrorSelfie(enabled: Boolean) {
        context.opticaDataStore.edit { it[Keys.MIRROR_SELFIE] = enabled }
    }

    suspend fun setGridOption(option: GridOption) {
        context.opticaDataStore.edit { it[Keys.GRID_OPTION] = option.name }
    }

    suspend fun setShutterSound(enabled: Boolean) {
        context.opticaDataStore.edit { it[Keys.SHUTTER_SOUND] = enabled }
    }

    suspend fun setStorageLocation(location: StorageLocation) {
        context.opticaDataStore.edit { it[Keys.STORAGE_LOCATION] = location.name }
    }

    suspend fun setSdCardTreeUri(uriString: String?) {
        context.opticaDataStore.edit {
            if (uriString == null) {
                it.remove(Keys.SD_TREE_URI)
            } else {
                it[Keys.SD_TREE_URI] = uriString
                it[Keys.STORAGE_LOCATION] = StorageLocation.SD_CARD.name
            }
        }
    }

    suspend fun setShowHistogram(enabled: Boolean) {
        context.opticaDataStore.edit { it[Keys.SHOW_HISTOGRAM] = enabled }
    }

    suspend fun setShowHorizonLevel(enabled: Boolean) {
        context.opticaDataStore.edit { it[Keys.SHOW_HORIZON_LEVEL] = enabled }
    }

    suspend fun setRawAutoDevelop(enabled: Boolean) {
        context.opticaDataStore.edit { it[Keys.RAW_AUTO_DEVELOP] = enabled }
    }

    suspend fun setJpegQuality(quality: Int) {
        context.opticaDataStore.edit { it[Keys.JPEG_QUALITY] = quality.coerceIn(75, 100) }
    }

    suspend fun setDateWatermark(enabled: Boolean) {
        context.opticaDataStore.edit { it[Keys.DATE_WATERMARK] = enabled }
    }

    suspend fun setCustomColorConfig(config: CustomColorConfig) {
        context.opticaDataStore.edit {
            it[Keys.CUSTOM_CONTRAST] = config.contrast
            it[Keys.CUSTOM_SATURATION] = config.saturation
            it[Keys.CUSTOM_WARMTH] = config.warmth
            it[Keys.CUSTOM_BRIGHTNESS] = config.brightness
            it[Keys.CUSTOM_VIGNETTE] = config.vignette
        }
    }
}

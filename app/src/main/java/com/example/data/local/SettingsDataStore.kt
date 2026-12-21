package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.DEFAULT_UPDATE_FEED_URL
import com.example.data.model.GlassSettings
import com.example.data.model.SaveLocationMode
import com.example.data.model.VideoCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.glassSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "glass_video_settings"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_PRESET_ID = stringPreferencesKey("theme_preset_id")
        val USE_CUSTOM_HUE = booleanPreferencesKey("use_custom_hue")
        val CUSTOM_HUE = floatPreferencesKey("custom_hue")
        val IS_DARK_MODE = booleanPreferencesKey("is_dark_mode")
        val GLASS_OPACITY = floatPreferencesKey("glass_opacity")
        val GLOW_INTENSITY = floatPreferencesKey("glow_intensity")
        val SAVE_LOCATION_MODE = stringPreferencesKey("save_location_mode")
        val CUSTOM_FOLDER_URI = stringPreferencesKey("custom_folder_uri")
        val CUSTOM_FOLDER_NAME = stringPreferencesKey("custom_folder_name")
        val SUBFOLDER_NAME = stringPreferencesKey("subfolder_name")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val AUTO_DETECT_CLIPBOARD = booleanPreferencesKey("auto_detect_clipboard")
        val ENABLE_NOTIFICATIONS = booleanPreferencesKey("enable_notifications")
        val DEFAULT_CODEC = stringPreferencesKey("default_codec")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val HAS_SELECTED_LANGUAGE = booleanPreferencesKey("has_selected_language")
        val AD_BLOCKER_ENABLED = booleanPreferencesKey("ad_blocker_enabled")
        val TURBO_DOWNLOAD_ENABLED = booleanPreferencesKey("turbo_download_enabled")
        val UPDATE_FEED_URL = stringPreferencesKey("update_feed_url")
    }

    val settingsFlow: Flow<GlassSettings> = context.glassSettingsDataStore.data.map { prefs ->
        val mode = prefs[Keys.SAVE_LOCATION_MODE]?.let { raw ->
            runCatching { SaveLocationMode.valueOf(raw) }.getOrNull()
        } ?: SaveLocationMode.DOWNLOADS
        val codec = prefs[Keys.DEFAULT_CODEC]?.let { raw ->
            runCatching { VideoCodec.valueOf(raw) }.getOrNull()
        } ?: VideoCodec.H264
        val lang = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE])

        GlassSettings(
            themePresetId = prefs[Keys.THEME_PRESET_ID] ?: "sapphire",
            useCustomHue = prefs[Keys.USE_CUSTOM_HUE] ?: false,
            customHue = prefs[Keys.CUSTOM_HUE] ?: 200f,
            isDarkMode = prefs[Keys.IS_DARK_MODE] ?: true,
            glassOpacity = (prefs[Keys.GLASS_OPACITY] ?: 0.24f).coerceIn(0.08f, 0.45f),
            glowIntensity = (prefs[Keys.GLOW_INTENSITY] ?: 0.50f).coerceIn(0.15f, 1.0f),
            saveLocationMode = mode,
            customFolderUri = prefs[Keys.CUSTOM_FOLDER_URI],
            customFolderName = prefs[Keys.CUSTOM_FOLDER_NAME],
            subfolderName = prefs[Keys.SUBFOLDER_NAME] ?: "021dowanloder",
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            autoDetectClipboard = prefs[Keys.AUTO_DETECT_CLIPBOARD] ?: true,
            enableNotifications = prefs[Keys.ENABLE_NOTIFICATIONS] ?: true,
            defaultCodec = codec,
            appLanguage = lang,
            hasSelectedLanguage = prefs[Keys.HAS_SELECTED_LANGUAGE] ?: false,
            adBlockerEnabled = prefs[Keys.AD_BLOCKER_ENABLED] ?: true,
            turboDownloadEnabled = prefs[Keys.TURBO_DOWNLOAD_ENABLED] ?: true,
            updateFeedUrl = prefs[Keys.UPDATE_FEED_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_UPDATE_FEED_URL
        )
    }

    suspend fun updateThemePreset(presetId: String) {
        context.glassSettingsDataStore.edit {
            it[Keys.THEME_PRESET_ID] = presetId
            it[Keys.USE_CUSTOM_HUE] = false
        }
    }

    suspend fun updateCustomHue(hue: Float) {
        context.glassSettingsDataStore.edit {
            it[Keys.CUSTOM_HUE] = hue
            it[Keys.USE_CUSTOM_HUE] = true
        }
    }

    suspend fun updateDarkMode(isDark: Boolean) {
        context.glassSettingsDataStore.edit { it[Keys.IS_DARK_MODE] = isDark }
    }

    suspend fun updateGlassOpacity(opacity: Float) {
        context.glassSettingsDataStore.edit { it[Keys.GLASS_OPACITY] = opacity.coerceIn(0.08f, 0.45f) }
    }

    suspend fun updateGlowIntensity(intensity: Float) {
        context.glassSettingsDataStore.edit { it[Keys.GLOW_INTENSITY] = intensity.coerceIn(0.15f, 1.0f) }
    }

    suspend fun updateSaveLocationMode(mode: SaveLocationMode) {
        context.glassSettingsDataStore.edit { it[Keys.SAVE_LOCATION_MODE] = mode.name }
    }

    suspend fun updateCustomFolder(uriString: String?, displayName: String?) {
        context.glassSettingsDataStore.edit {
            if (uriString == null) {
                it.remove(Keys.CUSTOM_FOLDER_URI)
                it.remove(Keys.CUSTOM_FOLDER_NAME)
                it[Keys.SAVE_LOCATION_MODE] = SaveLocationMode.DOWNLOADS.name
            } else {
                it[Keys.CUSTOM_FOLDER_URI] = uriString
                it[Keys.CUSTOM_FOLDER_NAME] = displayName ?: "پوشه انتخابی"
                it[Keys.SAVE_LOCATION_MODE] = SaveLocationMode.CUSTOM_SAF.name
            }
        }
    }

    suspend fun updateSubfolderName(name: String) {
        val clean = name.replace(Regex("[\\\\/:*?\"<>|]+"), "").trim().ifBlank { "021dowanloder" }
        context.glassSettingsDataStore.edit { it[Keys.SUBFOLDER_NAME] = clean }
    }

    suspend fun updateWifiOnly(wifiOnly: Boolean) {
        context.glassSettingsDataStore.edit { it[Keys.WIFI_ONLY] = wifiOnly }
    }

    suspend fun updateAutoDetectClipboard(enabled: Boolean) {
        context.glassSettingsDataStore.edit { it[Keys.AUTO_DETECT_CLIPBOARD] = enabled }
    }

    suspend fun updateNotifications(enabled: Boolean) {
        context.glassSettingsDataStore.edit { it[Keys.ENABLE_NOTIFICATIONS] = enabled }
    }

    suspend fun updateDefaultCodec(codec: VideoCodec) {
        context.glassSettingsDataStore.edit { it[Keys.DEFAULT_CODEC] = codec.name }
    }

    suspend fun updateAppLanguage(language: AppLanguage, markSelected: Boolean = true) {
        context.glassSettingsDataStore.edit {
            it[Keys.APP_LANGUAGE] = language.code
            if (markSelected) it[Keys.HAS_SELECTED_LANGUAGE] = true
        }
    }

    suspend fun updateAdBlocker(enabled: Boolean) {
        context.glassSettingsDataStore.edit { it[Keys.AD_BLOCKER_ENABLED] = enabled }
    }

    suspend fun updateTurboDownload(enabled: Boolean) {
        context.glassSettingsDataStore.edit { it[Keys.TURBO_DOWNLOAD_ENABLED] = enabled }
    }

    suspend fun updateUpdateFeedUrl(url: String) {
        context.glassSettingsDataStore.edit { it[Keys.UPDATE_FEED_URL] = url.trim() }
    }
}

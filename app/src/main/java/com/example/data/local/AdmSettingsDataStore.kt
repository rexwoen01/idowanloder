package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AdmPostAction
import com.example.data.model.AdmSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.admSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "adm_downloader_settings"
)

/**
 * Stores ONLY advanced multi-threaded download engine settings.
 * Shared/global settings (Wi-Fi only, notifications, folder path, auto-categorize, clipboard detect,
 * language) live solely in [SettingsDataStore] as the single source of truth.
 */
class AdmSettingsDataStore(private val context: Context) {

    private object Keys {
        val SIMULTANEOUS = intPreferencesKey("simultaneous_downloads")
        val THREADS = intPreferencesKey("threads_per_download")
        val SPEED_LIMIT_KBPS = intPreferencesKey("speed_limit_kbps")
        val PREALLOCATE = booleanPreferencesKey("preallocate_file")
        val AUTO_RESUME = booleanPreferencesKey("auto_resume_on_error")
        val STOP_LOW_BATTERY = booleanPreferencesKey("stop_low_battery")
        val LOW_BATTERY_PERCENT = intPreferencesKey("low_battery_percent")
        val ENABLE_SOUND = booleanPreferencesKey("enable_sound")
        val ENABLE_VIBRATION = booleanPreferencesKey("enable_vibration")
        val DEFAULT_POST_ACTION = stringPreferencesKey("default_post_action")
        val SCHEDULER_ENABLED = booleanPreferencesKey("scheduler_enabled")
        val SCHEDULE_START = stringPreferencesKey("schedule_start")
        val SCHEDULE_STOP = stringPreferencesKey("schedule_stop")
    }

    val settingsFlow: Flow<AdmSettings> = context.admSettingsDataStore.data.map { prefs ->
        val action = prefs[Keys.DEFAULT_POST_ACTION]?.let { raw ->
            runCatching { AdmPostAction.valueOf(raw) }.getOrNull()
        } ?: AdmPostAction.NOTIFY_ONLY
        AdmSettings(
            simultaneousDownloads = (prefs[Keys.SIMULTANEOUS] ?: 3).coerceIn(1, 3),
            threadsPerDownload = (prefs[Keys.THREADS] ?: 9).coerceIn(1, 9),
            speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            preallocateFile = prefs[Keys.PREALLOCATE] ?: true,
            autoResumeOnError = prefs[Keys.AUTO_RESUME] ?: true,
            stopOnLowBattery = prefs[Keys.STOP_LOW_BATTERY] ?: false,
            lowBatteryPercent = (prefs[Keys.LOW_BATTERY_PERCENT] ?: 15).coerceIn(5, 40),
            enableSound = prefs[Keys.ENABLE_SOUND] ?: true,
            enableVibration = prefs[Keys.ENABLE_VIBRATION] ?: true,
            defaultPostAction = action,
            schedulerEnabled = prefs[Keys.SCHEDULER_ENABLED] ?: false,
            scheduleStartTime = prefs[Keys.SCHEDULE_START] ?: "02:00",
            scheduleStopTime = prefs[Keys.SCHEDULE_STOP] ?: "07:00"
        )
    }

    suspend fun update(transform: (AdmSettings) -> AdmSettings) {
        context.admSettingsDataStore.edit { prefs ->
            val current = AdmSettings(
                simultaneousDownloads = (prefs[Keys.SIMULTANEOUS] ?: 3).coerceIn(1, 3),
                threadsPerDownload = (prefs[Keys.THREADS] ?: 9).coerceIn(1, 9),
                speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
                preallocateFile = prefs[Keys.PREALLOCATE] ?: true,
                autoResumeOnError = prefs[Keys.AUTO_RESUME] ?: true,
                stopOnLowBattery = prefs[Keys.STOP_LOW_BATTERY] ?: false,
                lowBatteryPercent = (prefs[Keys.LOW_BATTERY_PERCENT] ?: 15).coerceIn(5, 40),
                enableSound = prefs[Keys.ENABLE_SOUND] ?: true,
                enableVibration = prefs[Keys.ENABLE_VIBRATION] ?: true,
                defaultPostAction = prefs[Keys.DEFAULT_POST_ACTION]?.let {
                    runCatching { AdmPostAction.valueOf(it) }.getOrNull()
                } ?: AdmPostAction.NOTIFY_ONLY,
                schedulerEnabled = prefs[Keys.SCHEDULER_ENABLED] ?: false,
                scheduleStartTime = prefs[Keys.SCHEDULE_START] ?: "02:00",
                scheduleStopTime = prefs[Keys.SCHEDULE_STOP] ?: "07:00"
            )
            val next = transform(current)
            prefs[Keys.SIMULTANEOUS] = next.simultaneousDownloads.coerceIn(1, 3)
            prefs[Keys.THREADS] = next.threadsPerDownload.coerceIn(1, 9)
            prefs[Keys.SPEED_LIMIT_KBPS] = next.speedLimitKbps.coerceAtLeast(0)
            prefs[Keys.PREALLOCATE] = next.preallocateFile
            prefs[Keys.AUTO_RESUME] = next.autoResumeOnError
            prefs[Keys.STOP_LOW_BATTERY] = next.stopOnLowBattery
            prefs[Keys.LOW_BATTERY_PERCENT] = next.lowBatteryPercent.coerceIn(5, 40)
            prefs[Keys.ENABLE_SOUND] = next.enableSound
            prefs[Keys.ENABLE_VIBRATION] = next.enableVibration
            prefs[Keys.DEFAULT_POST_ACTION] = next.defaultPostAction.name
            prefs[Keys.SCHEDULER_ENABLED] = next.schedulerEnabled
            prefs[Keys.SCHEDULE_START] = next.scheduleStartTime
            prefs[Keys.SCHEDULE_STOP] = next.scheduleStopTime
        }
    }
}

package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.OutputFormat
import com.example.data.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "catdrop_settings"
)

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    private object Keys {
        val USERHASH = stringPreferencesKey("userhash")
        val PARALLEL_UPLOADS = intPreferencesKey("parallel_uploads")
        val AUTO_RETRY_COUNT = intPreferencesKey("auto_retry_count")
        val OUTPUT_FORMAT = stringPreferencesKey("output_format")
        val JPG_QUALITY = intPreferencesKey("jpg_quality")
        val AUTO_START = booleanPreferencesKey("auto_start")
        val THEME = stringPreferencesKey("theme")
    }

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            userhash = prefs[Keys.USERHASH] ?: "",
            parallelUploads = (prefs[Keys.PARALLEL_UPLOADS] ?: 3).coerceIn(1, 5),
            autoRetryCount = (prefs[Keys.AUTO_RETRY_COUNT] ?: 2).coerceIn(0, 5),
            outputFormat = prefs[Keys.OUTPUT_FORMAT]
                ?.let { runCatching { OutputFormat.valueOf(it) }.getOrNull() }
                ?: OutputFormat.AUTO,
            jpgQuality = (prefs[Keys.JPG_QUALITY] ?: 88).coerceIn(50, 100),
            autoStart = prefs[Keys.AUTO_START] ?: true,
            theme = prefs[Keys.THEME]
                ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
                ?: ThemePreference.LIGHT
        )
    }

    suspend fun setUserhash(value: String) {
        dataStore.edit { it[Keys.USERHASH] = value.trim() }
    }

    suspend fun setParallelUploads(value: Int) {
        dataStore.edit { it[Keys.PARALLEL_UPLOADS] = value.coerceIn(1, 5) }
    }

    suspend fun setAutoRetryCount(value: Int) {
        dataStore.edit { it[Keys.AUTO_RETRY_COUNT] = value.coerceIn(0, 5) }
    }

    suspend fun setOutputFormat(format: OutputFormat) {
        dataStore.edit { it[Keys.OUTPUT_FORMAT] = format.name }
    }

    suspend fun setJpgQuality(quality: Int) {
        dataStore.edit { it[Keys.JPG_QUALITY] = quality.coerceIn(50, 100) }
    }

    suspend fun setAutoStart(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_START] = enabled }
    }

    suspend fun setTheme(theme: ThemePreference) {
        dataStore.edit { it[Keys.THEME] = theme.name }
    }
}

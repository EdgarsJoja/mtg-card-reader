package com.mtgreader.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mtgreader.export.ExportFormat
import com.mtgreader.scan.Sensitivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class Settings(
    val sensitivity: Sensitivity = Sensitivity.BALANCED,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val wifiOnlyDownload: Boolean = true,
    val exportFormat: ExportFormat = ExportFormat.CSV,
    val offline: OfflineDataInfo? = null,
    val theme: AppTheme = AppTheme.DEFAULT,
    val darkMode: DarkMode = DarkMode.SYSTEM,
    val deckSort: DeckSort = DeckSort.RECENT,
    /** Show basic lands as one row per name in deck lists, regardless of printing. */
    val groupBasicLands: Boolean = true,
)

/** Metadata about the imported offline card database. */
data class OfflineDataInfo(val generation: Int, val scryfallUpdatedAt: String, val cardCount: Int, val importedAt: Long)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val sensitivity = stringPreferencesKey("sensitivity")
        val sound = booleanPreferencesKey("sound")
        val haptics = booleanPreferencesKey("haptics")
        val wifiOnly = booleanPreferencesKey("wifi_only")
        val exportFormat = stringPreferencesKey("export_format")
        val theme = stringPreferencesKey("theme")
        val darkMode = stringPreferencesKey("dark_mode")
        val deckSort = stringPreferencesKey("deck_sort")
        val groupBasics = booleanPreferencesKey("group_basics")
        val offlineGeneration = intPreferencesKey("offline_generation")
        val offlineUpdatedAt = stringPreferencesKey("offline_updated_at")
        val offlineCount = intPreferencesKey("offline_count")
        val offlineImportedAt = longPreferencesKey("offline_imported_at")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p -> p.toSettings() }

    suspend fun current(): Settings = settings.first()

    private fun Preferences.toSettings(): Settings {
        val gen = this[Keys.offlineGeneration] ?: 0
        val count = this[Keys.offlineCount] ?: 0
        return Settings(
            sensitivity = this[Keys.sensitivity]?.let { runCatching { Sensitivity.valueOf(it) }.getOrNull() } ?: Sensitivity.BALANCED,
            sound = this[Keys.sound] ?: true,
            haptics = this[Keys.haptics] ?: true,
            groupBasicLands = this[Keys.groupBasics] ?: true,
            wifiOnlyDownload = this[Keys.wifiOnly] ?: true,
            exportFormat = this[Keys.exportFormat]?.let { runCatching { ExportFormat.valueOf(it) }.getOrNull() } ?: ExportFormat.CSV,
            theme = this[Keys.theme]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() } ?: AppTheme.DEFAULT,
            deckSort = this[Keys.deckSort]?.let { runCatching { DeckSort.valueOf(it) }.getOrNull() } ?: DeckSort.RECENT,
            darkMode = this[Keys.darkMode]?.let { runCatching { DarkMode.valueOf(it) }.getOrNull() } ?: DarkMode.SYSTEM,
            offline = if (gen > 0 && count > 0) {
                OfflineDataInfo(gen, this[Keys.offlineUpdatedAt].orEmpty(), count, this[Keys.offlineImportedAt] ?: 0L)
            } else {
                null
            },
        )
    }

    suspend fun setSensitivity(s: Sensitivity) = context.dataStore.edit { it[Keys.sensitivity] = s.name }
    suspend fun setSound(on: Boolean) = context.dataStore.edit { it[Keys.sound] = on }
    suspend fun setHaptics(on: Boolean) = context.dataStore.edit { it[Keys.haptics] = on }
    suspend fun setGroupBasicLands(on: Boolean) = context.dataStore.edit { it[Keys.groupBasics] = on }
    suspend fun setWifiOnly(on: Boolean) = context.dataStore.edit { it[Keys.wifiOnly] = on }
    suspend fun setTheme(t: AppTheme) = context.dataStore.edit { it[Keys.theme] = t.name }
    suspend fun setDeckSort(v: DeckSort) = context.dataStore.edit { it[Keys.deckSort] = v.name }
    suspend fun setDarkMode(m: DarkMode) = context.dataStore.edit { it[Keys.darkMode] = m.name }
    suspend fun setExportFormat(f: ExportFormat) = context.dataStore.edit { it[Keys.exportFormat] = f.name }

    suspend fun lastOfflineGeneration(): Int = context.dataStore.data.first()[Keys.offlineGeneration] ?: 0

    suspend fun setOfflineData(info: OfflineDataInfo?) = context.dataStore.edit {
        if (info == null) {
            it[Keys.offlineCount] = 0
        } else {
            it[Keys.offlineGeneration] = info.generation
            it[Keys.offlineUpdatedAt] = info.scryfallUpdatedAt
            it[Keys.offlineCount] = info.cardCount
            it[Keys.offlineImportedAt] = info.importedAt
        }
    }
}

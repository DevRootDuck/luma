package com.luma.camera.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "luma_settings")

/** Persistência das preferências com DataStore. */
class SettingsRepository(private val store: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }
        .distinctUntilChanged()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs ->
            val updated = transform(prefs.toSettings())
            prefs[Keys.PHOTO_RES] = updated.photoResolution.name
            prefs[Keys.VIDEO_QUALITY] = updated.videoQuality.name
            prefs[Keys.LIVE_DURATION] = updated.liveDurationSec
            prefs[Keys.LIVE_AUDIO] = updated.liveAudio
            prefs[Keys.SHUTTER_SOUND] = updated.shutterSound
            prefs[Keys.GRID] = updated.gridEnabled
            prefs[Keys.TIMER] = updated.timer.name
            prefs[Keys.DEFAULT_FLASH] = updated.defaultFlash.name
            prefs[Keys.AUTO_SAVE] = updated.autoSave
            prefs[Keys.SAVE_TO_SYSTEM] = updated.saveToSystemGallery
            prefs[Keys.THEME] = updated.themeMode.name
            prefs[Keys.HAPTICS] = updated.haptics
        }
    }

    private object Keys {
        val PHOTO_RES = stringPreferencesKey("photo_resolution")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val LIVE_DURATION = intPreferencesKey("live_duration_sec")
        val LIVE_AUDIO = booleanPreferencesKey("live_audio")
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val GRID = booleanPreferencesKey("grid")
        val TIMER = stringPreferencesKey("timer")
        val DEFAULT_FLASH = stringPreferencesKey("default_flash")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val SAVE_TO_SYSTEM = booleanPreferencesKey("save_to_system_gallery")
        val THEME = stringPreferencesKey("theme")
        val HAPTICS = booleanPreferencesKey("haptics")
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            photoResolution = enumOrDefault(this[Keys.PHOTO_RES], d.photoResolution),
            videoQuality = enumOrDefault(this[Keys.VIDEO_QUALITY], d.videoQuality),
            liveDurationSec = (this[Keys.LIVE_DURATION] ?: d.liveDurationSec)
                .takeIf { it in AppSettings.LIVE_DURATIONS } ?: d.liveDurationSec,
            liveAudio = this[Keys.LIVE_AUDIO] ?: d.liveAudio,
            shutterSound = this[Keys.SHUTTER_SOUND] ?: d.shutterSound,
            gridEnabled = this[Keys.GRID] ?: d.gridEnabled,
            timer = enumOrDefault(this[Keys.TIMER], d.timer),
            defaultFlash = enumOrDefault(this[Keys.DEFAULT_FLASH], d.defaultFlash),
            autoSave = this[Keys.AUTO_SAVE] ?: d.autoSave,
            saveToSystemGallery = this[Keys.SAVE_TO_SYSTEM] ?: d.saveToSystemGallery,
            themeMode = enumOrDefault(this[Keys.THEME], d.themeMode),
            haptics = this[Keys.HAPTICS] ?: d.haptics,
        )
    }
}

internal inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default

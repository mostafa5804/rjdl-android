package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import com.example.data.model.AudioQuality
import com.example.data.model.EqPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.userPrefsDataStore by preferencesDataStore(name = "rj_dl_preferences")

data class UserPrefsSnapshot(
    val quality: AudioQuality = AudioQuality.Q128,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val podcastSpeed: Float = 1.0f,
    val eqPreset: EqPreset = EqPreset.NORMAL,
    val bassBoostStrength: Int = 0
)

class UserPreferences(context: Context) {
    private val dataStore = context.applicationContext.userPrefsDataStore

    private object Keys {
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PODCAST_SPEED = floatPreferencesKey("podcast_speed")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
    }

    val preferencesFlow: Flow<UserPrefsSnapshot> = dataStore.data.map { prefs ->
        UserPrefsSnapshot(
            quality = AudioQuality.fromKbps(prefs[Keys.AUDIO_QUALITY]),
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            podcastSpeed = (prefs[Keys.PODCAST_SPEED] ?: 1.0f).coerceIn(0.75f, 2.0f),
            eqPreset = EqPreset.fromId(prefs[Keys.EQ_PRESET]),
            bassBoostStrength = (prefs[Keys.BASS_BOOST] ?: 0).coerceIn(0, 1000)
        )
    }

    suspend fun getSnapshot(): UserPrefsSnapshot = preferencesFlow.first()

    suspend fun setQuality(quality: AudioQuality) {
        dataStore.edit { it[Keys.AUDIO_QUALITY] = quality.kbps }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setPodcastSpeed(speed: Float) {
        dataStore.edit { it[Keys.PODCAST_SPEED] = speed.coerceIn(0.75f, 2.0f) }
    }

    suspend fun setEqPreset(preset: EqPreset) {
        dataStore.edit { it[Keys.EQ_PRESET] = preset.id }
    }

    suspend fun setBassBoostStrength(strength: Int) {
        dataStore.edit { it[Keys.BASS_BOOST] = strength.coerceIn(0, 1000) }
    }
}

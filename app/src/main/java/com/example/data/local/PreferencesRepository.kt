package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voiceSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulsevoice_settings"
)

enum class SpeedMode(val label: String, val subtitle: String) {
    ULTRA_FAST("Ultra-Fast", "Flash-Lite instant streaming (<300ms target)"),
    BALANCED("Balanced", "Hydrogen intelligence + automatic fast failover")
}

data class VoiceSettings(
    val speedMode: SpeedMode = SpeedMode.ULTRA_FAST,
    val speakReplies: Boolean = true,
    val speechRate: Float = 1.15f,
    val continuousConversation: Boolean = false,
    val forceOfflineMode: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val SPEED_MODE = stringPreferencesKey("speed_mode")
        val SPEAK_REPLIES = booleanPreferencesKey("speak_replies")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val CONTINUOUS = booleanPreferencesKey("continuous_conversation")
        val FORCE_OFFLINE = booleanPreferencesKey("force_offline_mode")
    }

    val settingsFlow: Flow<VoiceSettings> = context.voiceSettingsDataStore.data.map { prefs ->
        val modeName = prefs[Keys.SPEED_MODE] ?: SpeedMode.ULTRA_FAST.name
        val mode = SpeedMode.entries.firstOrNull { it.name == modeName } ?: SpeedMode.ULTRA_FAST
        VoiceSettings(
            speedMode = mode,
            speakReplies = prefs[Keys.SPEAK_REPLIES] ?: true,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.15f,
            continuousConversation = prefs[Keys.CONTINUOUS] ?: false,
            forceOfflineMode = prefs[Keys.FORCE_OFFLINE] ?: false
        )
    }

    suspend fun setSpeedMode(mode: SpeedMode) {
        context.voiceSettingsDataStore.edit { it[Keys.SPEED_MODE] = mode.name }
    }

    suspend fun setSpeakReplies(enabled: Boolean) {
        context.voiceSettingsDataStore.edit { it[Keys.SPEAK_REPLIES] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.voiceSettingsDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.8f, 1.8f) }
    }

    suspend fun setContinuousConversation(enabled: Boolean) {
        context.voiceSettingsDataStore.edit { it[Keys.CONTINUOUS] = enabled }
    }

    suspend fun setForceOfflineMode(enabled: Boolean) {
        context.voiceSettingsDataStore.edit { it[Keys.FORCE_OFFLINE] = enabled }
    }
}

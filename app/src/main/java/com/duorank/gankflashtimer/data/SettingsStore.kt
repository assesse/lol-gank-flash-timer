package com.duorank.gankflashtimer.data

import android.content.Context
import com.duorank.gankflashtimer.domain.AlertMode
import com.duorank.gankflashtimer.domain.TeamSide
import com.duorank.gankflashtimer.domain.VoiceSensitivity
import com.duorank.gankflashtimer.domain.VoiceTone

data class AppSettings(
    val geminiApiKey: String = "",
    val geminiModel: String = "",
    val riotApiKey: String = SettingsStore.DEFAULT_RIOT_API_KEY,
    val riotKeyUpdatedAtMs: Long = 0L,
    val myRiotId: String = "",
    val riotPlatform: String = "kr",
    val teamSide: TeamSide = TeamSide.BLUE,
    val alertMode: AlertMode = AlertMode.SOUND_VIBRATE,
    val voiceTone: VoiceTone = VoiceTone.FEMALE,
    val autoSaveVoiceClips: Boolean = true,
    val voiceSensitivity: VoiceSensitivity = VoiceSensitivity.BALANCED
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("lol_timer_prefs", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val storedRiotKey = if (prefs.contains(KEY_RIOT_API_KEY)) {
            prefs.getString(KEY_RIOT_API_KEY, "") ?: ""
        } else {
            DEFAULT_RIOT_API_KEY
        }
        val sideName = prefs.getString(KEY_TEAM_SIDE, TeamSide.BLUE.name) ?: TeamSide.BLUE.name
        val alertName = prefs.getString(KEY_ALERT_MODE, AlertMode.SOUND_VIBRATE.name) ?: AlertMode.SOUND_VIBRATE.name
        val toneName = prefs.getString(KEY_VOICE_TONE, VoiceTone.FEMALE.name) ?: VoiceTone.FEMALE.name
        val sensName = prefs.getString(KEY_VOICE_SENSITIVITY, VoiceSensitivity.BALANCED.name) ?: VoiceSensitivity.BALANCED.name

        return AppSettings(
            geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "") ?: "",
            geminiModel = prefs.getString(KEY_GEMINI_MODEL, "") ?: "",
            riotApiKey = storedRiotKey,
            riotKeyUpdatedAtMs = prefs.getLong(KEY_RIOT_KEY_UPDATED_AT, 0L),
            myRiotId = prefs.getString(KEY_MY_RIOT_ID, "") ?: "",
            riotPlatform = prefs.getString(KEY_RIOT_PLATFORM, "kr") ?: "kr",
            teamSide = runCatching { TeamSide.valueOf(sideName) }.getOrDefault(TeamSide.BLUE),
            alertMode = runCatching { AlertMode.valueOf(alertName) }.getOrDefault(AlertMode.SOUND_VIBRATE),
            voiceTone = runCatching { VoiceTone.valueOf(toneName) }.getOrDefault(VoiceTone.FEMALE),
            autoSaveVoiceClips = prefs.getBoolean(KEY_AUTO_SAVE_VOICE_CLIPS, true),
            voiceSensitivity = runCatching { VoiceSensitivity.valueOf(sensName) }.getOrDefault(VoiceSensitivity.BALANCED)
        )
    }

    fun saveApiSettings(
        geminiApiKey: String,
        geminiModel: String,
        riotApiKey: String,
        myRiotId: String,
        riotPlatform: String
    ) {
        val prevRiotKey = prefs.getString(KEY_RIOT_API_KEY, "") ?: ""
        val cleanRiotKey = riotApiKey.trim()
        val editor = prefs.edit()
            .putString(KEY_GEMINI_API_KEY, geminiApiKey.trim())
            .putString(KEY_GEMINI_MODEL, geminiModel.trim())
            .putString(KEY_RIOT_API_KEY, cleanRiotKey)
            .putString(KEY_MY_RIOT_ID, myRiotId.trim())
            .putString(KEY_RIOT_PLATFORM, riotPlatform.trim().lowercase().ifEmpty { "kr" })
        if (cleanRiotKey != prevRiotKey) {
            editor.putLong(
                KEY_RIOT_KEY_UPDATED_AT,
                if (cleanRiotKey.isNotEmpty()) System.currentTimeMillis() else 0L
            )
        }
        editor.apply()
    }

    fun saveRiotApiKey(
        riotApiKey: String,
        updatedAtMs: Long = System.currentTimeMillis()
    ) {
        val cleanRiotKey = riotApiKey.trim()
        prefs.edit()
            .putString(KEY_RIOT_API_KEY, cleanRiotKey)
            .putLong(KEY_RIOT_KEY_UPDATED_AT, if (cleanRiotKey.isNotEmpty()) updatedAtMs else 0L)
            .apply()
    }

    fun saveTeamSide(teamSide: TeamSide) {
        prefs.edit().putString(KEY_TEAM_SIDE, teamSide.name).apply()
    }

    fun saveAlertMode(alertMode: AlertMode) {
        prefs.edit().putString(KEY_ALERT_MODE, alertMode.name).apply()
    }

    fun saveVoiceTone(voiceTone: VoiceTone) {
        prefs.edit().putString(KEY_VOICE_TONE, voiceTone.name).apply()
    }

    fun saveAutoSaveVoiceClips(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SAVE_VOICE_CLIPS, enabled).apply()
    }

    fun saveVoiceSensitivity(sensitivity: VoiceSensitivity) {
        prefs.edit().putString(KEY_VOICE_SENSITIVITY, sensitivity.name).apply()
    }

    companion object {
        const val DEFAULT_RIOT_API_KEY = ""

        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_RIOT_API_KEY = "riot_api_key"
        private const val KEY_RIOT_KEY_UPDATED_AT = "riot_key_updated_at"
        private const val KEY_MY_RIOT_ID = "my_riot_id"
        private const val KEY_RIOT_PLATFORM = "riot_platform"
        private const val KEY_TEAM_SIDE = "team_side"
        private const val KEY_ALERT_MODE = "alert_mode"
        private const val KEY_VOICE_TONE = "voice_tone"
        private const val KEY_AUTO_SAVE_VOICE_CLIPS = "auto_save_voice_clips"
        private const val KEY_VOICE_SENSITIVITY = "voice_sensitivity"
    }
}

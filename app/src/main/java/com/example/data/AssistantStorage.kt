package com.example.data

import android.content.Context
import com.example.model.AiProvider
import com.example.model.AssistantSettings
import com.example.model.GeminiVoiceProfile
import com.example.model.MoodChoice
import com.example.model.NoteItem
import com.example.model.VoicePreset
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AssistantStorage(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AssistantSettings {
        val providerRaw = prefs.getString(KEY_PROVIDER, AiProvider.BUILT_IN_GEMINI.name)
        val provider = runCatching { AiProvider.valueOf(providerRaw ?: "") }
            .getOrDefault(AiProvider.BUILT_IN_GEMINI)

        val presetRaw = prefs.getString(KEY_VOICE_PRESET, VoicePreset.SWEET_FEMALE.name)
        val voicePreset = runCatching { VoicePreset.valueOf(presetRaw ?: "") }
            .getOrDefault(VoicePreset.SWEET_FEMALE)

        val geminiVoiceRaw = prefs.getString(KEY_GEMINI_VOICE, GeminiVoiceProfile.AOEDE.name)
        val geminiVoice = runCatching { GeminiVoiceProfile.valueOf(geminiVoiceRaw ?: "") }
            .getOrDefault(GeminiVoiceProfile.AOEDE)

        val moodRaw = prefs.getString(KEY_MOOD, MoodChoice.LOVE.name)
        val mood = runCatching { MoodChoice.valueOf(moodRaw ?: "") }
            .getOrDefault(MoodChoice.LOVE)

        return AssistantSettings(
            userName = prefs.getString(KEY_USER_NAME, AssistantSettings.DEFAULT_USER_NAME)
                ?.takeIf { it.isNotBlank() } ?: AssistantSettings.DEFAULT_USER_NAME,
            weatherCity = prefs.getString(KEY_WEATHER_CITY, AssistantSettings.DEFAULT_CITY)
                ?.takeIf { it.isNotBlank() } ?: AssistantSettings.DEFAULT_CITY,
            mood = mood,
            provider = provider,
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            baseUrl = prefs.getString(KEY_BASE_URL, AssistantSettings.DEFAULT_BASE_URL)
                ?.takeIf { it.isNotBlank() } ?: AssistantSettings.DEFAULT_BASE_URL,
            model = prefs.getString(KEY_MODEL, AssistantSettings.DEFAULT_MODEL)
                ?.takeIf { it.isNotBlank() } ?: AssistantSettings.DEFAULT_MODEL,
            speechLangTag = prefs.getString(KEY_SPEECH_LANG, AssistantSettings.LANG_BN_BD)
                ?.takeIf { it.isNotBlank() } ?: AssistantSettings.LANG_BN_BD,
            autoSpeak = prefs.getBoolean(KEY_AUTO_SPEAK, true),
            wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD_ENABLED, false),
            useGeminiVoice = prefs.getBoolean(KEY_USE_GEMINI_VOICE, true),
            geminiVoiceProfile = geminiVoice,
            voicePreset = voicePreset,
            voiceName = prefs.getString(KEY_VOICE_NAME, "") ?: "",
            voicePitch = prefs.getFloat(KEY_VOICE_PITCH, voicePreset.pitch).coerceIn(0.6f, 1.5f),
            voiceSpeed = prefs.getFloat(KEY_VOICE_SPEED, voicePreset.speed).coerceIn(0.6f, 1.5f)
        )
    }

    fun saveSettings(settings: AssistantSettings) {
        prefs.edit()
            .putString(KEY_USER_NAME, settings.userName.trim().ifBlank { AssistantSettings.DEFAULT_USER_NAME })
            .putString(KEY_WEATHER_CITY, settings.weatherCity.trim().ifBlank { AssistantSettings.DEFAULT_CITY })
            .putString(KEY_MOOD, settings.mood.name)
            .putString(KEY_PROVIDER, settings.provider.name)
            .putString(KEY_API_KEY, settings.apiKey.trim())
            .putString(
                KEY_BASE_URL,
                settings.baseUrl.trim().ifBlank { AssistantSettings.DEFAULT_BASE_URL }
            )
            .putString(
                KEY_MODEL,
                settings.model.trim().ifBlank { AssistantSettings.DEFAULT_MODEL }
            )
            .putString(KEY_SPEECH_LANG, settings.speechLangTag)
            .putBoolean(KEY_AUTO_SPEAK, settings.autoSpeak)
            .putBoolean(KEY_WAKE_WORD_ENABLED, settings.wakeWordEnabled)
            .putBoolean(KEY_USE_GEMINI_VOICE, settings.useGeminiVoice)
            .putString(KEY_GEMINI_VOICE, settings.geminiVoiceProfile.name)
            .putString(KEY_VOICE_PRESET, settings.voicePreset.name)
            .putString(KEY_VOICE_NAME, settings.voiceName)
            .putFloat(KEY_VOICE_PITCH, settings.voicePitch.coerceIn(0.6f, 1.5f))
            .putFloat(KEY_VOICE_SPEED, settings.voiceSpeed.coerceIn(0.6f, 1.5f))
            .apply()
    }

    fun loadNotes(): List<NoteItem> {
        val raw = prefs.getString(KEY_NOTES, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    when (item) {
                        is JSONObject -> {
                            val text = item.optString("text").trim()
                            if (text.isNotEmpty()) {
                                add(
                                    NoteItem(
                                        id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                                        text = text,
                                        createdAtMs = item.optLong("createdAtMs", System.currentTimeMillis())
                                    )
                                )
                            }
                        }
                        is String -> {
                            val text = item.trim()
                            if (text.isNotEmpty()) {
                                add(NoteItem(text = text))
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveNotes(notes: List<NoteItem>) {
        val arr = JSONArray()
        notes.forEach { note ->
            arr.put(
                JSONObject().apply {
                    put("id", note.id)
                    put("text", note.text)
                    put("createdAtMs", note.createdAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    fun addNote(text: String): List<NoteItem> {
        val updated = listOf(NoteItem(text = text.trim())) + loadNotes()
        saveNotes(updated)
        return updated
    }

    fun deleteNote(noteId: String): List<NoteItem> {
        val updated = loadNotes().filterNot { it.id == noteId }
        saveNotes(updated)
        return updated
    }

    fun clearNotes(): List<NoteItem> {
        saveNotes(emptyList())
        return emptyList()
    }

    companion object {
        private const val PREFS_NAME = "assistant"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_WEATHER_CITY = "weather_city"
        private const val KEY_MOOD = "user_mood"
        private const val KEY_PROVIDER = "ai_provider"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_MODEL = "model"
        private const val KEY_SPEECH_LANG = "speech_lang"
        private const val KEY_AUTO_SPEAK = "auto_speak"
        private const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"
        private const val KEY_USE_GEMINI_VOICE = "use_gemini_voice"
        private const val KEY_GEMINI_VOICE = "gemini_voice_profile"
        private const val KEY_VOICE_PRESET = "voice_preset"
        private const val KEY_VOICE_NAME = "voice_name"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_NOTES = "notes"
    }
}

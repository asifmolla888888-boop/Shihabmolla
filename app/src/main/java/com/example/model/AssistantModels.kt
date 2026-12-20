package com.example.model

import android.graphics.Bitmap
import java.util.UUID

enum class MessageSender {
    USER,
    ASSISTANT
}

enum class CommandKind {
    GENERAL,
    AI,
    VISION,
    FILE,
    TIME,
    DATE,
    WEATHER,
    NOTE_SAVED,
    NOTE_LIST,
    CALC,
    SEARCH,
    APP_OPEN,
    URL_OPEN,
    ERROR
}

data class MessageAttachment(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long = 0L,
    val isImage: Boolean = mimeType.startsWith("image/", ignoreCase = true),
    val previewBitmap: Bitmap? = null,
    val bytes: ByteArray? = null
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val kind: CommandKind = CommandKind.GENERAL,
    val timestampMs: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val sourceBadge: String? = null,
    val isError: Boolean = false,
    val retryPrompt: String? = null,
    val attachment: MessageAttachment? = null
)

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

enum class AiProvider {
    BUILT_IN_GEMINI,
    CUSTOM_OPENAI
}

enum class GeminiVoiceProfile(
    val apiVoiceName: String,
    val isFemale: Boolean
) {
    AOEDE("Aoede", true),
    LEDA("Leda", true),
    ZEPHYR("Zephyr", true),
    KORE("Kore", true),
    PUCK("Puck", false),
    CHARON("Charon", false)
}

enum class VoicePreset(
    val pitch: Float,
    val speed: Float
) {
    SWEET_FEMALE(pitch = 1.16f, speed = 0.95f),
    NATURAL_FEMALE(pitch = 1.04f, speed = 0.98f),
    SOFT_CALM(pitch = 1.00f, speed = 0.86f),
    CHEERFUL(pitch = 1.24f, speed = 1.05f),
    DEEP(pitch = 0.82f, speed = 0.95f),
    CUSTOM(pitch = 1.16f, speed = 0.95f)
}

data class VoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isFemaleHint: Boolean,
    val isMatchingLang: Boolean
)

data class WeatherInfo(
    val city: String,
    val temperatureC: Int,
    val humidityPercent: Int,
    val conditionLabel: String,
    val weatherCode: Int
)

enum class ActiveTab {
    HOME,
    CHAT
}

enum class MoodChoice(val titleBn: String, val subtitleBn: String) {
    HAPPY("খুশি আছি", "সব দারুণ"),
    LOVE("ভালোবাসা", "মন ভালো"),
    CALM("শান্ত", "রিল্যাক্স"),
    STUDY("পড়াশোনা", "মনোযোগী"),
    TIRED("ক্লান্ত", "বিশ্রাম চাই")
}

data class AssistantSettings(
    val userName: String = DEFAULT_USER_NAME,
    val weatherCity: String = DEFAULT_CITY,
    val mood: MoodChoice = MoodChoice.LOVE,
    val provider: AiProvider = AiProvider.BUILT_IN_GEMINI,
    val apiKey: String = "",
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    val speechLangTag: String = LANG_BN_BD,
    val autoSpeak: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val useGeminiVoice: Boolean = true,
    val geminiVoiceProfile: GeminiVoiceProfile = GeminiVoiceProfile.AOEDE,
    val voicePreset: VoicePreset = VoicePreset.SWEET_FEMALE,
    val voiceName: String = "",
    val voicePitch: Float = VoicePreset.SWEET_FEMALE.pitch,
    val voiceSpeed: Float = VoicePreset.SWEET_FEMALE.speed
) {
    companion object {
        const val DEFAULT_USER_NAME = "Shihab"
        const val DEFAULT_CITY = "Dhaka"
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_MODEL = "gpt-4o-mini"
        const val LANG_BN_BD = "bn-BD"
        const val LANG_EN_US = "en-US"
    }
}

enum class ActiveSheet {
    NONE,
    SETTINGS,
    NOTES,
    CAMERA
}

data class AssistantUiState(
    val activeTab: ActiveTab = ActiveTab.HOME,
    val messages: List<ChatMessage> = emptyList(),
    val notes: List<NoteItem> = emptyList(),
    val settings: AssistantSettings = AssistantSettings(),
    val weather: WeatherInfo? = null,
    val isWeatherLoading: Boolean = false,
    val batteryPercent: Int = -1,
    val isBatteryCharging: Boolean = false,
    val isTorchOn: Boolean = false,
    val pendingAttachment: MessageAttachment? = null,
    val availableVoices: List<VoiceOption> = emptyList(),
    val activeVoiceLabel: String = "",
    val isProcessing: Boolean = false,
    val isSpeaking: Boolean = false,
    val isGeneratingVoice: Boolean = false,
    val speakingMessageId: String? = null,
    val isWakeListening: Boolean = false,
    val isAwaitingWakeCommand: Boolean = false,
    val ttsReady: Boolean = false,
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val statusBanner: String? = null
)

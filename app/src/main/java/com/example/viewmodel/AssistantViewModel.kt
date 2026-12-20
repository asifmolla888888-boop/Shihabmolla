package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AssistantStorage
import com.example.engine.AiClient
import com.example.engine.AiStreamEvent
import com.example.engine.AssistantEngine
import com.example.engine.AttachmentHelper
import com.example.engine.CommandOutcome
import com.example.engine.GeminiVoicePlayer
import com.example.engine.WakeWordManager
import com.example.engine.WeatherRepository
import com.example.model.ActiveSheet
import com.example.model.ActiveTab
import com.example.model.AiProvider
import com.example.model.AssistantSettings
import com.example.model.AssistantUiState
import com.example.model.ChatMessage
import com.example.model.CommandKind
import com.example.model.GeminiVoiceProfile
import com.example.model.MessageAttachment
import com.example.model.MessageSender
import com.example.model.MoodChoice
import com.example.model.VoiceOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val TAG = "AssistantViewModel"

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = AssistantStorage(application)
    private val engine = AssistantEngine(application, storage)
    private val aiClient = AiClient()
    private val geminiVoicePlayer = GeminiVoicePlayer(application)
    private val weatherRepository = WeatherRepository()

    private val _uiState = MutableStateFlow(
        AssistantUiState(
            notes = storage.loadNotes(),
            settings = storage.loadSettings()
        )
    )
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private var tts: TextToSpeech? = null
    private var activeAiJob: Job? = null
    private var activeVoiceJob: Job? = null
    private var cachedVoices: List<Voice> = emptyList()
    private var isAppInForeground: Boolean = true
    private var pendingFollowUpAfterSpeak: Boolean = false

    private var onRequestCameraPermission: (() -> Unit)? = null

    fun registerCameraPermissionRequester(requester: () -> Unit) {
        onRequestCameraPermission = requester
    }

    private val wakeWordManager = WakeWordManager(
        context = application,
        onWakeOnly = { handleWakeOnlyDetected() },
        onCommand = { spokenCommand ->
            _uiState.update { it.copy(isAwaitingWakeCommand = false) }
            submitQuery(spokenCommand)
        },
        onListeningChanged = { listening ->
            _uiState.update { it.copy(isWakeListening = listening) }
        },
        onErrorNotice = { notice ->
            _uiState.update {
                val updatedSettings = if (notice.contains("পারমিশন")) {
                    it.settings.copy(wakeWordEnabled = false).also(storage::saveSettings)
                } else {
                    it.settings
                }
                it.copy(
                    settings = updatedSettings,
                    isWakeListening = false,
                    isAwaitingWakeCommand = false,
                    statusBanner = notice
                )
            }
        }
    )

    init {
        initTextToSpeech()
        refreshBatteryState()
        refreshWeather()
    }

    fun selectTab(tab: ActiveTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun refreshBatteryState() {
        val (pct, charging) = engine.phoneController.getBatteryInfo()
        _uiState.update {
            it.copy(
                batteryPercent = pct,
                isBatteryCharging = charging,
                isTorchOn = engine.phoneController.isTorchOn()
            )
        }
    }

    fun refreshWeather(forceCity: String? = null) {
        val city = (forceCity ?: _uiState.value.settings.weatherCity).trim().ifBlank {
            AssistantSettings.DEFAULT_CITY
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isWeatherLoading = true) }
            val result = weatherRepository.fetchWeatherForCity(city)
            _uiState.update {
                it.copy(
                    weather = result ?: it.weather,
                    isWeatherLoading = false
                )
            }
        }
    }

    fun cycleMood() {
        val current = _uiState.value.settings
        val entries = MoodChoice.entries
        val next = entries[(entries.indexOf(current.mood) + 1) % entries.size]
        val updated = current.copy(mood = next)
        storage.saveSettings(updated)
        _uiState.update { it.copy(settings = updated) }
    }

    fun toggleTorch() {
        val nextEnable = !engine.phoneController.isTorchOn()
        val outcome = engine.phoneController.setFlashlight(nextEnable)
        _uiState.update {
            it.copy(
                isTorchOn = engine.phoneController.isTorchOn(),
                statusBanner = outcome.text
            )
        }
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(getApplication()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                cachedVoices = runCatching { tts?.voices?.toList().orEmpty() }.getOrDefault(emptyList())
                refreshVoiceCatalogAndApply(_uiState.value.settings)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        wakeWordManager.pause()
                        _uiState.update {
                            it.copy(
                                isSpeaking = true,
                                isGeneratingVoice = false,
                                speakingMessageId = utteranceId
                            )
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        handleTtsFinished(utteranceId)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        handleTtsFinished(utteranceId)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        handleTtsFinished(utteranceId)
                    }
                })
                _uiState.update { it.copy(ttsReady = true) }
            }
        }
    }

    private fun handleTtsFinished(utteranceId: String?) {
        val followUp = pendingFollowUpAfterSpeak && utteranceId != PREVIEW_UTTERANCE_ID
        pendingFollowUpAfterSpeak = false
        _uiState.update {
            it.copy(
                isSpeaking = false,
                isGeneratingVoice = false,
                speakingMessageId = null,
                isAwaitingWakeCommand = followUp && it.settings.wakeWordEnabled
            )
        }
        if (isAppInForeground && _uiState.value.settings.wakeWordEnabled) {
            wakeWordManager.setAwaitingFollowUp(followUp)
            wakeWordManager.resume()
        }
    }

    private fun handleWakeOnlyDetected() {
        val currentSettings = _uiState.value.settings
        val replyText = engine.nextWakeReply(currentSettings.speechLangTag)
        val userMsg = ChatMessage(
            sender = MessageSender.USER,
            text = if (currentSettings.speechLangTag.startsWith("en", ignoreCase = true)) {
                "Hello Mim"
            } else {
                "হেলো মিম"
            }
        )
        val assistantMsg = ChatMessage(
            sender = MessageSender.ASSISTANT,
            text = replyText,
            kind = CommandKind.GENERAL,
            sourceBadge = "মিম"
        )
        _uiState.update {
            it.copy(
                activeTab = ActiveTab.CHAT,
                messages = it.messages + userMsg + assistantMsg,
                statusBanner = null,
                isAwaitingWakeCommand = true
            )
        }
        pendingFollowUpAfterSpeak = currentSettings.wakeWordEnabled
        speakMessage(assistantMsg.id, replyText)
    }

    private fun refreshVoiceCatalogAndApply(settings: AssistantSettings) {
        val engineTts = tts ?: return
        val targetLangPrefix = if (settings.speechLangTag.startsWith("en", ignoreCase = true)) "en" else "bn"

        val sortedVoices = cachedVoices
            .filter { voice ->
                voice.locale != null && !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }
            .sortedWith(
                compareByDescending<Voice> { it.locale.language.equals(targetLangPrefix, ignoreCase = true) }
                    .thenByDescending { it.locale.toLanguageTag().equals(settings.speechLangTag, ignoreCase = true) }
                    .thenByDescending { isFemaleVoiceHint(it.name) }
                    .thenBy { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
                    .thenBy { it.name }
            )

        val options = buildVoiceOptions(sortedVoices, targetLangPrefix)
        val chosenVoice = resolveVoice(
            voiceName = settings.voiceName,
            langTag = settings.speechLangTag,
            voices = sortedVoices
        )

        applyVoiceAndTone(
            engineTts = engineTts,
            voice = chosenVoice,
            langTag = settings.speechLangTag,
            pitch = settings.voicePitch,
            speed = settings.voiceSpeed
        )

        val activeLabel = if (settings.useGeminiVoice) {
            settings.geminiVoiceProfile.apiVoiceName
        } else {
            chosenVoice?.let { v ->
                options.firstOrNull { it.name == v.name }?.displayLabel
            } ?: "Device TTS"
        }

        _uiState.update {
            it.copy(
                availableVoices = options,
                activeVoiceLabel = activeLabel
            )
        }
    }

    private fun buildVoiceOptions(voices: List<Voice>, targetLangPrefix: String): List<VoiceOption> {
        val counters = mutableMapOf<String, Int>()
        return voices.map { voice ->
            val locale = voice.locale
            val langCode = locale.language.lowercase(Locale.ROOT)
            val region = locale.country.uppercase(Locale.ROOT).takeIf { it.isNotBlank() }
            val femaleHint = isFemaleVoiceHint(voice.name)
            val maleHint = isMaleVoiceHint(voice.name)
            val matchingLang = langCode == targetLangPrefix

            val baseLangLabel = when (langCode) {
                "bn" -> if (region == "BD") "বাংলা (BD)" else if (region == "IN") "বাংলা (IN)" else "বাংলা"
                "en" -> if (region.isNullOrBlank()) "English" else "English ($region)"
                "hi" -> "হিন্দি"
                else -> locale.getDisplayLanguage(Locale.forLanguageTag("bn-BD"))
                    .ifBlank { locale.toLanguageTag() }
            }
            val genderTag = when {
                femaleHint -> "নারী কণ্ঠ"
                maleHint -> "পুরুষ কণ্ঠ"
                else -> "ভয়েস"
            }
            val counterKey = "$baseLangLabel-$genderTag"
            val index = (counters[counterKey] ?: 0) + 1
            counters[counterKey] = index
            val offlineNote = if (voice.isNetworkConnectionRequired) " • অনলাইন" else ""
            VoiceOption(
                name = voice.name,
                displayLabel = "$baseLangLabel • $genderTag $index$offlineNote",
                localeTag = locale.toLanguageTag(),
                isFemaleHint = femaleHint,
                isMatchingLang = matchingLang
            )
        }
    }

    private fun resolveVoice(
        voiceName: String,
        langTag: String,
        voices: List<Voice> = cachedVoices
    ): Voice? {
        if (voiceName.isNotBlank()) {
            voices.firstOrNull { it.name == voiceName }?.let { return it }
        }
        val langPrefix = if (langTag.startsWith("en", ignoreCase = true)) "en" else "bn"
        val matching = voices.filter {
            it.locale != null &&
                it.locale.language.equals(langPrefix, ignoreCase = true) &&
                !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }
        return matching.firstOrNull {
            it.locale.toLanguageTag().equals(langTag, ignoreCase = true) && isFemaleVoiceHint(it.name)
        } ?: matching.firstOrNull {
            isFemaleVoiceHint(it.name)
        } ?: matching.firstOrNull {
            !isMaleVoiceHint(it.name)
        } ?: matching.firstOrNull()
    }

    private fun applyVoiceAndTone(
        engineTts: TextToSpeech,
        voice: Voice?,
        langTag: String,
        pitch: Float,
        speed: Float
    ) {
        if (voice != null) {
            runCatching { engineTts.voice = voice }
        } else {
            val desired = Locale.forLanguageTag(langTag)
            val result = engineTts.setLanguage(desired)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engineTts.setLanguage(Locale.forLanguageTag("bn-IN"))
                    .takeIf { it == TextToSpeech.LANG_MISSING_DATA || it == TextToSpeech.LANG_NOT_SUPPORTED }
                    ?.let { engineTts.setLanguage(Locale.US) }
            }
        }
        engineTts.setPitch(pitch.coerceIn(0.6f, 1.5f))
        engineTts.setSpeechRate(speed.coerceIn(0.6f, 1.5f))
    }

    private fun isFemaleVoiceHint(voiceName: String): Boolean {
        val n = voiceName.lowercase(Locale.ROOT)
        if (n.contains("female") || n.contains("woman") || n.contains("girl")) return true
        val knownFemaleTokens = listOf(
            "bna", "bnb", "sfg", "tpf", "iom", "iol", "iog", "iob", "rjs",
            "x-bn-r-bna", "x-bn-local", "x-sfg", "wavenet-a", "wavenet-c", "wavenet-e", "wavenet-f",
            "standard-a", "standard-c", "standard-e"
        )
        return knownFemaleTokens.any { n.contains(it) }
    }

    private fun isMaleVoiceHint(voiceName: String): Boolean {
        val n = voiceName.lowercase(Locale.ROOT)
        if (n.contains("male") && !n.contains("female")) return true
        val knownMaleTokens = listOf("wavenet-b", "wavenet-d", "standard-b", "standard-d", "bnd", "bnc")
        return knownMaleTokens.any { n.contains(it) }
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val attachment = AttachmentHelper.loadImageAttachment(getApplication(), uri)
                _uiState.update { it.copy(pendingAttachment = attachment, statusBanner = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load image attachment", e)
                _uiState.update {
                    it.copy(statusBanner = e.localizedMessage ?: "ছবিটি লোড করা যায়নি।")
                }
            }
        }
    }

    fun attachFileFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val attachment = AttachmentHelper.loadFileAttachment(getApplication(), uri)
                _uiState.update { it.copy(pendingAttachment = attachment, statusBanner = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load file attachment", e)
                _uiState.update {
                    it.copy(statusBanner = e.localizedMessage ?: "ফাইলটি লোড করা যায়নি।")
                }
            }
        }
    }

    fun clearPendingAttachment() {
        _uiState.update { it.copy(pendingAttachment = null) }
    }

    fun submitCameraCapture(bitmap: Bitmap, rotationDegrees: Float, prompt: String) {
        val attachment = AttachmentHelper.fromCameraBitmap(bitmap, rotationDegrees)
        _uiState.update { it.copy(activeSheet = ActiveSheet.NONE, pendingAttachment = null) }
        val effectivePrompt = prompt.trim().ifBlank {
            "ক্যামেরায় যা দেখা যাচ্ছে সব কিছু স্পষ্ট ও সহজ বাংলায় বর্ণনা করো।"
        }
        submitMultimodalQuery(effectivePrompt, attachment)
    }

    fun submitQuery(rawText: String) {
        val pending = _uiState.value.pendingAttachment
        if (pending != null) {
            _uiState.update { it.copy(pendingAttachment = null) }
            submitMultimodalQuery(rawText.trim(), pending)
            return
        }

        val query = rawText.trim()
        if (query.isEmpty()) return

        activeAiJob?.cancel()
        stopSpeaking()
        wakeWordManager.setAwaitingFollowUp(false)

        val userMessage = ChatMessage(
            sender = MessageSender.USER,
            text = query
        )
        _uiState.update {
            it.copy(
                activeTab = ActiveTab.CHAT,
                messages = it.messages + userMessage,
                statusBanner = null,
                isAwaitingWakeCommand = false
            )
        }

        val currentSettings = _uiState.value.settings
        when (val outcome = engine.processCommand(query, currentSettings.speechLangTag)) {
            is CommandOutcome.OpenCamera -> {
                val msg = ChatMessage(
                    sender = MessageSender.ASSISTANT,
                    text = "ক্যামেরা খুলছি — যা দেখাবেন আমি চিনে বলে দেবো।",
                    kind = CommandKind.VISION,
                    sourceBadge = "ক্যামেরা"
                )
                _uiState.update { it.copy(messages = it.messages + msg, isProcessing = false) }
                onRequestCameraPermission?.invoke()
            }

            is CommandOutcome.QueryWeather -> {
                handleWeatherCommand(currentSettings)
            }

            is CommandOutcome.Local -> {
                val (pct, charging) = engine.phoneController.getBatteryInfo()
                val assistantMsg = ChatMessage(
                    sender = MessageSender.ASSISTANT,
                    text = outcome.text,
                    kind = outcome.kind,
                    sourceBadge = outcome.sourceBadge,
                    isError = outcome.isError
                )
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages + assistantMsg,
                        notes = outcome.updatedNotes ?: state.notes,
                        batteryPercent = pct,
                        isBatteryCharging = charging,
                        isTorchOn = engine.phoneController.isTorchOn(),
                        isProcessing = false
                    )
                }
                if (currentSettings.autoSpeak && !outcome.isError) {
                    pendingFollowUpAfterSpeak = outcome.expectFollowUp && currentSettings.wakeWordEnabled
                    speakMessage(assistantMsg.id, outcome.text)
                } else if (outcome.expectFollowUp && currentSettings.wakeWordEnabled && isAppInForeground) {
                    _uiState.update { it.copy(isAwaitingWakeCommand = true) }
                    wakeWordManager.setAwaitingFollowUp(true)
                    wakeWordManager.resume()
                }
            }

            is CommandOutcome.AskAi -> {
                askAiStreaming(outcome.prompt, currentSettings)
            }
        }
    }

    private fun handleWeatherCommand(currentSettings: AssistantSettings) {
        val city = currentSettings.weatherCity.trim().ifBlank { AssistantSettings.DEFAULT_CITY }
        _uiState.update { it.copy(isProcessing = true, isWeatherLoading = true) }
        activeAiJob = viewModelScope.launch {
            val fresh = weatherRepository.fetchWeatherForCity(city) ?: _uiState.value.weather
            val assistantMsg = if (fresh != null) {
                val humidityPart = if (fresh.humidityPercent >= 0) " আর্দ্রতা ${fresh.humidityPercent}%।" else ""
                ChatMessage(
                    sender = MessageSender.ASSISTANT,
                    text = "${fresh.city}-এর এখন তাপমাত্রা ${fresh.temperatureC}°C, আবহাওয়া ${fresh.conditionLabel}।$humidityPart",
                    kind = CommandKind.WEATHER,
                    sourceBadge = "আবহাওয়া"
                )
            } else {
                ChatMessage(
                    sender = MessageSender.ASSISTANT,
                    text = "এই মুহূর্তে আবহাওয়ার তথ্য আনা যায়নি। ইন্টারনেট সংযোগ বা শহরের নাম দেখে আবার চেষ্টা করুন।",
                    kind = CommandKind.ERROR,
                    sourceBadge = "আবহাওয়া",
                    isError = true
                )
            }
            _uiState.update {
                it.copy(
                    weather = fresh,
                    isWeatherLoading = false,
                    isProcessing = false,
                    messages = it.messages + assistantMsg
                )
            }
            if (currentSettings.autoSpeak && !assistantMsg.isError) {
                speakMessage(assistantMsg.id, assistantMsg.text)
            }
        }
    }

    private fun submitMultimodalQuery(rawPrompt: String, attachment: MessageAttachment) {
        activeAiJob?.cancel()
        stopSpeaking()
        wakeWordManager.setAwaitingFollowUp(false)

        val displayPrompt = rawPrompt.ifBlank {
            if (attachment.isImage) "এই ছবিতে কী আছে?" else "এই ফাইলটি বিশ্লেষণ করো।"
        }
        val userMessage = ChatMessage(
            sender = MessageSender.USER,
            text = displayPrompt,
            kind = if (attachment.isImage) CommandKind.VISION else CommandKind.FILE,
            attachment = attachment
        )

        val placeholderId = UUID.randomUUID().toString()
        val loadingMsg = ChatMessage(
            id = placeholderId,
            sender = MessageSender.ASSISTANT,
            text = "",
            kind = if (attachment.isImage) CommandKind.VISION else CommandKind.FILE,
            isStreaming = true,
            sourceBadge = if (attachment.isImage) "মিম • Gemini Vision" else "মিম • Gemini File"
        )

        _uiState.update {
            it.copy(
                activeTab = ActiveTab.CHAT,
                messages = it.messages + userMessage + loadingMsg,
                isProcessing = true,
                statusBanner = null,
                isAwaitingWakeCommand = false
            )
        }

        activeAiJob = viewModelScope.launch {
            try {
                aiClient.streamMultimodalReply(displayPrompt, attachment).collect { event ->
                    when (event) {
                        is AiStreamEvent.Chunk -> {
                            updateMessage(placeholderId) {
                                it.copy(
                                    text = event.fullText,
                                    isStreaming = true,
                                    sourceBadge = "মিম • ${event.badge}",
                                    isError = false
                                )
                            }
                        }

                        is AiStreamEvent.Complete -> {
                            updateMessage(placeholderId) {
                                it.copy(
                                    text = event.fullText,
                                    isStreaming = false,
                                    sourceBadge = "মিম • ${event.badge}",
                                    isError = false
                                )
                            }
                            _uiState.update { it.copy(isProcessing = false) }
                            if (_uiState.value.settings.autoSpeak) {
                                speakMessage(placeholderId, event.fullText)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Multimodal AI generation failed", e)
                val errorText = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "ছবি বা ফাইল বিশ্লেষণ করতে সমস্যা হয়েছে।"
                updateMessage(placeholderId) {
                    it.copy(
                        text = errorText,
                        kind = CommandKind.ERROR,
                        isStreaming = false,
                        isError = true
                    )
                }
                _uiState.update { it.copy(isProcessing = false) }
            }
        }
    }

    private fun askAiStreaming(prompt: String, settings: AssistantSettings) {
        val placeholderId = UUID.randomUUID().toString()
        val initialBadge = if (settings.provider == AiProvider.BUILT_IN_GEMINI) {
            "মিম • Gemini AI"
        } else {
            settings.model.ifBlank { "Custom API" }
        }
        val loadingMsg = ChatMessage(
            id = placeholderId,
            sender = MessageSender.ASSISTANT,
            text = "",
            kind = CommandKind.AI,
            isStreaming = true,
            sourceBadge = initialBadge
        )
        _uiState.update {
            it.copy(
                messages = it.messages + loadingMsg,
                isProcessing = true
            )
        }

        activeAiJob = viewModelScope.launch {
            try {
                aiClient.streamReply(prompt, settings).collect { event ->
                    when (event) {
                        is AiStreamEvent.Chunk -> {
                            updateMessage(placeholderId) {
                                it.copy(
                                    text = event.fullText,
                                    isStreaming = true,
                                    sourceBadge = if (settings.provider == AiProvider.BUILT_IN_GEMINI) {
                                        "মিম • ${event.badge}"
                                    } else {
                                        event.badge
                                    },
                                    isError = false
                                )
                            }
                        }

                        is AiStreamEvent.Complete -> {
                            updateMessage(placeholderId) {
                                it.copy(
                                    text = event.fullText,
                                    isStreaming = false,
                                    sourceBadge = if (settings.provider == AiProvider.BUILT_IN_GEMINI) {
                                        "মিম • ${event.badge}"
                                    } else {
                                        event.badge
                                    },
                                    isError = false
                                )
                            }
                            _uiState.update { it.copy(isProcessing = false) }
                            if (_uiState.value.settings.autoSpeak) {
                                speakMessage(placeholderId, event.fullText)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errorText = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "AI উত্তর আনতে সমস্যা হয়েছে।"
                updateMessage(placeholderId) {
                    it.copy(
                        text = errorText,
                        kind = CommandKind.ERROR,
                        isStreaming = false,
                        isError = true,
                        retryPrompt = prompt
                    )
                }
                _uiState.update { it.copy(isProcessing = false) }
            }
        }
    }

    private fun updateMessage(messageId: String, transform: (ChatMessage) -> ChatMessage) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id == messageId) transform(msg) else msg
                }
            )
        }
    }

    fun speakMessage(messageId: String, text: String) {
        val settings = _uiState.value.settings
        speakInternal(
            utteranceId = messageId,
            text = text,
            useGemini = settings.useGeminiVoice,
            geminiProfile = settings.geminiVoiceProfile,
            deviceVoiceName = settings.voiceName,
            pitch = settings.voicePitch,
            speed = settings.voiceSpeed,
            langTag = settings.speechLangTag
        )
    }

    fun previewVoice(
        useGeminiVoice: Boolean,
        geminiProfile: GeminiVoiceProfile,
        voiceName: String,
        pitch: Float,
        speed: Float,
        langTag: String,
        sampleText: String
    ) {
        pendingFollowUpAfterSpeak = false
        speakInternal(
            utteranceId = PREVIEW_UTTERANCE_ID,
            text = sampleText,
            useGemini = useGeminiVoice,
            geminiProfile = geminiProfile,
            deviceVoiceName = voiceName,
            pitch = pitch,
            speed = speed,
            langTag = langTag
        )
    }

    private fun speakInternal(
        utteranceId: String,
        text: String,
        useGemini: Boolean,
        geminiProfile: GeminiVoiceProfile,
        deviceVoiceName: String,
        pitch: Float,
        speed: Float,
        langTag: String
    ) {
        activeVoiceJob?.cancel()
        geminiVoicePlayer.stop()
        tts?.stop()
        wakeWordManager.pause()

        if (useGemini) {
            _uiState.update {
                it.copy(
                    isGeneratingVoice = true,
                    isSpeaking = false,
                    speakingMessageId = utteranceId
                )
            }
            activeVoiceJob = viewModelScope.launch {
                try {
                    geminiVoicePlayer.speak(
                        text = text,
                        profile = geminiProfile,
                        speed = speed,
                        onPlaybackStart = {
                            _uiState.update {
                                it.copy(
                                    isGeneratingVoice = false,
                                    isSpeaking = true,
                                    speakingMessageId = utteranceId
                                )
                            }
                        },
                        onPlaybackDone = {
                            handleTtsFinished(utteranceId)
                        }
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Gemini TTS failed for voice=${geminiProfile.apiVoiceName}; falling back to device TTS", e)
                    _uiState.update {
                        it.copy(
                            isGeneratingVoice = false,
                            statusBanner = "Gemini ভয়েস লোড করা যায়নি, ডিভাইস ভয়েস ব্যবহার হচ্ছে।"
                        )
                    }
                    speakWithDeviceTts(utteranceId, text, deviceVoiceName, pitch, speed, langTag)
                }
            }
        } else {
            speakWithDeviceTts(utteranceId, text, deviceVoiceName, pitch, speed, langTag)
        }
    }

    private fun speakWithDeviceTts(
        utteranceId: String,
        text: String,
        deviceVoiceName: String,
        pitch: Float,
        speed: Float,
        langTag: String
    ) {
        val engineTts = tts
        if (engineTts == null || !_uiState.value.ttsReady) {
            handleTtsFinished(utteranceId)
            return
        }
        val voice = resolveVoice(deviceVoiceName, langTag)
        applyVoiceAndTone(engineTts, voice, langTag, pitch, speed)

        val cleaned = text
            .replace(Regex("[*#`>~•]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) {
            handleTtsFinished(utteranceId)
            return
        }
        engineTts.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stopSpeaking() {
        pendingFollowUpAfterSpeak = false
        activeVoiceJob?.cancel()
        geminiVoicePlayer.stop()
        tts?.stop()
        _uiState.update {
            it.copy(
                isSpeaking = false,
                isGeneratingVoice = false,
                speakingMessageId = null,
                isAwaitingWakeCommand = false
            )
        }
        if (isAppInForeground && _uiState.value.settings.wakeWordEnabled) {
            wakeWordManager.setAwaitingFollowUp(false)
            wakeWordManager.resume()
        }
    }

    fun setWakeWordEnabled(enabled: Boolean, notice: String? = null) {
        val updated = _uiState.value.settings.copy(wakeWordEnabled = enabled)
        storage.saveSettings(updated)
        _uiState.update {
            it.copy(
                settings = updated,
                isAwaitingWakeCommand = false,
                statusBanner = notice ?: it.statusBanner
            )
        }
        if (enabled && isAppInForeground) {
            wakeWordManager.start(updated.speechLangTag)
        } else {
            wakeWordManager.stop()
        }
    }

    fun onAppResumed(hasMicPermission: Boolean) {
        isAppInForeground = true
        refreshBatteryState()
        val settings = _uiState.value.settings
        if (settings.wakeWordEnabled && hasMicPermission && !_uiState.value.isSpeaking && _uiState.value.activeSheet != ActiveSheet.CAMERA) {
            wakeWordManager.start(settings.speechLangTag)
        }
    }

    fun onAppPaused() {
        isAppInForeground = false
        wakeWordManager.stop()
    }

    fun pauseWakeForManualMic() {
        wakeWordManager.pause()
    }

    fun resumeWakeAfterManualMic() {
        if (isAppInForeground && _uiState.value.settings.wakeWordEnabled && !_uiState.value.isSpeaking && _uiState.value.activeSheet != ActiveSheet.CAMERA) {
            wakeWordManager.resume()
        }
    }

    fun showSystemNotice(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun openSheet(sheet: ActiveSheet) {
        if (sheet == ActiveSheet.CAMERA) {
            wakeWordManager.pause()
        }
        _uiState.update { it.copy(activeSheet = sheet) }
    }

    fun closeSheet() {
        val wasCamera = _uiState.value.activeSheet == ActiveSheet.CAMERA
        if (tts != null && _uiState.value.ttsReady) {
            refreshVoiceCatalogAndApply(_uiState.value.settings)
        }
        _uiState.update { it.copy(activeSheet = ActiveSheet.NONE) }
        if (wasCamera && isAppInForeground && _uiState.value.settings.wakeWordEnabled && !_uiState.value.isSpeaking) {
            wakeWordManager.resume()
        }
    }

    fun saveSettings(settings: AssistantSettings, hasMicPermission: Boolean) {
        val prevCity = _uiState.value.settings.weatherCity
        storage.saveSettings(settings)
        if (tts != null && _uiState.value.ttsReady) {
            refreshVoiceCatalogAndApply(settings)
        }
        wakeWordManager.updateLanguage(settings.speechLangTag)
        if (settings.wakeWordEnabled && hasMicPermission && isAppInForeground) {
            wakeWordManager.start(settings.speechLangTag)
        } else if (!settings.wakeWordEnabled) {
            wakeWordManager.stop()
        }
        _uiState.update {
            it.copy(
                settings = settings,
                activeSheet = ActiveSheet.NONE,
                statusBanner = "মিমের সেটিংস ও কণ্ঠ সংরক্ষিত হয়েছে।"
            )
        }
        if (!prevCity.equals(settings.weatherCity, ignoreCase = true)) {
            refreshWeather(settings.weatherCity)
        }
    }

    fun addNoteDirectly(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val updated = storage.addNote(trimmed)
        _uiState.update { it.copy(notes = updated) }
    }

    fun deleteNote(noteId: String) {
        val updated = storage.deleteNote(noteId)
        _uiState.update { it.copy(notes = updated) }
    }

    fun clearAllNotes() {
        val updated = storage.clearNotes()
        _uiState.update {
            it.copy(
                notes = updated,
                statusBanner = "সব নোট মুছে ফেলা হয়েছে।"
            )
        }
    }

    fun clearConversation() {
        activeAiJob?.cancel()
        stopSpeaking()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                pendingAttachment = null,
                isProcessing = false,
                statusBanner = "নতুন কথোপকথন শুরু হয়েছে।"
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeAiJob?.cancel()
        activeVoiceJob?.cancel()
        wakeWordManager.release()
        geminiVoicePlayer.release()
        tts?.stop()
        tts?.shutdown()
    }

    companion object {
        private const val PREVIEW_UTTERANCE_ID = "voice_preview_id"
    }
}

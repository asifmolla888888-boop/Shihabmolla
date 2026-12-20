package com.example.engine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

private const val TAG = "WakeWordManager"

/**
 * Foreground-only continuous SpeechRecognizer listener for the "হেলো মিম" / "Hello Mim"
 * wake phrase. Pauses automatically while TTS is speaking to avoid self-triggering.
 */
class WakeWordManager(
    context: Context,
    private val onWakeOnly: () -> Unit,
    private val onCommand: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onErrorNotice: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var langTag: String = "bn-BD"
    private var isEnabled: Boolean = false
    private var isPaused: Boolean = false
    private var awaitingFollowUp: Boolean = false
    private var isListeningNow: Boolean = false
    private var isDestroyed: Boolean = false

    private val restartRunnable = Runnable {
        if (shouldListen()) {
            startSingleCycle()
        }
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun start(languageTag: String) {
        mainHandler.post {
            if (isDestroyed) return@post
            if (!isAvailable()) {
                onErrorNotice("ভয়েস রেকগনিশন পাওয়া যায়নি — অনুগ্রহ করে Google অ্যাপ ইনস্টল বা চালু করুন।")
                return@post
            }
            langTag = languageTag
            isEnabled = true
            isPaused = false
            mainHandler.removeCallbacks(restartRunnable)
            startSingleCycle()
        }
    }

    fun updateLanguage(languageTag: String) {
        mainHandler.post {
            if (langTag == languageTag) return@post
            langTag = languageTag
            if (shouldListen()) {
                cancelCurrentCycle()
                scheduleRestart(300L)
            }
        }
    }

    fun setAwaitingFollowUp(awaiting: Boolean) {
        mainHandler.post {
            awaitingFollowUp = awaiting
        }
    }

    fun pause() {
        mainHandler.post {
            isPaused = true
            mainHandler.removeCallbacks(restartRunnable)
            cancelCurrentCycle()
            setListeningState(false)
        }
    }

    fun resume() {
        mainHandler.post {
            isPaused = false
            if (shouldListen()) {
                scheduleRestart(350L)
            }
        }
    }

    fun stop() {
        mainHandler.post {
            isEnabled = false
            isPaused = false
            awaitingFollowUp = false
            mainHandler.removeCallbacks(restartRunnable)
            destroyRecognizer()
            setListeningState(false)
        }
    }

    fun release() {
        mainHandler.post {
            isDestroyed = true
            isEnabled = false
            isPaused = false
            awaitingFollowUp = false
            mainHandler.removeCallbacks(restartRunnable)
            destroyRecognizer()
            setListeningState(false)
        }
    }

    private fun shouldListen(): Boolean = isEnabled && !isPaused && !isDestroyed

    private fun setListeningState(active: Boolean) {
        if (isListeningNow != active) {
            isListeningNow = active
            onListeningChanged(active)
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (recognizer == null) {
            recognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(listener)
                }
            }.onFailure { e ->
                Log.e(TAG, "Failed to create SpeechRecognizer", e)
            }.getOrNull()
        }
        return recognizer
    }

    private fun startSingleCycle() {
        if (!shouldListen()) return
        val sr = ensureRecognizer()
        if (sr == null) {
            isEnabled = false
            setListeningState(false)
            onErrorNotice("ভয়েস রেকগনিশন চালু করা যায়নি।")
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }

        try {
            sr.startListening(intent)
            setListeningState(true)
        } catch (e: Exception) {
            Log.w(TAG, "startListening failed", e)
            setListeningState(false)
            scheduleRestart(1200L)
        }
    }

    private fun cancelCurrentCycle() {
        runCatching { recognizer?.cancel() }
    }

    private fun destroyRecognizer() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (shouldListen()) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private fun handleTranscripts(candidates: List<String>, isPartial: Boolean): Boolean {
        if (candidates.isEmpty()) return false

        // When waiting right after "হেলো মিম" reply, only accept final results as full command.
        if (awaitingFollowUp) {
            if (isPartial) return false
            val best = candidates.firstOrNull { it.isNotBlank() }?.trim() ?: return false
            awaitingFollowUp = false
            cancelCurrentCycle()
            when (val wake = AssistantEngine.parseWakePhrase(best)) {
                is WakeParseResult.WakeWithCommand -> onCommand(wake.command)
                is WakeParseResult.WakeOnly -> onWakeOnly()
                is WakeParseResult.None -> onCommand(best)
            }
            return true
        }

        // Check every recognition hypothesis for "হেলো মিম" / "Hello Mim"
        for (candidate in candidates) {
            when (val parsed = AssistantEngine.parseWakePhrase(candidate)) {
                is WakeParseResult.WakeWithCommand -> {
                    if (isPartial) {
                        // Wait briefly for final transcript so we don't cut off the user's command.
                        return false
                    }
                    cancelCurrentCycle()
                    onCommand(parsed.command)
                    return true
                }

                is WakeParseResult.WakeOnly -> {
                    if (!isPartial) {
                        cancelCurrentCycle()
                        onWakeOnly()
                        return true
                    }
                }

                is WakeParseResult.None -> Unit
            }
        }
        return false
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            setListeningState(true)
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            setListeningState(false)
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    isEnabled = false
                    onErrorNotice("মাইক্রোফোন পারমিশন ছাড়া \"হেলো মিম\" চালু করা যাবে না।")
                }

                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    scheduleRestart(1200L)
                }

                SpeechRecognizer.ERROR_AUDIO -> {
                    scheduleRestart(1400L)
                }

                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    scheduleRestart(2200L)
                }

                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    scheduleRestart(450L)
                }

                else -> {
                    scheduleRestart(900L)
                }
            }
        }

        override fun onResults(results: Bundle?) {
            setListeningState(false)
            val matches = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.filter { it.isNotBlank() }
                .orEmpty()
            val handled = handleTranscripts(matches, isPartial = false)
            if (!handled) {
                scheduleRestart(450L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.filter { it.isNotBlank() }
                .orEmpty()
            handleTranscripts(matches, isPartial = true)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}

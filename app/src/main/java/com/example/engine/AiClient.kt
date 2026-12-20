package com.example.engine

import android.util.Log
import com.example.model.AiProvider
import com.example.model.AssistantSettings
import com.example.model.MessageAttachment
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "AiClient"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private const val SYSTEM_PROMPT =
    "তোমার নাম মিম (Mim)। তুমি একজন মিষ্টি, ভদ্র, আন্তরিক ও বুদ্ধিমান মেয়ে ব্যক্তিগত ভয়েস অ্যাসিস্ট্যান্ট। " +
        "কেউ 'হেলো মিম' বা তোমার নাম ধরে ডাকলে আন্তরিকভাবে সাড়া দাও। " +
        "ছবি, ক্যামেরার দৃশ্য বা কোনো ফাইল/ডকুমেন্ট দেওয়া হলে খুব স্পষ্ট, নির্ভুল ও সহজ ভাষায় তার ভেতরের সব গুরুত্বপূর্ণ তথ্য বর্ণনা করো (কোনো লেখা থাকলে পড়ে দাও, কোনো জিনিস থাকলে চিনে নাম ও ব্যবহার বলো)। " +
        "ব্যবহারকারী বাংলায় লিখলে/বললে প্রাকৃতিক, কোমল ও প্রাঞ্জল বাংলায় এবং ইংরেজিতে প্রশ্ন করলে ইংরেজিতে উত্তর দাও। " +
        "ভয়েস আউটপুটের উপযোগী করে উত্তরগুলো স্পষ্ট, সংক্ষিপ্ত ও সহজবোধ্য রাখো (অপ্রয়োজনীয় মার্কডাউন সিম্বল এড়িয়ে চলো)।"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiStreamEvent {
    data class Chunk(val fullText: String, val badge: String) : AiStreamEvent
    data class Complete(val fullText: String, val badge: String) : AiStreamEvent
}

class AiClient {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val systemContent by lazy {
        content { text(SYSTEM_PROMPT) }
    }

    private fun createGeminiModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemContent,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
        createGeminiModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createGeminiModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    fun streamReply(
        prompt: String,
        settings: AssistantSettings
    ): Flow<AiStreamEvent> = flow {
        when (settings.provider) {
            AiProvider.BUILT_IN_GEMINI -> streamGeminiContent(
                promptContent = content { text(prompt) },
                badge = "Gemini AI"
            ).collect { emit(it) }

            AiProvider.CUSTOM_OPENAI -> {
                val reply = askOpenAiCompatible(prompt, settings)
                emit(AiStreamEvent.Complete(reply, badge = settings.model.ifBlank { "Custom API" }))
            }
        }
    }

    fun streamMultimodalReply(
        prompt: String,
        attachment: MessageAttachment
    ): Flow<AiStreamEvent> = flow {
        val badge = if (attachment.isImage) "Gemini Vision" else "Gemini File"
        val effectivePrompt = prompt.trim().ifBlank {
            if (attachment.isImage) {
                "এই ছবিতে কী কী আছে তা স্পষ্ট ও সহজ বাংলায় বর্ণনা করো। কোনো লেখা থাকলে পড়ে দাও।"
            } else {
                "এই ফাইলের (${attachment.displayName}) মূল তথ্য ও সারসংক্ষেপ সহজ বাংলায় বুঝিয়ে বলো।"
            }
        }

        val multimodalContent = content {
            val bitmap = attachment.previewBitmap
            val rawBytes = attachment.bytes
            when {
                attachment.isImage && bitmap != null -> {
                    image(bitmap)
                }
                rawBytes != null && rawBytes.isNotEmpty() -> {
                    if (isPlainTextMime(attachment.mimeType, attachment.displayName)) {
                        val decodedText = rawBytes.toString(Charsets.UTF_8).take(40_000)
                        text("ফাইলের নাম: ${attachment.displayName}\nফাইলের বিষয়বস্তু:\n$decodedText")
                    } else {
                        inlineData(rawBytes, normalizeInlineMime(attachment.mimeType))
                    }
                }
                else -> throw IOException("সংযুক্ত ফাইল বা ছবি পড়া যায়নি।")
            }
            text(effectivePrompt)
        }

        streamGeminiContent(promptContent = multimodalContent, badge = badge).collect { emit(it) }
    }

    private fun streamGeminiContent(
        promptContent: Content,
        badge: String
    ): Flow<AiStreamEvent> = flow {
        try {
            val result = runWithFallback(
                primary = primaryModel,
                fallback = fallbackModel,
                promptContent = promptContent,
                onStreamChunk = { accumulated ->
                    emit(AiStreamEvent.Chunk(accumulated, badge))
                }
            )
            if (result.isBlank()) {
                throw IOException("AI থেকে খালি উত্তর এসেছে। আবার চেষ্টা করুন।")
            }
            emit(AiStreamEvent.Complete(result.trim(), badge))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini streaming timed out after fallback attempt", e)
            throw IOException("AI উত্তর দিতে বেশি সময় নিচ্ছে। অনুগ্রহ করে আবার চেষ্টা করুন।", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic generation failed", e)
            throw e
        }
    }

    private suspend fun runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptContent: Content,
        onStreamChunk: suspend (String) -> Unit
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                collectStream(primary, promptContent, onStreamChunk)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            collectStream(fallback, promptContent, onStreamChunk)
        }
    }

    private suspend fun collectStream(
        model: GenerativeModel,
        promptContent: Content,
        onStreamChunk: suspend (String) -> Unit
    ): String {
        val accumulated = StringBuilder()
        model.generateContentStream(promptContent).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onStreamChunk(accumulated.toString())
            }
        }
        return accumulated.toString()
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun isPlainTextMime(mimeType: String, fileName: String): Boolean {
        val lowerMime = mimeType.lowercase()
        val lowerName = fileName.lowercase()
        return lowerMime.startsWith("text/") ||
            lowerMime == "application/json" ||
            lowerName.endsWith(".txt") ||
            lowerName.endsWith(".csv") ||
            lowerName.endsWith(".md") ||
            lowerName.endsWith(".json")
    }

    private fun normalizeInlineMime(mimeType: String): String {
        val trimmed = mimeType.trim()
        return if (trimmed.isBlank() || trimmed == "application/octet-stream") {
            "application/pdf"
        } else {
            trimmed
        }
    }

    private suspend fun askOpenAiCompatible(
        prompt: String,
        settings: AssistantSettings
    ): String = withContext(Dispatchers.IO) {
        val apiKey = settings.apiKey.trim()
        if (apiKey.isBlank()) {
            throw IllegalStateException(
                "Custom API Key দেওয়া হয়নি। সেটিংস থেকে API Key দিন অথবা বিল্ট-ইন Gemini AI চালু করুন।"
            )
        }

        val baseUrl = settings.baseUrl.trim().trimEnd('/').ifBlank {
            AssistantSettings.DEFAULT_BASE_URL
        }
        val endpointUrl = "$baseUrl/chat/completions"
        val model = settings.model.trim().ifBlank { AssistantSettings.DEFAULT_MODEL }

        if (!endpointUrl.startsWith("https://") && !endpointUrl.startsWith("http://")) {
            throw IllegalArgumentException("অবৈধ Base URL। https:// দিয়ে শুরু হওয়া URL দিন।")
        }

        val payload = JSONObject().apply {
            put("model", model)
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "system")
                            put("content", SYSTEM_PROMPT)
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", prompt)
                        }
                    )
                }
            )
            put("temperature", 0.6)
        }.toString()

        val req = Request.Builder()
            .url(endpointUrl)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("API ত্রুটি (${response.code}): ${body.take(200)}")
            }
            val parsed = JSONObject(body)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
                .trim()
            if (parsed.isBlank()) {
                throw IOException("AI থেকে খালি উত্তর এসেছে।")
            }
            parsed
        }
    }
}

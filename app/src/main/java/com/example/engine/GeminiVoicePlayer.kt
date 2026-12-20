package com.example.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.util.Log
import com.example.model.GeminiVoiceProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "GeminiVoicePlayer"
private const val TTS_MODEL_NAME = "gemini-3.1-flash-tts-preview"
private const val TTS_TIMEOUT_MS = 22_000L
private const val DEFAULT_SAMPLE_RATE = 24_000
private const val MAX_TTS_CHARS = 700
private const val MAX_CACHE_ENTRIES = 12

private data class SynthesizedAudio(
    val bytes: ByteArray,
    val mimeType: String
)

/**
 * Generates genuine, natural Bengali & English female/male studio voices using
 * Firebase AI Logic (gemini-3.1-flash-tts-preview) and plays PCM/WAV/MP3 audio natively.
 */
class GeminiVoicePlayer(context: Context) {

    private val cacheDir = context.applicationContext.cacheDir
    private val modelsByVoice = ConcurrentHashMap<String, GenerativeModel>()
    private val audioCache = object : LinkedHashMap<String, SynthesizedAudio>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SynthesizedAudio>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    @Volatile
    private var currentAudioTrack: AudioTrack? = null

    @Volatile
    private var currentMediaPlayer: MediaPlayer? = null

    @Volatile
    private var stopRequested: Boolean = false

    @OptIn(PublicPreviewAPI::class)
    private fun modelFor(voiceName: String): GenerativeModel =
        modelsByVoice.getOrPut(voiceName) {
            Firebase.ai.generativeModel(
                modelName = TTS_MODEL_NAME,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(voiceName))
                }
            )
        }

    suspend fun speak(
        text: String,
        profile: GeminiVoiceProfile,
        speed: Float,
        onPlaybackStart: () -> Unit,
        onPlaybackDone: () -> Unit
    ) {
        val cleaned = cleanForSpeech(text)
        if (cleaned.isEmpty()) {
            onPlaybackDone()
            return
        }

        stopRequested = false
        val cacheKey = "${profile.apiVoiceName}::$cleaned"
        val audio = synchronized(audioCache) { audioCache[cacheKey] }
            ?: synthesize(cleaned, profile).also { generated ->
                synchronized(audioCache) { audioCache[cacheKey] = generated }
            }

        if (stopRequested) {
            onPlaybackDone()
            return
        }

        onPlaybackStart()
        try {
            playAudioBytes(audio, speed.coerceIn(0.75f, 1.35f))
        } finally {
            onPlaybackDone()
        }
    }

    private suspend fun synthesize(
        text: String,
        profile: GeminiVoiceProfile
    ): SynthesizedAudio {
        val prompt = text
        val response = withTimeout(TTS_TIMEOUT_MS) {
            modelFor(profile.apiVoiceName).generateContent(prompt)
        }
        val part = response.inlineDataParts.firstOrNull {
            it.inlineData.isNotEmpty()
        } ?: throw IOException("Gemini TTS returned no audio data.")

        val mimeType = part.mimeType.ifBlank { "audio/L16;rate=$DEFAULT_SAMPLE_RATE" }
        Log.d(TAG, "Synthesized ${part.inlineData.size} bytes ($mimeType) with voice=${profile.apiVoiceName}")
        return SynthesizedAudio(bytes = part.inlineData, mimeType = mimeType)
    }

    private suspend fun playAudioBytes(audio: SynthesizedAudio, speed: Float) =
        withContext(Dispatchers.IO) {
            val bytes = audio.bytes
            val mime = audio.mimeType.lowercase()

            if (isWavHeader(bytes)) {
                val parsed = parseWav(bytes)
                if (parsed != null) {
                    playPcm(
                        pcmData = parsed.pcmBytes,
                        sampleRate = parsed.sampleRate,
                        channels = parsed.channels,
                        speed = speed
                    )
                    return@withContext
                }
            }

            if (mime.contains("l16") || mime.contains("pcm") || mime.isBlank()) {
                val sampleRate = extractSampleRate(mime) ?: DEFAULT_SAMPLE_RATE
                playPcm(
                    pcmData = bytes,
                    sampleRate = sampleRate,
                    channels = 1,
                    speed = speed
                )
            } else {
                playEncodedWithMediaPlayer(bytes, mime, speed)
            }
        }

    private fun playPcm(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        speed: Float
    ) {
        if (pcmData.isEmpty() || stopRequested) return

        val channelConfig = if (channels >= 2) {
            AudioFormat.CHANNEL_OUT_STEREO
        } else {
            AudioFormat.CHANNEL_OUT_MONO
        }
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            channelConfig,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelConfig)
                    .build()
            )
            .setBufferSizeInBytes(minBuf.coerceAtLeast(8192))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        currentAudioTrack = track
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && kotlin.math.abs(speed - 1.0f) > 0.04f) {
                runCatching {
                    track.playbackParams = PlaybackParams().setSpeed(speed)
                }
            }
            track.play()

            val chunkSize = 4096
            var offset = 0
            while (offset < pcmData.size && !stopRequested) {
                val count = minOf(chunkSize, pcmData.size - offset)
                val written = track.write(pcmData, offset, count)
                if (written < 0) break
                offset += written
            }

            if (!stopRequested) {
                // Allow buffered tail to finish playing cleanly
                val bytesPerFrame = 2 * channels.coerceAtLeast(1)
                val totalMs = ((pcmData.size.toLong() / bytesPerFrame) * 1000L) / sampleRate.coerceAtLeast(1)
                val waitTailMs = (totalMs.coerceAtMost(250L) / speed.coerceAtLeast(0.75f)).toLong()
                if (waitTailMs > 0L) {
                    runCatching { Thread.sleep(waitTailMs) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "PCM AudioTrack playback failed", e)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
            if (currentAudioTrack === track) {
                currentAudioTrack = null
            }
        }
    }

    private fun playEncodedWithMediaPlayer(bytes: ByteArray, mime: String, speed: Float) {
        val ext = when {
            mime.contains("mp3") || mime.contains("mpeg") -> ".mp3"
            mime.contains("ogg") || mime.contains("opus") -> ".ogg"
            mime.contains("wav") -> ".wav"
            else -> ".audio"
        }
        val tempFile = File.createTempFile("mim_tts_", ext, cacheDir)
        try {
            tempFile.writeBytes(bytes)
            if (stopRequested) return

            val player = MediaPlayer()
            currentMediaPlayer = player
            val latch = java.util.concurrent.CountDownLatch(1)

            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(tempFile.absolutePath)
            player.setOnCompletionListener { latch.countDown() }
            player.setOnErrorListener { _, _, _ ->
                latch.countDown()
                true
            }
            player.prepare()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && kotlin.math.abs(speed - 1.0f) > 0.04f) {
                runCatching {
                    player.playbackParams = player.playbackParams.setSpeed(speed)
                }
            }
            if (!stopRequested) {
                player.start()
                while (!stopRequested && latch.count > 0) {
                    if (latch.await(150, java.util.concurrent.TimeUnit.MILLISECONDS)) break
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer playback failed", e)
        } finally {
            currentMediaPlayer?.let { p ->
                runCatching { p.stop() }
                runCatching { p.release() }
            }
            currentMediaPlayer = null
            runCatching { tempFile.delete() }
        }
    }

    fun stop() {
        stopRequested = true
        currentAudioTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
        }
        currentMediaPlayer?.let { player ->
            runCatching { player.stop() }
        }
    }

    fun release() {
        stop()
        modelsByVoice.clear()
        synchronized(audioCache) { audioCache.clear() }
    }

    private fun cleanForSpeech(raw: String): String {
        val stripped = raw
            .replace(Regex("[*#`>~•]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (stripped.length <= MAX_TTS_CHARS) stripped else stripped.take(MAX_TTS_CHARS)
    }

    private fun extractSampleRate(mime: String): Int? {
        val match = Regex("rate=(\\d+)").find(mime) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it in 8_000..96_000 }
    }

    private fun isWavHeader(bytes: ByteArray): Boolean {
        return bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
    }

    private data class WavData(
        val pcmBytes: ByteArray,
        val sampleRate: Int,
        val channels: Int
    )

    private fun parseWav(bytes: ByteArray): WavData? {
        return runCatching {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var pos = 12
            var sampleRate = DEFAULT_SAMPLE_RATE
            var channels = 1
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4, Charsets.US_ASCII)
                val size = buffer.getInt(pos + 4)
                val payloadStart = pos + 8
                if (id == "fmt " && size >= 16 && payloadStart + 16 <= bytes.size) {
                    channels = buffer.getShort(payloadStart + 2).toInt().coerceAtLeast(1)
                    sampleRate = buffer.getInt(payloadStart + 4).coerceAtLeast(8_000)
                } else if (id == "data" && payloadStart <= bytes.size) {
                    val actualSize = size.coerceIn(0, bytes.size - payloadStart)
                    val pcm = bytes.copyOfRange(payloadStart, payloadStart + actualSize)
                    return@runCatching WavData(pcm, sampleRate, channels)
                }
                if (size <= 0) break
                pos = payloadStart + size + (size % 2)
            }
            null
        }.getOrNull()
    }
}

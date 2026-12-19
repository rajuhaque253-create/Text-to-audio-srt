package com.example.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.VoiceGender
import com.example.model.VoiceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

data class TtsSynthesisResult(
    val file: File,
    val durationMs: Long,
    val usedLocaleTag: String,
    val note: String? = null
)

class OnDeviceTtsEngine(context: Context) {
    private val appContext = context.applicationContext
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var initialized = false

    private suspend fun ensureInitialized(): TextToSpeech? = withContext(Dispatchers.Main) {
        if (initialized && tts != null) return@withContext tts
        withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<TextToSpeech?> { cont ->
                var instance: TextToSpeech? = null
                instance = TextToSpeech(appContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        tts = instance
                        initialized = true
                        if (cont.isActive) cont.resume(instance)
                    } else {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                cont.invokeOnCancellation {
                    // Keep singleton TTS alive while app is running
                }
            }
        }
    }

    suspend fun synthesizeToWav(
        text: String,
        language: VoiceLanguage,
        gender: VoiceGender,
        speed: Float,
        pitch: Float,
        outputFile: File
    ): Result<TtsSynthesisResult> {
        val engine = ensureInitialized()
            ?: return Result.failure(
                IllegalStateException("On-device Speech Services are unavailable on this device. Connect your ElevenLabs API key in Settings for cloud synthesis.")
            )

        return withContext(Dispatchers.IO) {
            try {
                outputFile.parentFile?.mkdirs()
                if (outputFile.exists()) outputFile.delete()

                val targetLocales = when (language) {
                    VoiceLanguage.BENGALI -> listOf(Locale("bn", "BD"), Locale("bn", "IN"), Locale("bn"))
                    VoiceLanguage.HINDI -> listOf(Locale("hi", "IN"), Locale("hi"))
                    VoiceLanguage.ENGLISH -> listOf(Locale.US, Locale.UK, Locale.ENGLISH)
                    VoiceLanguage.URDU -> listOf(Locale("ur", "PK"), Locale("ur", "IN"), Locale("ur"))
                }

                var selectedLocale: Locale? = null
                for (loc in targetLocales) {
                    val avail = engine.isLanguageAvailable(loc)
                    if (avail >= TextToSpeech.LANG_AVAILABLE) {
                        engine.language = loc
                        selectedLocale = loc
                        break
                    }
                }

                val note = if (selectedLocale == null) {
                    engine.language = Locale.US
                    "${language.displayName} offline pack not installed on this device; synthesized with default system voice. Connect ElevenLabs API for native ${language.displayName} voices."
                } else {
                    null
                }

                val activeLocale = selectedLocale ?: Locale.US
                selectPreferredVoice(engine, activeLocale, gender)?.let { engine.voice = it }

                engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))
                engine.setPitch(pitch.coerceIn(0.5f, 2.0f))

                val utteranceId = "vm_${UUID.randomUUID()}"
                val synthSuccess = withTimeoutOrNull(45_000L) {
                    suspendCancellableCoroutine<Boolean> { cont ->
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(id: String?) = Unit
                            override fun onDone(id: String?) {
                                if (id == utteranceId && cont.isActive) cont.resume(true)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(id: String?) {
                                if (id == utteranceId && cont.isActive) cont.resume(false)
                            }
                            override fun onError(id: String?, errorCode: Int) {
                                if (id == utteranceId && cont.isActive) cont.resume(false)
                            }
                        })
                        val params = Bundle()
                        val code = engine.synthesizeToFile(text, params, outputFile, utteranceId)
                        if (code != TextToSpeech.SUCCESS && cont.isActive) {
                            cont.resume(false)
                        }
                    }
                } ?: false

                if (!synthSuccess || !outputFile.exists() || outputFile.length() <= 44L) {
                    return@withContext Result.failure(
                        IllegalStateException("Speech synthesis failed on this device. Verify Speech Services are installed or connect your ElevenLabs API key.")
                    )
                }

                val measuredDuration = measureAudioDurationMs(outputFile)
                    .takeIf { it > 0L }
                    ?: SrtGenerator.estimateDurationMs(text, speed)

                Result.success(
                    TtsSynthesisResult(
                        file = outputFile,
                        durationMs = measuredDuration,
                        usedLocaleTag = activeLocale.toLanguageTag(),
                        note = note
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun selectPreferredVoice(engine: TextToSpeech, locale: Locale, gender: VoiceGender): Voice? {
        return try {
            val voices = engine.voices?.filter {
                it.locale.language.equals(locale.language, ignoreCase = true)
            }.orEmpty()
            if (voices.isEmpty()) return null
            val desiredHints = if (gender == VoiceGender.MALE) {
                listOf("male", "man", "iom", "iol", "sfg", "tpd", "b-in-x-hie", "d-in-x-end")
            } else {
                listOf("female", "woman", "iob", "iof", "tpc", "a-in-x-hia", "a-us-x-sfg")
            }
            voices.firstOrNull { voice ->
                desiredHints.any { hint -> voice.name.lowercase(Locale.ROOT).contains(hint) }
            } ?: voices.firstOrNull()
        } catch (_: Exception) {
            null
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        } finally {
            tts = null
            initialized = false
        }
    }
}

fun measureAudioDurationMs(file: File): Long {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
        0L
    } finally {
        try {
            retriever.release()
        } catch (_: Exception) {
        }
    }
}

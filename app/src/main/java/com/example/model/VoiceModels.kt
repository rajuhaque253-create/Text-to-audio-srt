package com.example.model

import androidx.compose.runtime.Immutable

enum class NavTab(val label: String) {
    DASHBOARD("Dashboard"),
    STUDIO("Studio"),
    VOICES("Voices"),
    CLONE("Clone"),
    SETTINGS("Settings")
}

enum class VoiceLanguage(
    val code: String,
    val displayName: String,
    val nativeName: String,
    val bcp47: String,
    val sampleText: String
) {
    BENGALI(
        code = "bn",
        displayName = "Bengali",
        nativeName = "বাংলা",
        bcp47 = "bn-BD",
        sampleText = "স্বাগতম ভয়েসমাস্টার স্টুডিওতে। আপনার বাংলা লেখা এখন স্বাভাবিক ও স্পষ্ট কণ্ঠে রূপান্তর করুন এবং স্বয়ংক্রিয় সাবটাইটেল তৈরি করুন।"
    ),
    HINDI(
        code = "hi",
        displayName = "Hindi",
        nativeName = "हिन्दी",
        bcp47 = "hi-IN",
        sampleText = "वॉइसमास्टर स्टूडियो में आपका स्वागत है। अपने हिंदी पाठ को प्राकृतिक आवाज और सटीक सबटाइटल के साथ ऑडियो में बदलें।"
    ),
    ENGLISH(
        code = "en",
        displayName = "English",
        nativeName = "English",
        bcp47 = "en-US",
        sampleText = "Welcome to VoiceMaster Studio. Transform your scripts into expressive, studio-quality narration with automatic synchronized SRT subtitles."
    ),
    URDU(
        code = "ur",
        displayName = "Urdu",
        nativeName = "اردو",
        bcp47 = "ur-PK",
        sampleText = "وائس ماسٹر اسٹوڈیو میں خوش آمدید۔ اپنی اردو تحریر کو قدرتی آواز اور درست سب ٹائٹلز کے ساتھ آڈیو میں تبدیل کریں۔"
    );

    companion object {
        fun fromCode(code: String): VoiceLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

enum class VoiceGender(val displayName: String) {
    MALE("Male"),
    FEMALE("Female");

    companion object {
        fun fromRaw(raw: String): VoiceGender =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FEMALE
    }
}

enum class VoiceEngine(val displayName: String, val badgeLabel: String) {
    ON_DEVICE_TTS("On-Device TTS", "Local"),
    ELEVENLABS("ElevenLabs API", "Cloud"),
    GEMINI_AI("Google AI Voice", "Requires Firebase");

    companion object {
        fun fromRaw(raw: String): VoiceEngine =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ON_DEVICE_TTS
    }
}

enum class AudioFormat(val extension: String, val mimeType: String, val displayName: String) {
    WAV("wav", "audio/wav", "WAV"),
    MP3("mp3", "audio/mpeg", "MP3");

    companion object {
        fun fromRaw(raw: String): AudioFormat =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WAV
    }
}

enum class SrtGranularity(val displayName: String) {
    SENTENCE("Sentence-level"),
    WORD("Word-level");

    companion object {
        fun fromRaw(raw: String): SrtGranularity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SENTENCE
    }
}

@Immutable
data class SrtCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String
)

@Immutable
data class ElevenLabsConnectionState(
    val isTesting: Boolean = false,
    val isConnected: Boolean = false,
    val hasApiKey: Boolean = false,
    val keySourceLabel: String = "Not configured",
    val tierName: String = "",
    val characterCount: Int = 0,
    val characterLimit: Int = 0,
    val statusMessage: String = "Add an ElevenLabs API key in Settings to unlock cloud voices & cloning."
)

@Immutable
data class DailyQuotaState(
    val dateKey: String = "",
    val usedSeconds: Long = 0L,
    val maxSeconds: Long = DAILY_LIMIT_SECONDS,
    val isLimitReached: Boolean = false,
    val resetCountdownText: String = ""
) {
    val remainingSeconds: Long get() = (maxSeconds - usedSeconds).coerceAtLeast(0L)
    val usedMinutes: Long get() = usedSeconds / 60L
    val remainingMinutes: Long get() = (remainingSeconds / 60L).coerceAtLeast(0L)
    val progressFraction: Float get() = (usedSeconds.toFloat() / maxSeconds.toFloat()).coerceIn(0f, 1f)

    companion object {
        const val DAILY_LIMIT_MINUTES = 300L
        const val DAILY_LIMIT_SECONDS = DAILY_LIMIT_MINUTES * 60L // 18,000 seconds = 5 hours
    }
}

@Immutable
data class AudioPlayerState(
    val activeRecordId: Long? = null,
    val activeFilePath: String? = null,
    val activeTitle: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class RecorderState(
    val isRecording: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val amplitude: Float = 0f,
    val samplePath: String? = null,
    val sampleDisplayName: String = "",
    val sampleDurationSec: Long = 0L,
    val isImportedFile: Boolean = false,
    val permissionDenied: Boolean = false
)

sealed interface GenerationStatus {
    data object Idle : GenerationStatus
    data class Generating(val message: String) : GenerationStatus
    data class Success(val message: String) : GenerationStatus
    data class Error(val message: String) : GenerationStatus
}

@Immutable
data class StudioDraft(
    val text: String = VoiceLanguage.BENGALI.sampleText,
    val language: VoiceLanguage = VoiceLanguage.BENGALI,
    val engine: VoiceEngine = VoiceEngine.ON_DEVICE_TTS,
    val selectedVoiceId: String = "builtin_bn_female",
    val genderFilter: VoiceGender? = null,
    val format: AudioFormat = AudioFormat.WAV,
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val stability: Float = 0.55f,
    val similarity: Float = 0.75f,
    val srtGranularity: SrtGranularity = SrtGranularity.SENTENCE
)

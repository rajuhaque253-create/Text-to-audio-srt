package com.example.data

import android.content.Context
import com.example.audio.OnDeviceTtsEngine
import com.example.audio.SrtGenerator
import com.example.audio.measureAudioDurationMs
import com.example.data.ai.AiRepository
import com.example.data.ai.PlaceholderAiRepository
import com.example.data.local.DailyUsageEntity
import com.example.data.local.GenerationRecordEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SrtExportEntity
import com.example.data.local.StudioPreferences
import com.example.data.local.VoiceMasterDatabase
import com.example.data.local.VoiceProfileEntity
import com.example.data.remote.ElevenLabsApi
import com.example.data.remote.ElevenTtsRequest
import com.example.data.remote.ElevenVoiceSettings
import com.example.model.AudioFormat
import com.example.model.DailyQuotaState
import com.example.model.ElevenLabsConnectionState
import com.example.model.SrtGranularity
import com.example.model.StudioDraft
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.model.VoiceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class SynthesisOutcome(
    val record: GenerationRecordEntity,
    val infoMessage: String
)

class VoiceMasterRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = VoiceMasterDatabase.getInstance(appContext)
    private val voiceDao = db.voiceProfileDao()
    private val recordDao = db.generationRecordDao()
    private val srtDao = db.srtExportDao()
    private val usageDao = db.dailyUsageDao()
    private val prefsRepo = PreferencesRepository(appContext)
    private val elevenLabsApi = ElevenLabsApi.create()
    private val ttsEngine = OnDeviceTtsEngine(appContext)
    val aiRepository: AiRepository = PlaceholderAiRepository()

    val preferencesFlow: Flow<StudioPreferences> = prefsRepo.preferencesFlow
    val voicesFlow: Flow<List<VoiceProfileEntity>> = voiceDao.observeAll()
    val historyFlow: Flow<List<GenerationRecordEntity>> = recordDao.observeAll()
    val srtExportsFlow: Flow<List<SrtExportEntity>> = srtDao.observeAll()
    val totalGeneratedMsFlow: Flow<Long> = recordDao.observeTotalDurationMs()

    fun currentDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun observeTodayQuota(): Flow<DailyQuotaState> {
        val dateKey = currentDateKey()
        return usageDao.observeForDate(dateKey).map { entity ->
            val used = entity?.usedSeconds ?: 0L
            DailyQuotaState(
                dateKey = dateKey,
                usedSeconds = used,
                maxSeconds = DailyQuotaState.DAILY_LIMIT_SECONDS,
                isLimitReached = used >= DailyQuotaState.DAILY_LIMIT_SECONDS,
                resetCountdownText = formatTimeUntilMidnight()
            )
        }
    }

    suspend fun seedDefaultsIfNeeded() = withContext(Dispatchers.IO) {
        if (voiceDao.count() == 0) {
            voiceDao.insertAllIgnore(VoiceMasterDatabase.defaultVoices)
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) = prefsRepo.setDarkTheme(enabled)
    suspend fun setDefaultSrtGranularity(mode: SrtGranularity) = prefsRepo.setDefaultSrtGranularity(mode)
    suspend fun setDefaultFormat(format: AudioFormat) = prefsRepo.setDefaultFormat(format)
    suspend fun setDefaultLanguage(language: VoiceLanguage) = prefsRepo.setDefaultLanguage(language)

    fun saveElevenLabsApiKey(rawKey: String) = prefsRepo.saveElevenLabsApiKey(rawKey)
    fun clearElevenLabsApiKey() = prefsRepo.clearElevenLabsApiKey()
    fun getMaskedApiKey(): String = prefsRepo.getMaskedElevenLabsKey()
    fun getKeySourceLabel(): String = prefsRepo.getElevenLabsKeySource()
    fun hasApiKey(): Boolean = prefsRepo.getElevenLabsApiKey().isNotBlank()

    suspend fun testElevenLabsConnection(): ElevenLabsConnectionState = withContext(Dispatchers.IO) {
        val apiKey = prefsRepo.getElevenLabsApiKey()
        val sourceLabel = prefsRepo.getElevenLabsKeySource()
        if (apiKey.isBlank()) {
            return@withContext ElevenLabsConnectionState(
                isConnected = false,
                hasApiKey = false,
                keySourceLabel = sourceLabel,
                statusMessage = "No ElevenLabs API key configured. Enter your key below to connect."
            )
        }
        try {
            val response = elevenLabsApi.getUser(apiKey)
            if (response.isSuccessful) {
                val sub = response.body()?.subscription
                ElevenLabsConnectionState(
                    isConnected = true,
                    hasApiKey = true,
                    keySourceLabel = sourceLabel,
                    tierName = sub?.tier.orEmpty().replaceFirstChar { it.uppercase() },
                    characterCount = sub?.characterCount ?: 0,
                    characterLimit = sub?.characterLimit ?: 0,
                    statusMessage = "Connected to ElevenLabs API (${sub?.tier ?: "Active"})."
                )
            } else {
                val msg = when (response.code()) {
                    401 -> "Invalid ElevenLabs API key (HTTP 401)."
                    429 -> "Rate limit reached on ElevenLabs account (HTTP 429)."
                    else -> "ElevenLabs returned HTTP ${response.code()}."
                }
                ElevenLabsConnectionState(
                    isConnected = false,
                    hasApiKey = true,
                    keySourceLabel = sourceLabel,
                    statusMessage = msg
                )
            }
        } catch (e: Exception) {
            ElevenLabsConnectionState(
                isConnected = false,
                hasApiKey = true,
                keySourceLabel = sourceLabel,
                statusMessage = e.localizedMessage ?: "Network error connecting to ElevenLabs."
            )
        }
    }

    suspend fun syncElevenLabsVoices(): Result<Int> = withContext(Dispatchers.IO) {
        val apiKey = prefsRepo.getElevenLabsApiKey()
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Add an ElevenLabs API key in Settings first."))
        }
        try {
            val response = elevenLabsApi.getVoices(apiKey)
            if (!response.isSuccessful) {
                return@withContext Result.failure(IllegalStateException("Failed to fetch voices (HTTP ${response.code()})."))
            }
            val dtos = response.body()?.voices.orEmpty()
            val mapped = dtos.map { dto ->
                val rawGender = dto.labels?.get("gender").orEmpty()
                val gender = if (rawGender.equals("male", ignoreCase = true)) "MALE" else "FEMALE"
                val langHint = dto.labels?.get("language").orEmpty().lowercase(Locale.ROOT)
                val langCode = when {
                    "bn" in langHint || "bengali" in langHint -> "bn"
                    "hi" in langHint || "hindi" in langHint -> "hi"
                    "ur" in langHint || "urdu" in langHint -> "ur"
                    else -> "en"
                }
                VoiceProfileEntity(
                    voiceId = "el_${dto.voiceId}",
                    name = dto.name,
                    description = dto.description?.takeIf { it.isNotBlank() }
                        ?: dto.labels?.values?.joinToString(" • ")?.ifBlank { "ElevenLabs neural voice" }
                        ?: "ElevenLabs neural voice",
                    languageCode = langCode,
                    gender = gender,
                    engine = VoiceEngine.ELEVENLABS.name,
                    isCloned = dto.category.equals("cloned", ignoreCase = true),
                    isCustom = false
                )
            }
            voiceDao.insertAllIgnore(mapped)
            mapped.forEach { voiceDao.upsert(it) }
            Result.success(mapped.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addCustomVoiceProfile(
        voiceId: String,
        name: String,
        description: String,
        language: VoiceLanguage,
        gender: VoiceGender,
        engine: VoiceEngine,
        isCloned: Boolean = false,
        sampleFilePath: String? = null,
        consentVerified: Boolean = false
    ): Result<VoiceProfileEntity> = withContext(Dispatchers.IO) {
        val cleanId = voiceId.trim()
        val cleanName = name.trim()
        if (cleanId.isBlank() || cleanName.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Voice ID and name are required."))
        }
        val storedId = if (engine == VoiceEngine.ELEVENLABS && !cleanId.startsWith("el_")) {
            "el_$cleanId"
        } else {
            cleanId
        }
        val profile = VoiceProfileEntity(
            voiceId = storedId,
            name = cleanName,
            description = description.trim().ifBlank { "Custom saved voice profile" },
            languageCode = language.code,
            gender = gender.name,
            engine = engine.name,
            isCloned = isCloned,
            isCustom = true,
            isFavorite = true,
            sampleFilePath = sampleFilePath,
            consentVerified = consentVerified
        )
        voiceDao.upsert(profile)
        Result.success(profile)
    }

    suspend fun cloneVoiceWithConsent(
        name: String,
        description: String,
        language: VoiceLanguage,
        gender: VoiceGender,
        sampleFilePath: String,
        consentConfirmed: Boolean,
        uploadToElevenLabs: Boolean
    ): Result<Pair<VoiceProfileEntity, String>> = withContext(Dispatchers.IO) {
        if (!consentConfirmed) {
            return@withContext Result.failure(IllegalStateException("Owner consent confirmation is required before cloning a voice."))
        }
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Please enter a name for your cloned voice."))
        }
        val sampleFile = File(sampleFilePath)
        if (!sampleFile.exists() || sampleFile.length() == 0L) {
            return@withContext Result.failure(IllegalStateException("Record or import a voice sample first."))
        }

        val apiKey = prefsRepo.getElevenLabsApiKey()
        if (uploadToElevenLabs && apiKey.isNotBlank()) {
            try {
                val mime = if (sampleFile.extension.equals("mp3", true)) "audio/mpeg"
                else if (sampleFile.extension.equals("wav", true)) "audio/wav"
                else "audio/mp4"
                val filePart = MultipartBody.Part.createFormData(
                    "files",
                    sampleFile.name,
                    sampleFile.asRequestBody(mime.toMediaTypeOrNull())
                )
                val nameBody = cleanName.toRequestBody("text/plain".toMediaType())
                val descBody = description.ifBlank { "Consented personal clone (${language.displayName})" }
                    .toRequestBody("text/plain".toMediaType())
                val response = elevenLabsApi.addClonedVoice(apiKey, nameBody, descBody, filePart)
                if (response.isSuccessful && response.body()?.voiceId != null) {
                    val remoteId = response.body()!!.voiceId
                    val profile = VoiceProfileEntity(
                        voiceId = "el_$remoteId",
                        name = cleanName,
                        description = description.ifBlank { "Personal cloned voice (ElevenLabs)" },
                        languageCode = language.code,
                        gender = gender.name,
                        engine = VoiceEngine.ELEVENLABS.name,
                        isCloned = true,
                        isCustom = true,
                        isFavorite = true,
                        sampleFilePath = sampleFilePath,
                        consentVerified = true
                    )
                    voiceDao.upsert(profile)
                    return@withContext Result.success(profile to "Cloned and uploaded to ElevenLabs (ID: $remoteId).")
                } else {
                    return@withContext Result.failure(
                        IllegalStateException("ElevenLabs clone upload failed (HTTP ${response.code()}). You can disable cloud upload to save locally.")
                    )
                }
            } catch (e: Exception) {
                return@withContext Result.failure(e)
            }
        }

        // Save local personal voice profile
        val localId = "clone_local_${System.currentTimeMillis()}"
        val profile = VoiceProfileEntity(
            voiceId = localId,
            name = cleanName,
            description = description.ifBlank { "Personal voice profile saved locally (${language.displayName})" },
            languageCode = language.code,
            gender = gender.name,
            engine = VoiceEngine.ON_DEVICE_TTS.name,
            isCloned = true,
            isCustom = true,
            isFavorite = true,
            sampleFilePath = sampleFilePath,
            consentVerified = true
        )
        voiceDao.upsert(profile)
        val note = if (uploadToElevenLabs && apiKey.isBlank()) {
            "Saved locally. Add an ElevenLabs API key in Settings to upload for neural cloning."
        } else {
            "Personal voice profile saved securely on device."
        }
        Result.success(profile to note)
    }

    suspend fun toggleFavoriteVoice(voiceId: String, currentFav: Boolean) {
        voiceDao.setFavorite(voiceId, !currentFav)
    }

    suspend fun deleteVoice(voiceId: String) {
        voiceDao.deleteById(voiceId)
    }

    suspend fun generateSpeech(
        draft: StudioDraft,
        voice: VoiceProfileEntity?
    ): Result<SynthesisOutcome> = withContext(Dispatchers.IO) {
        val text = draft.text.trim()
        if (text.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Please enter text to synthesize."))
        }

        val todayKey = currentDateKey()
        val currentUsage = usageDao.getForDate(todayKey)
        val usedSeconds = currentUsage?.usedSeconds ?: 0L
        if (usedSeconds >= DailyQuotaState.DAILY_LIMIT_SECONDS) {
            return@withContext Result.failure(
                IllegalStateException("Daily 5-hour (300 minute) limit reached. Automatic reset occurs at midnight.")
            )
        }

        val estimatedSec = (SrtGenerator.estimateDurationMs(text, draft.speed) / 1000L).coerceAtLeast(1L)
        if (usedSeconds + estimatedSec > DailyQuotaState.DAILY_LIMIT_SECONDS) {
            val remainingMin = ((DailyQuotaState.DAILY_LIMIT_SECONDS - usedSeconds) / 60L).coerceAtLeast(0L)
            return@withContext Result.failure(
                IllegalStateException("Estimated duration exceeds your remaining daily quota ($remainingMin min left). Shorten your script or wait for midnight reset.")
            )
        }

        val outputDir = File(appContext.filesDir, "generated_audio").apply { mkdirs() }
        val timestamp = System.currentTimeMillis()
        val gender = VoiceGender.fromRaw(voice?.gender ?: VoiceGender.FEMALE.name)
        val voiceName = voice?.name ?: "${draft.language.displayName} ${gender.displayName}"

        val isElevenLabsAttempt = draft.engine == VoiceEngine.ELEVENLABS
        val isGeminiPlaceholder = draft.engine == VoiceEngine.GEMINI_AI
        var isPlaceholder = false
        var actualFormat = draft.format
        var noteMessage: String
        val audioFile: File
        val durationMs: Long

        if (isElevenLabsAttempt) {
            val apiKey = prefsRepo.getElevenLabsApiKey()
            if (apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("ElevenLabs API key not configured. Enter your key in Settings or switch to On-Device TTS.")
                )
            }
            val remoteVoiceId = draft.selectedVoiceId.removePrefix("el_")
                .takeIf { it.isNotBlank() && !it.startsWith("builtin_") && !it.startsWith("gemini_") && !it.startsWith("clone_local_") }
                ?: "21m00Tcm4TlvDq8ikWAM" // ElevenLabs Rachel default ID

            val outFormatQuery = if (draft.format == AudioFormat.WAV) "mp3_44100_128" else "mp3_44100_128"
            audioFile = File(outputDir, "vm_el_$timestamp.mp3")
            actualFormat = AudioFormat.MP3

            try {
                val request = ElevenTtsRequest(
                    text = text,
                    modelId = "eleven_multilingual_v2",
                    voiceSettings = ElevenVoiceSettings(
                        stability = draft.stability.toDouble().coerceIn(0.0, 1.0),
                        similarityBoost = draft.similarity.toDouble().coerceIn(0.0, 1.0),
                        style = 0.0,
                        speed = draft.speed.toDouble().coerceIn(0.7, 1.2),
                        useSpeakerBoost = true
                    )
                )
                val response = elevenLabsApi.textToSpeech(
                    apiKey = apiKey,
                    voiceId = remoteVoiceId,
                    outputFormat = outFormatQuery,
                    request = request
                )
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("ElevenLabs synthesis failed (HTTP ${response.code()}). Check your API key, credits, or Voice ID.")
                    )
                }
                val body = response.body()
                    ?: return@withContext Result.failure(IllegalStateException("ElevenLabs returned empty audio response."))
                body.byteStream().use { input ->
                    FileOutputStream(audioFile).use { output -> input.copyTo(output) }
                }
                durationMs = measureAudioDurationMs(audioFile).takeIf { it > 0L }
                    ?: SrtGenerator.estimateDurationMs(text, draft.speed)
                noteMessage = "Generated MP3 with ElevenLabs Multilingual v2."
            } catch (e: Exception) {
                return@withContext Result.failure(e)
            }
        } else {
            // Real local WAV synthesis via Android TextToSpeech (also provides playable preview when Gemini placeholder mode is chosen)
            audioFile = File(outputDir, "vm_tts_$timestamp.wav")
            actualFormat = AudioFormat.WAV
            val ttsResult = ttsEngine.synthesizeToWav(
                text = text,
                language = draft.language,
                gender = gender,
                speed = draft.speed,
                pitch = draft.pitch,
                outputFile = audioFile
            )
            if (ttsResult.isFailure) {
                return@withContext Result.failure(
                    ttsResult.exceptionOrNull() ?: IllegalStateException("Audio generation failed.")
                )
            }
            val result = ttsResult.getOrThrow()
            durationMs = result.durationMs
            if (isGeminiPlaceholder) {
                isPlaceholder = true
                val aiNote = aiRepository.describeGeminiVoicePreview(voiceName, text, draft.language)
                noteMessage = aiNote.notice
            } else {
                noteMessage = result.note ?: "Generated WAV (${result.usedLocaleTag}) with synchronized SRT."
            }
        }

        val srtContent = SrtGenerator.generateSrt(text, durationMs, draft.srtGranularity)
        val title = text.take(42).replace('\n', ' ').trim().ifBlank { "${draft.language.displayName} Audio" }

        val record = GenerationRecordEntity(
            title = title,
            inputText = text,
            languageCode = draft.language.code,
            voiceId = voice?.voiceId ?: draft.selectedVoiceId,
            voiceName = voiceName,
            engine = draft.engine.name,
            format = actualFormat.name,
            durationMs = durationMs,
            speed = draft.speed,
            pitch = draft.pitch,
            stability = draft.stability,
            similarity = draft.similarity,
            audioFilePath = audioFile.absolutePath,
            srtContent = srtContent,
            srtMode = draft.srtGranularity.name,
            fileSizeBytes = audioFile.length(),
            isPlaceholder = isPlaceholder
        )
        val id = recordDao.insert(record)

        // Enforce & record daily usage securely inside local DB
        val addedSeconds = (durationMs / 1000L).coerceAtLeast(1L)
        usageDao.upsert(
            DailyUsageEntity(
                dateKey = todayKey,
                usedSeconds = (usedSeconds + addedSeconds).coerceAtMost(DailyQuotaState.DAILY_LIMIT_SECONDS),
                generationCount = (currentUsage?.generationCount ?: 0) + 1,
                updatedAt = System.currentTimeMillis()
            )
        )

        Result.success(SynthesisOutcome(record = record.copy(id = id), infoMessage = noteMessage))
    }

    suspend fun regenerateSrt(recordId: Long, granularity: SrtGranularity): GenerationRecordEntity? =
        withContext(Dispatchers.IO) {
            val existing = recordDao.getById(recordId) ?: return@withContext null
            val newSrt = SrtGenerator.generateSrt(existing.inputText, existing.durationMs, granularity)
            recordDao.updateSrt(recordId, newSrt, granularity.name)
            existing.copy(srtContent = newSrt, srtMode = granularity.name)
        }

    suspend fun logSrtExport(record: GenerationRecordEntity, fileName: String) {
        val cueCount = SrtGenerator.parseSrtCues(record.srtContent).size
        srtDao.insert(
            SrtExportEntity(
                generationId = record.id,
                fileName = fileName,
                languageCode = record.languageCode,
                srtMode = record.srtMode,
                cueCount = cueCount
            )
        )
    }

    suspend fun deleteRecord(record: GenerationRecordEntity) = withContext(Dispatchers.IO) {
        try {
            File(record.audioFilePath).delete()
        } catch (_: Exception) {
        }
        recordDao.deleteById(record.id)
    }

    suspend fun clearAllHistory() = withContext(Dispatchers.IO) {
        val dir = File(appContext.filesDir, "generated_audio")
        if (dir.exists()) dir.listFiles()?.forEach { it.delete() }
        recordDao.clearAll()
        srtDao.clearAll()
    }

    fun release() {
        ttsEngine.release()
    }

    private fun formatTimeUntilMidnight(): String {
        val now = Calendar.getInstance()
        val midnight = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = (midnight.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
        val hours = diffMs / 3_600_000L
        val minutes = (diffMs % 3_600_000L) / 60_000L
        return "${hours}h ${minutes}m"
    }
}

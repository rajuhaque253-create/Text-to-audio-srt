package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioExportHelper
import com.example.audio.StudioAudioPlayer
import com.example.audio.VoiceSampleRecorder
import com.example.data.VoiceMasterRepository
import com.example.data.local.GenerationRecordEntity
import com.example.data.local.SrtExportEntity
import com.example.data.local.StudioPreferences
import com.example.data.local.VoiceProfileEntity
import com.example.model.AudioFormat
import com.example.model.AudioPlayerState
import com.example.model.DailyQuotaState
import com.example.model.ElevenLabsConnectionState
import com.example.model.GenerationStatus
import com.example.model.NavTab
import com.example.model.RecorderState
import com.example.model.SrtGranularity
import com.example.model.StudioDraft
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.model.VoiceLanguage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class VoiceMasterViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val repository = VoiceMasterRepository(application)
    private val audioPlayer = StudioAudioPlayer(viewModelScope)
    private val sampleRecorder = VoiceSampleRecorder(application, viewModelScope)

    private val _selectedTab = MutableStateFlow(NavTab.DASHBOARD)
    val selectedTab: StateFlow<NavTab> = _selectedTab.asStateFlow()

    val preferences: StateFlow<StudioPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioPreferences())

    val voices: StateFlow<List<VoiceProfileEntity>> = repository.voicesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val history: StateFlow<List<GenerationRecordEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val srtExports: StateFlow<List<SrtExportEntity>> = repository.srtExportsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val totalGeneratedMs: StateFlow<Long> = repository.totalGeneratedMsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    val dailyQuota: StateFlow<DailyQuotaState> = repository.observeTodayQuota()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DailyQuotaState())

    val playerState: StateFlow<AudioPlayerState> = audioPlayer.state
    val recorderState: StateFlow<RecorderState> = sampleRecorder.state

    private val _draft = MutableStateFlow(StudioDraft())
    val draft: StateFlow<StudioDraft> = _draft.asStateFlow()

    private val _activeRecord = MutableStateFlow<GenerationRecordEntity?>(null)
    val activeRecord: StateFlow<GenerationRecordEntity?> = _activeRecord.asStateFlow()

    private val _generationStatus = MutableStateFlow<GenerationStatus>(GenerationStatus.Idle)
    val generationStatus: StateFlow<GenerationStatus> = _generationStatus.asStateFlow()

    private val _showQuotaDialog = MutableStateFlow(false)
    val showQuotaDialog: StateFlow<Boolean> = _showQuotaDialog.asStateFlow()

    private val _elevenLabsState = MutableStateFlow(
        ElevenLabsConnectionState(
            hasApiKey = repository.hasApiKey(),
            keySourceLabel = repository.getKeySourceLabel()
        )
    )
    val elevenLabsState: StateFlow<ElevenLabsConnectionState> = _elevenLabsState.asStateFlow()

    private val _maskedApiKey = MutableStateFlow(repository.getMaskedApiKey())
    val maskedApiKey: StateFlow<String> = _maskedApiKey.asStateFlow()

    private val _aiEnhanceNotice = MutableStateFlow<String?>(null)
    val aiEnhanceNotice: StateFlow<String?> = _aiEnhanceNotice.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private var pendingAudioExport: GenerationRecordEntity? = null
    private var pendingSrtExport: GenerationRecordEntity? = null

    init {
        viewModelScope.launch {
            repository.seedDefaultsIfNeeded()
            val prefs = repository.preferencesFlow.first()
            _draft.update {
                it.copy(
                    language = prefs.defaultLanguage,
                    text = prefs.defaultLanguage.sampleText,
                    format = prefs.defaultFormat,
                    srtGranularity = prefs.defaultSrtGranularity,
                    selectedVoiceId = "builtin_${prefs.defaultLanguage.code}_female"
                )
            }
            if (repository.hasApiKey()) {
                testElevenLabsConnection()
            }
        }
    }

    fun selectTab(tab: NavTab) {
        _selectedTab.value = tab
    }

    fun dismissQuotaDialog() {
        _showQuotaDialog.value = false
    }

    fun updateDraftText(text: String) {
        _draft.update { it.copy(text = text) }
        if (_aiEnhanceNotice.value != null) _aiEnhanceNotice.value = null
    }

    fun selectLanguage(language: VoiceLanguage, loadSampleIfDefault: Boolean = false) {
        val currentVoices = voices.value
        val matchingVoice = currentVoices.firstOrNull {
            it.languageCode.equals(language.code, ignoreCase = true) &&
                it.engine == _draft.value.engine.name
        } ?: currentVoices.firstOrNull {
            it.languageCode.equals(language.code, ignoreCase = true)
        }
        _draft.update {
            val shouldSwapText = loadSampleIfDefault ||
                VoiceLanguage.entries.any { lang -> lang.sampleText == it.text.trim() } ||
                it.text.isBlank()
            it.copy(
                language = language,
                text = if (shouldSwapText) language.sampleText else it.text,
                selectedVoiceId = matchingVoice?.voiceId ?: it.selectedVoiceId
            )
        }
    }

    fun selectEngine(engine: VoiceEngine) {
        val defaultFormat = if (engine == VoiceEngine.ELEVENLABS) AudioFormat.MP3 else AudioFormat.WAV
        val matchingVoice = voices.value.firstOrNull { it.engine == engine.name }
        _draft.update {
            it.copy(
                engine = engine,
                format = defaultFormat,
                selectedVoiceId = matchingVoice?.voiceId ?: it.selectedVoiceId
            )
        }
    }

    fun selectVoice(voice: VoiceProfileEntity) {
        val engine = VoiceEngine.fromRaw(voice.engine)
        val lang = VoiceLanguage.fromCode(voice.languageCode)
        _draft.update {
            it.copy(
                selectedVoiceId = voice.voiceId,
                engine = engine,
                language = lang,
                format = if (engine == VoiceEngine.ELEVENLABS) AudioFormat.MP3 else it.format
            )
        }
    }

    fun setGenderFilter(gender: VoiceGender?) {
        _draft.update { it.copy(genderFilter = gender) }
    }

    fun setFormat(format: AudioFormat) {
        _draft.update { it.copy(format = format) }
    }

    fun setSpeed(speed: Float) {
        _draft.update { it.copy(speed = speed.coerceIn(0.5f, 2.0f)) }
    }

    fun setPitch(pitch: Float) {
        _draft.update { it.copy(pitch = pitch.coerceIn(0.5f, 2.0f)) }
    }

    fun setStability(stability: Float) {
        _draft.update { it.copy(stability = stability.coerceIn(0f, 1f)) }
    }

    fun setSimilarity(similarity: Float) {
        _draft.update { it.copy(similarity = similarity.coerceIn(0f, 1f)) }
    }

    fun setSrtGranularity(mode: SrtGranularity) {
        _draft.update { it.copy(srtGranularity = mode) }
        val active = _activeRecord.value ?: return
        viewModelScope.launch {
            val updated = repository.regenerateSrt(active.id, mode)
            if (updated != null) {
                _activeRecord.value = updated
            }
        }
    }

    fun runAiScriptEnhancement() {
        viewModelScope.launch {
            val current = _draft.value
            val result = repository.aiRepository.enhanceScriptForSpeech(current.text, current.language)
            _draft.update { it.copy(text = result.text) }
            _aiEnhanceNotice.value = result.notice
        }
    }

    fun generateSpeech() {
        val currentQuota = dailyQuota.value
        if (currentQuota.isLimitReached) {
            _showQuotaDialog.value = true
            _generationStatus.value = GenerationStatus.Error(
                "Daily 5-hour (300 minute) limit reached. Automatic reset at midnight."
            )
            return
        }
        val currentDraft = _draft.value
        val selectedVoice = voices.value.firstOrNull { it.voiceId == currentDraft.selectedVoiceId }

        viewModelScope.launch {
            _generationStatus.value = GenerationStatus.Generating(
                when (currentDraft.engine) {
                    VoiceEngine.ELEVENLABS -> "Synthesizing with ElevenLabs Multilingual v2..."
                    VoiceEngine.GEMINI_AI -> "Preparing Gemini placeholder & playable preview..."
                    VoiceEngine.ON_DEVICE_TTS -> "Synthesizing ${currentDraft.language.displayName} audio & SRT..."
                }
            )
            val result = repository.generateSpeech(currentDraft, selectedVoice)
            result.onSuccess { outcome ->
                _activeRecord.value = outcome.record
                _generationStatus.value = GenerationStatus.Success(outcome.infoMessage)
                audioPlayer.playFile(outcome.record.audioFilePath, outcome.record.title, outcome.record.id)
                _toastMessages.emit(outcome.infoMessage)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Audio generation failed."
                if (msg.contains("limit reached", ignoreCase = true)) {
                    _showQuotaDialog.value = true
                }
                _generationStatus.value = GenerationStatus.Error(msg)
                _toastMessages.emit(msg)
            }
        }
    }

    fun previewVoice(voice: VoiceProfileEntity) {
        selectVoice(voice)
        val lang = VoiceLanguage.fromCode(voice.languageCode)
        val shortGreeting = when (lang) {
            VoiceLanguage.BENGALI -> "নমস্কার, আমি ${voice.name}। ভয়েসমাস্টার স্টুডিওতে স্বাগতম।"
            VoiceLanguage.HINDI -> "नमस्ते, मैं ${voice.name} हूँ। वॉइसमास्टर स्टूडियो में आपका स्वागत है।"
            VoiceLanguage.URDU -> "سلام، میں ${voice.name} ہوں۔ وائس ماسٹر اسٹوڈیو میں خوش آمدید۔"
            VoiceLanguage.ENGLISH -> "Hello, I am ${voice.name}. Welcome to VoiceMaster Studio."
        }
        val previewDraft = _draft.value.copy(
            text = shortGreeting,
            language = lang,
            engine = VoiceEngine.fromRaw(voice.engine),
            selectedVoiceId = voice.voiceId
        )
        viewModelScope.launch {
            _toastMessages.emit("Generating preview for ${voice.name}...")
            val result = repository.generateSpeech(previewDraft, voice)
            result.onSuccess { outcome ->
                _activeRecord.value = outcome.record
                audioPlayer.playFile(outcome.record.audioFilePath, outcome.record.title, outcome.record.id)
            }.onFailure { err ->
                _toastMessages.emit(err.localizedMessage ?: "Preview failed.")
            }
        }
    }

    fun playRecord(record: GenerationRecordEntity) {
        _activeRecord.value = record
        audioPlayer.togglePlayFile(record.audioFilePath, record.title, record.id)
    }

    fun pauseOrResumePlayer() {
        val state = playerState.value
        if (state.isPlaying) {
            audioPlayer.pause()
        } else if (state.activeFilePath != null) {
            audioPlayer.resume()
        }
    }

    fun seekPlayer(fraction: Float) {
        audioPlayer.seekTo(fraction)
    }

    fun stopPlayer() {
        audioPlayer.stop()
    }

    fun deleteRecord(record: GenerationRecordEntity) {
        viewModelScope.launch {
            if (playerState.value.activeRecordId == record.id) {
                audioPlayer.stop()
            }
            if (_activeRecord.value?.id == record.id) {
                _activeRecord.value = null
            }
            repository.deleteRecord(record)
            _toastMessages.emit("Generation deleted.")
        }
    }

    fun toggleFavoriteVoice(voice: VoiceProfileEntity) {
        viewModelScope.launch {
            repository.toggleFavoriteVoice(voice.voiceId, voice.isFavorite)
        }
    }

    fun deleteVoice(voice: VoiceProfileEntity) {
        viewModelScope.launch {
            repository.deleteVoice(voice.voiceId)
            _toastMessages.emit("Removed ${voice.name}.")
        }
    }

    fun addCustomVoiceId(
        voiceId: String,
        name: String,
        description: String,
        language: VoiceLanguage,
        gender: VoiceGender,
        engine: VoiceEngine
    ) {
        viewModelScope.launch {
            val result = repository.addCustomVoiceProfile(
                voiceId = voiceId,
                name = name,
                description = description,
                language = language,
                gender = gender,
                engine = engine
            )
            result.onSuccess {
                _toastMessages.emit("Saved voice profile '${it.name}'.")
            }.onFailure {
                _toastMessages.emit(it.localizedMessage ?: "Could not save voice profile.")
            }
        }
    }

    fun syncElevenLabsVoices() {
        viewModelScope.launch {
            _toastMessages.emit("Syncing voices from ElevenLabs...")
            repository.syncElevenLabsVoices()
                .onSuccess { count -> _toastMessages.emit("Synced $count ElevenLabs voices.") }
                .onFailure { err -> _toastMessages.emit(err.localizedMessage ?: "Voice sync failed.") }
        }
    }

    // Voice Cloning Studio actions
    fun onRecordPermissionResult(granted: Boolean) {
        sampleRecorder.setPermissionDenied(!granted)
        if (granted) {
            sampleRecorder.startRecording().onFailure { err ->
                viewModelScope.launch { _toastMessages.emit(err.localizedMessage ?: "Unable to start microphone.") }
            }
        } else {
            viewModelScope.launch { _toastMessages.emit("Microphone permission denied. You can still import an audio file.") }
        }
    }

    fun stopSampleRecording() {
        sampleRecorder.stopRecording()
    }

    fun importVoiceSample(uri: Uri) {
        viewModelScope.launch {
            sampleRecorder.importAudioSample(uri)
                .onSuccess { _toastMessages.emit("Audio sample ready for cloning.") }
                .onFailure { err -> _toastMessages.emit(err.localizedMessage ?: "Failed to import audio sample.") }
        }
    }

    fun previewRecordedSample() {
        val path = recorderState.value.samplePath ?: return
        val name = recorderState.value.sampleDisplayName.ifBlank { "Voice Sample" }
        audioPlayer.togglePlayFile(path, name, recordId = null)
    }

    fun clearSample() {
        val path = recorderState.value.samplePath
        if (path != null && playerState.value.activeFilePath == path) {
            audioPlayer.stop()
        }
        sampleRecorder.clearSample()
    }

    fun saveClonedVoice(
        name: String,
        description: String,
        language: VoiceLanguage,
        gender: VoiceGender,
        consentConfirmed: Boolean,
        uploadToElevenLabs: Boolean
    ) {
        val samplePath = recorderState.value.samplePath
        if (samplePath.isNullOrBlank()) {
            viewModelScope.launch { _toastMessages.emit("Record or import a voice sample first.") }
            return
        }
        viewModelScope.launch {
            val result = repository.cloneVoiceWithConsent(
                name = name,
                description = description,
                language = language,
                gender = gender,
                sampleFilePath = samplePath,
                consentConfirmed = consentConfirmed,
                uploadToElevenLabs = uploadToElevenLabs
            )
            result.onSuccess { (profile, note) ->
                _toastMessages.emit(note)
                selectVoice(profile)
            }.onFailure { err ->
                _toastMessages.emit(err.localizedMessage ?: "Voice clone creation failed.")
            }
        }
    }

    // Export helpers (SAF)
    fun prepareAudioExport(record: GenerationRecordEntity): String {
        pendingAudioExport = record
        val safeTitle = record.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "voice_audio" }
        val ext = AudioFormat.fromRaw(record.format).extension
        return "voicemaster_${safeTitle}_${record.id}.$ext"
    }

    fun completeAudioExport(uri: Uri?) {
        val record = pendingAudioExport ?: return
        pendingAudioExport = null
        if (uri == null) return
        viewModelScope.launch {
            AudioExportHelper.copyFileToUri(getApplication(), record.audioFilePath, uri)
                .onSuccess { _toastMessages.emit("Audio exported successfully.") }
                .onFailure { _toastMessages.emit(it.localizedMessage ?: "Failed to export audio.") }
        }
    }

    fun prepareSrtExport(record: GenerationRecordEntity): String {
        pendingSrtExport = record
        val safeTitle = record.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "subtitles" }
        return "voicemaster_${safeTitle}_${record.languageCode}.srt"
    }

    fun completeSrtExport(uri: Uri?) {
        val record = pendingSrtExport ?: return
        pendingSrtExport = null
        if (uri == null) return
        viewModelScope.launch {
            AudioExportHelper.writeTextToUri(getApplication(), record.srtContent, uri)
                .onSuccess {
                    val fileName = "voicemaster_${record.languageCode}_${record.id}.srt"
                    repository.logSrtExport(record, fileName)
                    _toastMessages.emit("SRT subtitle file exported.")
                }
                .onFailure { _toastMessages.emit(it.localizedMessage ?: "Failed to export SRT file.") }
        }
    }

    // Settings actions
    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { repository.setDarkTheme(enabled) }
    }

    fun setDefaultSrtGranularity(mode: SrtGranularity) {
        viewModelScope.launch { repository.setDefaultSrtGranularity(mode) }
    }

    fun setDefaultFormat(format: AudioFormat) {
        viewModelScope.launch { repository.setDefaultFormat(format) }
    }

    fun setDefaultLanguage(language: VoiceLanguage) {
        viewModelScope.launch { repository.setDefaultLanguage(language) }
    }

    fun saveElevenLabsApiKey(key: String) {
        repository.saveElevenLabsApiKey(key)
        _maskedApiKey.value = repository.getMaskedApiKey()
        _elevenLabsState.update {
            it.copy(
                hasApiKey = repository.hasApiKey(),
                keySourceLabel = repository.getKeySourceLabel()
            )
        }
        viewModelScope.launch {
            _toastMessages.emit("API key encrypted and saved on device.")
            testElevenLabsConnection()
        }
    }

    fun clearElevenLabsApiKey() {
        repository.clearElevenLabsApiKey()
        _maskedApiKey.value = repository.getMaskedApiKey()
        _elevenLabsState.value = ElevenLabsConnectionState(
            hasApiKey = repository.hasApiKey(),
            keySourceLabel = repository.getKeySourceLabel(),
            statusMessage = "ElevenLabs API key removed."
        )
        viewModelScope.launch { _toastMessages.emit("Saved ElevenLabs API key cleared.") }
    }

    fun testElevenLabsConnection() {
        viewModelScope.launch {
            _elevenLabsState.update { it.copy(isTesting = true, statusMessage = "Testing ElevenLabs connection...") }
            val result = repository.testElevenLabsConnection()
            _elevenLabsState.value = result
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            audioPlayer.stop()
            _activeRecord.value = null
            repository.clearAllHistory()
            _toastMessages.emit("Generation and SRT history cleared.")
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
        sampleRecorder.release()
        repository.release()
    }
}

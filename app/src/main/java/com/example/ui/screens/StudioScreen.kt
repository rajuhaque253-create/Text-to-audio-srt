package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.SrtGenerator
import com.example.data.local.GenerationRecordEntity
import com.example.data.local.VoiceProfileEntity
import com.example.model.AudioFormat
import com.example.model.AudioPlayerState
import com.example.model.DailyQuotaState
import com.example.model.GenerationStatus
import com.example.model.SrtGranularity
import com.example.model.StudioDraft
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.model.VoiceLanguage
import com.example.ui.components.ActiveAudioPlayerCard
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.LiveWaveformBars
import com.example.ui.components.SrtCueRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    draft: StudioDraft,
    voices: List<VoiceProfileEntity>,
    quota: DailyQuotaState,
    generationStatus: GenerationStatus,
    activeRecord: GenerationRecordEntity?,
    playerState: AudioPlayerState,
    aiEnhanceNotice: String?,
    onTextChange: (String) -> Unit,
    onLanguageSelected: (VoiceLanguage) -> Unit,
    onEngineSelected: (VoiceEngine) -> Unit,
    onVoiceSelected: (VoiceProfileEntity) -> Unit,
    onGenderFilterChanged: (VoiceGender?) -> Unit,
    onFormatSelected: (AudioFormat) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onPitchChanged: (Float) -> Unit,
    onStabilityChanged: (Float) -> Unit,
    onSimilarityChanged: (Float) -> Unit,
    onSrtGranularityChanged: (SrtGranularity) -> Unit,
    onAiEnhanceClick: () -> Unit,
    onGenerateClick: () -> Unit,
    onPlayPause: () -> Unit,
    onStopPlayer: () -> Unit,
    onSeekPlayer: (Float) -> Unit,
    onExportAudio: (GenerationRecordEntity) -> Unit,
    onExportSrt: (GenerationRecordEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredVoices = remember(voices, draft.engine, draft.genderFilter, draft.language) {
        val byEngine = voices.filter { it.engine == draft.engine.name }
        val pool = if (byEngine.isNotEmpty()) byEngine else voices
        pool.filter { v ->
            (draft.genderFilter == null || v.gender.equals(draft.genderFilter.name, ignoreCase = true))
        }.sortedByDescending { it.languageCode.equals(draft.language.code, ignoreCase = true) }
    }

    val isGenerating = generationStatus is GenerationStatus.Generating
    val estimatedSeconds = remember(draft.text, draft.speed) {
        (SrtGenerator.estimateDurationMs(draft.text, draft.speed) / 1000L).coerceAtLeast(1L)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar with live quota chip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(text = "Voice Studio", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "Text to Speech & Synchronized SRT",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = "${quota.remainingMinutes}m left today",
                        color = when {
                            quota.isLimitReached -> StudioRose
                            quota.progressFraction > 0.8f -> StudioAmber
                            else -> StudioEmerald
                        }
                    )
                }
            }

            // Language selector
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VoiceLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = draft.language == lang,
                            onClick = { onLanguageSelected(lang) },
                            label = {
                                Text(
                                    text = "${lang.displayName} • ${lang.nativeName}",
                                    fontFamily = BengaliFontFamily
                                )
                            },
                            modifier = Modifier.testTag("lang_chip_${lang.code}")
                        )
                    }
                }
            }

            // Script Editor Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Script (${draft.language.displayName})", style = MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = onAiEnhanceClick,
                                    modifier = Modifier.testTag("studio_ai_enhance_btn")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("AI Polish")
                                }
                                if (draft.text.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onTextChange("") },
                                        modifier = Modifier.testTag("studio_clear_text_btn")
                                    ) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear script")
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = draft.text,
                            onValueChange = onTextChange,
                            placeholder = {
                                Text(
                                    "Enter Bengali, Hindi, English, or Urdu text...",
                                    fontFamily = BengaliFontFamily
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = BengaliFontFamily),
                            minLines = 4,
                            maxLines = 8,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_script_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${draft.text.length} chars • ~${estimatedSeconds}s est.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "UTF-8 ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Placeholder notice if AI Polish clicked or Gemini engine selected
            if (aiEnhanceNotice != null || draft.engine == VoiceEngine.GEMINI_AI) {
                item {
                    FirebaseNoticeBanner()
                }
            }

            // Engine & Format Controls
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = "Synthesis Engine", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceEngine.entries.forEach { eng ->
                                FilterChip(
                                    selected = draft.engine == eng,
                                    onClick = { onEngineSelected(eng) },
                                    label = { Text("${eng.displayName} (${eng.badgeLabel})") },
                                    modifier = Modifier.testTag("engine_chip_${eng.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Output Format", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AudioFormat.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = draft.format == fmt,
                                        onClick = { onFormatSelected(fmt) },
                                        label = { Text(fmt.displayName) },
                                        modifier = Modifier.testTag("format_chip_${fmt.extension}")
                                    )
                                }
                            }
                        }
                        if (draft.engine == VoiceEngine.ON_DEVICE_TTS && draft.format == AudioFormat.MP3) {
                            Text(
                                text = "On-Device TTS outputs lossless WAV. Connect ElevenLabs API for cloud MP3 synthesis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioAmber
                            )
                        }
                    }
                }
            }

            // Voice Picker (Male/Female filter + Horizontal chips)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Select Voice", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = draft.genderFilter == null,
                                    onClick = { onGenderFilterChanged(null) },
                                    label = { Text("All") }
                                )
                                FilterChip(
                                    selected = draft.genderFilter == VoiceGender.FEMALE,
                                    onClick = { onGenderFilterChanged(VoiceGender.FEMALE) },
                                    label = { Text("Female") }
                                )
                                FilterChip(
                                    selected = draft.genderFilter == VoiceGender.MALE,
                                    onClick = { onGenderFilterChanged(VoiceGender.MALE) },
                                    label = { Text("Male") }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            filteredVoices.forEach { voice ->
                                val selected = voice.voiceId == draft.selectedVoiceId
                                Surface(
                                    onClick = { onVoiceSelected(voice) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = if (selected) {
                                        androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else null
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = voice.name,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = BengaliFontFamily,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${VoiceGender.fromRaw(voice.gender).displayName} • ${VoiceLanguage.fromCode(voice.languageCode).displayName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Voice Tuning Sliders (Speed, Pitch, Stability, Similarity)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(text = "Voice Controls", style = MaterialTheme.typography.titleMedium)
                        }
                        SliderRow(
                            label = "Speed",
                            valueText = "${"%.2f".format(draft.speed)}x",
                            value = draft.speed,
                            range = 0.5f..2.0f,
                            onValueChange = onSpeedChanged
                        )
                        SliderRow(
                            label = "Pitch",
                            valueText = "${"%.2f".format(draft.pitch)}x",
                            value = draft.pitch,
                            range = 0.5f..2.0f,
                            onValueChange = onPitchChanged
                        )
                        SliderRow(
                            label = "Stability (ElevenLabs)",
                            valueText = "${(draft.stability * 100).roundToInt()}%",
                            value = draft.stability,
                            range = 0f..1f,
                            onValueChange = onStabilityChanged
                        )
                        SliderRow(
                            label = "Similarity (ElevenLabs)",
                            valueText = "${(draft.similarity * 100).roundToInt()}%",
                            value = draft.similarity,
                            range = 0f..1f,
                            onValueChange = onSimilarityChanged
                        )
                    }
                }
            }

            // Generate Button & Status
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onGenerateClick,
                        enabled = !isGenerating && draft.text.isNotBlank() && !quota.isLimitReached,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("studio_generate_button")
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Generating Audio & SRT...")
                        } else {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (quota.isLimitReached) "Daily 5-Hour Limit Reached" else "Generate Audio & SRT",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    AnimatedVisibility(visible = isGenerating) {
                        LiveWaveformBars(
                            isAnimating = true,
                            barCount = 30,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        )
                    }

                    when (generationStatus) {
                        is GenerationStatus.Error -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = generationStatus.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        is GenerationStatus.Success -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = StudioEmerald.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = generationStatus.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioEmerald,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }

            // Active Audio Player
            if (activeRecord != null) {
                item {
                    ActiveAudioPlayerCard(
                        playerState = playerState,
                        onPlayPause = onPlayPause,
                        onStop = onStopPlayer,
                        onSeek = onSeekPlayer,
                        onDownloadAudio = { onExportAudio(activeRecord) },
                        onDownloadSrt = { onExportSrt(activeRecord) }
                    )
                }

                // Automatic Synchronized SRT Subtitle Preview Panel
                item {
                    val cues = remember(activeRecord.srtContent) {
                        SrtGenerator.parseSrtCues(activeRecord.srtContent)
                    }
                    val currentPos = if (playerState.activeRecordId == activeRecord.id) playerState.positionMs else -1L
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Subtitles,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Synchronized SRT (${cues.size} cues)",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Surface(
                                    onClick = { onExportSrt(activeRecord) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.testTag("srt_panel_export_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Download SRT file",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            "Save .SRT",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SrtGranularity.entries.forEach { mode ->
                                    FilterChip(
                                        selected = draft.srtGranularity == mode,
                                        onClick = { onSrtGranularityChanged(mode) },
                                        label = { Text(mode.displayName) },
                                        modifier = Modifier.testTag("srt_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                cues.take(24).forEach { cue ->
                                    val isActive = currentPos in cue.startMs..cue.endMs
                                    SrtCueRow(
                                        cue = cue,
                                        isActive = isActive,
                                        onClick = {
                                            if (playerState.activeRecordId == activeRecord.id && activeRecord.durationMs > 0L) {
                                                onSeekPlayer(cue.startMs.toFloat() / activeRecord.durationMs.toFloat())
                                            }
                                        }
                                    )
                                }
                                if (cues.size > 24) {
                                    Text(
                                        text = "+ ${cues.size - 24} more cues included in exported .srt file",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

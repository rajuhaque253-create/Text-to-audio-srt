package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.AudioPlayerState
import com.example.model.ElevenLabsConnectionState
import com.example.model.RecorderState
import com.example.model.VoiceGender
import com.example.model.VoiceLanguage
import com.example.ui.components.LiveWaveformBars
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose

@Composable
fun CloneLabScreen(
    recorderState: RecorderState,
    playerState: AudioPlayerState,
    elevenLabsState: ElevenLabsConnectionState,
    onRecordPermissionResult: (Boolean) -> Unit,
    onStopRecording: () -> Unit,
    onImportAudioUri: (android.net.Uri) -> Unit,
    onPreviewSample: () -> Unit,
    onClearSample: () -> Unit,
    onSaveClonedVoice: (
        name: String,
        description: String,
        language: VoiceLanguage,
        gender: VoiceGender,
        consentConfirmed: Boolean,
        uploadToElevenLabs: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(VoiceLanguage.BENGALI) }
    var gender by remember { mutableStateOf(VoiceGender.FEMALE) }
    var consentConfirmed by remember { mutableStateOf(false) }
    var uploadToElevenLabs by remember { mutableStateOf(elevenLabsState.isConnected) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRecordPermissionResult(granted)
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportAudioUri(uri)
    }

    val isPlayingSample = recorderState.samplePath != null &&
        playerState.activeFilePath == recorderState.samplePath &&
        playerState.isPlaying

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Visual Hero Banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_voice_clone_art),
                            contentDescription = "Voice cloning resonance illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF0B1120).copy(alpha = 0.15f),
                                            Color(0xFF0B1120).copy(alpha = 0.9f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            StatusPill(
                                label = "CONSENT REQUIRED",
                                color = StudioAmber,
                                icon = Icons.Rounded.VerifiedUser
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Personal Voice Clone Lab",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Record a clean 15–60s sample or import WAV/MP3 audio to build your personal profile.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                    }
                }
            }

            // Record / Upload Sample Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "1. Capture Voice Sample", style = MaterialTheme.typography.titleMedium)
                            if (recorderState.isRecording) {
                                StatusPill(label = "REC ${formatSec(recorderState.elapsedSeconds)}", color = StudioRose)
                            } else if (recorderState.samplePath != null) {
                                StatusPill(
                                    label = "Ready (${recorderState.sampleDurationSec}s)",
                                    color = StudioEmerald,
                                    icon = Icons.Rounded.CheckCircle
                                )
                            }
                        }

                        LiveWaveformBars(
                            isAnimating = recorderState.isRecording || isPlayingSample,
                            amplitudeOverride = if (recorderState.isRecording) recorderState.amplitude else null,
                            barCount = 28,
                            color = if (recorderState.isRecording) StudioRose else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (recorderState.isRecording) {
                                Button(
                                    onClick = onStopRecording,
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioRose),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("clone_stop_record_btn")
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Stop Recording")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            onRecordPermissionResult(true)
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("clone_record_btn")
                                ) {
                                    Icon(Icons.Rounded.Mic, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Record Mic")
                                }
                            }

                            FilledTonalButton(
                                onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                enabled = !recorderState.isRecording,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("clone_import_audio_btn")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import File")
                            }
                        }

                        if (recorderState.permissionDenied) {
                            Text(
                                text = "Microphone access was denied. Enable permission in system settings or tap Import File to upload an audio sample.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioAmber
                            )
                        }

                        if (recorderState.samplePath != null && !recorderState.isRecording) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(onClick = onPreviewSample) {
                                        Icon(
                                            imageVector = if (isPlayingSample) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlayingSample) "Pause sample" else "Play sample",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = recorderState.sampleDisplayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${recorderState.sampleDurationSec}s • ${if (recorderState.isImportedFile) "Imported audio" else "Mic recording"}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = onClearSample) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Discard sample",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Profile Metadata & Consent Form
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = "2. Voice Profile & Consent", style = MaterialTheme.typography.titleMedium)

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Voice Profile Name") },
                            placeholder = { Text("e.g. My Studio Voice") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clone_name_input")
                        )

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Style / Notes (optional)") },
                            placeholder = { Text("Warm narration, calm studio tone") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(text = "Primary Language", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = language == lang,
                                    onClick = { language = lang },
                                    label = { Text(lang.displayName) }
                                )
                            }
                        }

                        Text(text = "Voice Gender", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VoiceGender.entries.forEach { g ->
                                FilterChip(
                                    selected = gender == g,
                                    onClick = { gender = g },
                                    label = { Text(g.displayName) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Upload to ElevenLabs Clone API", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (elevenLabsState.isConnected) {
                                        "Creates a real neural clone via /v1/voices/add"
                                    } else {
                                        "Connect ElevenLabs API key in Settings to enable cloud upload"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uploadToElevenLabs,
                                onCheckedChange = { uploadToElevenLabs = it },
                                enabled = elevenLabsState.hasApiKey
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioAmber.copy(alpha = 0.1f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, StudioAmber.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { consentConfirmed = !consentConfirmed }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = consentConfirmed,
                                    onCheckedChange = { consentConfirmed = it },
                                    modifier = Modifier.testTag("clone_consent_checkbox")
                                )
                                Text(
                                    text = stringResource(R.string.clone_consent_label),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Button(
                            onClick = {
                                onSaveClonedVoice(
                                    name,
                                    description,
                                    language,
                                    gender,
                                    consentConfirmed,
                                    uploadToElevenLabs
                                )
                            },
                            enabled = consentConfirmed && name.isNotBlank() && recorderState.samplePath != null && !recorderState.isRecording,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("clone_save_profile_btn")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create Voice Profile")
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }
}

private fun formatSec(sec: Long): String {
    val m = sec / 60L
    val s = sec % 60L
    return "%02d:%02d".format(m, s)
}

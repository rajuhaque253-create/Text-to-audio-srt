package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.StudioPreferences
import com.example.model.AudioFormat
import com.example.model.ElevenLabsConnectionState
import com.example.model.SrtGranularity
import com.example.model.VoiceLanguage
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose

@Composable
fun SettingsScreen(
    preferences: StudioPreferences,
    elevenLabsState: ElevenLabsConnectionState,
    maskedApiKey: String,
    onToggleDarkTheme: (Boolean) -> Unit,
    onDefaultLanguageChanged: (VoiceLanguage) -> Unit,
    onDefaultFormatChanged: (AudioFormat) -> Unit,
    onDefaultSrtChanged: (SrtGranularity) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestConnection: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var apiKeyDraft by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(text = "API & Studio Settings", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Encrypted credentials, themes, defaults & setup guide",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Theme Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (preferences.isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(text = "Dark Studio Theme", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (preferences.isDarkTheme) "Nocturne Obsidian active" else "Warm Alabaster light active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = preferences.isDarkTheme,
                            onCheckedChange = onToggleDarkTheme,
                            modifier = Modifier.testTag("settings_theme_switch")
                        )
                    }
                }
            }

            // ElevenLabs Secure API Key Card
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(text = "ElevenLabs API Key", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusPill(
                                label = when {
                                    elevenLabsState.isTesting -> "Testing..."
                                    elevenLabsState.isConnected -> "Connected"
                                    elevenLabsState.hasApiKey -> "Saved"
                                    else -> "Not Set"
                                },
                                color = when {
                                    elevenLabsState.isConnected -> StudioEmerald
                                    elevenLabsState.hasApiKey -> StudioAmber
                                    else -> StudioRose
                                }
                            )
                        }

                        if (maskedApiKey.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Active Key (${elevenLabsState.keySourceLabel})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = maskedApiKey,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = { apiKeyDraft = it },
                            label = { Text("Enter new ElevenLabs API Key") },
                            placeholder = { Text("sk_...") },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showKey) "Hide key" else "Show key"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_elevenlabs_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (apiKeyDraft.isNotBlank()) {
                                        onSaveApiKey(apiKeyDraft)
                                        apiKeyDraft = ""
                                    }
                                },
                                enabled = apiKeyDraft.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_save_key_btn")
                            ) {
                                Text("Save Key")
                            }
                            FilledTonalButton(
                                onClick = onTestConnection,
                                enabled = !elevenLabsState.isTesting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_test_connection_btn")
                            ) {
                                if (elevenLabsState.isTesting) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Test API")
                            }
                        }

                        if (elevenLabsState.hasApiKey) {
                            OutlinedButton(
                                onClick = onClearApiKey,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Remove Saved Key")
                            }
                        }

                        Text(
                            text = elevenLabsState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (elevenLabsState.isConnected) StudioEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (elevenLabsState.isConnected) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StudioEmerald.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Plan: ${elevenLabsState.tierName} • Characters used: ${elevenLabsState.characterCount} / ${elevenLabsState.characterLimit}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StudioEmerald,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Keys entered here are encrypted with Android Keystore (AES-256-GCM) and kept private on your device. Never share your APK publicly if default secrets are configured.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Google AI Studio / Firebase status
            item {
                FirebaseNoticeBanner()
            }

            // Default Preferences Card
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
                        Text(text = "Studio Defaults", style = MaterialTheme.typography.titleMedium)

                        Text(text = "Default Language", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = preferences.defaultLanguage == lang,
                                    onClick = { onDefaultLanguageChanged(lang) },
                                    label = { Text(lang.displayName) }
                                )
                            }
                        }

                        Text(text = "Default Export Format", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = preferences.defaultFormat == fmt,
                                    onClick = { onDefaultFormatChanged(fmt) },
                                    label = { Text(fmt.displayName) }
                                )
                            }
                        }

                        Text(text = "Default SRT Mode", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SrtGranularity.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferences.defaultSrtGranularity == mode,
                                    onClick = { onDefaultSrtChanged(mode) },
                                    label = { Text(mode.displayName) }
                                )
                            }
                        }
                    }
                }
            }

            // Setup Instructions Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = "Quick Setup Guide", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "1. Local TTS works immediately offline/online for Bengali, Hindi, English & Urdu WAV synthesis.\n" +
                                "2. For ElevenLabs ultra-natural MP3 voices & cloud voice cloning, add your key above (or via AI Studio Secrets as ELEVENLABS_API_KEY) and tap Test API.\n" +
                                "3. Daily quota resets automatically at midnight local time (300 min / 5 hrs per day).\n" +
                                "4. For cloud Gemini voices & cross-device sync, enable Firebase setup to connect Firebase AI Logic and Firestore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Storage Cleanup
            item {
                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_clear_history_btn")
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = StudioRose)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear Audio & SRT History", color = StudioRose)
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear all history?") },
            text = { Text("This removes generated audio files and SRT export records stored on this device. Your saved voice profiles remain intact.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearHistory()
                        showClearConfirm = false
                    }
                ) {
                    Text("Clear History")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

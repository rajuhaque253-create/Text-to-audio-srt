package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.GenerationRecordEntity
import com.example.model.AudioFormat
import com.example.model.NavTab
import com.example.ui.ApplySystemBarStyle
import com.example.ui.VoiceMasterViewModel
import com.example.ui.components.QuotaLimitReachedDialog
import com.example.ui.screens.CloneLabScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VoicesScreen
import com.example.ui.theme.VoiceMasterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VoiceMasterApp()
        }
    }
}

private data class NavItemSpec(
    val tab: NavTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavItemSpec(NavTab.DASHBOARD, "Dashboard", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    NavItemSpec(NavTab.STUDIO, "Studio", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_studio"),
    NavItemSpec(NavTab.VOICES, "Voices", Icons.Rounded.RecordVoiceOver, Icons.Outlined.RecordVoiceOver, "nav_voices"),
    NavItemSpec(NavTab.CLONE, "Clone", Icons.Rounded.Mic, Icons.Outlined.Mic, "nav_clone"),
    NavItemSpec(NavTab.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun VoiceMasterApp(
    vm: VoiceMasterViewModel = viewModel()
) {
    val preferences by vm.preferences.collectAsStateWithLifecycle()
    val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
    val voices by vm.voices.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val srtExports by vm.srtExports.collectAsStateWithLifecycle()
    val totalGeneratedMs by vm.totalGeneratedMs.collectAsStateWithLifecycle()
    val dailyQuota by vm.dailyQuota.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    val activeRecord by vm.activeRecord.collectAsStateWithLifecycle()
    val generationStatus by vm.generationStatus.collectAsStateWithLifecycle()
    val playerState by vm.playerState.collectAsStateWithLifecycle()
    val recorderState by vm.recorderState.collectAsStateWithLifecycle()
    val elevenLabsState by vm.elevenLabsState.collectAsStateWithLifecycle()
    val maskedApiKey by vm.maskedApiKey.collectAsStateWithLifecycle()
    val aiEnhanceNotice by vm.aiEnhanceNotice.collectAsStateWithLifecycle()
    val showQuotaDialog by vm.showQuotaDialog.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.toastMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // SAF CreateDocument launchers for zero-permission MP3/WAV and SRT exports
    val exportWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri -> vm.completeAudioExport(uri) }

    val exportMp3Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mpeg")
    ) { uri -> vm.completeAudioExport(uri) }

    val exportSrtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri -> vm.completeSrtExport(uri) }

    val triggerAudioExport: (GenerationRecordEntity) -> Unit = { record ->
        val fileName = vm.prepareAudioExport(record)
        val fmt = AudioFormat.fromRaw(record.format)
        if (fmt == AudioFormat.MP3) {
            exportMp3Launcher.launch(fileName)
        } else {
            exportWavLauncher.launch(fileName)
        }
    }

    val triggerSrtExport: (GenerationRecordEntity) -> Unit = { record ->
        val fileName = vm.prepareSrtExport(record)
        exportSrtLauncher.launch(fileName)
    }

    // Back press on secondary tabs returns cleanly to Dashboard
    if (selectedTab != NavTab.DASHBOARD) {
        BackHandler { vm.selectTab(NavTab.DASHBOARD) }
    }

    VoiceMasterTheme(darkTheme = preferences.isDarkTheme) {
        ApplySystemBarStyle(darkTheme = preferences.isDarkTheme)

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                navItems.forEach { spec ->
                                    val selected = selectedTab == spec.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { vm.selectTab(spec.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                                contentDescription = spec.label
                                            )
                                        },
                                        label = { Text(spec.label) },
                                        modifier = Modifier.testTag(spec.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                navItems.forEach { spec ->
                                    val selected = selectedTab == spec.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { vm.selectTab(spec.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                                contentDescription = spec.label
                                            )
                                        },
                                        label = { Text(spec.label) },
                                        modifier = Modifier.testTag(spec.testTag)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (selectedTab) {
                                NavTab.DASHBOARD -> DashboardScreen(
                                    quota = dailyQuota,
                                    totalGeneratedMs = totalGeneratedMs,
                                    savedVoicesCount = voices.size,
                                    history = history,
                                    srtExports = srtExports,
                                    elevenLabsState = elevenLabsState,
                                    playerState = playerState,
                                    onNavigate = vm::selectTab,
                                    onPlayRecord = vm::playRecord,
                                    onExportAudio = triggerAudioExport,
                                    onExportSrt = triggerSrtExport,
                                    onDeleteRecord = vm::deleteRecord
                                )

                                NavTab.STUDIO -> StudioScreen(
                                    draft = draft,
                                    voices = voices,
                                    quota = dailyQuota,
                                    generationStatus = generationStatus,
                                    activeRecord = activeRecord,
                                    playerState = playerState,
                                    aiEnhanceNotice = aiEnhanceNotice,
                                    onTextChange = vm::updateDraftText,
                                    onLanguageSelected = { vm.selectLanguage(it) },
                                    onEngineSelected = vm::selectEngine,
                                    onVoiceSelected = vm::selectVoice,
                                    onGenderFilterChanged = vm::setGenderFilter,
                                    onFormatSelected = vm::setFormat,
                                    onSpeedChanged = vm::setSpeed,
                                    onPitchChanged = vm::setPitch,
                                    onStabilityChanged = vm::setStability,
                                    onSimilarityChanged = vm::setSimilarity,
                                    onSrtGranularityChanged = vm::setSrtGranularity,
                                    onAiEnhanceClick = vm::runAiScriptEnhancement,
                                    onGenerateClick = vm::generateSpeech,
                                    onPlayPause = vm::pauseOrResumePlayer,
                                    onStopPlayer = vm::stopPlayer,
                                    onSeekPlayer = vm::seekPlayer,
                                    onExportAudio = triggerAudioExport,
                                    onExportSrt = triggerSrtExport
                                )

                                NavTab.VOICES -> VoicesScreen(
                                    voices = voices,
                                    elevenLabsState = elevenLabsState,
                                    onSyncElevenLabs = vm::syncElevenLabsVoices,
                                    onAddCustomVoice = vm::addCustomVoiceId,
                                    onPreviewVoice = vm::previewVoice,
                                    onUseVoiceInStudio = { voice ->
                                        vm.selectVoice(voice)
                                        vm.selectTab(NavTab.STUDIO)
                                    },
                                    onToggleFavorite = vm::toggleFavoriteVoice,
                                    onDeleteVoice = vm::deleteVoice
                                )

                                NavTab.CLONE -> CloneLabScreen(
                                    recorderState = recorderState,
                                    playerState = playerState,
                                    elevenLabsState = elevenLabsState,
                                    onRecordPermissionResult = vm::onRecordPermissionResult,
                                    onStopRecording = vm::stopSampleRecording,
                                    onImportAudioUri = vm::importVoiceSample,
                                    onPreviewSample = vm::previewRecordedSample,
                                    onClearSample = vm::clearSample,
                                    onSaveClonedVoice = vm::saveClonedVoice
                                )

                                NavTab.SETTINGS -> SettingsScreen(
                                    preferences = preferences,
                                    elevenLabsState = elevenLabsState,
                                    maskedApiKey = maskedApiKey,
                                    onToggleDarkTheme = vm::setDarkTheme,
                                    onDefaultLanguageChanged = vm::setDefaultLanguage,
                                    onDefaultFormatChanged = vm::setDefaultFormat,
                                    onDefaultSrtChanged = vm::setDefaultSrtGranularity,
                                    onSaveApiKey = vm::saveElevenLabsApiKey,
                                    onClearApiKey = vm::clearElevenLabsApiKey,
                                    onTestConnection = vm::testElevenLabsConnection,
                                    onClearHistory = vm::clearAllHistory
                                )
                            }
                        }
                    }
                }
            }

            if (showQuotaDialog) {
                QuotaLimitReachedDialog(
                    resetCountdown = dailyQuota.resetCountdownText,
                    onDismiss = vm::dismissQuotaDialog
                )
            }
        }
    }
}

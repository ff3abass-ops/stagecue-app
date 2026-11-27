package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.StageTab
import com.example.ui.StageViewModel
import com.example.ui.components.CreateCueModal
import com.example.ui.components.StageConsoleHeader
import com.example.ui.screens.MusicAdvisorScreen
import com.example.ui.screens.SoundboardScreen
import com.example.ui.theme.StageAmberContainer
import com.example.ui.theme.StageAmberPrimary
import com.example.ui.theme.StageConsoleSurface
import com.example.ui.theme.StageCueTheme
import com.example.ui.theme.StageObsidian
import com.example.ui.theme.StageTextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            StageCueTheme {
                StageCueApp()
            }
        }
    }
}

@Composable
fun StageCueApp(
    viewModel: StageViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val systemDirection = LocalLayoutDirection.current
    val resolvedDirection = when (uiState.rtlOverride) {
        true -> LayoutDirection.Rtl
        false -> LayoutDirection.Ltr
        null -> systemDirection
    }
    val isRtl = resolvedDirection == LayoutDirection.Rtl

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    // Handle back navigation cleanly when on Soundboard tab or modal open
    BackHandler(enabled = uiState.isCreateModalOpen || uiState.selectedTab == StageTab.SOUNDBOARD) {
        if (uiState.isCreateModalOpen) {
            viewModel.closeCreateModal()
        } else if (uiState.selectedTab == StageTab.SOUNDBOARD) {
            viewModel.selectTab(StageTab.ADVISOR)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides resolvedDirection) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(StageObsidian)
        ) {
            val useNavRail = maxWidth >= 700.dp

            Scaffold(
                containerColor = StageObsidian,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    StageConsoleHeader(
                        activeCount = uiState.activeCueIds.count { it != "__preview__" },
                        masterVolume = uiState.masterVolume,
                        isRtl = isRtl,
                        onVolumeChange = viewModel::setMasterVolume,
                        onStopAll = viewModel::stopAll,
                        onToggleRtl = { viewModel.toggleRtl(isRtl) }
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = StageConsoleSurface,
                            tonalElevation = 0.dp,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            NavigationBarItem(
                                selected = uiState.selectedTab == StageTab.ADVISOR,
                                onClick = { viewModel.selectTab(StageTab.ADVISOR) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = stringResource(R.string.tab_advisor)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_advisor),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StageAmberPrimary,
                                    selectedTextColor = StageAmberPrimary,
                                    indicatorColor = StageAmberContainer,
                                    unselectedIconColor = StageTextSecondary,
                                    unselectedTextColor = StageTextSecondary
                                ),
                                modifier = Modifier.testTag("nav_tab_advisor")
                            )
                            NavigationBarItem(
                                selected = uiState.selectedTab == StageTab.SOUNDBOARD,
                                onClick = { viewModel.selectTab(StageTab.SOUNDBOARD) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.GridView,
                                        contentDescription = stringResource(R.string.tab_soundboard)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_soundboard),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StageAmberPrimary,
                                    selectedTextColor = StageAmberPrimary,
                                    indicatorColor = StageAmberContainer,
                                    unselectedIconColor = StageTextSecondary,
                                    unselectedTextColor = StageTextSecondary
                                ),
                                modifier = Modifier.testTag("nav_tab_soundboard")
                            )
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
                            containerColor = StageConsoleSurface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            NavigationRailItem(
                                selected = uiState.selectedTab == StageTab.ADVISOR,
                                onClick = { viewModel.selectTab(StageTab.ADVISOR) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = stringResource(R.string.tab_advisor)
                                    )
                                },
                                label = {
                                    Text(stringResource(R.string.tab_advisor))
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = StageAmberPrimary,
                                    selectedTextColor = StageAmberPrimary,
                                    indicatorColor = StageAmberContainer,
                                    unselectedIconColor = StageTextSecondary,
                                    unselectedTextColor = StageTextSecondary
                                )
                            )
                            NavigationRailItem(
                                selected = uiState.selectedTab == StageTab.SOUNDBOARD,
                                onClick = { viewModel.selectTab(StageTab.SOUNDBOARD) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.GridView,
                                        contentDescription = stringResource(R.string.tab_soundboard)
                                    )
                                },
                                label = {
                                    Text(stringResource(R.string.tab_soundboard))
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = StageAmberPrimary,
                                    selectedTextColor = StageAmberPrimary,
                                    indicatorColor = StageAmberContainer,
                                    unselectedIconColor = StageTextSecondary,
                                    unselectedTextColor = StageTextSecondary
                                )
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        when (uiState.selectedTab) {
                            StageTab.ADVISOR -> {
                                MusicAdvisorScreen(
                                    messages = uiState.advisorMessages,
                                    isThinking = uiState.isAdvisorThinking,
                                    onSendPrompt = viewModel::sendScenePrompt,
                                    onAddRecommendation = viewModel::addRecommendationToSoundboard,
                                    onOpenSoundboard = { viewModel.selectTab(StageTab.SOUNDBOARD) },
                                    onClearChat = viewModel::clearAdvisorChat
                                )
                            }

                            StageTab.SOUNDBOARD -> {
                                SoundboardScreen(
                                    cues = uiState.cues,
                                    activeCueIds = uiState.activeCueIds,
                                    selectedFilter = uiState.soundboardFilter,
                                    onSelectFilter = viewModel::selectFilter,
                                    onToggleCue = viewModel::toggleCue,
                                    onDeleteCue = viewModel::deleteCue,
                                    onOpenCreateModal = viewModel::openCreateModal
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.isCreateModalOpen) {
                CreateCueModal(
                    importedAudio = uiState.importedAudio,
                    isImportingAudio = uiState.isImportingAudio,
                    isPreviewPlaying = uiState.activeCueIds.contains("__preview__"),
                    onDismiss = viewModel::closeCreateModal,
                    onImportAudioUri = viewModel::importAudioFile,
                    onClearImportedAudio = viewModel::clearImportedAudio,
                    onPreviewPreset = viewModel::previewPreset,
                    onStopPreview = viewModel::stopPreview,
                    onSaveCue = viewModel::createCustomCue
                )
            }
        }
    }
}

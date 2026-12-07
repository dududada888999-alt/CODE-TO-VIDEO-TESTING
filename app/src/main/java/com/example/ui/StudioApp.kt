package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.CodeEditorPanel
import com.example.ui.components.LivePreviewAndPlayer
import com.example.ui.components.NodeServerSheet
import com.example.ui.components.RenderedGalleryScreen
import com.example.ui.components.StudioTopBar
import com.example.ui.components.VideoConfigPanel
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCardSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletPrimary
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

@Composable
fun StudioApp(
    viewModel: StudioViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    if (state.showServerSheet) {
        NodeServerSheet(
            serverUrl = state.serverUrl,
            serverStatus = state.serverStatus,
            onServerUrlChange = viewModel::updateServerUrl,
            onTestConnection = { viewModel.checkNodeServer(silent = false) },
            onDismiss = { viewModel.openServerSheet(false) }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBgDeep)
    ) {
        val isExpandedScreen = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = StudioBgDeep,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                StudioTopBar(
                    aspectRatio = state.aspectRatio,
                    quality = state.quality,
                    fps = state.fps,
                    serverStatus = state.serverStatus,
                    onOpenServerSheet = { viewModel.openServerSheet(true) }
                )
            },
            bottomBar = {
                if (!isExpandedScreen) {
                    StudioBottomBar(
                        selectedIndex = state.selectedNavIndex,
                        renderedCount = state.renderedVideos.size,
                        onSelectIndex = viewModel::selectNavIndex
                    )
                }
            }
        ) { innerPadding ->
            if (isExpandedScreen) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    StudioNavigationRail(
                        selectedIndex = state.selectedNavIndex,
                        renderedCount = state.renderedVideos.size,
                        onSelectIndex = viewModel::selectNavIndex
                    )
                    ExpandedStudioContent(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                CompactStudioContent(
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun CompactStudioContent(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    when (state.selectedNavIndex) {
        0 -> {
            Column(
                modifier = modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CodeEditorPanel(
                    projectTitle = state.projectTitle,
                    codeMode = state.codeMode,
                    activeCodeTab = state.activeCodeTab,
                    selectedTemplateId = state.selectedTemplateId,
                    htmlCode = state.htmlCode,
                    cssCode = state.cssCode,
                    jsCode = state.jsCode,
                    singleFileCode = state.singleFileCode,
                    aiPrompt = state.aiPrompt,
                    aiEnhanceExisting = state.aiEnhanceExisting,
                    aiState = state.aiState,
                    onTitleChange = viewModel::setProjectTitle,
                    onCodeModeChange = viewModel::setCodeMode,
                    onSelectCodeTab = viewModel::selectCodeTab,
                    onCodeChange = viewModel::updateActiveCode,
                    onInsertSnippet = viewModel::insertSnippet,
                    onSelectTemplate = viewModel::applyTemplate,
                    onRunPreview = {
                        viewModel.refreshPreview()
                        viewModel.selectNavIndex(1)
                    },
                    onAiPromptChange = viewModel::updateAiPrompt,
                    onAiEnhanceChange = viewModel::setAiEnhanceExisting,
                    onGenerateWithAi = viewModel::generateCodeWithAi
                )
                VideoConfigPanel(
                    aspectRatio = state.aspectRatio,
                    quality = state.quality,
                    fps = state.fps,
                    durationSec = state.durationSec,
                    engineMode = state.engineMode,
                    renderStatus = state.renderStatus,
                    onSelectAspectRatio = viewModel::setAspectRatio,
                    onSelectQuality = viewModel::setQuality,
                    onSelectFps = viewModel::setFps,
                    onDurationChange = viewModel::setDurationSec,
                    onSelectEngineMode = viewModel::setEngineMode,
                    onProcessVideo = viewModel::startRenderVideo,
                    onCancelRender = viewModel::cancelRender
                )
            }
        }
        1 -> {
            Column(
                modifier = modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LivePreviewAndPlayer(
                    htmlCode = state.htmlCode,
                    cssCode = state.cssCode,
                    jsCode = state.jsCode,
                    singleFileCode = state.singleFileCode,
                    codeMode = state.codeMode,
                    aspectRatio = state.aspectRatio,
                    quality = state.quality,
                    previewRefreshToken = state.previewRefreshToken,
                    activePlayerVideo = state.activePlayerVideo,
                    onRefreshPreview = viewModel::refreshPreview,
                    onSaveToGallery = viewModel::saveVideoToGallery,
                    onShareVideo = viewModel::shareVideo,
                    onExportZip = viewModel::exportProjectZip
                )
            }
        }
        else -> {
            RenderedGalleryScreen(
                videos = state.renderedVideos,
                onPlayVideo = viewModel::selectVideoForPlayback,
                onLoadCode = viewModel::loadVideoProjectIntoEditor,
                onSaveToGallery = viewModel::saveVideoToGallery,
                onShareVideo = viewModel::shareVideo,
                onExportZip = viewModel::exportProjectZip,
                onDeleteVideo = viewModel::deleteRenderedVideo,
                onGoToStudio = { viewModel.selectNavIndex(0) },
                modifier = modifier
            )
        }
    }
}

@Composable
private fun ExpandedStudioContent(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    if (state.selectedNavIndex == 2) {
        RenderedGalleryScreen(
            videos = state.renderedVideos,
            onPlayVideo = viewModel::selectVideoForPlayback,
            onLoadCode = viewModel::loadVideoProjectIntoEditor,
            onSaveToGallery = viewModel::saveVideoToGallery,
            onShareVideo = viewModel::shareVideo,
            onExportZip = viewModel::exportProjectZip,
            onDeleteVideo = viewModel::deleteRenderedVideo,
            onGoToStudio = { viewModel.selectNavIndex(0) },
            modifier = modifier
                .fillMaxSize()
                .widthIn(max = 900.dp)
        )
    } else {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CodeEditorPanel(
                    projectTitle = state.projectTitle,
                    codeMode = state.codeMode,
                    activeCodeTab = state.activeCodeTab,
                    selectedTemplateId = state.selectedTemplateId,
                    htmlCode = state.htmlCode,
                    cssCode = state.cssCode,
                    jsCode = state.jsCode,
                    singleFileCode = state.singleFileCode,
                    aiPrompt = state.aiPrompt,
                    aiEnhanceExisting = state.aiEnhanceExisting,
                    aiState = state.aiState,
                    onTitleChange = viewModel::setProjectTitle,
                    onCodeModeChange = viewModel::setCodeMode,
                    onSelectCodeTab = viewModel::selectCodeTab,
                    onCodeChange = viewModel::updateActiveCode,
                    onInsertSnippet = viewModel::insertSnippet,
                    onSelectTemplate = viewModel::applyTemplate,
                    onRunPreview = viewModel::refreshPreview,
                    onAiPromptChange = viewModel::updateAiPrompt,
                    onAiEnhanceChange = viewModel::setAiEnhanceExisting,
                    onGenerateWithAi = viewModel::generateCodeWithAi
                )
            }
            Column(
                modifier = Modifier
                    .weight(0.9f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LivePreviewAndPlayer(
                    htmlCode = state.htmlCode,
                    cssCode = state.cssCode,
                    jsCode = state.jsCode,
                    singleFileCode = state.singleFileCode,
                    codeMode = state.codeMode,
                    aspectRatio = state.aspectRatio,
                    quality = state.quality,
                    previewRefreshToken = state.previewRefreshToken,
                    activePlayerVideo = state.activePlayerVideo,
                    onRefreshPreview = viewModel::refreshPreview,
                    onSaveToGallery = viewModel::saveVideoToGallery,
                    onShareVideo = viewModel::shareVideo,
                    onExportZip = viewModel::exportProjectZip
                )
                VideoConfigPanel(
                    aspectRatio = state.aspectRatio,
                    quality = state.quality,
                    fps = state.fps,
                    durationSec = state.durationSec,
                    engineMode = state.engineMode,
                    renderStatus = state.renderStatus,
                    onSelectAspectRatio = viewModel::setAspectRatio,
                    onSelectQuality = viewModel::setQuality,
                    onSelectFps = viewModel::setFps,
                    onDurationChange = viewModel::setDurationSec,
                    onSelectEngineMode = viewModel::setEngineMode,
                    onProcessVideo = viewModel::startRenderVideo,
                    onCancelRender = viewModel::cancelRender
                )
            }
        }
    }
}

@Composable
private fun StudioBottomBar(
    selectedIndex: Int,
    renderedCount: Int,
    onSelectIndex: (Int) -> Unit
) {
    NavigationBar(
        containerColor = StudioCardSurface,
        windowInsets = WindowInsets.navigationBars
    ) {
        val navColors = NavigationBarItemDefaults.colors(
            selectedIconColor = CyanAccent,
            selectedTextColor = TextPrimary,
            indicatorColor = VioletPrimary.copy(alpha = 0.28f),
            unselectedIconColor = TextSecondary,
            unselectedTextColor = TextSecondary
        )

        NavigationBarItem(
            selected = selectedIndex == 0,
            onClick = { onSelectIndex(0) },
            colors = navColors,
            icon = {
                Icon(
                    imageVector = if (selectedIndex == 0) Icons.Rounded.Code else Icons.Outlined.Code,
                    contentDescription = "Studio Kode"
                )
            },
            label = { Text("Studio") },
            modifier = Modifier.testTag("nav_studio")
        )

        NavigationBarItem(
            selected = selectedIndex == 1,
            onClick = { onSelectIndex(1) },
            colors = navColors,
            icon = {
                Icon(
                    imageVector = if (selectedIndex == 1) Icons.Rounded.PlayCircle else Icons.Outlined.PlayCircle,
                    contentDescription = "Pratinjau & Pemutar"
                )
            },
            label = { Text("Pratinjau") },
            modifier = Modifier.testTag("nav_preview")
        )

        NavigationBarItem(
            selected = selectedIndex == 2,
            onClick = { onSelectIndex(2) },
            colors = navColors,
            icon = {
                BadgedBox(
                    badge = {
                        if (renderedCount > 0) {
                            Badge(containerColor = CyanAccent, contentColor = StudioBgDeep) {
                                Text(renderedCount.toString())
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (selectedIndex == 2) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary,
                        contentDescription = "Hasil Render"
                    )
                }
            },
            label = { Text("Hasil") },
            modifier = Modifier.testTag("nav_gallery")
        )
    }
}

@Composable
private fun StudioNavigationRail(
    selectedIndex: Int,
    renderedCount: Int,
    onSelectIndex: (Int) -> Unit
) {
    NavigationRail(
        containerColor = StudioCardSurface,
        modifier = Modifier.fillMaxHeight()
    ) {
        val railColors = NavigationRailItemDefaults.colors(
            selectedIconColor = CyanAccent,
            selectedTextColor = TextPrimary,
            indicatorColor = StudioCardElevated,
            unselectedIconColor = TextSecondary,
            unselectedTextColor = TextSecondary
        )
        NavigationRailItem(
            selected = selectedIndex != 2,
            onClick = { onSelectIndex(0) },
            colors = railColors,
            icon = { Icon(Icons.Rounded.Code, contentDescription = "Studio") },
            label = { Text("Studio") }
        )
        NavigationRailItem(
            selected = selectedIndex == 2,
            onClick = { onSelectIndex(2) },
            colors = railColors,
            icon = {
                BadgedBox(
                    badge = {
                        if (renderedCount > 0) {
                            Badge(containerColor = CyanAccent, contentColor = StudioBgDeep) {
                                Text(renderedCount.toString())
                            }
                        }
                    }
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = "Hasil")
                }
            },
            label = { Text("Hasil") }
        )
    }
}

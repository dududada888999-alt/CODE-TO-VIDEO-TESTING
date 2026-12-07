package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiCodeState
import com.example.ai.GeminiCodeAssistant
import com.example.data.StudioPreferences
import com.example.data.VideoRepository
import com.example.engine.HtmlComposer
import com.example.model.AspectRatioOption
import com.example.model.CodeMode
import com.example.model.CodeTab
import com.example.model.CodeTemplate
import com.example.model.FrameRateOption
import com.example.model.NodeServerStatus
import com.example.model.RenderEngineMode
import com.example.model.RenderStatus
import com.example.model.RenderedVideo
import com.example.model.VideoQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class StudioUiState(
    val projectTitle: String = "Neon Orbit Studio",
    val codeMode: CodeMode = CodeMode.SPLIT_WEB,
    val activeCodeTab: CodeTab = CodeTab.HTML,
    val selectedTemplateId: String = HtmlComposer.defaultTemplates.first().id,
    val htmlCode: String = HtmlComposer.defaultTemplates.first().html,
    val cssCode: String = HtmlComposer.defaultTemplates.first().css,
    val jsCode: String = HtmlComposer.defaultTemplates.first().js,
    val singleFileCode: String = HtmlComposer.defaultTemplates.first().singleFileCode,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val quality: VideoQuality = VideoQuality.Q_720P,
    val fps: FrameRateOption = FrameRateOption.FPS_30,
    val durationSec: Int = 5,
    val engineMode: RenderEngineMode = RenderEngineMode.AUTO,
    val serverUrl: String = "http://10.0.2.2:3000",
    val serverStatus: NodeServerStatus = NodeServerStatus(),
    val renderStatus: RenderStatus = RenderStatus.Idle,
    val renderedVideos: List<RenderedVideo> = emptyList(),
    val activePlayerVideo: RenderedVideo? = null,
    val previewRefreshToken: Int = 0,
    val selectedNavIndex: Int = 0,
    val showServerSheet: Boolean = false,
    val snackbarMessage: String? = null,
    val aiPrompt: String = "",
    val aiEnhanceExisting: Boolean = false,
    val aiState: AiCodeState = AiCodeState.Idle
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = StudioPreferences(application)
    private val repository = VideoRepository(application)
    private val aiAssistant = GeminiCodeAssistant()

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var renderJob: Job? = null
    private var aiJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = prefs.settingsFlow.first()
            val history = repository.loadHistory()
            _uiState.update {
                it.copy(
                    serverUrl = saved.serverUrl,
                    engineMode = saved.engineMode,
                    aspectRatio = saved.aspectRatio,
                    quality = saved.quality,
                    fps = saved.fps,
                    durationSec = saved.durationSec,
                    renderedVideos = history,
                    activePlayerVideo = history.firstOrNull()
                )
            }
            checkNodeServer(silent = true)
        }
    }

    fun selectNavIndex(index: Int) {
        _uiState.update { it.copy(selectedNavIndex = index) }
    }

    fun setProjectTitle(title: String) {
        _uiState.update { it.copy(projectTitle = title) }
    }

    fun setCodeMode(mode: CodeMode) {
        _uiState.update {
            val nextSingle = if (mode == CodeMode.SINGLE_FILE && it.singleFileCode.isBlank()) {
                HtmlComposer.buildDocument(
                    html = it.htmlCode,
                    css = it.cssCode,
                    js = it.jsCode,
                    singleFileCode = "",
                    codeMode = CodeMode.SPLIT_WEB,
                    width = 1280,
                    height = 720,
                    virtualClockMode = false
                )
            } else {
                it.singleFileCode
            }
            it.copy(codeMode = mode, singleFileCode = nextSingle, previewRefreshToken = it.previewRefreshToken + 1)
        }
    }

    fun selectCodeTab(tab: CodeTab) {
        _uiState.update { it.copy(activeCodeTab = tab) }
    }

    fun updateActiveCode(newCode: String) {
        _uiState.update { state ->
            when {
                state.codeMode == CodeMode.SINGLE_FILE -> state.copy(singleFileCode = newCode)
                state.activeCodeTab == CodeTab.HTML -> state.copy(htmlCode = newCode)
                state.activeCodeTab == CodeTab.CSS -> state.copy(cssCode = newCode)
                else -> state.copy(jsCode = newCode)
            }
        }
    }

    fun insertSnippet(snippet: String) {
        _uiState.update { state ->
            val current = when {
                state.codeMode == CodeMode.SINGLE_FILE -> state.singleFileCode
                state.activeCodeTab == CodeTab.HTML -> state.htmlCode
                state.activeCodeTab == CodeTab.CSS -> state.cssCode
                else -> state.jsCode
            }
            val updated = if (current.isBlank()) snippet else "$current\n$snippet"
            when {
                state.codeMode == CodeMode.SINGLE_FILE -> state.copy(singleFileCode = updated)
                state.activeCodeTab == CodeTab.HTML -> state.copy(htmlCode = updated)
                state.activeCodeTab == CodeTab.CSS -> state.copy(cssCode = updated)
                else -> state.copy(jsCode = updated)
            }
        }
    }

    fun applyTemplate(template: CodeTemplate) {
        _uiState.update {
            it.copy(
                selectedTemplateId = template.id,
                projectTitle = template.title,
                htmlCode = template.html,
                cssCode = template.css,
                jsCode = template.js,
                singleFileCode = template.singleFileCode.ifBlank {
                    HtmlComposer.buildDocument(
                        html = template.html,
                        css = template.css,
                        js = template.js,
                        singleFileCode = "",
                        codeMode = CodeMode.SPLIT_WEB,
                        width = 1280,
                        height = 720,
                        virtualClockMode = false
                    )
                },
                previewRefreshToken = it.previewRefreshToken + 1,
                snackbarMessage = "Template '${template.title}' dimuat"
            )
        }
    }

    fun loadVideoProjectIntoEditor(video: RenderedVideo) {
        val mode = CodeMode.entries.find { it.name == video.codeMode } ?: CodeMode.SPLIT_WEB
        _uiState.update {
            it.copy(
                projectTitle = video.title,
                codeMode = mode,
                htmlCode = video.html,
                cssCode = video.css,
                jsCode = video.js,
                singleFileCode = video.singleCode,
                selectedNavIndex = 0,
                previewRefreshToken = it.previewRefreshToken + 1,
                snackbarMessage = "Kode dari '${video.title}' dimuat ulang"
            )
        }
    }

    fun refreshPreview() {
        _uiState.update { it.copy(previewRefreshToken = it.previewRefreshToken + 1) }
    }

    fun setAspectRatio(ratio: AspectRatioOption) {
        _uiState.update { it.copy(aspectRatio = ratio) }
        persistVideoConfig()
    }

    fun setQuality(quality: VideoQuality) {
        _uiState.update { it.copy(quality = quality) }
        persistVideoConfig()
    }

    fun setFps(fps: FrameRateOption) {
        _uiState.update { it.copy(fps = fps) }
        persistVideoConfig()
    }

    fun setDurationSec(sec: Int) {
        _uiState.update { it.copy(durationSec = sec.coerceIn(2, 15)) }
        persistVideoConfig()
    }

    fun setEngineMode(mode: RenderEngineMode) {
        _uiState.update { it.copy(engineMode = mode) }
        viewModelScope.launch { prefs.saveEngineMode(mode) }
    }

    private fun persistVideoConfig() {
        val s = _uiState.value
        viewModelScope.launch {
            prefs.saveVideoConfig(s.aspectRatio, s.quality, s.fps, s.durationSec)
        }
    }

    fun openServerSheet(show: Boolean) {
        _uiState.update { it.copy(showServerSheet = show) }
    }

    fun updateServerUrl(url: String) {
        _uiState.update { it.copy(serverUrl = url) }
        viewModelScope.launch { prefs.saveServerUrl(url) }
    }

    fun checkNodeServer(silent: Boolean = false) {
        val url = _uiState.value.serverUrl
        viewModelScope.launch {
            _uiState.update {
                it.copy(serverStatus = it.serverStatus.copy(isChecking = true))
            }
            val result = repository.checkNodeServer(url)
            _uiState.update {
                it.copy(
                    serverStatus = result,
                    snackbarMessage = if (silent) it.snackbarMessage else result.statusText
                )
            }
        }
    }

    fun startRenderVideo() {
        if (renderJob?.isActive == true) return
        val state = _uiState.value

        val hasAnyCode = if (state.codeMode == CodeMode.SINGLE_FILE) {
            state.singleFileCode.isNotBlank()
        } else {
            state.htmlCode.isNotBlank() || state.cssCode.isNotBlank() || state.jsCode.isNotBlank()
        }

        if (!hasAnyCode) {
            _uiState.update { it.copy(snackbarMessage = "Tulis kode HTML, CSS, atau JS terlebih dahulu.") }
            return
        }

        renderJob = viewModelScope.launch {
            val totalFrames = state.fps.fps * state.durationSec
            _uiState.update {
                it.copy(
                    renderStatus = RenderStatus.Rendering(
                        progress = 1,
                        currentFrame = 0,
                        totalFrames = totalFrames,
                        message = "Memulai proses render video…",
                        engineLabel = state.engineMode.label
                    )
                )
            }

            try {
                val rendered = repository.renderVideo(
                    title = state.projectTitle,
                    html = state.htmlCode,
                    css = state.cssCode,
                    js = state.jsCode,
                    singleCode = state.singleFileCode,
                    codeMode = state.codeMode,
                    aspectRatio = state.aspectRatio,
                    quality = state.quality,
                    fpsOption = state.fps,
                    durationSec = state.durationSec,
                    engineMode = state.engineMode,
                    serverUrl = state.serverUrl
                ) { pct, cur, total, msg, engineLabel ->
                    _uiState.update {
                        it.copy(
                            renderStatus = RenderStatus.Rendering(
                                progress = pct,
                                currentFrame = cur,
                                totalFrames = total,
                                message = msg,
                                engineLabel = engineLabel
                            )
                        )
                    }
                }

                val updatedList = repository.loadHistory()
                _uiState.update {
                    it.copy(
                        renderStatus = RenderStatus.Success(rendered),
                        renderedVideos = updatedList,
                        activePlayerVideo = rendered,
                        selectedNavIndex = 1,
                        snackbarMessage = "Video MP4 selesai (${rendered.width}x${rendered.height}, ${rendered.fps} FPS)"
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        renderStatus = RenderStatus.Error(t.message ?: "Gagal merender video"),
                        snackbarMessage = t.message ?: "Gagal merender video"
                    )
                }
            }
        }
    }

    fun cancelRender() {
        renderJob?.cancel()
        renderJob = null
        _uiState.update {
            it.copy(
                renderStatus = RenderStatus.Idle,
                snackbarMessage = "Proses render dibatalkan"
            )
        }
    }

    fun selectVideoForPlayback(video: RenderedVideo) {
        _uiState.update {
            it.copy(
                activePlayerVideo = video,
                selectedNavIndex = 1
            )
        }
    }

    fun deleteRenderedVideo(video: RenderedVideo) {
        viewModelScope.launch {
            val updated = repository.deleteVideo(video.id)
            _uiState.update {
                val nextPlayer = if (it.activePlayerVideo?.id == video.id) updated.firstOrNull() else it.activePlayerVideo
                it.copy(
                    renderedVideos = updated,
                    activePlayerVideo = nextPlayer,
                    snackbarMessage = "Video dihapus"
                )
            }
        }
    }

    fun saveVideoToGallery(video: RenderedVideo) {
        viewModelScope.launch {
            val res = repository.saveVideoToGallery(video)
            _uiState.update {
                it.copy(
                    snackbarMessage = res.fold(
                        onSuccess = { "Tersimpan ke Galeri (Movies/Code2Video)" },
                        onFailure = { err -> "Gagal menyimpan ke Galeri: ${err.message}" }
                    )
                )
            }
        }
    }

    fun shareVideo(video: RenderedVideo) {
        val ctx = getApplication<Application>()
        val file = File(video.filePath)
        if (!file.exists()) {
            _uiState.update { it.copy(snackbarMessage = "File MP4 tidak ditemukan") }
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, video.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(Intent.createChooser(intent, "Bagikan Video MP4").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun exportProjectZip(video: RenderedVideo) {
        viewModelScope.launch {
            try {
                val zipFile = repository.exportProjectZip(video)
                val ctx = getApplication<Application>()
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", zipFile)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "${video.title} - Bundle ZIP")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(Intent.createChooser(intent, "Ekspor Paket ZIP (Kode + MP4)").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                _uiState.update { it.copy(snackbarMessage = "Paket ZIP siap diekspor: ${zipFile.name}") }
            } catch (t: Throwable) {
                _uiState.update { it.copy(snackbarMessage = "Gagal membuat ZIP: ${t.message}") }
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun updateAiPrompt(prompt: String) {
        _uiState.update { it.copy(aiPrompt = prompt) }
    }

    fun setAiEnhanceExisting(enhance: Boolean) {
        _uiState.update { it.copy(aiEnhanceExisting = enhance) }
    }

    fun clearAiError() {
        _uiState.update {
            if (it.aiState is AiCodeState.Error) it.copy(aiState = AiCodeState.Idle) else it
        }
    }

    fun generateCodeWithAi() {
        val state = _uiState.value
        val prompt = state.aiPrompt.trim()
        if (prompt.isBlank()) {
            _uiState.update {
                it.copy(aiState = AiCodeState.Error("Masukkan deskripsi animasi yang ingin dibuat."))
            }
            return
        }

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(aiState = AiCodeState.Generating(0)) }
            try {
                val generated = aiAssistant.generateAnimationCode(
                    userPrompt = prompt,
                    aspectRatioLabel = state.aspectRatio.label,
                    durationSec = state.durationSec,
                    existingHtml = state.htmlCode,
                    existingCss = state.cssCode,
                    existingJs = state.jsCode,
                    enhanceExisting = state.aiEnhanceExisting,
                    onStreamProgress = { chars ->
                        _uiState.update { it.copy(aiState = AiCodeState.Generating(chars)) }
                    }
                )
                _uiState.update {
                    it.copy(
                        projectTitle = generated.title,
                        codeMode = CodeMode.SPLIT_WEB,
                        htmlCode = generated.html,
                        cssCode = generated.css,
                        jsCode = generated.js,
                        previewRefreshToken = it.previewRefreshToken + 1,
                        aiState = AiCodeState.Success(generated),
                        snackbarMessage = "Kode '${generated.title}' siap dipratinjau & dirender!"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("StudioViewModel", "Gemini code generation timed out", e)
                _uiState.update {
                    it.copy(aiState = AiCodeState.Error("Permintaan AI timeout. Silakan coba lagi."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val rootCause = e.cause?.let { "${it.javaClass.simpleName}: ${it.localizedMessage}" }
                Log.e("StudioViewModel", "Gemini code generation failed (cause=$rootCause)", e)
                val userMsg = listOfNotNull(e.localizedMessage, e.cause?.localizedMessage)
                    .distinct()
                    .joinToString(" — ")
                    .ifBlank { "Gagal membuat kode dengan Gemini." }
                _uiState.update {
                    it.copy(aiState = AiCodeState.Error(userMsg))
                }
            }
        }
    }
}

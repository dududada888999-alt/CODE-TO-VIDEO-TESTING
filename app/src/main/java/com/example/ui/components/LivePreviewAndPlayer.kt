package com.example.ui.components

import android.annotation.SuppressLint
import android.media.MediaPlayer
import android.net.Uri
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine.HtmlComposer
import com.example.model.AspectRatioOption
import com.example.model.CodeMode
import com.example.model.RenderedVideo
import com.example.model.VideoQuality
import com.example.model.resolveVideoDimensions
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCardSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletPrimary
import java.io.File
import java.util.Locale

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LivePreviewAndPlayer(
    htmlCode: String,
    cssCode: String,
    jsCode: String,
    singleFileCode: String,
    codeMode: CodeMode,
    aspectRatio: AspectRatioOption,
    quality: VideoQuality,
    previewRefreshToken: Int,
    activePlayerVideo: RenderedVideo?,
    onRefreshPreview: () -> Unit,
    onSaveToGallery: (RenderedVideo) -> Unit,
    onShareVideo: (RenderedVideo) -> Unit,
    onExportZip: (RenderedVideo) -> Unit,
    modifier: Modifier = Modifier
) {
    var showRenderedPlayer by remember(activePlayerVideo?.id) {
        mutableStateOf(activePlayerVideo != null)
    }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                try {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.onPause()
                    wv.removeAllViews()
                    wv.postDelayed({
                        try {
                            wv.destroy()
                        } catch (_: Throwable) {}
                    }, 150L)
                } catch (_: Throwable) {}
            }
            webViewRef = null
        }
    }

    val dims = resolveVideoDimensions(aspectRatio, quality)
    val liveDoc = remember(htmlCode, cssCode, jsCode, singleFileCode, codeMode, previewRefreshToken, dims) {
        HtmlComposer.buildDocument(
            html = htmlCode,
            css = cssCode,
            js = jsCode,
            singleFileCode = singleFileCode,
            codeMode = codeMode,
            width = dims.width,
            height = dims.height,
            virtualClockMode = false
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioCardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StageModeChip(
                            label = "Live Kode",
                            icon = Icons.Rounded.Visibility,
                            selected = !showRenderedPlayer || activePlayerVideo == null,
                            onClick = { showRenderedPlayer = false },
                            testTag = "stage_mode_live"
                        )
                        if (activePlayerVideo != null) {
                            StageModeChip(
                                label = "Pemutar MP4",
                                icon = Icons.Rounded.Movie,
                                selected = showRenderedPlayer,
                                onClick = { showRenderedPlayer = true },
                                testTag = "stage_mode_mp4"
                            )
                        }
                    }

                    if (!showRenderedPlayer || activePlayerVideo == null) {
                        IconButton(
                            onClick = {
                                webViewRef?.tag = null
                                onRefreshPreview()
                            },
                            modifier = Modifier.testTag("refresh_live_preview")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Muat Ulang Pratinjau",
                                tint = CyanAccent
                            )
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioBgDeep)
                        .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val activeRatio = if (showRenderedPlayer && activePlayerVideo != null) {
                        activePlayerVideo.width.toFloat() / activePlayerVideo.height.coerceAtLeast(1).toFloat()
                    } else {
                        aspectRatio.ratio
                    }
                    val maxBoxW = if (activeRatio < 1f) 240.dp else maxWidth

                    Box(
                        modifier = Modifier
                            .widthIn(max = maxBoxW)
                            .fillMaxWidth()
                            .aspectRatio(activeRatio)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioBgDeep)
                            .border(1.dp, VioletPrimary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        if (showRenderedPlayer && activePlayerVideo != null && File(activePlayerVideo.filePath).exists()) {
                            Mp4VideoStagePlayer(
                                video = activePlayerVideo,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            androidx.compose.runtime.key(webViewGeneration) {
                                AndroidView(
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            layoutParams = ViewGroup.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.loadWithOverviewMode = true
                                            settings.useWideViewPort = false
                                            webViewClient = object : WebViewClient() {
                                                override fun onRenderProcessGone(
                                                    view: WebView?,
                                                    detail: RenderProcessGoneDetail?
                                                ): Boolean {
                                                    webViewRef = null
                                                    webViewGeneration++
                                                    return true
                                                }
                                            }
                                            webViewRef = this
                                        }
                                    },
                                    update = { wv ->
                                        if (wv.tag != liveDoc) {
                                            wv.tag = liveDoc
                                            wv.loadDataWithBaseURL(
                                                null,
                                                liveDoc,
                                                "text/html",
                                                "UTF-8",
                                                null
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("live_webview_preview")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activePlayerVideo != null) {
            val sizeKb = (activePlayerVideo.fileSizeBytes / 1024.0)
            val sizeLabel = if (sizeKb >= 1024.0) {
                String.format(Locale.US, "%.2f MB", sizeKb / 1024.0)
            } else {
                String.format(Locale.US, "%.0f KB", sizeKb)
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioCardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MintSuccess.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activePlayerVideo.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "${activePlayerVideo.width}×${activePlayerVideo.height} • ${activePlayerVideo.fps} FPS • ${activePlayerVideo.durationSec}s • $sizeLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MintSuccess.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = activePlayerVideo.engineUsed,
                                style = MaterialTheme.typography.labelSmall,
                                color = MintSuccess,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSaveToGallery(activePlayerVideo) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VioletPrimary,
                                contentColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_gallery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SaveAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan MP4", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = { onShareVideo(activePlayerVideo) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_mp4_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Bagikan",
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanAccent
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onExportZip(activePlayerVideo) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_zip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderZip,
                            contentDescription = null,
                            tint = VioletBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Ekspor Paket ZIP (Kode Mentah + MP4)",
                            style = MaterialTheme.typography.labelLarge,
                            color = VioletBright
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StageModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) VioletPrimary.copy(alpha = 0.25f) else StudioCardElevated,
        modifier = Modifier
            .border(
                1.dp,
                if (selected) VioletBright else StudioBorder,
                RoundedCornerShape(10.dp)
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) CyanAccent else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
private fun Mp4VideoStagePlayer(
    video: RenderedVideo,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember(video.id) { mutableStateOf(true) }
    var videoViewRef by remember(video.id) { mutableStateOf<VideoView?>(null) }

    DisposableEffect(video.id) {
        onDispose {
            try {
                videoViewRef?.stopPlayback()
            } catch (_: Throwable) {}
            videoViewRef = null
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setOnPreparedListener { mp: MediaPlayer ->
                        mp.isLooping = true
                        start()
                        isPlaying = true
                    }
                    setOnErrorListener { _, _, _ ->
                        isPlaying = false
                        true
                    }
                    setVideoURI(Uri.fromFile(File(video.filePath)))
                    tag = video.filePath
                    videoViewRef = this
                }
            },
            update = { vv ->
                videoViewRef = vv
                if (vv.tag != video.filePath) {
                    vv.tag = video.filePath
                    vv.setVideoURI(Uri.fromFile(File(video.filePath)))
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("mp4_video_view")
        )

        Surface(
            onClick = {
                val vv = videoViewRef ?: return@Surface
                if (vv.isPlaying) {
                    vv.pause()
                    isPlaying = false
                } else {
                    vv.start()
                    isPlaying = true
                }
            },
            shape = RoundedCornerShape(999.dp),
            color = StudioBgDeep.copy(alpha = 0.78f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                .testTag("toggle_play_mp4_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda Video" else "Putar Video",
                    tint = CyanAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isPlaying) "Jeda" else "Putar",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
            }
        }
    }
}

package com.example.model

import androidx.compose.runtime.Immutable

enum class CodeMode(val label: String) {
    SPLIT_WEB("HTML + CSS + JS"),
    SINGLE_FILE("Kode Bebas / Tunggal")
}

enum class CodeTab(val label: String, val extension: String) {
    HTML("HTML", "html"),
    CSS("CSS", "css"),
    JS("JS", "js")
}

enum class AspectRatioOption(
    val label: String,
    val subtitle: String,
    val ratio: Float,
    val apiValue: String
) {
    RATIO_16_9("16:9", "YouTube / Landscape", 16f / 9f, "16:9"),
    RATIO_9_16("9:16", "Reels / TikTok / Shorts", 9f / 16f, "9:16"),
    RATIO_1_1("1:1", "Square Feed", 1f, "1:1"),
    RATIO_4_5("4:5", "Instagram Portrait", 4f / 5f, "4:5")
}

enum class VideoQuality(
    val label: String,
    val shortSide: Int,
    val bitrateBps: Int,
    val apiValue: String
) {
    Q_480P("480p", 480, 2_500_000, "480p"),
    Q_720P("720p", 720, 5_000_000, "720p"),
    Q_1080P("1080p", 1080, 10_000_000, "1080p"),
    Q_4K("4K", 2160, 24_000_000, "4k")
}

enum class FrameRateOption(val fps: Int, val label: String) {
    FPS_24(24, "24 FPS"),
    FPS_30(30, "30 FPS"),
    FPS_60(60, "60 FPS")
}

enum class RenderEngineMode(val label: String, val description: String) {
    AUTO("Otomatis", "Pakai server Node.js jika aktif, fallback ke Mesin Lokal"),
    ON_DEVICE("Lokal Studio", "Render langsung di perangkat (MediaCodec MP4)"),
    NODE_SERVER("Server Node.js", "Kirim & render lewat backend server Node.js")
}

@Immutable
data class VideoDimensions(
    val width: Int,
    val height: Int
)

fun resolveVideoDimensions(
    aspectRatio: AspectRatioOption,
    quality: VideoQuality,
    alignTo16: Boolean = true
): VideoDimensions {
    val base = quality.shortSide
    val rawW: Int
    val rawH: Int
    when (aspectRatio) {
        AspectRatioOption.RATIO_16_9 -> {
            rawW = Math.round(base * 16f / 9f)
            rawH = base
        }
        AspectRatioOption.RATIO_9_16 -> {
            rawW = base
            rawH = Math.round(base * 16f / 9f)
        }
        AspectRatioOption.RATIO_1_1 -> {
            rawW = base
            rawH = base
        }
        AspectRatioOption.RATIO_4_5 -> {
            rawW = base
            rawH = Math.round(base * 5f / 4f)
        }
    }
    val step = if (alignTo16) 16 else 2
    fun align(value: Int): Int {
        val rem = value % step
        return if (rem == 0) value else value + (step - rem)
    }
    return VideoDimensions(width = align(rawW), height = align(rawH))
}

@Immutable
data class CodeTemplate(
    val id: String,
    val title: String,
    val badge: String,
    val html: String,
    val css: String,
    val js: String,
    val singleFileCode: String
)

@Immutable
data class RenderedVideo(
    val id: String,
    val title: String,
    val filePath: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val durationSec: Int,
    val qualityLabel: String,
    val aspectRatioLabel: String,
    val engineUsed: String,
    val fileSizeBytes: Long,
    val createdAtMillis: Long,
    val html: String,
    val css: String,
    val js: String,
    val singleCode: String,
    val codeMode: String
)

sealed interface RenderStatus {
    data object Idle : RenderStatus
    data class Rendering(
        val progress: Int,
        val currentFrame: Int,
        val totalFrames: Int,
        val message: String,
        val engineLabel: String
    ) : RenderStatus

    data class Success(val video: RenderedVideo) : RenderStatus
    data class Error(val message: String) : RenderStatus
}

@Immutable
data class NodeServerStatus(
    val isConnected: Boolean = false,
    val isChecking: Boolean = false,
    val ffmpegAvailable: Boolean = false,
    val chromiumAvailable: Boolean = false,
    val statusText: String = "Belum dicek"
)

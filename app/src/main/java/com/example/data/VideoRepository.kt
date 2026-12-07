package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.engine.HtmlComposer
import com.example.engine.OnDeviceVideoRenderer
import com.example.model.AspectRatioOption
import com.example.model.CodeMode
import com.example.model.FrameRateOption
import com.example.model.NodeServerStatus
import com.example.model.RenderEngineMode
import com.example.model.RenderedVideo
import com.example.model.VideoQuality
import com.example.network.NodeServerClientFactory
import com.example.network.RenderRequestDto
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@JsonClass(generateAdapter = true)
data class StoredVideoDto(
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
    val html: String = "",
    val css: String = "",
    val js: String = "",
    val singleCode: String = "",
    val codeMode: String = CodeMode.SPLIT_WEB.name
)

class VideoRepository(private val context: Context) {

    private val videosDir = File(context.filesDir, "videos").apply { mkdirs() }
    private val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    private val historyFile = File(videosDir, "history.json")
    private val onDeviceRenderer = OnDeviceVideoRenderer(context)

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
    private val listType = Types.newParameterizedType(List::class.java, StoredVideoDto::class.java)
    private val historyAdapter = moshi.adapter<List<StoredVideoDto>>(listType)

    suspend fun loadHistory(): List<RenderedVideo> = withContext(Dispatchers.IO) {
        if (!historyFile.exists()) return@withContext emptyList()
        return@withContext try {
            val raw = historyFile.readText()
            val items = historyAdapter.fromJson(raw).orEmpty()
            items.filter { File(it.filePath).exists() }.map {
                RenderedVideo(
                    id = it.id,
                    title = it.title,
                    filePath = it.filePath,
                    width = it.width,
                    height = it.height,
                    fps = it.fps,
                    durationSec = it.durationSec,
                    qualityLabel = it.qualityLabel,
                    aspectRatioLabel = it.aspectRatioLabel,
                    engineUsed = it.engineUsed,
                    fileSizeBytes = File(it.filePath).length(),
                    createdAtMillis = it.createdAtMillis,
                    html = it.html,
                    css = it.css,
                    js = it.js,
                    singleCode = it.singleCode,
                    codeMode = it.codeMode
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun saveHistory(videos: List<RenderedVideo>) = withContext(Dispatchers.IO) {
        val dtos = videos.map {
            StoredVideoDto(
                id = it.id,
                title = it.title,
                filePath = it.filePath,
                width = it.width,
                height = it.height,
                fps = it.fps,
                durationSec = it.durationSec,
                qualityLabel = it.qualityLabel,
                aspectRatioLabel = it.aspectRatioLabel,
                engineUsed = it.engineUsed,
                fileSizeBytes = it.fileSizeBytes,
                createdAtMillis = it.createdAtMillis,
                html = it.html,
                css = it.css,
                js = it.js,
                singleCode = it.singleCode,
                codeMode = it.codeMode
            )
        }
        historyFile.writeText(historyAdapter.toJson(dtos))
    }

    suspend fun deleteVideo(videoId: String): List<RenderedVideo> {
        val current = loadHistory()
        val target = current.find { it.id == videoId }
        if (target != null) {
            withContext(Dispatchers.IO) {
                File(target.filePath).delete()
            }
        }
        val updated = current.filterNot { it.id == videoId }
        saveHistory(updated)
        return updated
    }

    suspend fun checkNodeServer(serverUrl: String): NodeServerStatus = withContext(Dispatchers.IO) {
        return@withContext try {
            val api = NodeServerClientFactory.create(serverUrl)
            val resp = api.health()
            if (resp.ok) {
                val engineDesc = if (resp.engines?.chromium == true) {
                    "Node.js + Chromium + FFmpeg"
                } else {
                    "Node.js + FFmpeg Studio"
                }
                NodeServerStatus(
                    isConnected = true,
                    isChecking = false,
                    ffmpegAvailable = resp.engines?.ffmpeg == true,
                    chromiumAvailable = resp.engines?.chromium == true,
                    statusText = "Aktif ($engineDesc)"
                )
            } else {
                NodeServerStatus(
                    isConnected = false,
                    statusText = "Server merespons tidak valid"
                )
            }
        } catch (t: Throwable) {
            NodeServerStatus(
                isConnected = false,
                statusText = "Server Node.js offline (${t.javaClass.simpleName})"
            )
        }
    }

    suspend fun renderVideo(
        title: String,
        html: String,
        css: String,
        js: String,
        singleCode: String,
        codeMode: CodeMode,
        aspectRatio: AspectRatioOption,
        quality: VideoQuality,
        fpsOption: FrameRateOption,
        durationSec: Int,
        engineMode: RenderEngineMode,
        serverUrl: String,
        onProgress: (progress: Int, currentFrame: Int, totalFrames: Int, message: String, engineLabel: String) -> Unit
    ): RenderedVideo {
        val id = UUID.randomUUID().toString().take(8)
        val outFile = File(videosDir, "code2video_${id}.mp4")

        val shouldTryNode = engineMode == RenderEngineMode.NODE_SERVER || engineMode == RenderEngineMode.AUTO
        if (shouldTryNode) {
            val health = checkNodeServer(serverUrl)
            if (health.isConnected) {
                try {
                    return renderViaNodeServer(
                        id = id,
                        title = title,
                        html = html,
                        css = css,
                        js = js,
                        singleCode = singleCode,
                        codeMode = codeMode,
                        aspectRatio = aspectRatio,
                        quality = quality,
                        fps = fpsOption.fps,
                        durationSec = durationSec,
                        serverUrl = serverUrl,
                        outFile = outFile,
                        onProgress = onProgress
                    )
                } catch (e: Throwable) {
                    if (engineMode == RenderEngineMode.NODE_SERVER) {
                        throw IllegalStateException("Render Node.js gagal: ${e.message}")
                    }
                    onProgress(
                        4,
                        0,
                        fpsOption.fps * durationSec,
                        "Node.js terputus, beralih otomatis ke Mesin Lokal…",
                        "Lokal Studio"
                    )
                }
            } else if (engineMode == RenderEngineMode.NODE_SERVER) {
                throw IllegalStateException("Server Node.js tidak terjangkau di $serverUrl. Aktifkan server atau pilih mode Otomatis / Lokal Studio.")
            }
        }

        val result = onDeviceRenderer.renderToMp4(
            html = html,
            css = css,
            js = js,
            singleFileCode = singleCode,
            codeMode = codeMode,
            aspectRatio = aspectRatio,
            quality = quality,
            fps = fpsOption.fps,
            durationSec = durationSec,
            outputFile = outFile
        ) { pct, cur, total, msg ->
            onProgress(pct, cur, total, msg, "Lokal Studio (MP4)")
        }

        val rendered = RenderedVideo(
            id = id,
            title = title.ifBlank { "Studio Clip $id" },
            filePath = result.outputFile.absolutePath,
            width = result.width,
            height = result.height,
            fps = fpsOption.fps,
            durationSec = durationSec,
            qualityLabel = quality.label,
            aspectRatioLabel = aspectRatio.label,
            engineUsed = "Lokal Studio",
            fileSizeBytes = result.fileSizeBytes,
            createdAtMillis = System.currentTimeMillis(),
            html = html,
            css = css,
            js = js,
            singleCode = singleCode,
            codeMode = codeMode.name
        )

        val updated = listOf(rendered) + loadHistory()
        saveHistory(updated)
        return rendered
    }

    private suspend fun renderViaNodeServer(
        id: String,
        title: String,
        html: String,
        css: String,
        js: String,
        singleCode: String,
        codeMode: CodeMode,
        aspectRatio: AspectRatioOption,
        quality: VideoQuality,
        fps: Int,
        durationSec: Int,
        serverUrl: String,
        outFile: File,
        onProgress: (progress: Int, currentFrame: Int, totalFrames: Int, message: String, engineLabel: String) -> Unit
    ): RenderedVideo = withContext(Dispatchers.IO) {
        val api = NodeServerClientFactory.create(serverUrl)
        val totalFrames = fps * durationSec
        onProgress(5, 0, totalFrames, "Mengirim kode ke server Node.js…", "Server Node.js")

        val submitResp = api.submitRender(
            RenderRequestDto(
                title = title.ifBlank { "Code2Video Studio" },
                html = html,
                css = css,
                js = js,
                codeMode = if (codeMode == CodeMode.SINGLE_FILE) "single" else "split",
                rawCode = singleCode,
                aspectRatio = aspectRatio.apiValue,
                quality = quality.apiValue,
                fps = fps,
                durationSec = durationSec
            )
        )
        if (!submitResp.ok || submitResp.jobId.isBlank()) {
            throw IllegalStateException(submitResp.error ?: "Server menolak job render")
        }

        var finalWidth = submitResp.width
        var finalHeight = submitResp.height

        while (true) {
            delay(350)
            val status = api.getJobStatus(submitResp.jobId)
            finalWidth = status.width
            finalHeight = status.height
            onProgress(
                status.progress.coerceIn(5, 95),
                status.currentFrame,
                status.totalFrames.coerceAtLeast(1),
                status.message ?: "Merender di server Node.js…",
                "Server Node.js"
            )
            if (status.status == "completed") break
            if (status.status == "failed") {
                throw IllegalStateException(status.error ?: "Server Node.js gagal merender")
            }
        }

        onProgress(97, totalFrames, totalFrames, "Mengunduh hasil MP4 dari Node.js…", "Server Node.js")
        val dlResp = api.downloadVideo(submitResp.jobId)
        val body = dlResp.body()
        if (!dlResp.isSuccessful || body == null) {
            throw IllegalStateException("Gagal mengunduh file MP4 (${dlResp.code()})")
        }
        body.byteStream().use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        }

        val rendered = RenderedVideo(
            id = id,
            title = title.ifBlank { "Node Clip $id" },
            filePath = outFile.absolutePath,
            width = finalWidth,
            height = finalHeight,
            fps = fps,
            durationSec = durationSec,
            qualityLabel = quality.label,
            aspectRatioLabel = aspectRatio.label,
            engineUsed = "Server Node.js",
            fileSizeBytes = outFile.length(),
            createdAtMillis = System.currentTimeMillis(),
            html = html,
            css = css,
            js = js,
            singleCode = singleCode,
            codeMode = codeMode.name
        )
        val updated = listOf(rendered) + loadHistory()
        saveHistory(updated)
        rendered
    }

    suspend fun saveVideoToGallery(video: RenderedVideo): Result<Uri> = withContext(Dispatchers.IO) {
        return@withContext runCatching {
            val sourceFile = File(video.filePath)
            require(sourceFile.exists()) { "File video tidak ditemukan" }

            val fileName = "Code2Video_${video.id}_${video.qualityLabel}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Code2Video")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Gagal membuat entri MediaStore")

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: error("Gagal menulis file ke Galeri")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            }
            uri
        }
    }

    suspend fun exportProjectZip(video: RenderedVideo): File = withContext(Dispatchers.IO) {
        val zipFile = File(exportsDir, "Code2Video_Project_${video.id}.zip")
        if (zipFile.exists()) zipFile.delete()

        val mode = CodeMode.entries.find { it.name == video.codeMode } ?: CodeMode.SPLIT_WEB
        val combinedIndexHtml = HtmlComposer.buildDocument(
            html = video.html,
            css = video.css,
            js = video.js,
            singleFileCode = video.singleCode,
            codeMode = mode,
            width = video.width,
            height = video.height,
            virtualClockMode = false
        )

        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            fun addTextEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addTextEntry("raw_code/index.html", combinedIndexHtml)
            addTextEntry("raw_code/markup.html", video.html)
            addTextEntry("raw_code/styles.css", video.css)
            addTextEntry("raw_code/script.js", video.js)
            if (video.singleCode.isNotBlank()) {
                addTextEntry("raw_code/single_code.html", video.singleCode)
            }

            val mp4File = File(video.filePath)
            if (mp4File.exists()) {
                zos.putNextEntry(ZipEntry("video/code2video_${video.id}.mp4"))
                FileInputStream(mp4File).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        zipFile
    }
}

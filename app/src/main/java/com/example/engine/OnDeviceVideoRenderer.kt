package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.model.AspectRatioOption
import com.example.model.CodeMode
import com.example.model.VideoDimensions
import com.example.model.VideoQuality
import com.example.model.resolveVideoDimensions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "OnDeviceVideoRenderer"

class OnDeviceVideoRenderer(private val context: Context) {

    data class RenderResult(
        val outputFile: File,
        val width: Int,
        val height: Int,
        val fileSizeBytes: Long
    )

    private data class EncoderSelection(
        val codecName: String?,
        val colorFormat: Int,
        val maxWidth: Int,
        val maxHeight: Int
    )

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun renderToMp4(
        html: String,
        css: String,
        js: String,
        singleFileCode: String,
        codeMode: CodeMode,
        aspectRatio: AspectRatioOption,
        quality: VideoQuality,
        fps: Int,
        durationSec: Int,
        outputFile: File,
        onProgress: (progress: Int, currentFrame: Int, totalFrames: Int, message: String) -> Unit
    ): RenderResult {
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val encoderSelection = selectAvcEncoder()
        val requestedDims = resolveVideoDimensions(aspectRatio, quality, alignTo16 = true)
        val safeDims = clampToSupportedEncoderSize(
            requested = requestedDims,
            aspectRatio = aspectRatio,
            maxW = encoderSelection.maxWidth,
            maxH = encoderSelection.maxHeight
        )
        val width = safeDims.width
        val height = safeDims.height
        val totalFrames = (fps * durationSec).coerceAtLeast(1)

        val webScale = if (minOf(width, height) > 720) {
            720f / minOf(width, height).toFloat()
        } else {
            1f
        }
        val webW = ((width * webScale).toInt() / 2 * 2).coerceAtLeast(320)
        val webH = ((height * webScale).toInt() / 2 * 2).coerceAtLeast(320)

        val document = HtmlComposer.buildDocument(
            html = html,
            css = css,
            js = js,
            singleFileCode = singleFileCode,
            codeMode = codeMode,
            width = webW,
            height = webH,
            virtualClockMode = true
        )

        onProgress(2, 0, totalFrames, "Menyiapkan studio & encoder H.264 (${width}×${height})…")

        var webView: WebView? = null
        var webViewHealthy = true
        val pageLoaded = CompletableDeferred<Unit>()

        withContext(Dispatchers.Main) {
            try {
                val hostContainer = OffscreenWebViewHost.getHostContainer()
                val wvContext = OffscreenWebViewHost.getContextOrFallback(context)
                val wv = WebView(wvContext).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = false
                    settings.loadWithOverviewMode = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!pageLoaded.isCompleted) {
                                pageLoaded.complete(Unit)
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            Log.w(TAG, "WebView renderer gone during capture; switching to Studio Canvas")
                            webViewHealthy = false
                            if (!pageLoaded.isCompleted) {
                                pageLoaded.complete(Unit)
                            }
                            return true
                        }
                    }
                }
                if (hostContainer != null) {
                    hostContainer.addView(wv, ViewGroup.LayoutParams(webW, webH))
                } else {
                    val wSpec = View.MeasureSpec.makeMeasureSpec(webW, View.MeasureSpec.EXACTLY)
                    val hSpec = View.MeasureSpec.makeMeasureSpec(webH, View.MeasureSpec.EXACTLY)
                    wv.measure(wSpec, hSpec)
                    wv.layout(0, 0, webW, webH)
                }
                wv.loadDataWithBaseURL(null, document, "text/html", "UTF-8", null)
                webView = wv
            } catch (t: Throwable) {
                Log.w(TAG, "WebView init failed, using Studio Canvas fallback", t)
                webViewHealthy = false
                if (!pageLoaded.isCompleted) pageLoaded.complete(Unit)
            }
        }

        try {
            val loaded = withTimeoutOrNull(3_000L) { pageLoaded.await() }
            if (loaded == null) {
                Log.w(TAG, "WebView load timed out; switching to Studio Canvas")
                webViewHealthy = false
            }
            if (webViewHealthy) delay(120)

            var codec: MediaCodec? = null
            var webBitmap: Bitmap? = null
            var encodeBitmap: Bitmap? = null
            val state = MuxerState(outputPath = outputFile.absolutePath, fps = fps)

            try {
                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, encoderSelection.colorFormat)
                    setInteger(MediaFormat.KEY_BIT_RATE, quality.bitrateBps.coerceAtMost(8_000_000))
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }

                val encoder = createAndConfigureEncoder(encoderSelection, format)
                codec = encoder
                encoder.start()

                val captureBmp = Bitmap.createBitmap(webW, webH, Bitmap.Config.ARGB_8888)
                webBitmap = captureBmp
                val captureCanvas = Canvas(captureBmp)

                val scaledBmp = if (webW == width && webH == height) {
                    captureBmp
                } else {
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { encodeBitmap = it }
                }
                val scaledCanvas = if (scaledBmp === captureBmp) null else Canvas(scaledBmp)
                val destRect = RectF(0f, 0f, width.toFloat(), height.toFloat())
                val scalePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

                val argbBuffer = IntArray(width * height)
                val fallbackDrawer = NativeFallbackFrameDrawer(
                    codeSnippet = when (codeMode) {
                        CodeMode.SINGLE_FILE -> singleFileCode
                        CodeMode.SPLIT_WEB -> listOf(html, css, js).filter { it.isNotBlank() }.joinToString("\n")
                    }
                )

                val dtMs = 1000.0 / fps.toDouble()

                for (frameIdx in 0 until totalFrames) {
                    coroutineContext.ensureActive()
                    val targetTimeMs = frameIdx * dtMs

                    if (webViewHealthy && webView != null) {
                        val jsDone = CompletableDeferred<Unit>()
                        withContext(Dispatchers.Main) {
                            val wv = webView
                            if (wv == null || !webViewHealthy) {
                                if (!jsDone.isCompleted) jsDone.complete(Unit)
                                return@withContext
                            }
                            try {
                                wv.evaluateJavascript(
                                    "if(window.__stepToTime){window.__stepToTime($targetTimeMs);}true;"
                                ) {
                                    if (!jsDone.isCompleted) jsDone.complete(Unit)
                                }
                            } catch (_: Throwable) {
                                webViewHealthy = false
                                if (!jsDone.isCompleted) jsDone.complete(Unit)
                            }
                        }
                        val stepResult = withTimeoutOrNull(400L) { jsDone.await() }
                        if (stepResult == null) {
                            // Do not stall 400ms on every remaining frame if WebView renderer is unresponsive
                            Log.w(TAG, "WebView JS step timed out at frame $frameIdx; switching to Studio Canvas")
                            webViewHealthy = false
                        } else {
                            delay(6)
                            withContext(Dispatchers.Main) {
                                val wv = webView
                                if (wv != null && webViewHealthy) {
                                    try {
                                        if (wv.width != webW || wv.height != webH) {
                                            val wSpec = View.MeasureSpec.makeMeasureSpec(webW, View.MeasureSpec.EXACTLY)
                                            val hSpec = View.MeasureSpec.makeMeasureSpec(webH, View.MeasureSpec.EXACTLY)
                                            wv.measure(wSpec, hSpec)
                                            wv.layout(0, 0, webW, webH)
                                        }
                                        captureBmp.eraseColor(android.graphics.Color.parseColor("#070713"))
                                        wv.draw(captureCanvas)
                                    } catch (_: Throwable) {
                                        webViewHealthy = false
                                    }
                                }
                            }
                        }
                    }

                    withContext(Dispatchers.Default) {
                        if (!webViewHealthy) {
                            fallbackDrawer.drawFrame(
                                canvas = captureCanvas,
                                width = webW,
                                height = webH,
                                frameIdx = frameIdx,
                                totalFrames = totalFrames,
                                fps = fps
                            )
                        }

                        if (scaledCanvas != null) {
                            scaledCanvas.drawBitmap(captureBmp, null, destRect, scalePaint)
                        }

                        scaledBmp.getPixels(argbBuffer, 0, width, 0, 0, width, height)
                        val ptsUs = frameIdx.toLong() * 1_000_000L / fps.toLong()
                        queueFrameIntoCodec(
                            encoder = encoder,
                            argb = argbBuffer,
                            width = width,
                            height = height,
                            ptsUs = ptsUs,
                            colorFormat = encoderSelection.colorFormat
                        )
                        drainEncoder(encoder, state, endOfStream = false)
                    }

                    val pct = (((frameIdx + 1).toFloat() / totalFrames.toFloat()) * 94f).toInt().coerceIn(5, 96)
                    val modeText = if (webViewHealthy) "WebView" else "Studio Canvas"
                    onProgress(
                        pct,
                        frameIdx + 1,
                        totalFrames,
                        "Merender frame ${frameIdx + 1}/$totalFrames ($modeText • $fps FPS)…"
                    )
                }

                onProgress(98, totalFrames, totalFrames, "Menyelesaikan file MP4…")
                withContext(Dispatchers.Default) {
                    signalEndOfInputBuffer(encoder, totalFrames.toLong() * 1_000_000L / fps.toLong())
                    drainEncoder(encoder, state, endOfStream = true)
                }

                if (!state.muxerStarted || state.encodedFrameCount == 0L || outputFile.length() == 0L) {
                    throw IllegalStateException("Encoder tidak menghasilkan track video yang valid.")
                }

                return RenderResult(
                    outputFile = outputFile,
                    width = width,
                    height = height,
                    fileSizeBytes = outputFile.length()
                )
            } finally {
                encodeBitmap?.recycle()
                webBitmap?.recycle()
                try {
                    codec?.stop()
                } catch (_: Throwable) {}
                try {
                    codec?.release()
                } catch (_: Throwable) {}
                // Only stop muxer if it was actually started and received samples;
                // never create or stop an empty MediaMuxer so MPEG4Writer never errors.
                if (state.muxerStarted) {
                    try {
                        state.muxer?.stop()
                    } catch (_: Throwable) {}
                }
                try {
                    state.muxer?.release()
                } catch (_: Throwable) {}
            }
        } finally {
            withContext(Dispatchers.Main) {
                val wv = webView
                if (wv != null) {
                    try {
                        wv.stopLoading()
                        wv.loadUrl("about:blank")
                        wv.onPause()
                        (wv.parent as? ViewGroup)?.removeView(wv)
                        wv.removeAllViews()
                        wv.postDelayed({
                            try {
                                wv.destroy()
                            } catch (_: Throwable) {}
                        }, 150L)
                    } catch (_: Throwable) {}
                }
            }
        }
    }

    private fun createAndConfigureEncoder(
        selection: EncoderSelection,
        format: MediaFormat
    ): MediaCodec {
        val primary = try {
            if (selection.codecName != null) {
                MediaCodec.createByCodecName(selection.codecName)
            } else {
                MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            }
        } catch (_: Throwable) {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        }
        return try {
            primary.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            primary
        } catch (e: Throwable) {
            try {
                primary.release()
            } catch (_: Throwable) {}
            val fallback = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            fallback.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            fallback
        }
    }

    private fun queueFrameIntoCodec(
        encoder: MediaCodec,
        argb: IntArray,
        width: Int,
        height: Int,
        ptsUs: Long,
        colorFormat: Int
    ) {
        val inputIndex = encoder.dequeueInputBuffer(15_000L)
        if (inputIndex < 0) return

        if (colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible) {
            val image = try {
                encoder.getInputImage(inputIndex)
            } catch (_: Throwable) {
                null
            }
            if (image != null) {
                try {
                    fillYuvImageFromArgb(image, argb, width, height)
                    val yuvSize = width * height * 3 / 2
                    encoder.queueInputBuffer(inputIndex, 0, yuvSize, ptsUs, 0)
                } finally {
                    image.close()
                }
                return
            }
        }

        val inputBuf: ByteBuffer = encoder.getInputBuffer(inputIndex) ?: return
        inputBuf.clear()
        val isSemiPlanar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
        val yuvBytes = encodeArgbToYuv420(argb, width, height, semiPlanar = isSemiPlanar)
        val writeLen = minOf(yuvBytes.size, inputBuf.remaining())
        inputBuf.put(yuvBytes, 0, writeLen)
        encoder.queueInputBuffer(inputIndex, 0, writeLen, ptsUs, 0)
    }

    private fun signalEndOfInputBuffer(encoder: MediaCodec, ptsUs: Long) {
        val inputIndex = encoder.dequeueInputBuffer(15_000L)
        if (inputIndex >= 0) {
            encoder.queueInputBuffer(inputIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        }
    }

    private fun fillYuvImageFromArgb(image: android.media.Image, argb: IntArray, width: Int, height: Int) {
        val planes = image.planes
        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer

        val yRowStride = planes[0].rowStride
        val yPixelStride = planes[0].pixelStride
        val uRowStride = planes[1].rowStride
        val uPixelStride = planes[1].pixelStride
        val vRowStride = planes[2].rowStride
        val vPixelStride = planes[2].pixelStride

        for (j in 0 until height) {
            val yRowOffset = j * yRowStride
            val srcRowOffset = j * width
            val isEvenRow = (j and 1) == 0
            val uvRow = j shr 1
            val uRowOffset = uvRow * uRowStride
            val vRowOffset = uvRow * vRowStride

            for (i in 0 until width) {
                val c = argb[srcRowOffset + i]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuf.put(yRowOffset + i * yPixelStride, y.coerceIn(0, 255).toByte())

                if (isEvenRow && (i and 1) == 0) {
                    val uvCol = i shr 1
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    uBuf.put(uRowOffset + uvCol * uPixelStride, u.coerceIn(0, 255).toByte())
                    vBuf.put(vRowOffset + uvCol * vPixelStride, v.coerceIn(0, 255).toByte())
                }
            }
        }
    }

    private fun encodeArgbToYuv420(argb: IntArray, width: Int, height: Int, semiPlanar: Boolean): ByteArray {
        val frameSize = width * height
        val yuv = ByteArray(frameSize * 3 / 2)
        var yIndex = 0
        var uvIndex = frameSize
        var uIndex = frameSize
        var vIndex = frameSize + frameSize / 4

        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[j * width + i]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    if (semiPlanar) {
                        yuv[uvIndex++] = u.toByte()
                        yuv[uvIndex++] = v.toByte()
                    } else {
                        yuv[uIndex++] = u.toByte()
                        yuv[vIndex++] = v.toByte()
                    }
                }
            }
        }
        return yuv
    }

    private class MuxerState(val outputPath: String, val fps: Int) {
        var muxer: MediaMuxer? = null
        var trackIndex: Int = -1
        var muxerStarted: Boolean = false
        var encodedFrameCount: Long = 0L
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        state: MuxerState,
        endOfStream: Boolean
    ) {
        val bufferInfo = MediaCodec.BufferInfo()
        val timeoutUs = if (endOfStream) 10_000L else 1_500L
        var emptyAttempts = 0

        while (true) {
            val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    emptyAttempts++
                    if (emptyAttempts > 150) break
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!state.muxerStarted) {
                        val mp4Muxer = MediaMuxer(state.outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                        state.muxer = mp4Muxer
                        state.trackIndex = mp4Muxer.addTrack(encoder.outputFormat)
                        mp4Muxer.start()
                        state.muxerStarted = true
                    }
                }
                outputIndex >= 0 -> {
                    emptyAttempts = 0
                    val encodedData = encoder.getOutputBuffer(outputIndex)
                    if (encodedData != null) {
                        val isCodecConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (isCodecConfig) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size > 0 && state.muxerStarted) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            bufferInfo.presentationTimeUs = state.encodedFrameCount * 1_000_000L / state.fps
                            state.encodedFrameCount++
                            state.muxer?.writeSampleData(state.trackIndex, encodedData, bufferInfo)
                        }
                    }
                    encoder.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    private fun isEmulator(): Boolean {
        return Build.FINGERPRINT.contains("generic", ignoreCase = true) ||
            Build.FINGERPRINT.contains("emulator", ignoreCase = true) ||
            Build.HARDWARE.contains("ranchu", ignoreCase = true) ||
            Build.HARDWARE.contains("goldfish", ignoreCase = true) ||
            Build.MODEL.contains("Emulator", ignoreCase = true) ||
            Build.MODEL.contains("Android SDK built for", ignoreCase = true)
    }

    private fun selectAvcEncoder(): EncoderSelection {
        // Explicit planar/semi-planar formats first so ByteBuffer encoding is exact without driver stride quirks.
        val preferredFormats = listOf(
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
        )
        return try {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val candidates = list.codecInfos.filter { info ->
                info.isEncoder && info.supportedTypes.any {
                    it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)
                }
            }
            val preferSoftware = isEmulator()
            val sorted = candidates.sortedBy { info ->
                val isSoftware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isSoftwareOnly
                } else {
                    info.name.startsWith("OMX.google.", ignoreCase = true) ||
                        info.name.startsWith("c2.android.", ignoreCase = true)
                }
                if (preferSoftware) {
                    if (isSoftware) 0 else 1
                } else {
                    if (isSoftware) 1 else 0
                }
            }
            for (info in sorted) {
                val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                val supportedColor = preferredFormats.firstOrNull { fmt -> caps.colorFormats.contains(fmt) }
                if (supportedColor != null) {
                    val vCaps = caps.videoCapabilities
                    val maxW = (vCaps?.supportedWidths?.upper ?: 1280).coerceAtMost(1920)
                    val maxH = (vCaps?.supportedHeights?.upper ?: 1280).coerceAtMost(1920)
                    Log.d(TAG, "Selected AVC encoder: ${info.name}, colorFormat=$supportedColor, max=${maxW}x${maxH}")
                    return EncoderSelection(info.name, supportedColor, maxW, maxH)
                }
            }
            EncoderSelection(
                codecName = null,
                colorFormat = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
                maxWidth = 1280,
                maxHeight = 1280
            )
        } catch (_: Throwable) {
            EncoderSelection(
                codecName = null,
                colorFormat = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
                maxWidth = 1280,
                maxHeight = 1280
            )
        }
    }

    private fun clampToSupportedEncoderSize(
        requested: VideoDimensions,
        aspectRatio: AspectRatioOption,
        maxW: Int,
        maxH: Int
    ): VideoDimensions {
        if (requested.width <= maxW && requested.height <= maxH) {
            return requested
        }
        val scale = minOf(
            maxW.toFloat() / requested.width.toFloat(),
            maxH.toFloat() / requested.height.toFloat(),
            1f
        )
        fun align16(v: Int): Int = ((v / 16) * 16).coerceAtLeast(320)
        val clampedW = align16((requested.width * scale).toInt())
        val clampedH = align16((clampedW / aspectRatio.ratio).toInt())
        return VideoDimensions(clampedW, clampedH)
    }

    private class NativeFallbackFrameDrawer(codeSnippet: String) {
        private val lines = codeSnippet.lines().take(12).map { it.take(48) }
        private val bgPaint = Paint().apply { color = android.graphics.Color.parseColor("#070713") }
        private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#14172E")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = android.graphics.Color.parseColor("#8B5CF6")
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#22D3EE")
            typeface = Typeface.MONOSPACE
        }
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#F4F6FF")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#4422D3EE")
        }

        fun drawFrame(
            canvas: Canvas,
            width: Int,
            height: Int,
            frameIdx: Int,
            totalFrames: Int,
            fps: Int
        ) {
            val progress = frameIdx.toFloat() / totalFrames.coerceAtLeast(1).toFloat()
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            val cx = width * 0.5f + cos(progress * Math.PI * 2).toFloat() * (width * 0.12f)
            val cy = height * 0.5f + sin(progress * Math.PI * 2).toFloat() * (height * 0.12f)
            canvas.drawCircle(cx, cy, minOf(width, height) * 0.28f, orbPaint)

            val pad = width * 0.08f
            val rect = RectF(pad, pad, width - pad, height - pad)
            canvas.drawRoundRect(rect, 24f, 24f, cardPaint)
            canvas.drawRoundRect(rect, 24f, 24f, borderPaint)

            titlePaint.textSize = (width * 0.036f).coerceIn(18f, 36f)
            canvas.drawText("Code2Video Studio • ${fps} FPS", pad + 24f, pad + 48f, titlePaint)

            textPaint.textSize = (width * 0.025f).coerceIn(13f, 24f)
            val lineHeight = textPaint.textSize * 1.45f
            var y = pad + 90f
            val maxChars = (progress * lines.sumOf { it.length }).toInt()
            var shown = 0
            for (line in lines) {
                if (y > height - pad - 36f) break
                val remaining = (maxChars - shown).coerceAtLeast(0)
                if (remaining <= 0 && frameIdx > 0) break
                val slice = if (frameIdx == totalFrames - 1) line else line.take(remaining.coerceAtLeast(1))
                canvas.drawText(slice, pad + 24f, y, textPaint)
                shown += line.length
                y += lineHeight
            }

            val barRect = RectF(
                pad + 24f,
                height - pad - 22f,
                pad + 24f + (width - (pad + 24f) * 2f) * progress,
                height - pad - 14f
            )
            canvas.drawRoundRect(barRect, 6f, 6f, textPaint)
        }
    }
}

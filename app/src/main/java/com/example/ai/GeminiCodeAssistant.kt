package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiCodeAssistant"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedAnimationCode(
    val title: String,
    val html: String,
    val css: String,
    val js: String
)

sealed interface AiCodeState {
    data object Idle : AiCodeState
    data class Generating(val streamChars: Int = 0) : AiCodeState
    data class Success(val result: GeneratedAnimationCode) : AiCodeState
    data class Error(val message: String) : AiCodeState
}

class GeminiCodeAssistant {

    private val animationSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short 2-4 word title for this code animation"),
            "html" to Schema.string(description = "Body HTML markup only without html/head/body wrapper tags"),
            "css" to Schema.string(description = "CSS styles and keyframe animations filling 100% width and height"),
            "js" to Schema.string(description = "Self-contained vanilla JavaScript using requestAnimationFrame(t) where t is milliseconds")
        )
    )

    private val systemPrompt = content {
        text(
            "You are an expert creative coder building animated HTML, CSS, and vanilla JavaScript scenes for a Code-to-Video studio. " +
                "Generate visually striking, smooth, responsive animations that fill 100% of the viewport (width: 100%; height: 100%) on a dark background. " +
                "Use requestAnimationFrame(t) with timestamp t (or CSS @keyframes) so the animation renders frame-accurately in video capture. " +
                "Do not depend on external CDNs, network images, or external fonts."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = animationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        val combinedMsg = buildString {
            append(e.message.orEmpty())
            append(' ')
            append(e.cause?.message.orEmpty())
        }.lowercase()

        if ("app check" in combinedMsg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMsg)) {
            return false
        }
        if (e is UnknownException) {
            // Allow failover when streaming/transport throws an unexpected socket/SSE exception
            return true
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMsg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combinedMsg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit recoverable error (${e.javaClass.simpleName}: ${e.cause?.message}); falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateAnimationCode(
        userPrompt: String,
        aspectRatioLabel: String,
        durationSec: Int,
        existingHtml: String,
        existingCss: String,
        existingJs: String,
        enhanceExisting: Boolean,
        onStreamProgress: (Int) -> Unit
    ): GeneratedAnimationCode {
        val fullPrompt = if (enhanceExisting) {
            """
            Modify or enhance the following Code2Video animation according to the user's request.
            Target aspect ratio: $aspectRatioLabel, duration: ${durationSec}s.
            User request: $userPrompt
            
            Current HTML:
            $existingHtml
            
            Current CSS:
            $existingCss
            
            Current JS:
            $existingJs
            """.trimIndent()
        } else {
            """
            Create a brand-new animated HTML + CSS + JavaScript visual scene for Code2Video Studio.
            Target aspect ratio: $aspectRatioLabel, duration: ${durationSec}s.
            User prompt: $userPrompt
            """.trimIndent()
        }

        val jsonString = runWithFallback { model ->
            try {
                val buffer = StringBuilder()
                model.generateContentStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamProgress(buffer.length)
                    }
                }
                buffer.toString()
            } catch (streamErr: UnknownException) {
                Log.w(TAG, "Streaming failed with UnknownException (cause=${streamErr.cause}), retrying unary generateContent", streamErr)
                currentCoroutineContext().ensureActive()
                val unaryResponse = model.generateContent(fullPrompt)
                val unaryText = unaryResponse.text.orEmpty()
                if (unaryText.isNotEmpty()) {
                    onStreamProgress(unaryText.length)
                }
                unaryText
            }
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini mengembalikan respons kosong.")
        }

        val json = JSONObject(jsonString)
        return GeneratedAnimationCode(
            title = json.optString("title", "AI Studio Scene").ifBlank { "AI Studio Scene" },
            html = json.getString("html"),
            css = json.getString("css"),
            js = json.getString("js")
        )
    }
}

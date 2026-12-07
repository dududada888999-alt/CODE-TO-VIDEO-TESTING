package com.example.network

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Streaming
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class EnginesCapabilityDto(
    val ffmpeg: Boolean = false,
    val chromium: Boolean = false
)

@JsonClass(generateAdapter = true)
data class HealthResponseDto(
    val ok: Boolean = false,
    val service: String = "",
    val version: String = "",
    val engines: EnginesCapabilityDto? = null,
    val uptimeSec: Long = 0
)

@JsonClass(generateAdapter = true)
data class RenderRequestDto(
    val title: String,
    val html: String,
    val css: String,
    val js: String,
    val codeMode: String,
    val rawCode: String,
    val aspectRatio: String,
    val quality: String,
    val fps: Int,
    val durationSec: Int
)

@JsonClass(generateAdapter = true)
data class RenderSubmitResponseDto(
    val ok: Boolean = false,
    val jobId: String = "",
    val status: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 30,
    val durationSec: Int = 5,
    val totalFrames: Int = 150,
    val message: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class JobStatusResponseDto(
    val ok: Boolean = false,
    val jobId: String = "",
    val status: String = "",
    val progress: Int = 0,
    val currentFrame: Int = 0,
    val totalFrames: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 30,
    val durationSec: Int = 5,
    val message: String? = null,
    val fileSizeBytes: Long = 0,
    val error: String? = null,
    val downloadUrl: String? = null
)

interface NodeRenderApi {
    @GET("api/health")
    suspend fun health(): HealthResponseDto

    @POST("api/render")
    suspend fun submitRender(@Body request: RenderRequestDto): RenderSubmitResponseDto

    @GET("api/jobs/{jobId}")
    suspend fun getJobStatus(@Path("jobId") jobId: String): JobStatusResponseDto

    @Streaming
    @GET("api/jobs/{jobId}/download")
    suspend fun downloadVideo(@Path("jobId") jobId: String): Response<ResponseBody>
}

object NodeServerClientFactory {
    fun create(baseUrl: String): NodeRenderApi {
        val normalized = normalizeUrl(baseUrl)
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logger)
            .build()

        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(NodeRenderApi::class.java)
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().ifEmpty { "http://10.0.2.2:3000" }
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
        return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
    }
}

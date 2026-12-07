package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AspectRatioOption
import com.example.model.FrameRateOption
import com.example.model.RenderEngineMode
import com.example.model.VideoQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "code2video_studio_prefs")

data class StudioSavedSettings(
    val serverUrl: String = "http://10.0.2.2:3000",
    val engineMode: RenderEngineMode = RenderEngineMode.AUTO,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val quality: VideoQuality = VideoQuality.Q_720P,
    val fps: FrameRateOption = FrameRateOption.FPS_30,
    val durationSec: Int = 5
)

class StudioPreferences(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val QUALITY = stringPreferencesKey("quality")
        val FPS = intPreferencesKey("fps")
        val DURATION_SEC = intPreferencesKey("duration_sec")
    }

    val settingsFlow: Flow<StudioSavedSettings> = context.studioDataStore.data.map { prefs ->
        StudioSavedSettings(
            serverUrl = prefs[Keys.SERVER_URL] ?: "http://10.0.2.2:3000",
            engineMode = prefs[Keys.ENGINE_MODE]?.let { name ->
                RenderEngineMode.entries.find { it.name == name }
            } ?: RenderEngineMode.AUTO,
            aspectRatio = prefs[Keys.ASPECT_RATIO]?.let { name ->
                AspectRatioOption.entries.find { it.name == name }
            } ?: AspectRatioOption.RATIO_16_9,
            quality = prefs[Keys.QUALITY]?.let { name ->
                VideoQuality.entries.find { it.name == name }
            } ?: VideoQuality.Q_720P,
            fps = prefs[Keys.FPS]?.let { f ->
                FrameRateOption.entries.find { it.fps == f }
            } ?: FrameRateOption.FPS_30,
            durationSec = (prefs[Keys.DURATION_SEC] ?: 5).coerceIn(2, 30)
        )
    }

    suspend fun saveServerUrl(url: String) {
        context.studioDataStore.edit { it[Keys.SERVER_URL] = url.trim() }
    }

    suspend fun saveEngineMode(mode: RenderEngineMode) {
        context.studioDataStore.edit { it[Keys.ENGINE_MODE] = mode.name }
    }

    suspend fun saveVideoConfig(
        aspectRatio: AspectRatioOption,
        quality: VideoQuality,
        fps: FrameRateOption,
        durationSec: Int
    ) {
        context.studioDataStore.edit {
            it[Keys.ASPECT_RATIO] = aspectRatio.name
            it[Keys.QUALITY] = quality.name
            it[Keys.FPS] = fps.fps
            it[Keys.DURATION_SEC] = durationSec
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AspectRatioOption
import com.example.model.FrameRateOption
import com.example.model.RenderEngineMode
import com.example.model.RenderStatus
import com.example.model.VideoQuality
import com.example.model.resolveVideoDimensions
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCardSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletPrimary
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoConfigPanel(
    aspectRatio: AspectRatioOption,
    quality: VideoQuality,
    fps: FrameRateOption,
    durationSec: Int,
    engineMode: RenderEngineMode,
    renderStatus: RenderStatus,
    onSelectAspectRatio: (AspectRatioOption) -> Unit,
    onSelectQuality: (VideoQuality) -> Unit,
    onSelectFps: (FrameRateOption) -> Unit,
    onDurationChange: (Int) -> Unit,
    onSelectEngineMode: (RenderEngineMode) -> Unit,
    onProcessVideo: () -> Unit,
    onCancelRender: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = resolveVideoDimensions(aspectRatio, quality)
    val isRendering = renderStatus is RenderStatus.Rendering

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioCardSurface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Aspect Ratio
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AspectRatio,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rasio Aspek",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AspectRatioOption.entries.forEach { option ->
                        val selected = option == aspectRatio
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) VioletPrimary.copy(alpha = 0.22f) else StudioCardElevated,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) VioletBright else StudioBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !isRendering) { onSelectAspectRatio(option) }
                                .testTag("aspect_ratio_${option.apiValue}")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier.height(22.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(if (option.ratio >= 1f) 14.dp else 20.dp)
                                            .aspectRatio(option.ratio)
                                            .border(
                                                width = 1.5.dp,
                                                color = if (selected) CyanAccent else TextSecondary,
                                                shape = RoundedCornerShape(3.dp)
                                            )
                                    )
                                }
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) TextPrimary else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Video Quality & Frame Rate
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quality
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.HighQuality,
                            contentDescription = null,
                            tint = VioletBright,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Kualitas",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VideoQuality.entries.forEach { q ->
                            val selected = q == quality
                            SelectablePill(
                                text = q.label,
                                selected = selected,
                                enabled = !isRendering,
                                onClick = { onSelectQuality(q) },
                                testTag = "quality_${q.apiValue}"
                            )
                        }
                    }
                }

                // Frame Rate
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Frame Rate",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FrameRateOption.entries.forEach { f ->
                            val selected = f == fps
                            SelectablePill(
                                text = f.label,
                                selected = selected,
                                enabled = !isRendering,
                                onClick = { onSelectFps(f) },
                                testTag = "fps_${f.fps}"
                            )
                        }
                    }
                }
            }

            // Section 3: Duration Slider
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = VioletBright,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Durasi Video",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "$durationSec detik (${fps.fps * durationSec} frame)",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAccent
                    )
                }

                Slider(
                    value = durationSec.toFloat(),
                    onValueChange = { onDurationChange(it.roundToInt()) },
                    valueRange = 2f..15f,
                    steps = 12,
                    enabled = !isRendering,
                    colors = SliderDefaults.colors(
                        thumbColor = CyanAccent,
                        activeTrackColor = VioletPrimary,
                        inactiveTrackColor = StudioCardElevated
                    ),
                    modifier = Modifier.testTag("duration_slider")
                )
            }

            // Section 4: Render Engine Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Mesin Render (${dims.width}×${dims.height} MP4)",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RenderEngineMode.entries.forEach { mode ->
                        val selected = mode == engineMode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) CyanAccent.copy(alpha = 0.16f) else StudioCardElevated,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    1.dp,
                                    if (selected) CyanAccent else StudioBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = !isRendering) { onSelectEngineMode(mode) }
                                .testTag("engine_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) CyanAccent else TextSecondary,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                            )
                        }
                    }
                }
            }

            // Render Progress Card (Visible when rendering)
            AnimatedVisibility(visible = renderStatus is RenderStatus.Rendering) {
                val r = renderStatus as? RenderStatus.Rendering
                if (r != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StudioBgDeep,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = r.engineLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanAccent
                                    )
                                    Text(
                                        text = r.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary
                                    )
                                }
                                IconButton(onClick = onCancelRender) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Batalkan Render",
                                        tint = TextSecondary
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (r.progress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = CyanAccent,
                                trackColor = StudioCardElevated,
                                strokeCap = StrokeCap.Round
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Frame ${r.currentFrame}/${r.totalFrames}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Text(
                                    text = "${r.progress}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAccent
                                )
                            }
                        }
                    }
                }
            }

            // Primary Process Video Button
            Button(
                onClick = onProcessVideo,
                enabled = !isRendering,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    disabledContainerColor = StudioCardElevated
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("process_video_button")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .background(
                            brush = if (!isRendering) {
                                Brush.horizontalGradient(listOf(VioletPrimary, CyanAccent))
                            } else {
                                Brush.horizontalGradient(listOf(StudioCardElevated, StudioCardElevated))
                            },
                            shape = RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            tint = if (!isRendering) StudioBgDeep else TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isRendering) "Merender Video MP4…" else "Proses Pembuatan Video",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (!isRendering) StudioBgDeep else TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectablePill(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) VioletPrimary.copy(alpha = 0.28f) else StudioCardElevated,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = 1.dp,
                color = if (selected) VioletBright else StudioBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) TextPrimary else TextSecondary,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
        )
    }
}

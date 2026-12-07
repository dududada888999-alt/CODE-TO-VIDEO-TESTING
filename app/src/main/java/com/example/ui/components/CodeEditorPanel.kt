package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiCodeState
import com.example.engine.HtmlComposer
import com.example.model.CodeMode
import com.example.model.CodeTab
import com.example.model.CodeTemplate
import com.example.ui.theme.CoralError
import com.example.ui.theme.CssBlue
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.HtmlOrange
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.JsYellow
import com.example.ui.theme.SingleFilePurple
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioCardSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletPrimary

@Composable
fun CodeEditorPanel(
    projectTitle: String,
    codeMode: CodeMode,
    activeCodeTab: CodeTab,
    selectedTemplateId: String,
    htmlCode: String,
    cssCode: String,
    jsCode: String,
    singleFileCode: String,
    aiPrompt: String,
    aiEnhanceExisting: Boolean,
    aiState: AiCodeState,
    onTitleChange: (String) -> Unit,
    onCodeModeChange: (CodeMode) -> Unit,
    onSelectCodeTab: (CodeTab) -> Unit,
    onCodeChange: (String) -> Unit,
    onInsertSnippet: (String) -> Unit,
    onSelectTemplate: (CodeTemplate) -> Unit,
    onRunPreview: () -> Unit,
    onAiPromptChange: (String) -> Unit,
    onAiEnhanceChange: (Boolean) -> Unit,
    onGenerateWithAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCode = when {
        codeMode == CodeMode.SINGLE_FILE -> singleFileCode
        activeCodeTab == CodeTab.HTML -> htmlCode
        activeCodeTab == CodeTab.CSS -> cssCode
        else -> jsCode
    }

    val linesCount = activeCode.lines().size.coerceAtLeast(1)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Project Title + Preview Shortcut
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = projectTitle,
                onValueChange = onTitleChange,
                label = { Text("Judul Proyek") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("project_title_input"),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = VioletPrimary,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = StudioCardSurface,
                    unfocusedContainerColor = StudioCardSurface
                )
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioCardElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onRunPreview)
                    .testTag("run_preview_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Jalankan Pratinjau",
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Run",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanAccent
                    )
                }
            }
        }

        // Gemini AI Code Generator Card
        val isAiGenerating = aiState is AiCodeState.Generating
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, VioletPrimary.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Gemini AI Studio",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !aiEnhanceExisting,
                            onClick = { onAiEnhanceChange(false) },
                            label = { Text("Buat Baru", style = MaterialTheme.typography.labelSmall) },
                            enabled = !isAiGenerating
                        )
                        FilterChip(
                            selected = aiEnhanceExisting,
                            onClick = { onAiEnhanceChange(true) },
                            label = { Text("Edit Kode", style = MaterialTheme.typography.labelSmall) },
                            enabled = !isAiGenerating
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = onAiPromptChange,
                        placeholder = {
                            Text(
                                text = "Contoh: Animasi partikel galaksi neon berputar",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        enabled = !isAiGenerating,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioBgDeep,
                            unfocusedContainerColor = StudioBgDeep
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_prompt_input")
                    )

                    Button(
                        onClick = onGenerateWithAi,
                        enabled = !isAiGenerating,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VioletPrimary,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ai_generate_button")
                    ) {
                        if (isAiGenerating) {
                            CircularProgressIndicator(
                                color = TextPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Buat", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Intro neon countdown 3-2-1",
                        "Hujan kode Matrix hijau",
                        "Partikel galaksi ungu berputar"
                    ).forEach { idea ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioCardElevated,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                                .clickable(enabled = !isAiGenerating) { onAiPromptChange(idea) }
                        ) {
                            Text(
                                text = idea,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                when (aiState) {
                    is AiCodeState.Generating -> {
                        Text(
                            text = "Gemini sedang menyusun kode HTML/CSS/JS… (${aiState.streamChars} karakter)",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAccent
                        )
                    }
                    is AiCodeState.Error -> {
                        Text(
                            text = aiState.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralError
                        )
                    }
                    else -> Unit
                }
            }
        }

        // Quick Templates Carousel
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = VioletBright,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Template Kode Siap Pakai",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(HtmlComposer.defaultTemplates, key = { it.id }) { tpl ->
                    val selected = tpl.id == selectedTemplateId
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTemplate(tpl) },
                        label = {
                            Text(
                                text = "${tpl.title} • ${tpl.badge}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VioletPrimary.copy(alpha = 0.25f),
                            selectedLabelColor = TextPrimary,
                            containerColor = StudioCardSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = VioletBright,
                            borderColor = StudioBorder
                        ),
                        modifier = Modifier.testTag("template_chip_${tpl.id}")
                    )
                }
            }
        }

        // Code Mode Selector + Language Tabs
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioCardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header Row: Mode switch + Language Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioCardElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (codeMode == CodeMode.SPLIT_WEB) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CodeTab.entries.forEach { tab ->
                                val isSelected = tab == activeCodeTab
                                val accent = when (tab) {
                                    CodeTab.HTML -> HtmlOrange
                                    CodeTab.CSS -> CssBlue
                                    CodeTab.JS -> JsYellow
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) accent.copy(alpha = 0.18f) else Color.Transparent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) accent.copy(alpha = 0.7f) else StudioBorder.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onSelectCodeTab(tab) }
                                        .testTag("code_tab_${tab.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isSelected) TextPrimary else TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(SingleFilePurple)
                            )
                            Text(
                                text = "Kode Tunggal (HTML/CSS/JS)",
                                style = MaterialTheme.typography.labelLarge,
                                color = SingleFilePurple
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            onCodeModeChange(
                                if (codeMode == CodeMode.SPLIT_WEB) CodeMode.SINGLE_FILE else CodeMode.SPLIT_WEB
                            )
                        },
                        modifier = Modifier.testTag("toggle_code_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = VioletBright
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (codeMode == CodeMode.SPLIT_WEB) "Mode Tunggal" else "Tab Terpisah",
                            style = MaterialTheme.typography.labelMedium,
                            color = VioletBright
                        )
                    }
                }

                // Code Input Area with Line Numbers Gutter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 210.dp, max = 320.dp)
                        .background(StudioBgDeep)
                        .padding(vertical = 12.dp)
                ) {
                    // Line number gutter
                    Column(
                        modifier = Modifier
                            .width(38.dp)
                            .padding(start = 8.dp, end = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        val visibleLines = linesCount.coerceAtMost(24)
                        for (line in 1..visibleLines) {
                            Text(
                                text = line.toString(),
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 19.sp,
                                    color = TextMuted
                                )
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .heightIn(min = 186.dp)
                            .background(StudioBorder.copy(alpha = 0.5f))
                    )

                    BasicTextField(
                        value = activeCode,
                        onValueChange = onCodeChange,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = TextPrimary
                        ),
                        cursorBrush = SolidColor(CyanAccent),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                            .testTag("code_editor_input"),
                        decorationBox = { innerTextField ->
                            if (activeCode.isEmpty()) {
                                Text(
                                    text = "// Tulis kode HTML, CSS, atau JavaScript Anda di sini…",
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 13.sp,
                                        color = TextMuted
                                    )
                                )
                            }
                            innerTextField()
                        }
                    )
                }

                // Quick Snippet Bar + Clear + Stats
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioCardElevated.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val snippets = when {
                            codeMode == CodeMode.SINGLE_FILE -> listOf("<canvas>", "@keyframes", "requestAnimationFrame")
                            activeCodeTab == CodeTab.HTML -> listOf("<div class=\"box\"></div>", "<canvas id=\"fx\"></canvas>", "<h1>Studio</h1>")
                            activeCodeTab == CodeTab.CSS -> listOf("@keyframes spin { to { transform: rotate(360deg); } }", "display: grid; place-items: center;")
                            else -> listOf("requestAnimationFrame(loop);", "const ctx = canvas.getContext('2d');")
                        }
                        snippets.forEach { snip ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = StudioCardSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                                    .clickable { onInsertSnippet(snip) }
                            ) {
                                Text(
                                    text = "+ ${snip.take(20)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${linesCount}L",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onCodeChange("") }
                                .testTag("clear_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Bersihkan Kode",
                                tint = TextSecondary,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

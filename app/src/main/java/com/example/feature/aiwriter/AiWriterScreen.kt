package com.example.feature.aiwriter

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.SeoCard
import com.example.core.design.components.SeoScoreRing
import com.example.core.preferences.AiProviderMode
import com.example.domain.ai.AiGenerationAction
import com.example.domain.ai.AiLanguage
import com.example.domain.ai.AiTone
import com.example.domain.ai.AiWordCountPreset
import com.example.domain.ai.AiWritingStyle
import com.example.domain.ai.WordCountCompletionStatus
import com.example.feature.editor.NativeHtmlPreview
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SeoTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiWriterScreen(
    onBack: () -> Unit,
    onOpenInEditor: (String) -> Unit,
    viewModel: AiWriterViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var showRawHtmlPreview by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("AI Article Writer", fontWeight = FontWeight.Bold)
                        val providerShort = when (state.providerMode) {
                            AiProviderMode.FIREBASE_GEMINI -> "Gemini • Firebase AI Logic"
                            AiProviderMode.BACKEND_GEMINI -> "Gemini • Backend Proxy"
                            AiProviderMode.BACKEND_OPENAI -> "OpenAI • Backend Proxy"
                        }
                        Text(
                            text = providerShort,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::openHistorySheet,
                        modifier = Modifier.testTag("ai_writer_history_btn")
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = "AI Generation History")
                    }
                    IconButton(
                        onClick = viewModel::openProviderSettings,
                        modifier = Modifier.testTag("ai_writer_settings_btn")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "AI Provider Settings")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            state.statusMessage?.let { msg ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::clearStatusMessage) { Text("OK") }
                        }
                    }
                }
            }

            // Brief & SEO Inputs Card
            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Article Brief (English & বাংলা)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                        OutlinedTextField(
                            value = state.topic,
                            onValueChange = viewModel::updateTopic,
                            label = { Text("Article Topic *") },
                            placeholder = { Text("e.g., How to Improve Core Web Vitals or এসইও করার সম্পূর্ণ গাইড") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_writer_topic_input")
                        )

                        OutlinedTextField(
                            value = state.primaryKeyword,
                            onValueChange = viewModel::updatePrimaryKeyword,
                            label = { Text("Primary Focus Keyword") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_writer_keyword_input")
                        )

                        OutlinedTextField(
                            value = state.secondaryKeywordsCsv,
                            onValueChange = viewModel::updateSecondaryKeywords,
                            label = { Text("Secondary Keywords (comma-separated)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Content Language", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = state.language == lang,
                                    onClick = { viewModel.updateLanguage(lang) },
                                    label = { Text(lang.displayName) },
                                    modifier = Modifier.testTag("ai_lang_${lang.code}")
                                )
                            }
                        }

                        Text("Target Word Count", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AiWordCountPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = state.wordCountPreset == preset,
                                    onClick = { viewModel.updateWordCountPreset(preset) },
                                    label = { Text(if (preset.words != null) "${preset.label}w" else preset.label) },
                                    modifier = Modifier.testTag("ai_words_${preset.name.lowercase()}")
                                )
                            }
                        }
                        if (state.wordCountPreset == AiWordCountPreset.CUSTOM) {
                            OutlinedTextField(
                                value = state.customWordCountText,
                                onValueChange = viewModel::updateCustomWordCount,
                                label = { Text("Custom Word Count (250–5000)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Text("Tone", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AiTone.entries.forEach { tone ->
                                FilterChip(
                                    selected = state.tone == tone,
                                    onClick = { viewModel.updateTone(tone) },
                                    label = { Text(tone.displayName, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Text("Writing Style", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AiWritingStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = state.writingStyle == style,
                                    onClick = { viewModel.updateWritingStyle(style) },
                                    label = { Text(style.displayName, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.audience,
                            onValueChange = viewModel::updateAudience,
                            label = { Text("Target Audience") },
                            placeholder = { Text("e.g., Bloggers, small business owners, beginners") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = state.additionalInstructions,
                            onValueChange = viewModel::updateAdditionalInstructions,
                            label = { Text("Additional Instructions (Optional)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.runAction(AiGenerationAction.GENERATE_ARTICLE) },
                                enabled = !state.isGenerating,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_writer_generate_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generate Article")
                            }
                            OutlinedButton(
                                onClick = { viewModel.runAction(AiGenerationAction.GENERATE_OUTLINE) },
                                enabled = !state.isGenerating
                            ) {
                                Text("Outline")
                            }
                        }
                    }
                }
            }

            // Loading & Live Streaming Progress
            if (state.isGenerating) {
                item {
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${state.activeAction?.displayName ?: "Generating"}...",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = viewModel::cancelGeneration,
                                    modifier = Modifier.testTag("ai_writer_cancel_button")
                                ) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                            }
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (state.streamingBuffer.isNotBlank()) {
                                Text(
                                    text = state.streamingBuffer.takeLast(600),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Error Card with Retry
            state.errorMessage?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = semantic.errorContainer,
                        border = BorderStroke(1.dp, semantic.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = semantic.error,
                                modifier = Modifier.testTag("ai_writer_error_text")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = viewModel::retryLastAction,
                                    modifier = Modifier.testTag("ai_writer_retry_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry")
                                }
                                OutlinedButton(onClick = viewModel::openProviderSettings) {
                                    Text("AI Settings")
                                }
                            }
                        }
                    }
                }
            }

            // Granular Section & Metadata Controls
            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Section & SEO Refinements", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = state.selectedExcerptForSectionAction,
                            onValueChange = viewModel::updateSectionExcerpt,
                            label = { Text("Optional Section Excerpt (for Expand / Shorten / Rewrite)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val refActions = listOf(
                            AiGenerationAction.REGENERATE_ARTICLE,
                            AiGenerationAction.EXPAND_ARTICLE,
                            AiGenerationAction.CONTINUE_WRITING,
                            AiGenerationAction.EXPAND_SECTION,
                            AiGenerationAction.SHORTEN_SECTION,
                            AiGenerationAction.REWRITE_SECTION,
                            AiGenerationAction.IMPROVE_INTRO,
                            AiGenerationAction.GENERATE_CONCLUSION,
                            AiGenerationAction.GENERATE_FAQ,
                            AiGenerationAction.GENERATE_SEO_TITLE,
                            AiGenerationAction.GENERATE_META_DESCRIPTION
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            refActions.forEach { act ->
                                FilterChip(
                                    selected = state.activeAction == act,
                                    enabled = !state.isGenerating,
                                    onClick = { viewModel.runAction(act) },
                                    label = { Text(act.displayName, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("ai_action_${act.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Snippet Output Card (for Outline, Expand/Shorten/Rewrite, SEO Title, Meta Description)
            state.lastSnippetOutput?.let { snippet ->
                item {
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.lastSnippetAction?.displayName ?: "Generated Output",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(onClick = { clipboard.setText(AnnotatedString(snippet)) }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Output")
                                }
                            }
                            Text(text = snippet, style = MaterialTheme.typography.bodyMedium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.applySnippetToArticle(createNew = true, onSaved = onOpenInEditor) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_writer_snippet_open_editor_btn")
                                ) {
                                    Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open in Editor")
                                }
                                if (state.existingTargetArticle != null) {
                                    OutlinedButton(
                                        onClick = { viewModel.applySnippetToArticle(createNew = false, onSaved = onOpenInEditor) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ai_writer_snippet_insert_btn")
                                    ) {
                                        Text("Apply to Article")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Generated Full Article Preview + Deterministic SEO Score + Import Actions
            state.generatedArticle?.let { article ->
                item {
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SeoScoreRing(
                                    score = article.seoReport?.totalScore ?: 0,
                                    size = 58.dp,
                                    strokeWidth = 5.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "SEO Readiness: ${article.seoReport?.totalScore ?: 0}/100",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${article.seoReport?.textMetrics?.wordCount ?: 0} words • Model: ${article.modelUsed}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            state.wordCountValidation?.let { wc ->
                                val statusColor = when (wc.status) {
                                    WordCountCompletionStatus.MATCHED,
                                    WordCountCompletionStatus.LONGER -> semantic.pass
                                    WordCountCompletionStatus.SLIGHTLY_SHORT -> semantic.warning
                                    WordCountCompletionStatus.TOO_SHORT -> semantic.error
                                }
                                val statusContainer = when (wc.status) {
                                    WordCountCompletionStatus.MATCHED,
                                    WordCountCompletionStatus.LONGER -> semantic.passContainer
                                    WordCountCompletionStatus.SLIGHTLY_SHORT -> semantic.warningContainer
                                    WordCountCompletionStatus.TOO_SHORT -> semantic.errorContainer
                                }
                                val statusText = when (wc.status) {
                                    WordCountCompletionStatus.MATCHED -> "Word target matched"
                                    WordCountCompletionStatus.SLIGHTLY_SHORT -> "Slightly below target"
                                    WordCountCompletionStatus.TOO_SHORT -> "Below target word count"
                                    WordCountCompletionStatus.LONGER -> "Longer than target"
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = statusContainer,
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_writer_word_count_validation")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = statusColor
                                            )
                                            val sign = if (wc.deltaWords >= 0) "+${wc.deltaWords}" else "${wc.deltaWords}"
                                            Text(
                                                text = "Requested ${wc.requestedWords} • Actual ${wc.actualWords} ($sign words)",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (wc.canOfferExpand) {
                                            OutlinedButton(
                                                onClick = { viewModel.runAction(AiGenerationAction.EXPAND_ARTICLE) },
                                                enabled = !state.isGenerating,
                                                modifier = Modifier.testTag("ai_writer_expand_target_btn")
                                            ) {
                                                Text("Expand")
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("SEO Title: ${article.seoTitle}", style = MaterialTheme.typography.labelLarge)
                                Text("Slug: /${article.slug}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text("Meta Description: ${article.metaDescription}", style = MaterialTheme.typography.bodySmall)
                                if (article.secondaryKeywords.isNotEmpty()) {
                                    Text(
                                        "Suggested Keywords: ${article.secondaryKeywords.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Action Buttons: Open in Editor / Insert / Create New / Copy
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.createNewArticleFromOutput(onOpenInEditor) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_writer_open_in_editor_btn")
                                ) {
                                    Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open in Editor")
                                }
                                if (state.existingTargetArticle != null) {
                                    OutlinedButton(
                                        onClick = { viewModel.requestInsertIntoCurrentArticle(onOpenInEditor) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ai_writer_insert_current_btn")
                                    ) {
                                        Text("Insert Current")
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(article.htmlContent))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy HTML")
                                }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString("${article.title}\n\n${article.plainText}"))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy Text")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Preview Mode", style = MaterialTheme.typography.labelMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = !showRawHtmlPreview,
                                        onClick = { showRawHtmlPreview = false },
                                        label = { Text("Rendered") }
                                    )
                                    FilterChip(
                                        selected = showRawHtmlPreview,
                                        onClick = { showRawHtmlPreview = true },
                                        label = { Text("HTML") }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    if (showRawHtmlPreview) {
                        SeoCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = article.htmlContent,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        NativeHtmlPreview(
                            title = article.title,
                            html = article.htmlContent,
                            slug = article.slug,
                            tags = article.secondaryKeywords,
                            wordCount = article.seoReport?.textMetrics?.wordCount ?: 0
                        )
                    }
                }
            }
        }
    }

    if (state.showConsentDialog) {
        AiConsentDialog(
            providerMode = state.providerMode,
            backendEndpointUrl = state.backendEndpointUrl,
            onAccept = viewModel::grantConsentAndRunPending,
            onDismiss = viewModel::dismissConsentDialog
        )
    }

    if (state.showProviderSettingsSheet) {
        AiProviderSettingsSheet(
            currentMode = state.providerMode,
            currentEndpointUrl = state.backendEndpointUrl,
            currentModelId = state.modelId,
            consentGranted = state.consentGranted,
            isTestingConnection = state.isTestingConnection,
            connectionTestMessage = state.connectionTestMessage,
            connectionTestError = state.connectionTestError,
            saveErrorMessage = state.providerSaveError,
            onTestConnection = viewModel::testProviderConnection,
            onClearFeedback = viewModel::clearProviderSheetFeedback,
            onRevokeConsent = viewModel::revokeAiConsent,
            onDismiss = viewModel::dismissProviderSettings,
            onSave = viewModel::saveProviderSettings
        )
    }

    if (state.showHistorySheet) {
        AiGenerationHistorySheet(
            history = state.history,
            onDismiss = viewModel::dismissHistorySheet,
            onSelect = viewModel::loadFromHistory,
            onDelete = viewModel::deleteHistoryItem
        )
    }

    if (state.pendingInsertOverwriteConfirmation) {
        InsertOverwriteConfirmationDialog(
            articleTitle = state.existingTargetArticle?.title.orEmpty(),
            onReplace = { viewModel.insertIntoTargetArticle(replaceExisting = true, onSaved = onOpenInEditor) },
            onAppend = { viewModel.insertIntoTargetArticle(replaceExisting = false, onSaved = onOpenInEditor) },
            onDismiss = viewModel::dismissInsertConfirmation
        )
    }
}

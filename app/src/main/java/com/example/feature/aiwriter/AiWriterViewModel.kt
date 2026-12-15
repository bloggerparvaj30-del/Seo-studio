package com.example.feature.aiwriter

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.SlugUtils
import com.example.core.common.UuidUtils
import com.example.core.database.entity.AiGenerationHistoryEntity
import com.example.core.preferences.AiProviderMode
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.ai.AiArticleGenerator
import com.example.domain.ai.AiArticleRequest
import com.example.domain.ai.AiGeneratedArticle
import com.example.domain.ai.AiGenerationAction
import com.example.domain.ai.AiLanguage
import com.example.domain.ai.AiModelCatalog
import com.example.domain.ai.AiProviderConfig
import com.example.domain.ai.AiProviderException
import com.example.domain.ai.AiTone
import com.example.domain.ai.AiWordCountPreset
import com.example.domain.ai.AiWritingStyle
import com.example.domain.ai.WordCountEvaluator
import com.example.domain.model.Article
import com.example.domain.model.ScoringConfig
import com.example.domain.text.MultilingualTextProcessor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import javax.inject.Inject

@HiltViewModel
class AiWriterViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val aiArticleGenerator: AiArticleGenerator,
    private val articleRepository: ArticleRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val textProcessor: MultilingualTextProcessor
) : ViewModel() {

    private val targetArticleId: String? = savedStateHandle.get<String>("targetArticleId")

    private val _uiState = MutableStateFlow(AiWriterUiState(targetArticleId = targetArticleId))
    val uiState: StateFlow<AiWriterUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null
    private var lastPendingAction: AiGenerationAction? = null
    private var scoringConfig: ScoringConfig = ScoringConfig()

    init {
        viewModelScope.launch {
            if (!targetArticleId.isNullOrBlank()) {
                val existing = articleRepository.getArticleById(targetArticleId)
                if (existing != null) {
                    _uiState.update {
                        it.copy(
                            existingTargetArticle = existing,
                            topic = if (it.topic.isBlank()) existing.title else it.topic,
                            primaryKeyword = if (it.primaryKeyword.isBlank()) existing.focusKeyword else it.primaryKeyword,
                            secondaryKeywordsCsv = if (it.secondaryKeywordsCsv.isBlank()) {
                                existing.secondaryKeywords.joinToString(", ")
                            } else it.secondaryKeywordsCsv
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                scoringConfig = prefs.scoringConfig
                _uiState.update {
                    it.copy(
                        uiLanguage = prefs.appLanguage,
                        providerMode = prefs.aiProviderMode,
                        backendEndpointUrl = prefs.aiBackendEndpointUrl,
                        modelId = prefs.aiModelId,
                        consentGranted = prefs.hasValidAiConsentForActiveDestination,
                        consentDestinationKey = prefs.aiConsentDestinationKey
                    )
                }
            }
        }

        viewModelScope.launch {
            aiArticleGenerator.observeHistory().collect { items ->
                _uiState.update { it.copy(history = items) }
            }
        }
    }

    fun updateTopic(value: String) = _uiState.update { it.copy(topic = value, errorMessage = null) }
    fun updatePrimaryKeyword(value: String) = _uiState.update { it.copy(primaryKeyword = value) }
    fun updateSecondaryKeywords(value: String) = _uiState.update { it.copy(secondaryKeywordsCsv = value) }
    fun updateLanguage(language: AiLanguage) = _uiState.update { it.copy(language = language) }
    fun updateWordCountPreset(preset: AiWordCountPreset) = _uiState.update { it.copy(wordCountPreset = preset) }
    fun updateCustomWordCount(value: String) = _uiState.update {
        it.copy(customWordCountText = value.filter { ch -> ch.isDigit() }.take(4))
    }
    fun updateTone(tone: AiTone) = _uiState.update { it.copy(tone = tone) }
    fun updateAudience(value: String) = _uiState.update { it.copy(audience = value) }
    fun updateWritingStyle(style: AiWritingStyle) = _uiState.update { it.copy(writingStyle = style) }
    fun updateAdditionalInstructions(value: String) = _uiState.update { it.copy(additionalInstructions = value) }
    fun updateSectionExcerpt(value: String) = _uiState.update { it.copy(selectedExcerptForSectionAction = value) }

    fun openProviderSettings() = _uiState.update {
        it.copy(
            showProviderSettingsSheet = true,
            connectionTestMessage = null,
            connectionTestError = false,
            providerSaveError = null
        )
    }

    fun dismissProviderSettings() = _uiState.update {
        it.copy(
            showProviderSettingsSheet = false,
            connectionTestMessage = null,
            connectionTestError = false,
            providerSaveError = null
        )
    }

    fun clearProviderSheetFeedback() = _uiState.update {
        it.copy(
            connectionTestMessage = null,
            connectionTestError = false,
            providerSaveError = null
        )
    }

    fun testProviderConnection(mode: AiProviderMode, endpointUrl: String, modelId: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestingConnection = true,
                    connectionTestMessage = null,
                    connectionTestError = false,
                    providerSaveError = null
                )
            }
            val result = aiArticleGenerator.testProviderConnection(mode, endpointUrl, modelId)
            result.onSuccess { msg ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestMessage = msg,
                        connectionTestError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestMessage = err.localizedMessage ?: "AI connection test failed.",
                        connectionTestError = true
                    )
                }
            }
        }
    }

    fun openHistorySheet() = _uiState.update { it.copy(showHistorySheet = true) }
    fun dismissHistorySheet() = _uiState.update { it.copy(showHistorySheet = false) }

    fun saveProviderSettings(mode: AiProviderMode, endpointUrl: String, modelId: String) {
        viewModelScope.launch {
            try {
                val validatedModel = AiModelCatalog.validateModel(mode, modelId)
                val validatedEndpoint = if (mode == AiProviderMode.FIREBASE_GEMINI) {
                    endpointUrl.trim()
                } else {
                    AiModelCatalog.validateHttpsBackendEndpoint(endpointUrl)
                }
                preferencesRepository.setAiProviderMode(mode)
                preferencesRepository.setAiBackendEndpointUrl(validatedEndpoint)
                preferencesRepository.setAiModelId(validatedModel)
                _uiState.update {
                    it.copy(
                        showProviderSettingsSheet = false,
                        errorMessage = null,
                        providerSaveError = null,
                        connectionTestMessage = null,
                        connectionTestError = false,
                        statusMessage = "AI provider configuration saved ($validatedModel)."
                    )
                }
            } catch (e: AiProviderException) {
                _uiState.update { it.copy(providerSaveError = e.message ?: "Invalid AI provider settings.") }
            }
        }
    }

    fun revokeAiConsent() {
        viewModelScope.launch {
            preferencesRepository.revokeAiConsent()
            _uiState.update {
                it.copy(
                    consentGranted = false,
                    consentDestinationKey = "",
                    statusMessage = "AI data sharing consent revoked."
                )
            }
        }
    }

    fun grantConsentAndRunPending() {
        viewModelScope.launch {
            val state = _uiState.value
            preferencesRepository.grantAiConsentForDestination(state.providerMode, state.backendEndpointUrl)
            _uiState.update {
                it.copy(
                    consentGranted = true,
                    consentDestinationKey = com.example.domain.ai.AiDestinationConsent.signatureFor(
                        state.providerMode,
                        state.backendEndpointUrl
                    ),
                    showConsentDialog = false,
                    errorMessage = null
                )
            }
            val action = lastPendingAction
            if (action != null) {
                runAction(action)
            }
        }
    }

    fun dismissConsentDialog() {
        _uiState.update { it.copy(showConsentDialog = false) }
    }

    fun runAction(action: AiGenerationAction) {
        val state = _uiState.value
        val validConsent = state.consentGranted && com.example.domain.ai.AiDestinationConsent.isConsentValid(
            consentGranted = state.consentGranted,
            consentedDestinationKey = state.consentDestinationKey,
            mode = state.providerMode,
            backendEndpointUrl = state.backendEndpointUrl
        )
        if (!validConsent) {
            lastPendingAction = action
            _uiState.update { it.copy(showConsentDialog = true) }
            return
        }

        if (state.topic.isBlank() && state.generatedArticle == null && state.existingTargetArticle == null) {
            _uiState.update { it.copy(errorMessage = "Enter an article topic first.") }
            return
        }

        generationJob?.cancel()
        lastPendingAction = action
        generationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGenerating = true,
                    activeAction = action,
                    streamingBuffer = "",
                    errorMessage = null
                )
            }

            try {
                val request = buildRequest(state, action)
                val config = AiProviderConfig(
                    mode = state.providerMode,
                    backendEndpointUrl = state.backendEndpointUrl,
                    modelId = state.modelId,
                    consentGranted = validConsent,
                    consentedDestinationKey = state.consentDestinationKey
                )

                when (action) {
                    AiGenerationAction.GENERATE_ARTICLE,
                    AiGenerationAction.REGENERATE_ARTICLE,
                    AiGenerationAction.EXPAND_ARTICLE -> {
                        val generated = aiArticleGenerator.generateFullArticle(
                            request = request,
                            targetArticleId = state.targetArticleId,
                            overrideConfig = config,
                            onStreamProgress = { partial ->
                                _uiState.update {
                                    it.copy(streamingBuffer = formatStructuredStreamPreview(partial))
                                }
                            }
                        )
                        val actualWords = generated.seoReport?.textMetrics?.wordCount
                            ?: textProcessor.countWords(generated.plainText)
                        val validation = WordCountEvaluator.evaluate(
                            requestedWords = request.targetWordCount,
                            actualWords = actualWords
                        )
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                activeAction = null,
                                generatedArticle = generated,
                                wordCountValidation = validation,
                                lastSnippetOutput = null,
                                streamingBuffer = "",
                                statusMessage = "${action.displayName}: $actualWords/${request.targetWordCount} words • SEO Score ${generated.seoReport?.totalScore ?: 0}/100"
                            )
                        }
                    }

                    AiGenerationAction.GENERATE_SEO_TITLE -> {
                        val seoTitle = aiArticleGenerator.generateSectionOrSnippet(request, config)
                        val updatedArticle = state.generatedArticle?.let { cur ->
                            val next = cur.copy(seoTitle = seoTitle.take(65))
                            next.copy(seoReport = aiArticleGenerator.evaluateGeneratedArticle(next, request.primaryKeyword, scoringConfig))
                        }
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                activeAction = null,
                                generatedArticle = updatedArticle,
                                lastSnippetOutput = seoTitle,
                                lastSnippetAction = action,
                                statusMessage = "Generated SEO title."
                            )
                        }
                    }

                    AiGenerationAction.GENERATE_META_DESCRIPTION -> {
                        val meta = aiArticleGenerator.generateSectionOrSnippet(request, config)
                        val updatedArticle = state.generatedArticle?.let { cur ->
                            val next = cur.copy(metaDescription = meta.take(165))
                            next.copy(seoReport = aiArticleGenerator.evaluateGeneratedArticle(next, request.primaryKeyword, scoringConfig))
                        }
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                activeAction = null,
                                generatedArticle = updatedArticle,
                                lastSnippetOutput = meta,
                                lastSnippetAction = action,
                                statusMessage = "Generated meta description."
                            )
                        }
                    }

                    AiGenerationAction.CONTINUE_WRITING,
                    AiGenerationAction.GENERATE_CONCLUSION,
                    AiGenerationAction.GENERATE_FAQ -> {
                        val fragmentHtml = aiArticleGenerator.generateSectionOrSnippet(
                            request = request,
                            overrideConfig = config,
                            onStreamProgress = { partial ->
                                _uiState.update { it.copy(streamingBuffer = partial) }
                            }
                        )
                        val current = state.generatedArticle
                        if (current != null) {
                            val mergedHtml = "${current.htmlContent}\n$fragmentHtml".trim()
                            val plain = textProcessor.extractPlainTextFromHtml(mergedHtml)
                            val updated = current.copy(htmlContent = mergedHtml, plainText = plain)
                            val evaluatedReport = aiArticleGenerator.evaluateGeneratedArticle(updated, request.primaryKeyword, scoringConfig)
                            val evaluated = updated.copy(seoReport = evaluatedReport)
                            val validation = WordCountEvaluator.evaluate(
                                requestedWords = state.effectiveWordCount,
                                actualWords = evaluatedReport.textMetrics.wordCount
                            )
                            _uiState.update {
                                it.copy(
                                    isGenerating = false,
                                    activeAction = null,
                                    generatedArticle = evaluated,
                                    wordCountValidation = validation,
                                    streamingBuffer = "",
                                    statusMessage = "Appended ${action.displayName} (${evaluatedReport.textMetrics.wordCount} words total)."
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    isGenerating = false,
                                    activeAction = null,
                                    lastSnippetOutput = fragmentHtml,
                                    lastSnippetAction = action,
                                    streamingBuffer = "",
                                    statusMessage = "Generated ${action.displayName}."
                                )
                            }
                        }
                    }

                    else -> {
                        val fragmentHtml = aiArticleGenerator.generateSectionOrSnippet(
                            request = request,
                            overrideConfig = config,
                            onStreamProgress = { partial ->
                                _uiState.update { it.copy(streamingBuffer = partial) }
                            }
                        )
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                activeAction = null,
                                lastSnippetOutput = fragmentHtml,
                                lastSnippetAction = action,
                                streamingBuffer = "",
                                statusMessage = "${action.displayName} ready."
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        activeAction = null,
                        statusMessage = "Generation cancelled."
                    )
                }
                throw e
            } catch (e: AiProviderException.ConsentRequired) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        activeAction = null,
                        showConsentDialog = true
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        activeAction = null,
                        errorMessage = e.localizedMessage ?: "AI generation failed."
                    )
                }
            }
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        _uiState.update {
            it.copy(
                isGenerating = false,
                activeAction = null,
                statusMessage = "Generation cancelled."
            )
        }
    }

    fun retryLastAction() {
        val action = lastPendingAction ?: AiGenerationAction.GENERATE_ARTICLE
        runAction(action)
    }

    fun createNewArticleFromOutput(onCreated: (String) -> Unit) {
        val state = _uiState.value
        val generated = state.generatedArticle ?: return
        viewModelScope.launch {
            val newArticle = Article(
                id = UuidUtils.newId(),
                title = generated.title,
                htmlContent = generated.htmlContent,
                seoTitle = generated.seoTitle,
                metaDescription = generated.metaDescription,
                focusKeyword = state.primaryKeyword.ifBlank { state.topic },
                secondaryKeywords = generated.secondaryKeywords,
                slug = generated.slug.ifBlank { SlugUtils.toSlug(generated.title) }
            )
            val (saved, _) = articleRepository.saveArticleAndAnalyze(
                article = newArticle,
                scoringConfig = scoringConfig,
                saveRevision = true,
                revisionNote = "Created with AI Article Writer"
            )
            onCreated(saved.id)
        }
    }

    fun requestInsertIntoCurrentArticle(onSaved: (String) -> Unit) {
        val state = _uiState.value
        val target = state.existingTargetArticle
        if (target == null) {
            createNewArticleFromOutput(onSaved)
            return
        }
        if (target.htmlContent.isNotBlank() || target.title.isNotBlank()) {
            _uiState.update { it.copy(pendingInsertOverwriteConfirmation = true) }
        } else {
            insertIntoTargetArticle(replaceExisting = true, onSaved = onSaved)
        }
    }

    fun dismissInsertConfirmation() {
        _uiState.update { it.copy(pendingInsertOverwriteConfirmation = false) }
    }

    fun applySnippetToArticle(createNew: Boolean = false, onSaved: (String) -> Unit) {
        val state = _uiState.value
        val snippet = state.lastSnippetOutput?.takeIf { it.isNotBlank() } ?: return
        val action = state.lastSnippetAction
        val target = if (createNew) null else state.existingTargetArticle

        viewModelScope.launch {
            val nextArticle = if (target != null) {
                when (action) {
                    AiGenerationAction.GENERATE_SEO_TITLE -> target.copy(seoTitle = snippet.take(65))
                    AiGenerationAction.GENERATE_META_DESCRIPTION -> target.copy(metaDescription = snippet.take(165))
                    else -> {
                        val htmlChunk = if (snippet.contains("<")) snippet else "<p>$snippet</p>"
                        val combined = listOf(target.htmlContent, htmlChunk)
                            .filter { it.isNotBlank() }
                            .joinToString("\n")
                        target.copy(htmlContent = combined)
                    }
                }
            } else {
                val baseTitle = state.topic.trim().ifBlank { "AI Draft" }
                when (action) {
                    AiGenerationAction.GENERATE_SEO_TITLE -> Article(
                        id = UuidUtils.newId(),
                        title = baseTitle,
                        seoTitle = snippet.take(65),
                        focusKeyword = state.primaryKeyword.ifBlank { baseTitle },
                        htmlContent = "<p>$baseTitle</p>",
                        slug = SlugUtils.toSlug(baseTitle)
                    )
                    AiGenerationAction.GENERATE_META_DESCRIPTION -> Article(
                        id = UuidUtils.newId(),
                        title = baseTitle,
                        metaDescription = snippet.take(165),
                        focusKeyword = state.primaryKeyword.ifBlank { baseTitle },
                        htmlContent = "<p>$baseTitle</p>",
                        slug = SlugUtils.toSlug(baseTitle)
                    )
                    else -> {
                        val htmlBody = if (snippet.contains("<")) snippet else "<p>$snippet</p>"
                        Article(
                            id = UuidUtils.newId(),
                            title = baseTitle,
                            focusKeyword = state.primaryKeyword.ifBlank { baseTitle },
                            htmlContent = htmlBody,
                            slug = SlugUtils.toSlug(baseTitle)
                        )
                    }
                }
            }
            val (saved, _) = articleRepository.saveArticleAndAnalyze(
                article = nextArticle,
                scoringConfig = scoringConfig,
                saveRevision = true,
                revisionNote = "Applied AI ${action?.displayName ?: "output"}"
            )
            onSaved(saved.id)
        }
    }

    fun insertIntoTargetArticle(replaceExisting: Boolean, onSaved: (String) -> Unit) {
        val state = _uiState.value
        val target = state.existingTargetArticle ?: run {
            createNewArticleFromOutput(onSaved)
            return
        }
        val generated = state.generatedArticle
        val snippet = state.lastSnippetOutput

        val nextArticle = if (generated != null) {
            if (replaceExisting) {
                target.copy(
                    title = generated.title,
                    htmlContent = generated.htmlContent,
                    seoTitle = generated.seoTitle.ifBlank { target.seoTitle },
                    metaDescription = generated.metaDescription.ifBlank { target.metaDescription },
                    focusKeyword = state.primaryKeyword.ifBlank { target.focusKeyword },
                    secondaryKeywords = (target.secondaryKeywords + generated.secondaryKeywords).distinct(),
                    slug = target.slug.ifBlank { generated.slug }
                )
            } else {
                val combinedHtml = listOf(target.htmlContent, generated.htmlContent)
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
                target.copy(
                    title = target.title.ifBlank { generated.title },
                    htmlContent = combinedHtml,
                    seoTitle = target.seoTitle.ifBlank { generated.seoTitle },
                    metaDescription = target.metaDescription.ifBlank { generated.metaDescription },
                    focusKeyword = target.focusKeyword.ifBlank { state.primaryKeyword },
                    secondaryKeywords = (target.secondaryKeywords + generated.secondaryKeywords).distinct()
                )
            }
        } else if (!snippet.isNullOrBlank()) {
            val combined = listOf(target.htmlContent, snippet).filter { it.isNotBlank() }.joinToString("\n")
            target.copy(htmlContent = combined)
        } else {
            return
        }

        _uiState.update { it.copy(pendingInsertOverwriteConfirmation = false) }
        viewModelScope.launch {
            val (saved, _) = articleRepository.saveArticleAndAnalyze(
                article = nextArticle,
                scoringConfig = scoringConfig,
                saveRevision = true,
                revisionNote = if (replaceExisting) "Replaced with AI Article Writer output" else "Appended AI Article Writer output"
            )
            onSaved(saved.id)
        }
    }

    fun loadFromHistory(entry: AiGenerationHistoryEntity) {
        val secKeywords = runCatching {
            val arr = JSONArray(entry.secondaryKeywordsJson)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

        val lang = if (entry.language == "bn") AiLanguage.BENGALI else AiLanguage.ENGLISH
        val plain = textProcessor.extractPlainTextFromHtml(entry.generatedHtml)
        val restored = AiGeneratedArticle(
            title = entry.generatedTitle,
            seoTitle = entry.generatedSeoTitle,
            metaDescription = entry.generatedMetaDescription,
            slug = entry.generatedSlug,
            secondaryKeywords = secKeywords,
            htmlContent = entry.generatedHtml,
            plainText = plain,
            modelUsed = entry.modelId
        )
        val report = aiArticleGenerator.evaluateGeneratedArticle(
            restored,
            entry.focusKeyword.ifBlank { entry.topic },
            scoringConfig
        )
        _uiState.update {
            val validation = WordCountEvaluator.evaluate(
                requestedWords = it.effectiveWordCount,
                actualWords = report.textMetrics.wordCount
            )
            it.copy(
                topic = entry.topic,
                primaryKeyword = entry.focusKeyword,
                secondaryKeywordsCsv = secKeywords.joinToString(", "),
                language = lang,
                generatedArticle = restored.copy(seoReport = report, requestedWordCount = it.effectiveWordCount),
                wordCountValidation = validation,
                showHistorySheet = false,
                statusMessage = "Loaded saved AI draft (${entry.wordCount} words)."
            )
        }
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch {
            aiArticleGenerator.deleteHistoryItem(id)
        }
    }

    fun clearStatusMessage() = _uiState.update { it.copy(statusMessage = null) }

    private fun buildRequest(state: AiWriterUiState, action: AiGenerationAction): AiArticleRequest {
        val secondary = state.secondaryKeywordsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val existingHtml = state.generatedArticle?.htmlContent
            ?: state.existingTargetArticle?.htmlContent
            ?: ""
        val existingTitle = state.generatedArticle?.title
            ?: state.existingTargetArticle?.title
            ?: state.topic

        return AiArticleRequest(
            topic = state.topic.trim().ifBlank { existingTitle },
            primaryKeyword = state.primaryKeyword.trim().ifBlank { state.topic.trim() },
            secondaryKeywords = secondary,
            language = state.language,
            targetWordCount = state.effectiveWordCount,
            tone = state.tone,
            audience = state.audience.trim(),
            writingStyle = state.writingStyle,
            additionalInstructions = state.additionalInstructions.trim(),
            existingTitle = existingTitle,
            existingHtml = existingHtml,
            selectedExcerpt = state.selectedExcerptForSectionAction.trim(),
            action = action
        )
    }

    private fun formatStructuredStreamPreview(raw: String): String {
        val htmlKeyIdx = raw.indexOf("\"htmlContent\"")
        if (htmlKeyIdx >= 0) {
            val colonIdx = raw.indexOf(':', htmlKeyIdx)
            val startQuote = if (colonIdx >= 0) raw.indexOf('"', colonIdx + 1) else -1
            if (startQuote >= 0 && startQuote + 1 < raw.length) {
                val body = raw.substring(startQuote + 1)
                    .replace("\\n", "\n")
                    .replace("\\\"", "\"")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (body.isNotBlank()) {
                    return body.takeLast(500)
                }
            }
        }
        val titleMatch = Regex("\"title\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.getOrNull(1)
        return if (!titleMatch.isNullOrBlank()) {
            "Drafting: $titleMatch (${raw.length} chars received)..."
        } else {
            "Drafting structured article (${raw.length} chars received)..."
        }
    }
}

package com.example.domain.ai

import com.example.core.common.UuidUtils
import com.example.core.database.dao.AiHistoryDao
import com.example.core.database.entity.AiGenerationHistoryEntity
import com.example.core.preferences.AiProviderMode
import com.example.core.preferences.UserPreferencesRepository
import com.example.domain.model.Article
import com.example.domain.model.ScoringConfig
import com.example.domain.seo.SeoAnalyzerEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiArticleGenerator @Inject constructor(
    private val firebaseAiProvider: FirebaseAiProvider,
    private val backendProxyAiProvider: BackendProxyAiProvider,
    private val promptBuilder: ArticlePromptBuilder,
    private val resultValidator: AiResultValidator,
    private val seoAnalyzerEngine: SeoAnalyzerEngine,
    private val preferencesRepository: UserPreferencesRepository,
    private val aiHistoryDao: AiHistoryDao
) {

    fun observeHistory(): Flow<List<AiGenerationHistoryEntity>> = aiHistoryDao.observeHistory()

    suspend fun deleteHistoryItem(id: String) = aiHistoryDao.deleteHistoryById(id)

    suspend fun clearHistory() = aiHistoryDao.clearHistory()

    suspend fun generateFullArticle(
        request: AiArticleRequest,
        targetArticleId: String? = null,
        overrideConfig: AiProviderConfig? = null,
        onStreamProgress: (String) -> Unit = {}
    ): AiGeneratedArticle {
        val prefs = preferencesRepository.preferences.first()
        val config = overrideConfig ?: AiProviderConfig(
            mode = prefs.aiProviderMode,
            backendEndpointUrl = prefs.aiBackendEndpointUrl,
            modelId = prefs.aiModelId,
            consentGranted = prefs.aiConsentGranted,
            consentedDestinationKey = prefs.aiConsentDestinationKey
        )
        if (!config.hasValidConsentForDestination()) {
            throw AiProviderException.ConsentRequired(
                "Consent is required for ${AiDestinationConsent.destinationServiceName(config.mode)} before generating articles."
            )
        }
        if (request.topic.isBlank() && request.existingHtml.isBlank()) {
            throw AiProviderException.InvalidResponse("Please enter an article topic before generating.")
        }

        val provider = selectProvider(config.mode)
        val generated = provider.generateStructuredArticle(
            request = request,
            config = config,
            onStreamProgress = onStreamProgress
        )

        val previewArticle = Article(
            id = targetArticleId ?: "ai-preview",
            title = generated.title,
            seoTitle = generated.seoTitle,
            metaDescription = generated.metaDescription,
            focusKeyword = request.primaryKeyword.ifBlank { request.topic },
            secondaryKeywords = generated.secondaryKeywords,
            slug = generated.slug,
            htmlContent = generated.htmlContent,
            plainTextContent = generated.plainText
        )
        val seoReport = seoAnalyzerEngine.analyze(previewArticle, prefs.scoringConfig)
        val enriched = generated.copy(
            seoReport = seoReport,
            requestedWordCount = request.targetWordCount
        )

        val secJson = JSONArray(enriched.secondaryKeywords).toString()
        aiHistoryDao.insertHistory(
            AiGenerationHistoryEntity(
                id = UuidUtils.newId(),
                articleId = targetArticleId,
                topic = request.topic.trim().ifBlank { enriched.title },
                focusKeyword = request.primaryKeyword.trim(),
                secondaryKeywordsJson = secJson,
                language = request.language.code,
                targetWordCount = request.targetWordCount,
                tone = request.tone.displayName,
                audience = request.audience.trim(),
                writingStyle = request.writingStyle.displayName,
                providerMode = config.mode.name,
                modelId = enriched.modelUsed,
                generatedTitle = enriched.title,
                generatedSeoTitle = enriched.seoTitle,
                generatedMetaDescription = enriched.metaDescription,
                generatedSlug = enriched.slug,
                generatedHtml = enriched.htmlContent,
                promptSummary = "${request.action.displayName} • ${request.targetWordCount} words • ${request.tone.displayName}",
                seoScore = seoReport.totalScore,
                wordCount = seoReport.textMetrics.wordCount,
                createdAt = System.currentTimeMillis()
            )
        )

        return enriched
    }

    suspend fun generateSectionOrSnippet(
        request: AiArticleRequest,
        overrideConfig: AiProviderConfig? = null,
        onStreamProgress: (String) -> Unit = {}
    ): String {
        val prefs = preferencesRepository.preferences.first()
        val config = overrideConfig ?: AiProviderConfig(
            mode = prefs.aiProviderMode,
            backendEndpointUrl = prefs.aiBackendEndpointUrl,
            modelId = prefs.aiModelId,
            consentGranted = prefs.aiConsentGranted,
            consentedDestinationKey = prefs.aiConsentDestinationKey
        )
        if (!config.hasValidConsentForDestination()) {
            throw AiProviderException.ConsentRequired(
                "Consent is required for ${AiDestinationConsent.destinationServiceName(config.mode)} before running AI generation."
            )
        }

        val provider = selectProvider(config.mode)
        val systemInstruction = promptBuilder.buildArticleSystemInstruction(request.language)
        val prompt = promptBuilder.buildSectionActionPrompt(request)
        val raw = provider.generateText(
            task = request.action.name.lowercase(),
            languageCode = request.language.code,
            prompt = prompt,
            systemInstruction = systemInstruction,
            config = config,
            onStreamProgress = onStreamProgress
        )

        return when (request.action) {
            AiGenerationAction.GENERATE_SEO_TITLE,
            AiGenerationAction.GENERATE_META_DESCRIPTION -> resultValidator.validatePlainResult(raw)
            else -> resultValidator.validateHtmlFragment(raw)
        }
    }

    fun evaluateGeneratedArticle(article: AiGeneratedArticle, focusKeyword: String, scoringConfig: ScoringConfig = ScoringConfig()) =
        seoAnalyzerEngine.analyze(
            Article(
                id = "ai-eval",
                title = article.title,
                seoTitle = article.seoTitle,
                metaDescription = article.metaDescription,
                focusKeyword = focusKeyword,
                secondaryKeywords = article.secondaryKeywords,
                slug = article.slug,
                htmlContent = article.htmlContent,
                plainTextContent = article.plainText
            ),
            scoringConfig
        )

    suspend fun testProviderConnection(
        mode: AiProviderMode,
        backendEndpointUrl: String,
        modelId: String
    ): Result<String> {
        val validModel = try {
            AiModelCatalog.validateModel(mode, modelId)
        } catch (e: AiProviderException) {
            return Result.failure(e)
        }
        val validEndpoint = if (mode == AiProviderMode.FIREBASE_GEMINI) {
            backendEndpointUrl.trim()
        } else {
            try {
                AiModelCatalog.validateHttpsBackendEndpoint(backendEndpointUrl)
            } catch (e: AiProviderException) {
                return Result.failure(e)
            }
        }
        val config = AiProviderConfig(
            mode = mode,
            backendEndpointUrl = validEndpoint,
            modelId = validModel,
            consentGranted = true,
            consentedDestinationKey = AiDestinationConsent.signatureFor(mode, validEndpoint)
        )
        return selectProvider(mode).testConnection(config)
    }

    private fun selectProvider(mode: AiProviderMode): AiProvider = when (mode) {
        AiProviderMode.FIREBASE_GEMINI -> firebaseAiProvider
        AiProviderMode.BACKEND_GEMINI, AiProviderMode.BACKEND_OPENAI -> backendProxyAiProvider
    }
}

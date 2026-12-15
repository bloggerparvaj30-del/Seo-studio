package com.example.domain.ai

import com.example.data.remote.ai.AiRemoteDataSource
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackendProxyAiProvider @Inject constructor(
    private val remoteDataSource: AiRemoteDataSource,
    private val promptBuilder: ArticlePromptBuilder,
    private val resultValidator: AiResultValidator
) : AiProvider {

    override suspend fun generateStructuredArticle(
        request: AiArticleRequest,
        config: AiProviderConfig,
        onStreamProgress: (String) -> Unit
    ): AiGeneratedArticle {
        val systemInstruction = promptBuilder.buildArticleSystemInstruction(request.language)
        val prompt = promptBuilder.buildStructuredArticlePrompt(request)

        val dto = remoteDataSource.executeBackendPrompt(
            endpointUrl = config.backendEndpointUrl,
            providerMode = config.mode,
            modelId = config.modelId,
            task = request.action.name.lowercase(),
            languageCode = request.language.code,
            systemInstruction = systemInstruction,
            prompt = prompt,
            responseFormat = "json_article",
            targetWordCount = request.targetWordCount,
            onStreamProgress = onStreamProgress
        )

        val modelUsed = dto.modelUsed?.ifBlank { null }
            ?: config.modelId.ifBlank { AiModelCatalog.defaultModelFor(config.mode) }
        if (!dto.htmlContent.isNullOrBlank() && !dto.title.isNullOrBlank()) {
            return resultValidator.validateAndSanitizeFields(
                title = dto.title,
                seoTitle = dto.seoTitle ?: dto.title,
                metaDescription = dto.metaDescription.orEmpty(),
                slug = dto.slug.orEmpty(),
                secondaryKeywords = dto.secondaryKeywords.orEmpty(),
                htmlContent = dto.htmlContent,
                modelUsed = modelUsed,
                requestedWordCount = request.targetWordCount
            )
        }

        val rawPayload = dto.text.orEmpty()
        return resultValidator.parseAndValidateStructuredArticle(
            rawJsonOrText = rawPayload,
            fallbackTopic = request.topic,
            fallbackKeyword = request.primaryKeyword,
            modelUsed = modelUsed,
            requestedWordCount = request.targetWordCount
        )
    }

    override suspend fun generateText(
        task: String,
        languageCode: String,
        prompt: String,
        systemInstruction: String,
        config: AiProviderConfig,
        onStreamProgress: (String) -> Unit
    ): String {
        val dto = remoteDataSource.executeBackendPrompt(
            endpointUrl = config.backendEndpointUrl,
            providerMode = config.mode,
            modelId = config.modelId,
            task = task,
            languageCode = languageCode,
            systemInstruction = systemInstruction,
            prompt = prompt,
            responseFormat = "text_or_html",
            targetWordCount = null,
            onStreamProgress = onStreamProgress
        )

        val result = dto.text?.takeIf { it.isNotBlank() }
            ?: dto.htmlContent?.takeIf { it.isNotBlank() }
            ?: throw AiProviderException.InvalidResponse("AI backend returned an empty response payload.")
        return result.trim()
    }

    override suspend fun testConnection(config: AiProviderConfig): Result<String> = runCatching {
        val cleanUrl = AiModelCatalog.validateHttpsBackendEndpoint(config.backendEndpointUrl)
        val effectiveModel = AiModelCatalog.validateModel(config.mode, config.modelId)
        val dto = remoteDataSource.executeBackendPrompt(
            endpointUrl = cleanUrl,
            providerMode = config.mode,
            modelId = effectiveModel,
            task = "health_check",
            languageCode = "en",
            systemInstruction = "Reply concisely with OK.",
            prompt = "Ping",
            responseFormat = "text_or_html",
            targetWordCount = null
        )
        val reply = dto.text?.trim().orEmpty().ifBlank { dto.htmlContent?.trim().orEmpty() }
        if (reply.isBlank()) {
            throw AiProviderException.InvalidResponse("AI backend returned an empty ping response.")
        }
        val host = AiModelCatalog.extractHostOrEmpty(cleanUrl)
        "Connected • ${config.mode.displayName} ($host / $effectiveModel)"
    }
}

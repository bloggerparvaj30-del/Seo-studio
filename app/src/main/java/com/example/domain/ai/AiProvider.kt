package com.example.domain.ai

import com.example.core.preferences.AiProviderMode
import com.example.domain.model.SeoReport

enum class AiLanguage(val displayName: String, val code: String) {
    BENGALI("বাংলা (Bengali)", "bn"),
    ENGLISH("English", "en")
}

enum class AiTone(val displayName: String) {
    INFORMATIVE("Informative"),
    CONVERSATIONAL("Conversational"),
    PROFESSIONAL("Professional"),
    STORYTELLING("Storytelling"),
    TECHNICAL("Technical")
}

enum class AiWritingStyle(val displayName: String) {
    BLOG_GUIDE("In-Depth Guide"),
    HOW_TO("Step-by-Step How-To"),
    LISTICLE("Listicle"),
    COMPARISON("Comparison & Review"),
    NEWS_EXPLAINER("News Explainer")
}

enum class AiWordCountPreset(val label: String, val words: Int?) {
    WORDS_500("500", 500),
    WORDS_1000("1000", 1000),
    WORDS_1500("1500", 1500),
    WORDS_2000("2000", 2000),
    WORDS_2500("2500", 2500),
    WORDS_3000("3000", 3000),
    CUSTOM("Custom", null)
}

enum class AiGenerationAction(val displayName: String) {
    GENERATE_ARTICLE("Generate Article"),
    REGENERATE_ARTICLE("Regenerate Article"),
    EXPAND_ARTICLE("Expand Article"),
    CONTINUE_WRITING("Continue Writing"),
    EXPAND_SECTION("Expand Section"),
    SHORTEN_SECTION("Shorten Section"),
    REWRITE_SECTION("Rewrite Section"),
    IMPROVE_INTRO("Improve Introduction"),
    GENERATE_CONCLUSION("Generate Conclusion"),
    GENERATE_FAQ("Generate FAQ"),
    GENERATE_SEO_TITLE("Generate SEO Title"),
    GENERATE_META_DESCRIPTION("Generate Meta Description"),
    GENERATE_OUTLINE("Generate Outline")
}

enum class AiAssistantAction(val displayName: String, val requiresSelectionPreferred: Boolean = true) {
    REWRITE_SELECTION("Rewrite Selection"),
    IMPROVE_WRITING("Improve Writing"),
    EXPAND_SELECTION("Expand Selection"),
    SHORTEN_SELECTION("Shorten Selection"),
    FIX_GRAMMAR("Fix Grammar"),
    TRANSLATE_BN_TO_EN("Translate Bengali → English"),
    TRANSLATE_EN_TO_BN("Translate English → Bengali"),
    MAKE_PROFESSIONAL("Make More Professional"),
    SIMPLIFY_LANGUAGE("Simplify Language")
}

enum class WordCountCompletionStatus {
    MATCHED,
    SLIGHTLY_SHORT,
    TOO_SHORT,
    LONGER
}

data class WordCountValidation(
    val requestedWords: Int,
    val actualWords: Int,
    val deltaWords: Int,
    val status: WordCountCompletionStatus
) {
    val canOfferExpand: Boolean
        get() = status == WordCountCompletionStatus.TOO_SHORT || status == WordCountCompletionStatus.SLIGHTLY_SHORT
}

object WordCountEvaluator {
    fun evaluate(requestedWords: Int, actualWords: Int): WordCountValidation {
        val safeRequested = requestedWords.coerceAtLeast(1)
        val delta = actualWords - safeRequested
        val ratio = actualWords.toDouble() / safeRequested.toDouble()
        val status = when {
            ratio < 0.72 -> WordCountCompletionStatus.TOO_SHORT
            ratio < 0.88 -> WordCountCompletionStatus.SLIGHTLY_SHORT
            ratio > 1.25 -> WordCountCompletionStatus.LONGER
            else -> WordCountCompletionStatus.MATCHED
        }
        return WordCountValidation(
            requestedWords = safeRequested,
            actualWords = actualWords,
            deltaWords = delta,
            status = status
        )
    }
}

object AiDestinationConsent {
    fun signatureFor(mode: AiProviderMode, backendEndpointUrl: String): String {
        return when (mode) {
            AiProviderMode.FIREBASE_GEMINI -> "${mode.name}|firebase-ai-logic"
            AiProviderMode.BACKEND_GEMINI, AiProviderMode.BACKEND_OPENAI -> {
                val host = AiModelCatalog.extractHostOrEmpty(backendEndpointUrl).ifBlank { "unconfigured" }
                "${mode.name}|host=$host"
            }
        }
    }

    fun isConsentValid(
        consentGranted: Boolean,
        consentedDestinationKey: String,
        mode: AiProviderMode,
        backendEndpointUrl: String
    ): Boolean {
        if (!consentGranted) return false
        val expected = signatureFor(mode, backendEndpointUrl)
        return consentedDestinationKey == expected
    }

    fun destinationServiceName(mode: AiProviderMode): String = when (mode) {
        AiProviderMode.FIREBASE_GEMINI -> "Google Gemini via Firebase AI Logic (Google Cloud / App Check)"
        AiProviderMode.BACKEND_GEMINI -> "Google Gemini via your configured HTTPS Proxy Server"
        AiProviderMode.BACKEND_OPENAI -> "OpenAI via your configured HTTPS Proxy Server"
    }

    fun destinationHostLabel(mode: AiProviderMode, backendEndpointUrl: String): String = when (mode) {
        AiProviderMode.FIREBASE_GEMINI -> "firebase-ai.googleapis.com"
        AiProviderMode.BACKEND_GEMINI, AiProviderMode.BACKEND_OPENAI ->
            AiModelCatalog.extractHostOrEmpty(backendEndpointUrl).ifBlank { "Not configured" }
    }
}

data class AiArticleRequest(
    val topic: String,
    val primaryKeyword: String,
    val secondaryKeywords: List<String> = emptyList(),
    val language: AiLanguage = AiLanguage.ENGLISH,
    val targetWordCount: Int = 1000,
    val tone: AiTone = AiTone.INFORMATIVE,
    val audience: String = "",
    val writingStyle: AiWritingStyle = AiWritingStyle.BLOG_GUIDE,
    val additionalInstructions: String = "",
    val existingTitle: String = "",
    val existingHtml: String = "",
    val selectedExcerpt: String = "",
    val action: AiGenerationAction = AiGenerationAction.GENERATE_ARTICLE
)

data class AiAssistRequest(
    val action: AiAssistantAction,
    val selectedText: String,
    val surroundingContext: String = "",
    val articleTitle: String = "",
    val focusKeyword: String = ""
)

data class AiGeneratedArticle(
    val title: String,
    val seoTitle: String,
    val metaDescription: String,
    val slug: String,
    val secondaryKeywords: List<String>,
    val htmlContent: String,
    val plainText: String,
    val modelUsed: String,
    val seoReport: SeoReport? = null,
    val requestedWordCount: Int? = null
)

data class AiProviderConfig(
    val mode: AiProviderMode = AiProviderMode.FIREBASE_GEMINI,
    val backendEndpointUrl: String = "",
    val modelId: String = AiModelCatalog.FIREBASE_DEFAULT_MODEL,
    val consentGranted: Boolean = false,
    val consentedDestinationKey: String = ""
) {
    fun hasValidConsentForDestination(): Boolean {
        if (!consentGranted) return false
        if (consentedDestinationKey.isBlank()) {
            // Legacy explicit test configs without destination key remain invalid unless matching
            return false
        }
        return AiDestinationConsent.isConsentValid(
            consentGranted = consentGranted,
            consentedDestinationKey = consentedDestinationKey,
            mode = mode,
            backendEndpointUrl = backendEndpointUrl
        )
    }
}

sealed class AiProviderException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class ConsentRequired(
        message: String = "AI data consent is required for the active AI destination before sending prompts or article text."
    ) : AiProviderException(message)
    class UnconfiguredEndpoint(message: String) : AiProviderException(message)
    class InvalidModel(message: String) : AiProviderException(message)
    class AuthenticationError(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class RateLimited(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class NetworkFailure(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class Timeout(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class InvalidResponse(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class StaleSelection(message: String) : AiProviderException(message)
}

interface AiProvider {
    suspend fun generateStructuredArticle(
        request: AiArticleRequest,
        config: AiProviderConfig,
        onStreamProgress: (String) -> Unit = {}
    ): AiGeneratedArticle

    suspend fun generateText(
        task: String,
        languageCode: String,
        prompt: String,
        systemInstruction: String,
        config: AiProviderConfig,
        onStreamProgress: (String) -> Unit = {}
    ): String

    suspend fun testConnection(config: AiProviderConfig): Result<String>
}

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
    WORDS_3000("3000", 3000),
    CUSTOM("Custom", null)
}

enum class AiGenerationAction(val displayName: String) {
    GENERATE_ARTICLE("Generate Article"),
    REGENERATE_ARTICLE("Regenerate Article"),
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
    val seoReport: SeoReport? = null
)

data class AiProviderConfig(
    val mode: AiProviderMode = AiProviderMode.FIREBASE_GEMINI,
    val backendEndpointUrl: String = "",
    val modelId: String = "gemini-4-hydrogen",
    val consentGranted: Boolean = false
)

sealed class AiProviderException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class ConsentRequired : AiProviderException(
        "AI data consent is required before sending article text or prompts to a cloud AI service."
    )
    class UnconfiguredEndpoint(message: String) : AiProviderException(message)
    class AuthenticationError(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class RateLimited(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class NetworkFailure(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class Timeout(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
    class InvalidResponse(message: String, cause: Throwable? = null) : AiProviderException(message, cause)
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
}

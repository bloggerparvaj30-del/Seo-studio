package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class CheckStatus {
    PASS,
    WARNING,
    ERROR,
    INFO
}

@Serializable
enum class SeoCategory(val displayName: String) {
    SEO_TITLE("SEO Title"),
    META_DESCRIPTION("Meta Description"),
    FOCUS_KEYWORD("Focus Keyword"),
    HEADING_STRUCTURE("Heading Structure"),
    CONTENT_STRUCTURE("Content Structure"),
    KEYWORD_PLACEMENT("Keyword Placement"),
    LINK_OPTIMIZATION("Link Optimization"),
    IMAGE_OPTIMIZATION("Image Optimization"),
    TECHNICAL_SEO("Technical SEO")
}

@Serializable
data class ScoringConfig(
    val seoTitleWeight: Int = 10,
    val metaDescriptionWeight: Int = 10,
    val focusKeywordWeight: Int = 15,
    val headingStructureWeight: Int = 10,
    val contentStructureWeight: Int = 15,
    val keywordPlacementWeight: Int = 10,
    val linkOptimizationWeight: Int = 10,
    val imageOptimizationWeight: Int = 10,
    val technicalSeoWeight: Int = 10,
    val minRecommendedWords: Int = 300,
    val minTitleLength: Int = 35,
    val maxTitleLength: Int = 60,
    val minMetaDescLength: Int = 120,
    val maxMetaDescLength: Int = 160
) {
    val totalWeight: Int
        get() = seoTitleWeight +
            metaDescriptionWeight +
            focusKeywordWeight +
            headingStructureWeight +
            contentStructureWeight +
            keywordPlacementWeight +
            linkOptimizationWeight +
            imageOptimizationWeight +
            technicalSeoWeight

    fun weightFor(category: SeoCategory): Int = when (category) {
        SeoCategory.SEO_TITLE -> seoTitleWeight
        SeoCategory.META_DESCRIPTION -> metaDescriptionWeight
        SeoCategory.FOCUS_KEYWORD -> focusKeywordWeight
        SeoCategory.HEADING_STRUCTURE -> headingStructureWeight
        SeoCategory.CONTENT_STRUCTURE -> contentStructureWeight
        SeoCategory.KEYWORD_PLACEMENT -> keywordPlacementWeight
        SeoCategory.LINK_OPTIMIZATION -> linkOptimizationWeight
        SeoCategory.IMAGE_OPTIMIZATION -> imageOptimizationWeight
        SeoCategory.TECHNICAL_SEO -> technicalSeoWeight
    }
}

@Serializable
data class SeoCheckResult(
    val checkId: String,
    val checkName: String,
    val category: SeoCategory,
    val description: String,
    val status: CheckStatus,
    val earnedPoints: Double,
    val maxPoints: Double,
    val suggestedImprovement: String
)

@Serializable
data class SeoCategoryBreakdown(
    val category: SeoCategory,
    val earnedPoints: Double,
    val maxPoints: Double
)

@Serializable
data class SeoReport(
    val id: String,
    val articleId: String,
    val totalScore: Int,
    val maxScore: Int = 100,
    val checks: List<SeoCheckResult>,
    val categoryBreakdowns: List<SeoCategoryBreakdown>,
    val textMetrics: MultilingualTextMetrics,
    val disclaimer: String = "Deterministic editorial readiness score based on configurable local SEO checks. Not an official Google ranking metric.",
    val analyzedAt: Long = System.currentTimeMillis()
)

@Serializable
data class MultilingualTextMetrics(
    val wordCount: Int = 0,
    val characterCountWithSpaces: Int = 0,
    val characterCountWithoutSpaces: Int = 0,
    val bengaliWordCount: Int = 0,
    val englishWordCount: Int = 0,
    val sentenceCount: Int = 0,
    val paragraphCount: Int = 0,
    val averageSentenceLengthWords: Double = 0.0,
    val averageParagraphLengthWords: Double = 0.0,
    val estimatedReadingTimeMinutes: Int = 0,
    val detectedLanguage: ContentLanguage = ContentLanguage.ENGLISH,
    val readabilityScore: Double = 0.0,
    val readabilityLabel: String = "N/A"
)

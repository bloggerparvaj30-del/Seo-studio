package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class KeywordOccurrence(
    val keyword: String,
    val exactCount: Int,
    val partialCount: Int,
    val densityPercent: Double,
    val inSeoTitle: Boolean,
    val inArticleTitle: Boolean,
    val inMetaDescription: Boolean,
    val inUrlSlug: Boolean,
    val inFirstParagraph: Boolean,
    val inHeadingsCount: Int,
    val distributionBuckets: List<Int>
)

@Serializable
data class KeywordAnalysisReport(
    val focusKeyword: KeywordOccurrence?,
    val secondaryKeywords: List<KeywordOccurrence>,
    val topTerms: List<Pair<String, Int>>,
    val totalWords: Int,
    val notes: List<String>
)

@Serializable
data class ImageInspectionItem(
    val src: String,
    val altText: String,
    val hasAlt: Boolean,
    val filenameQualityNote: String,
    val format: String,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val fileSizeBytes: Long? = null,
    val isLinkValidFormat: Boolean,
    val recommendations: List<String>
)

@Serializable
data class ImageSeoReport(
    val totalImages: Int,
    val missingAltCount: Int,
    val items: List<ImageInspectionItem>
)

@Serializable
data class TechnicalSeoReport(
    val slugCheck: SeoCheckResult,
    val canonicalCheck: SeoCheckResult,
    val robotsCheck: SeoCheckResult,
    val openGraphTags: Map<String, String>,
    val twitterCardTags: Map<String, String>,
    val jsonLdBlocks: List<String>,
    val jsonLdValid: Boolean,
    val jsonLdErrors: List<String>,
    val metaTagsFound: Map<String, String>
)

@Serializable
data class LiveAuditResult(
    val targetUrl: String,
    val finalUrl: String,
    val httpStatusCode: Int,
    val redirectChain: List<String>,
    val responseTimeMs: Long,
    val pageTitle: String,
    val metaDescription: String,
    val canonicalUrl: String,
    val robotsMeta: String,
    val openGraphTags: Map<String, String>,
    val twitterTags: Map<String, String>,
    val jsonLdCount: Int,
    val robotsTxtPresent: Boolean,
    val robotsTxtPreview: String,
    val sitemapPresent: Boolean,
    val sitemapUrlCount: Int,
    val checkedLinksCount: Int,
    val brokenLinks: List<BrokenLinkResult>,
    val errorMessage: String? = null
)

@Serializable
data class BrokenLinkResult(
    val url: String,
    val statusCode: Int,
    val message: String
)

package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ArticleStatus {
    DRAFT,
    READY,
    PUBLISHED,
    PARTIAL_FAILED
}

@Serializable
enum class EditorMode {
    RICH_TEXT,
    HTML_SOURCE
}

@Serializable
enum class ContentLanguage {
    ENGLISH,
    BENGALI,
    MIXED
}

@Serializable
data class Article(
    val id: String,
    val title: String = "",
    val plainTextContent: String = "",
    val htmlContent: String = "",
    val seoTitle: String = "",
    val metaDescription: String = "",
    val focusKeyword: String = "",
    val secondaryKeywords: List<String> = emptyList(),
    val slug: String = "",
    val canonicalUrl: String = "",
    val robotsMeta: String = "index, follow",
    val categories: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val featuredImageUri: String = "",
    val featuredImageAlt: String = "",
    val status: ArticleStatus = ArticleStatus.DRAFT,
    val lastEditorMode: EditorMode = EditorMode.RICH_TEXT,
    val detectedLanguage: ContentLanguage = ContentLanguage.ENGLISH,
    val wordCount: Int = 0,
    val characterCount: Int = 0,
    val lastSeoScore: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class ArticleRevision(
    val id: String,
    val articleId: String,
    val title: String,
    val htmlContent: String,
    val seoScore: Int,
    val summaryNote: String,
    val createdAt: Long
)

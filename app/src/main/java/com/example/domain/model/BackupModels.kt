package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class BackupBundle(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0.0",
    val articles: List<Article> = emptyList(),
    val seoReports: List<SeoReport> = emptyList(),
    val revisions: List<ArticleRevision> = emptyList()
)

@Serializable
data class BackupImportPreview(
    val schemaVersion: Int,
    val exportedAt: Long,
    val totalArticles: Int,
    val conflictingArticleIds: List<String>,
    val newArticleCount: Int,
    val totalReports: Int
)

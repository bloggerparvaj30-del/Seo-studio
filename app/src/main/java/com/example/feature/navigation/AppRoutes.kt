package com.example.feature.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable data object Home : AppRoute
    @Serializable data class Editor(val articleId: String? = null) : AppRoute
    @Serializable data object SeoTools : AppRoute
    @Serializable data object Articles : AppRoute
    @Serializable data object Settings : AppRoute

    @Serializable data class SeoAuditReport(val articleId: String) : AppRoute
    @Serializable data object WebsiteAudit : AppRoute
    @Serializable data class PublishingManager(val articleId: String) : AppRoute
    @Serializable data object BloggerAccounts : AppRoute
    @Serializable data object WordPressAccounts : AppRoute
    @Serializable data class KeywordAnalyzer(val articleId: String? = null) : AppRoute
    @Serializable data class ImageSeo(val articleId: String? = null) : AppRoute
    @Serializable data class TechnicalSeo(val articleId: String? = null) : AppRoute
    @Serializable data class ArticleHistory(val articleId: String) : AppRoute
    @Serializable data object BackupRestore : AppRoute
    @Serializable data class AiWriter(val targetArticleId: String? = null) : AppRoute
}

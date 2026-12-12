package com.example.domain.publishing

import com.example.core.common.UuidUtils
import com.example.core.database.dao.ArticleDao
import com.example.core.database.dao.PublishingDao
import com.example.core.database.entity.PublishingHistoryEntity
import com.example.core.database.entity.SyncQueueEntity
import com.example.domain.model.Article
import com.example.domain.model.ArticleStatus
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishRequest
import com.example.domain.model.PublishResult
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.PublishingDestination
import com.example.domain.model.PublishingStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

data class UnifiedPublishBatchResult(
    val batchId: String,
    val results: List<PublishResult>
) {
    val allSucceeded: Boolean get() = results.isNotEmpty() && results.all { it.status == PublishingStatus.SUCCEEDED }
    val hasPartialSuccess: Boolean
        get() = results.any { it.status == PublishingStatus.SUCCEEDED } &&
            results.any { it.status == PublishingStatus.FAILED }
    val failedDestinations: List<PublishResult> get() = results.filter { it.status == PublishingStatus.FAILED }
}

@Singleton
class UnifiedPublishingManager @Inject constructor(
    private val bloggerAdapter: BloggerAdapter,
    private val wordPressAdapter: WordPressAdapter,
    private val publishingDao: PublishingDao,
    private val articleDao: ArticleDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Publishes one article independently to all selected Blogger and WordPress destinations.
     * Supports partial failures without duplicating succeeded posts, and enforces idempotency keys.
     */
    suspend fun publishToDestinations(
        article: Article,
        destinations: List<PublishingDestination>,
        targetStatus: PublishTargetStatus,
        batchId: String = UuidUtils.newId()
    ): UnifiedPublishBatchResult = coroutineScope {
        if (destinations.isEmpty()) {
            return@coroutineScope UnifiedPublishBatchResult(batchId, emptyList())
        }

        val deferredResults = destinations.map { dest ->
            async {
                publishSingleDestination(
                    article = article,
                    destination = dest,
                    targetStatus = targetStatus,
                    idempotencyKey = "${batchId}_${dest.destinationId}"
                )
            }
        }

        val results = deferredResults.awaitAll()
        updateArticlePostPublishStatus(article.id, results, targetStatus)
        UnifiedPublishBatchResult(batchId = batchId, results = results)
    }

    /**
     * Retries only specific failed destinations while preserving all previously succeeded results.
     */
    suspend fun retryFailedDestinations(
        article: Article,
        failedDestinations: List<PublishingDestination>,
        targetStatus: PublishTargetStatus
    ): UnifiedPublishBatchResult {
        val retryBatchId = UuidUtils.newId()
        return publishToDestinations(
            article = article,
            destinations = failedDestinations,
            targetStatus = targetStatus,
            batchId = retryBatchId
        )
    }

    suspend fun queueForBackgroundSync(
        article: Article,
        destinations: List<PublishingDestination>,
        targetStatus: PublishTargetStatus,
        userApproved: Boolean
    ) {
        if (!userApproved) return
        val now = System.currentTimeMillis()
        for (dest in destinations) {
            val idempotencyKey = "sync_${article.id}_${dest.destinationId}_${now}"
            val task = SyncQueueEntity(
                id = UuidUtils.newId(),
                articleId = article.id,
                destinationId = dest.destinationId,
                platform = dest.platform,
                idempotencyKey = idempotencyKey,
                targetStatus = targetStatus,
                selectedCategoryIdsJson = json.encodeToString(dest.selectedCategoryIds),
                selectedTagNamesJson = json.encodeToString(dest.selectedTagNames),
                existingRemotePostId = dest.existingRemotePostId,
                status = PublishingStatus.RETRY_QUEUED,
                retryCount = 0,
                userApprovedForSync = true,
                lastError = null,
                createdAt = now,
                updatedAt = now
            )
            publishingDao.upsertSyncTask(task)
        }
    }

    internal suspend fun publishSingleDestination(
        article: Article,
        destination: PublishingDestination,
        targetStatus: PublishTargetStatus,
        idempotencyKey: String
    ): PublishResult {
        // 1. Idempotency guard: if this exact key already succeeded, return cached result without creating duplicate
        val existingByKey = publishingDao.findByIdempotencyKey(idempotencyKey)
        if (existingByKey != null && existingByKey.status == PublishingStatus.SUCCEEDED) {
            return PublishResult(
                destinationId = destination.destinationId,
                platform = destination.platform,
                blogName = destination.blogName,
                status = PublishingStatus.SUCCEEDED,
                remotePostId = existingByKey.remotePostId,
                remotePostUrl = existingByKey.remotePostUrl,
                timestamp = existingByKey.attemptedAt
            )
        }

        // 2. Duplicate protection: reuse prior remotePostId if this article was already published to this destination
        val previousSuccess = publishingDao.findLatestSuccessForDestination(
            articleId = article.id,
            destinationId = destination.destinationId
        )
        val resolvedRemoteId = destination.existingRemotePostId ?: previousSuccess?.remotePostId

        val request = PublishRequest(
            idempotencyKey = idempotencyKey,
            articleId = article.id,
            title = article.title,
            htmlContent = article.htmlContent,
            seoTitle = article.seoTitle,
            metaDescription = article.metaDescription,
            slug = article.slug,
            canonicalUrl = article.canonicalUrl,
            featuredImageUri = article.featuredImageUri,
            featuredImageAlt = article.featuredImageAlt,
            targetStatus = targetStatus,
            destination = destination.copy(existingRemotePostId = resolvedRemoteId),
            existingRemotePostId = resolvedRemoteId
        )

        val provider: PublishingProvider = when (destination.platform) {
            PlatformType.BLOGGER -> bloggerAdapter
            PlatformType.WORDPRESS -> wordPressAdapter
        }

        val result = provider.publish(request)

        publishingDao.upsertHistory(
            PublishingHistoryEntity(
                id = UuidUtils.newId(),
                articleId = article.id,
                articleTitle = article.title.ifBlank { article.seoTitle },
                destinationId = destination.destinationId,
                destinationName = destination.blogName,
                platform = destination.platform,
                idempotencyKey = idempotencyKey,
                remotePostId = result.remotePostId,
                remotePostUrl = result.remotePostUrl,
                targetStatus = targetStatus,
                status = result.status,
                errorType = result.errorType,
                errorMessage = result.errorMessage,
                attemptedAt = result.timestamp
            )
        )

        return result
    }

    private suspend fun updateArticlePostPublishStatus(
        articleId: String,
        results: List<PublishResult>,
        targetStatus: PublishTargetStatus
    ) {
        val current = articleDao.getArticleById(articleId) ?: return
        val anySuccess = results.any { it.status == PublishingStatus.SUCCEEDED }
        val anyFailed = results.any { it.status == PublishingStatus.FAILED }
        val nextStatus = when {
            anySuccess && anyFailed -> ArticleStatus.PARTIAL_FAILED
            anySuccess && targetStatus == PublishTargetStatus.PUBLISHED -> ArticleStatus.PUBLISHED
            anySuccess && targetStatus == PublishTargetStatus.DRAFT -> current.status
            else -> current.status
        }
        articleDao.upsertArticle(current.copy(status = nextStatus, updatedAt = System.currentTimeMillis()))
    }
}

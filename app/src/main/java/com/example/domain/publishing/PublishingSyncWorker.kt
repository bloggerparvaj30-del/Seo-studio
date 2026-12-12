package com.example.domain.publishing

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.database.dao.AccountDao
import com.example.core.database.dao.ArticleDao
import com.example.core.database.dao.PublishingDao
import com.example.data.repository.ArticleMapper
import com.example.domain.model.PublishingDestination
import com.example.domain.model.PublishingStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.json.Json

@HiltWorker
class PublishingSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val publishingDao: PublishingDao,
    private val articleDao: ArticleDao,
    private val accountDao: AccountDao,
    private val unifiedPublishingManager: UnifiedPublishingManager
) : CoroutineWorker(appContext, workerParams) {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun doWork(): Result {
        val tasks = publishingDao.getEligibleSyncTasks(
            listOf(PublishingStatus.PENDING, PublishingStatus.RETRY_QUEUED)
        )
        if (tasks.isEmpty()) return Result.success()

        var anyRetryableFailure = false
        for (task in tasks) {
            if (!task.userApprovedForSync) continue
            val articleEntity = articleDao.getArticleById(task.articleId) ?: continue
            val destEntity = accountDao.getDestinationById(task.destinationId) ?: continue
            val article = ArticleMapper.toDomain(articleEntity)
            val categoryIds = runCatching {
                json.decodeFromString<List<String>>(task.selectedCategoryIdsJson)
            }.getOrDefault(emptyList())
            val tagNames = runCatching {
                json.decodeFromString<List<String>>(task.selectedTagNamesJson)
            }.getOrDefault(emptyList())

            val destination = PublishingDestination(
                destinationId = destEntity.id,
                accountId = destEntity.accountId,
                platform = destEntity.platform,
                remoteBlogId = destEntity.remoteBlogId,
                blogName = destEntity.blogName,
                blogUrl = destEntity.blogUrl,
                selectedCategoryIds = categoryIds,
                selectedTagNames = tagNames,
                existingRemotePostId = task.existingRemotePostId
            )

            val result = unifiedPublishingManager.publishSingleDestination(
                article = article,
                destination = destination,
                targetStatus = task.targetStatus,
                idempotencyKey = task.idempotencyKey
            )

            if (result.status == PublishingStatus.SUCCEEDED) {
                publishingDao.deleteSyncTask(task.id)
            } else {
                val nextRetries = task.retryCount + 1
                val terminal = nextRetries >= 3
                if (!terminal) anyRetryableFailure = true
                publishingDao.upsertSyncTask(
                    task.copy(
                        status = if (terminal) PublishingStatus.FAILED else PublishingStatus.RETRY_QUEUED,
                        retryCount = nextRetries,
                        lastError = result.errorMessage,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
        return if (anyRetryableFailure) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "seo_studio_publishing_sync"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<PublishingSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                req
            )
        }
    }
}

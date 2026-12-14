package com.example.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.core.database.entity.AiGenerationHistoryEntity
import com.example.core.database.entity.ArticleEntity
import com.example.core.database.entity.ArticleRevisionEntity
import com.example.core.database.entity.BlogAccountEntity
import com.example.core.database.entity.BlogDestinationEntity
import com.example.core.database.entity.CategoryEntity
import com.example.core.database.entity.KeywordEntity
import com.example.core.database.entity.MediaEntity
import com.example.core.database.entity.PublishingHistoryEntity
import com.example.core.database.entity.SeoCheckResultEntity
import com.example.core.database.entity.SeoReportEntity
import com.example.core.database.entity.SyncQueueEntity
import com.example.core.database.entity.TagEntity
import com.example.core.database.entity.UserSettingsEntity
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishingStatus
import kotlinx.coroutines.flow.Flow

data class SeoReportWithChecks(
    @Embedded val report: SeoReportEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "reportId"
    )
    val checks: List<SeoCheckResultEntity>
)

@Dao
interface ArticleDao {
    @Query("SELECT * FROM articles ORDER BY updatedAt DESC")
    fun observeAllArticles(): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecentArticles(limit: Int): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE id = :id LIMIT 1")
    fun observeArticleById(id: String): Flow<ArticleEntity?>

    @Query("SELECT * FROM articles WHERE id = :id LIMIT 1")
    suspend fun getArticleById(id: String): ArticleEntity?

    @Query("SELECT * FROM articles ORDER BY updatedAt DESC")
    suspend fun getAllArticlesOnce(): List<ArticleEntity>

    @Upsert
    suspend fun upsertArticle(article: ArticleEntity)

    @Upsert
    suspend fun upsertArticles(articles: List<ArticleEntity>)

    @Query("DELETE FROM articles WHERE id = :id")
    suspend fun deleteArticleById(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRevision(revision: ArticleRevisionEntity)

    @Query("SELECT * FROM article_revisions WHERE articleId = :articleId ORDER BY createdAt DESC")
    fun observeRevisionsForArticle(articleId: String): Flow<List<ArticleRevisionEntity>>

    @Query("SELECT * FROM article_revisions ORDER BY createdAt DESC")
    suspend fun getAllRevisionsOnce(): List<ArticleRevisionEntity>
}

@Dao
interface SeoReportDao {
    @Upsert
    suspend fun insertReport(report: SeoReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChecks(checks: List<SeoCheckResultEntity>)

    @Transaction
    suspend fun saveFullReport(report: SeoReportEntity, checks: List<SeoCheckResultEntity>) {
        insertReport(report)
        insertChecks(checks)
    }

    @Transaction
    @Query("SELECT * FROM seo_reports WHERE articleId = :articleId ORDER BY analyzedAt DESC LIMIT 1")
    fun observeLatestReportForArticle(articleId: String): Flow<SeoReportWithChecks?>

    @Transaction
    @Query("SELECT * FROM seo_reports ORDER BY analyzedAt DESC")
    suspend fun getAllReportsWithChecksOnce(): List<SeoReportWithChecks>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKeywords(keywords: List<KeywordEntity>)

    @Query("DELETE FROM keywords WHERE articleId = :articleId")
    suspend fun deleteKeywordsForArticle(articleId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMedia(media: List<MediaEntity>)

    @Query("SELECT * FROM media WHERE articleId = :articleId ORDER BY createdAt DESC")
    fun observeMediaForArticle(articleId: String): Flow<List<MediaEntity>>
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM blog_accounts ORDER BY lastVerifiedAt DESC")
    fun observeAllAccounts(): Flow<List<BlogAccountEntity>>

    @Query("SELECT * FROM blog_accounts WHERE platform = :platform ORDER BY lastVerifiedAt DESC")
    fun observeAccountsByPlatform(platform: PlatformType): Flow<List<BlogAccountEntity>>

    @Query("SELECT * FROM blog_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: String): BlogAccountEntity?

    @Upsert
    suspend fun upsertAccount(account: BlogAccountEntity)

    @Query("DELETE FROM blog_accounts WHERE id = :id")
    suspend fun deleteAccountById(id: String)

    @Query("SELECT * FROM blog_destinations ORDER BY blogName ASC")
    fun observeAllDestinations(): Flow<List<BlogDestinationEntity>>

    @Query("SELECT * FROM blog_destinations WHERE accountId = :accountId")
    suspend fun getDestinationsForAccount(accountId: String): List<BlogDestinationEntity>

    @Query("SELECT * FROM blog_destinations WHERE id = :id LIMIT 1")
    suspend fun getDestinationById(id: String): BlogDestinationEntity?

    @Upsert
    suspend fun upsertDestinations(destinations: List<BlogDestinationEntity>)

    @Query("SELECT * FROM categories WHERE destinationId = :destinationId ORDER BY name ASC")
    fun observeCategories(destinationId: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM tags WHERE destinationId = :destinationId ORDER BY name ASC")
    fun observeTags(destinationId: String): Flow<List<TagEntity>>

    @Transaction
    suspend fun replaceTaxonomy(
        destinationId: String,
        categories: List<CategoryEntity>,
        tags: List<TagEntity>
    ) {
        deleteCategoriesForDestination(destinationId)
        deleteTagsForDestination(destinationId)
        insertCategories(categories)
        insertTags(tags)
    }

    @Query("DELETE FROM categories WHERE destinationId = :destinationId")
    suspend fun deleteCategoriesForDestination(destinationId: String)

    @Query("DELETE FROM tags WHERE destinationId = :destinationId")
    suspend fun deleteTagsForDestination(destinationId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTags(tags: List<TagEntity>)
}

@Dao
interface PublishingDao {
    @Query("SELECT * FROM publishing_history ORDER BY attemptedAt DESC")
    fun observeAllHistory(): Flow<List<PublishingHistoryEntity>>

    @Query("SELECT * FROM publishing_history ORDER BY attemptedAt DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int): Flow<List<PublishingHistoryEntity>>

    @Query("SELECT * FROM publishing_history WHERE articleId = :articleId ORDER BY attemptedAt DESC")
    fun observeHistoryForArticle(articleId: String): Flow<List<PublishingHistoryEntity>>

    @Query("SELECT * FROM publishing_history WHERE articleId = :articleId AND destinationId = :destinationId AND status = 'SUCCEEDED' ORDER BY attemptedAt DESC LIMIT 1")
    suspend fun findLatestSuccessForDestination(
        articleId: String,
        destinationId: String
    ): PublishingHistoryEntity?

    @Query("SELECT * FROM publishing_history WHERE idempotencyKey = :key LIMIT 1")
    suspend fun findByIdempotencyKey(key: String): PublishingHistoryEntity?

    @Upsert
    suspend fun upsertHistory(entry: PublishingHistoryEntity)

    @Query("SELECT * FROM sync_queue ORDER BY createdAt ASC")
    fun observeSyncQueue(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE status IN (:statuses) AND userApprovedForSync = 1 ORDER BY createdAt ASC")
    suspend fun getEligibleSyncTasks(statuses: List<PublishingStatus>): List<SyncQueueEntity>

    @Upsert
    suspend fun upsertSyncTask(task: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteSyncTask(id: String)
}

@Dao
interface UserSettingsDao {
    @Query("SELECT * FROM user_settings WHERE id = 'default' LIMIT 1")
    fun observeSettings(): Flow<UserSettingsEntity?>

    @Upsert
    suspend fun upsertSettings(settings: UserSettingsEntity)
}

@Dao
interface AiHistoryDao {
    @Query("SELECT * FROM ai_generation_history ORDER BY createdAt DESC LIMIT 50")
    fun observeHistory(): Flow<List<AiGenerationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: AiGenerationHistoryEntity)

    @Query("DELETE FROM ai_generation_history WHERE id = :id")
    suspend fun deleteHistoryById(id: String)

    @Query("DELETE FROM ai_generation_history")
    suspend fun clearHistory()
}

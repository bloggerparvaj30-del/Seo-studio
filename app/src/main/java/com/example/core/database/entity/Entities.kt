package com.example.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.ArticleStatus
import com.example.domain.model.CheckStatus
import com.example.domain.model.ContentLanguage
import com.example.domain.model.EditorMode
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishErrorType
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.PublishingStatus
import com.example.domain.model.SeoCategory

@Entity(
    tableName = "articles",
    indices = [
        Index(value = ["status"]),
        Index(value = ["updatedAt"])
    ]
)
data class ArticleEntity(
    @PrimaryKey val id: String,
    val title: String,
    val plainTextContent: String,
    val htmlContent: String,
    val seoTitle: String,
    val metaDescription: String,
    val focusKeyword: String,
    val secondaryKeywordsJson: String,
    val slug: String,
    val canonicalUrl: String,
    val robotsMeta: String,
    val categoriesJson: String,
    val tagsJson: String,
    val featuredImageUri: String,
    val featuredImageAlt: String,
    val status: ArticleStatus,
    val lastEditorMode: EditorMode,
    val detectedLanguage: ContentLanguage,
    val wordCount: Int,
    val characterCount: Int,
    val lastSeoScore: Int,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "article_revisions",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["articleId", "createdAt"])]
)
data class ArticleRevisionEntity(
    @PrimaryKey val id: String,
    val articleId: String,
    val title: String,
    val htmlContent: String,
    val seoScore: Int,
    val summaryNote: String,
    val createdAt: Long
)

@Entity(
    tableName = "seo_reports",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["articleId", "analyzedAt"])]
)
data class SeoReportEntity(
    @PrimaryKey val id: String,
    val articleId: String,
    val totalScore: Int,
    val maxScore: Int,
    val categoryBreakdownsJson: String,
    val textMetricsJson: String,
    val analyzedAt: Long
)

@Entity(
    tableName = "seo_check_results",
    foreignKeys = [
        ForeignKey(
            entity = SeoReportEntity::class,
            parentColumns = ["id"],
            childColumns = ["reportId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["reportId"])]
)
data class SeoCheckResultEntity(
    @PrimaryKey val id: String,
    val reportId: String,
    val checkId: String,
    val checkName: String,
    val category: SeoCategory,
    val description: String,
    val status: CheckStatus,
    val earnedPoints: Double,
    val maxPoints: Double,
    val suggestedImprovement: String
)

@Entity(
    tableName = "keywords",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["articleId"])]
)
data class KeywordEntity(
    @PrimaryKey val id: String,
    val articleId: String,
    val keyword: String,
    val isPrimary: Boolean,
    val exactCount: Int,
    val densityPercent: Double,
    val createdAt: Long
)

@Entity(
    tableName = "media",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["articleId"])]
)
data class MediaEntity(
    @PrimaryKey val id: String,
    val articleId: String?,
    val uriOrUrl: String,
    val altText: String,
    val format: String,
    val widthPx: Int?,
    val heightPx: Int?,
    val fileSizeBytes: Long?,
    val createdAt: Long
)

@Entity(
    tableName = "blog_accounts",
    indices = [Index(value = ["platform"])]
)
data class BlogAccountEntity(
    @PrimaryKey val id: String,
    val platform: PlatformType,
    val displayName: String,
    val emailOrUsername: String,
    val baseUrl: String,
    val isConnected: Boolean,
    val seoEndpointPath: String,
    val lastVerifiedAt: Long
)

@Entity(
    tableName = "blog_destinations",
    foreignKeys = [
        ForeignKey(
            entity = BlogAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["platform", "remoteBlogId"])
    ]
)
data class BlogDestinationEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val platform: PlatformType,
    val remoteBlogId: String,
    val blogName: String,
    val blogUrl: String,
    val isDefault: Boolean
)

@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(
            entity = BlogDestinationEntity::class,
            parentColumns = ["id"],
            childColumns = ["destinationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["destinationId"])]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val destinationId: String,
    val remoteId: String,
    val name: String,
    val slug: String
)

@Entity(
    tableName = "tags",
    foreignKeys = [
        ForeignKey(
            entity = BlogDestinationEntity::class,
            parentColumns = ["id"],
            childColumns = ["destinationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["destinationId"])]
)
data class TagEntity(
    @PrimaryKey val id: String,
    val destinationId: String,
    val remoteId: String,
    val name: String,
    val slug: String
)

@Entity(
    tableName = "publishing_history",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["articleId"]),
        Index(value = ["destinationId"]),
        Index(value = ["idempotencyKey"], unique = true)
    ]
)
data class PublishingHistoryEntity(
    @PrimaryKey val id: String,
    val articleId: String,
    val articleTitle: String,
    val destinationId: String,
    val destinationName: String,
    val platform: PlatformType,
    val idempotencyKey: String,
    val remotePostId: String?,
    val remotePostUrl: String?,
    val targetStatus: PublishTargetStatus,
    val status: PublishingStatus,
    val errorType: PublishErrorType,
    val errorMessage: String?,
    val attemptedAt: Long
)

@Entity(
    tableName = "sync_queue",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["articleId"]),
        Index(value = ["status"]),
        Index(value = ["idempotencyKey"], unique = true)
    ]
)
data class SyncQueueEntity(
    @PrimaryKey val id: String,
    val articleId: String,
    val destinationId: String,
    val platform: PlatformType,
    val idempotencyKey: String,
    val targetStatus: PublishTargetStatus,
    val selectedCategoryIdsJson: String,
    val selectedTagNamesJson: String,
    val existingRemotePostId: String?,
    val status: PublishingStatus,
    val retryCount: Int,
    val userApprovedForSync: Boolean,
    val lastError: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "user_settings")
data class UserSettingsEntity(
    @PrimaryKey val id: String = "default",
    val themeMode: String = "SYSTEM",
    val languageCode: String = "en",
    val defaultEditorMode: String = "RICH_TEXT",
    val defaultPublishStatus: String = "DRAFT",
    val autoSaveIntervalSec: Int = 5,
    val scoringConfigJson: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_generation_history",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["articleId"])
    ]
)
data class AiGenerationHistoryEntity(
    @PrimaryKey val id: String,
    val articleId: String?,
    val topic: String,
    val focusKeyword: String,
    val secondaryKeywordsJson: String,
    val language: String,
    val targetWordCount: Int,
    val tone: String,
    val audience: String,
    val writingStyle: String,
    val providerMode: String,
    val modelId: String,
    val generatedTitle: String,
    val generatedSeoTitle: String,
    val generatedMetaDescription: String,
    val generatedSlug: String,
    val generatedHtml: String,
    val promptSummary: String,
    val seoScore: Int,
    val wordCount: Int,
    val createdAt: Long
)

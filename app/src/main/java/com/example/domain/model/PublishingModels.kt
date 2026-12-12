package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class PlatformType {
    BLOGGER,
    WORDPRESS
}

@Serializable
enum class PublishTargetStatus {
    DRAFT,
    PUBLISHED
}

@Serializable
enum class PublishingStatus {
    PENDING,
    IN_PROGRESS,
    SUCCEEDED,
    FAILED,
    RETRY_QUEUED
}

@Serializable
enum class PublishErrorType {
    NONE,
    AUTHENTICATION_ERROR,
    PERMISSION_ERROR,
    NETWORK_ERROR,
    RATE_LIMIT_ERROR,
    INVALID_CONTENT,
    SERVER_ERROR,
    UNKNOWN_ERROR
}

@Serializable
data class BlogAccount(
    val id: String,
    val platform: PlatformType,
    val displayName: String,
    val emailOrUsername: String,
    val baseUrl: String = "",
    val isConnected: Boolean = true,
    val seoEndpointPath: String = "",
    val lastVerifiedAt: Long = System.currentTimeMillis()
)

@Serializable
data class BlogDestination(
    val id: String,
    val accountId: String,
    val platform: PlatformType,
    val remoteBlogId: String,
    val blogName: String,
    val blogUrl: String,
    val isDefault: Boolean = false
)

@Serializable
data class RemoteCategory(
    val id: String,
    val destinationId: String,
    val remoteId: String,
    val name: String,
    val slug: String = ""
)

@Serializable
data class RemoteTag(
    val id: String,
    val destinationId: String,
    val remoteId: String,
    val name: String,
    val slug: String = ""
)

@Serializable
data class PublishingDestination(
    val destinationId: String,
    val accountId: String,
    val platform: PlatformType,
    val remoteBlogId: String,
    val blogName: String,
    val blogUrl: String,
    val selectedCategoryIds: List<String> = emptyList(),
    val selectedTagNames: List<String> = emptyList(),
    val existingRemotePostId: String? = null
)

@Serializable
data class PublishRequest(
    val idempotencyKey: String,
    val articleId: String,
    val title: String,
    val htmlContent: String,
    val seoTitle: String,
    val metaDescription: String,
    val slug: String,
    val canonicalUrl: String,
    val featuredImageUri: String,
    val featuredImageAlt: String,
    val targetStatus: PublishTargetStatus,
    val destination: PublishingDestination,
    val existingRemotePostId: String? = null
)

@Serializable
data class PublishResult(
    val destinationId: String,
    val platform: PlatformType,
    val blogName: String,
    val status: PublishingStatus,
    val remotePostId: String? = null,
    val remotePostUrl: String? = null,
    val errorType: PublishErrorType = PublishErrorType.NONE,
    val errorMessage: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class PublishingHistoryItem(
    val id: String,
    val articleId: String,
    val articleTitle: String,
    val destinationId: String,
    val destinationName: String,
    val platform: PlatformType,
    val idempotencyKey: String,
    val remotePostId: String? = null,
    val remotePostUrl: String? = null,
    val targetStatus: PublishTargetStatus,
    val status: PublishingStatus,
    val errorType: PublishErrorType = PublishErrorType.NONE,
    val errorMessage: String? = null,
    val attemptedAt: Long = System.currentTimeMillis()
)

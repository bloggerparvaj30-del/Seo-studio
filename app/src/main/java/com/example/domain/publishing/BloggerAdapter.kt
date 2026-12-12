package com.example.domain.publishing

import com.example.data.remote.blogger.BloggerApiService
import com.example.data.remote.blogger.BloggerAuthManager
import com.example.data.remote.blogger.BloggerPostRequestDto
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishErrorType
import com.example.domain.model.PublishRequest
import com.example.domain.model.PublishResult
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.PublishingStatus
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BloggerAdapter @Inject constructor(
    private val bloggerApiService: BloggerApiService,
    private val bloggerAuthManager: BloggerAuthManager
) : PublishingProvider {

    override val platform: PlatformType = PlatformType.BLOGGER

    override suspend fun publish(request: PublishRequest): PublishResult {
        val dest = request.destination
        val accessToken = bloggerAuthManager.getValidAccessToken(dest.accountId)
            ?: return PublishResult(
                destinationId = dest.destinationId,
                platform = PlatformType.BLOGGER,
                blogName = dest.blogName,
                status = PublishingStatus.FAILED,
                errorType = PublishErrorType.AUTHENTICATION_ERROR,
                errorMessage = "Google OAuth token missing or revoked. Reconnect Blogger account."
            )

        if (request.title.isBlank()) {
            return PublishResult(
                destinationId = dest.destinationId,
                platform = PlatformType.BLOGGER,
                blogName = dest.blogName,
                status = PublishingStatus.FAILED,
                errorType = PublishErrorType.INVALID_CONTENT,
                errorMessage = "Article title cannot be empty for Blogger."
            )
        }

        val bearer = "Bearer $accessToken"
        val preparedHtml = buildBloggerHtml(request)
        val labels = dest.selectedTagNames
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .ifEmpty { null }

        val payload = BloggerPostRequestDto(
            title = request.seoTitle.ifBlank { request.title },
            content = preparedHtml,
            labels = labels
        )

        return try {
            val isDraft = request.targetStatus == PublishTargetStatus.DRAFT
            val existingId = request.existingRemotePostId ?: dest.existingRemotePostId
            val response = if (!existingId.isNullOrBlank()) {
                val updated = bloggerApiService.updatePost(
                    bearerAuth = bearer,
                    blogId = dest.remoteBlogId,
                    postId = existingId,
                    body = payload
                )
                if (updated.isSuccessful && !isDraft) {
                    bloggerApiService.publishDraftPost(bearer, dest.remoteBlogId, existingId)
                } else {
                    updated
                }
            } else {
                bloggerApiService.createPost(
                    bearerAuth = bearer,
                    blogId = dest.remoteBlogId,
                    isDraft = isDraft,
                    body = payload
                )
            }

            if (response.isSuccessful && response.body() != null) {
                val post = response.body()!!
                PublishResult(
                    destinationId = dest.destinationId,
                    platform = PlatformType.BLOGGER,
                    blogName = dest.blogName,
                    status = PublishingStatus.SUCCEEDED,
                    remotePostId = post.id,
                    remotePostUrl = post.url
                )
            } else {
                val errBody = response.errorBody()?.string()?.take(240).orEmpty()
                PublishResult(
                    destinationId = dest.destinationId,
                    platform = PlatformType.BLOGGER,
                    blogName = dest.blogName,
                    status = PublishingStatus.FAILED,
                    errorType = PublishErrorClassifier.classifyHttpCode(response.code()),
                    errorMessage = "Blogger API HTTP ${response.code()}: ${errBody.ifBlank { response.message() }}"
                )
            }
        } catch (t: Throwable) {
            PublishResult(
                destinationId = dest.destinationId,
                platform = PlatformType.BLOGGER,
                blogName = dest.blogName,
                status = PublishingStatus.FAILED,
                errorType = PublishErrorClassifier.classifyThrowable(t),
                errorMessage = t.message ?: "Blogger request failed"
            )
        }
    }

    /**
     * Blogger API v3 does not expose a standalone featured image field.
     * Embeds an accessible <figure> header image only when an HTTPS URL is provided and not already present.
     */
    internal fun buildBloggerHtml(request: PublishRequest): String {
        val imgUri = request.featuredImageUri.trim()
        val hasHttpsFeatured = imgUri.startsWith("https://", ignoreCase = true)
        val alreadyContainsImg = hasHttpsFeatured && request.htmlContent.contains(imgUri)
        return if (hasHttpsFeatured && !alreadyContainsImg) {
            val escapedAlt = request.featuredImageAlt.replace("\"", "&quot;")
            """<figure><img src="$imgUri" alt="$escapedAlt" /></figure>${"\n"}${request.htmlContent}"""
        } else {
            request.htmlContent
        }
    }
}

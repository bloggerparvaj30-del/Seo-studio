package com.example.domain.publishing

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.core.database.dao.AccountDao
import com.example.core.security.CredentialVault
import com.example.data.remote.wordpress.WordPressApiService
import com.example.data.remote.wordpress.WpMediaMetaUpdateDto
import com.example.data.remote.wordpress.WpPostCreateRequestDto
import com.example.data.remote.wordpress.WpSeoMetaRequestDto
import com.example.data.remote.wordpress.WpTagCreateRequestDto
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishErrorType
import com.example.domain.model.PublishRequest
import com.example.domain.model.PublishResult
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.PublishingStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WordPressAdapter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val wordPressApiService: WordPressApiService,
    private val credentialVault: CredentialVault,
    private val accountDao: AccountDao
) : PublishingProvider {

    override val platform: PlatformType = PlatformType.WORDPRESS

    override suspend fun publish(request: PublishRequest): PublishResult {
        val dest = request.destination
        val account = accountDao.getAccountById(dest.accountId)
            ?: return PublishResult(
                destinationId = dest.destinationId,
                platform = PlatformType.WORDPRESS,
                blogName = dest.blogName,
                status = PublishingStatus.FAILED,
                errorType = PublishErrorType.AUTHENTICATION_ERROR,
                errorMessage = "WordPress account configuration not found."
            )

        val cred = credentialVault.getWordPressCredential(dest.accountId)
            ?: return PublishResult(
                destinationId = dest.destinationId,
                platform = PlatformType.WORDPRESS,
                blogName = dest.blogName,
                status = PublishingStatus.FAILED,
                errorType = PublishErrorType.AUTHENTICATION_ERROR,
                errorMessage = "WordPress Application Password missing. Re-enter credentials in WordPress Sites."
            )

        if (request.title.isBlank()) {
            return PublishResult(
                destinationId = dest.destinationId,
                platform = PlatformType.WORDPRESS,
                blogName = dest.blogName,
                status = PublishingStatus.FAILED,
                errorType = PublishErrorType.INVALID_CONTENT,
                errorMessage = "Article title cannot be empty for WordPress."
            )
        }

        val baseSiteUrl = normalizeSiteBase(dest.blogUrl.ifBlank { account.baseUrl })
        val basicAuth = buildBasicAuth(cred.username, cred.applicationPassword)

        return try {
            // 1. Upload featured media if a local content:// URI is chosen
            val featuredMediaId = uploadFeaturedImageIfLocal(
                baseSiteUrl = baseSiteUrl,
                basicAuth = basicAuth,
                imageUri = request.featuredImageUri,
                altText = request.featuredImageAlt
            )

            // 2. Resolve category IDs
            val categoryIds = dest.selectedCategoryIds.mapNotNull { it.toLongOrNull() }.ifEmpty { null }

            // 3. Resolve or create tag IDs by name
            val tagIds = resolveTagIds(baseSiteUrl, basicAuth, dest.selectedTagNames)

            val wpStatus = when (request.targetStatus) {
                PublishTargetStatus.DRAFT -> "draft"
                PublishTargetStatus.PUBLISHED -> "publish"
            }

            val payload = WpPostCreateRequestDto(
                title = request.title,
                content = request.htmlContent,
                status = wpStatus,
                slug = request.slug.ifBlank { null },
                excerpt = request.metaDescription.ifBlank { null },
                categories = categoryIds,
                tags = tagIds.ifEmpty { null },
                featuredMedia = featuredMediaId
            )

            val existingId = request.existingRemotePostId ?: dest.existingRemotePostId
            val postUrl = if (!existingId.isNullOrBlank()) {
                "$baseSiteUrl/wp-json/wp/v2/posts/$existingId"
            } else {
                "$baseSiteUrl/wp-json/wp/v2/posts"
            }

            val response = wordPressApiService.createOrUpdatePost(
                url = postUrl,
                basicAuth = basicAuth,
                body = payload
            )

            if (response.isSuccessful && response.body() != null) {
                val created = response.body()!!
                // Optional SEO plugin custom REST endpoint if explicitly configured by user
                if (account.seoEndpointPath.isNotBlank()) {
                    val customSeoUrl = buildCustomEndpointUrl(baseSiteUrl, account.seoEndpointPath)
                    runCatching {
                        wordPressApiService.pushOptionalSeoMeta(
                            url = customSeoUrl,
                            basicAuth = basicAuth,
                            body = WpSeoMetaRequestDto(
                                postId = created.id,
                                seoTitle = request.seoTitle,
                                metaDescription = request.metaDescription,
                                canonicalUrl = request.canonicalUrl,
                                focusKeyword = ""
                            )
                        )
                    }
                }
                PublishResult(
                    destinationId = dest.destinationId,
                    platform = PlatformType.WORDPRESS,
                    blogName = dest.blogName,
                    status = PublishingStatus.SUCCEEDED,
                    remotePostId = created.id.toString(),
                    remotePostUrl = created.link
                )
            } else {
                val errBody = response.errorBody()?.string()?.take(240).orEmpty()
                PublishResult(
                    destinationId = dest.destinationId,
                    platform = PlatformType.WORDPRESS,
                    blogName = dest.blogName,
                    status = PublishingStatus.FAILED,
                    errorType = PublishErrorClassifier.classifyHttpCode(response.code()),
                    errorMessage = "WordPress HTTP ${response.code()}: ${errBody.ifBlank { response.message() }}"
                )
            }
        } catch (t: Throwable) {
            PublishResult(
                destinationId = dest.destinationId,
                platform = PlatformType.WORDPRESS,
                blogName = dest.blogName,
                status = PublishingStatus.FAILED,
                errorType = PublishErrorClassifier.classifyThrowable(t),
                errorMessage = t.message ?: "WordPress request failed"
            )
        }
    }

    private suspend fun uploadFeaturedImageIfLocal(
        baseSiteUrl: String,
        basicAuth: String,
        imageUri: String,
        altText: String
    ): Long? {
        if (!imageUri.startsWith("content://") && !imageUri.startsWith("file://")) return null
        val uri = runCatching { Uri.parse(imageUri) }.getOrNull() ?: return null
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            else -> "jpg"
        }
        val body = bytes.toRequestBody(mime.toMediaTypeOrNull())
        val resp = wordPressApiService.uploadMedia(
            url = "$baseSiteUrl/wp-json/wp/v2/media",
            basicAuth = basicAuth,
            contentDisposition = """attachment; filename="featured-$ext.$ext"""",
            body = body
        )
        if (!resp.isSuccessful || resp.body() == null) return null
        val mediaId = resp.body()!!.id
        if (altText.isNotBlank()) {
            runCatching {
                wordPressApiService.updateMediaAlt(
                    url = "$baseSiteUrl/wp-json/wp/v2/media/$mediaId",
                    basicAuth = basicAuth,
                    body = WpMediaMetaUpdateDto(altText = altText)
                )
            }
        }
        return mediaId
    }

    private suspend fun resolveTagIds(
        baseSiteUrl: String,
        basicAuth: String,
        tagNames: List<String>
    ): List<Long> {
        val cleanNames = tagNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanNames.isEmpty()) return emptyList()
        val existingResp = runCatching {
            wordPressApiService.getTags("$baseSiteUrl/wp-json/wp/v2/tags?per_page=100", basicAuth)
        }.getOrNull()
        val existingMap = existingResp?.body().orEmpty()
            .associateBy({ it.name.lowercase() }, { it.id })
            .toMutableMap()

        val resultIds = mutableListOf<Long>()
        for (name in cleanNames) {
            val knownId = existingMap[name.lowercase()]
            if (knownId != null) {
                resultIds.add(knownId)
            } else {
                val created = runCatching {
                    wordPressApiService.createTag(
                        url = "$baseSiteUrl/wp-json/wp/v2/tags",
                        basicAuth = basicAuth,
                        body = WpTagCreateRequestDto(name = name)
                    )
                }.getOrNull()
                if (created?.isSuccessful == true && created.body() != null) {
                    resultIds.add(created.body()!!.id)
                }
            }
        }
        return resultIds
    }

    companion object {
        fun buildBasicAuth(username: String, appPassword: String): String {
            val raw = "$username:$appPassword"
            val encoded = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            return "Basic $encoded"
        }

        fun normalizeSiteBase(url: String): String {
            val trimmed = url.trim().trimEnd('/')
            return if (trimmed.startsWith("https://", ignoreCase = true)) {
                trimmed
            } else {
                "https://" + trimmed.removePrefix("http://").removePrefix("HTTP://")
            }
        }

        private fun buildCustomEndpointUrl(baseSiteUrl: String, path: String): String {
            val cleanPath = path.trim()
            return if (cleanPath.startsWith("https://")) cleanPath
            else "$baseSiteUrl/${cleanPath.trimStart('/')}"
        }
    }
}

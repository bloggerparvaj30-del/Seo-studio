package com.example.data.repository

import com.example.core.common.UuidUtils
import com.example.core.database.dao.AccountDao
import com.example.core.database.dao.PublishingDao
import com.example.core.database.entity.BlogAccountEntity
import com.example.core.database.entity.BlogDestinationEntity
import com.example.core.database.entity.CategoryEntity
import com.example.core.database.entity.TagEntity
import com.example.core.security.BloggerOAuthToken
import com.example.core.security.CredentialVault
import com.example.core.security.WordPressCredential
import com.example.data.remote.blogger.BloggerApiService
import com.example.data.remote.blogger.BloggerAuthManager
import com.example.data.remote.blogger.BloggerPostDto
import com.example.data.remote.wordpress.WordPressApiService
import com.example.data.remote.wordpress.WpPostDto
import com.example.domain.model.BlogAccount
import com.example.domain.model.BlogDestination
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishingHistoryItem
import com.example.domain.model.RemoteCategory
import com.example.domain.model.RemoteTag
import com.example.domain.publishing.WordPressAdapter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepository @Inject constructor(
    private val accountDao: AccountDao,
    private val publishingDao: PublishingDao,
    private val credentialVault: CredentialVault,
    private val bloggerApiService: BloggerApiService,
    private val bloggerAuthManager: BloggerAuthManager,
    private val wordPressApiService: WordPressApiService
) {

    fun observeAllAccounts(): Flow<List<BlogAccount>> =
        accountDao.observeAllAccounts().map { rows ->
            rows.map {
                BlogAccount(
                    id = it.id,
                    platform = it.platform,
                    displayName = it.displayName,
                    emailOrUsername = it.emailOrUsername,
                    baseUrl = it.baseUrl,
                    isConnected = it.isConnected,
                    seoEndpointPath = it.seoEndpointPath,
                    lastVerifiedAt = it.lastVerifiedAt
                )
            }
        }

    fun observeAllDestinations(): Flow<List<BlogDestination>> =
        accountDao.observeAllDestinations().map { rows ->
            rows.map {
                BlogDestination(
                    id = it.id,
                    accountId = it.accountId,
                    platform = it.platform,
                    remoteBlogId = it.remoteBlogId,
                    blogName = it.blogName,
                    blogUrl = it.blogUrl,
                    isDefault = it.isDefault
                )
            }
        }

    fun observeCategories(destinationId: String): Flow<List<RemoteCategory>> =
        accountDao.observeCategories(destinationId).map { rows ->
            rows.map { RemoteCategory(it.id, it.destinationId, it.remoteId, it.name, it.slug) }
        }

    fun observeTags(destinationId: String): Flow<List<RemoteTag>> =
        accountDao.observeTags(destinationId).map { rows ->
            rows.map { RemoteTag(it.id, it.destinationId, it.remoteId, it.name, it.slug) }
        }

    fun observeAllPublishingHistory(): Flow<List<PublishingHistoryItem>> =
        publishingDao.observeAllHistory().map { rows ->
            rows.map {
                PublishingHistoryItem(
                    id = it.id,
                    articleId = it.articleId,
                    articleTitle = it.articleTitle,
                    destinationId = it.destinationId,
                    destinationName = it.destinationName,
                    platform = it.platform,
                    idempotencyKey = it.idempotencyKey,
                    remotePostId = it.remotePostId,
                    remotePostUrl = it.remotePostUrl,
                    targetStatus = it.targetStatus,
                    status = it.status,
                    errorType = it.errorType,
                    errorMessage = it.errorMessage,
                    attemptedAt = it.attemptedAt
                )
            }
        }

    fun observeRecentHistory(limit: Int = 5): Flow<List<PublishingHistoryItem>> =
        publishingDao.observeRecentHistory(limit).map { rows ->
            rows.map {
                PublishingHistoryItem(
                    id = it.id,
                    articleId = it.articleId,
                    articleTitle = it.articleTitle,
                    destinationId = it.destinationId,
                    destinationName = it.destinationName,
                    platform = it.platform,
                    idempotencyKey = it.idempotencyKey,
                    remotePostId = it.remotePostId,
                    remotePostUrl = it.remotePostUrl,
                    targetStatus = it.targetStatus,
                    status = it.status,
                    errorType = it.errorType,
                    errorMessage = it.errorMessage,
                    attemptedAt = it.attemptedAt
                )
            }
        }

    suspend fun connectBloggerAccountWithToken(token: BloggerOAuthToken): Result<List<BlogDestination>> {
        return runCatching {
            val bearer = "Bearer ${token.accessToken}"
            val userResp = bloggerApiService.getUserInfo(bearer)
            val email = userResp.body()?.email ?: "Google Blogger Account"
            val name = userResp.body()?.name ?: email

            val blogsResp = bloggerApiService.getUserBlogs(bearer)
            if (!blogsResp.isSuccessful) {
                val detail = blogsResp.errorBody()?.string()?.take(220).orEmpty()
                val suffix = if (detail.isNotBlank()) " — $detail" else ""
                throw IllegalStateException("Failed to fetch Blogger blogs (HTTP ${blogsResp.code()}$suffix)")
            }

            val accountId = "blogger_${email.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
            credentialVault.saveBloggerToken(accountId, token)

            accountDao.upsertAccount(
                BlogAccountEntity(
                    id = accountId,
                    platform = PlatformType.BLOGGER,
                    displayName = name,
                    emailOrUsername = email,
                    baseUrl = "https://www.blogger.com",
                    isConnected = true,
                    seoEndpointPath = "",
                    lastVerifiedAt = System.currentTimeMillis()
                )
            )

            val blogs = blogsResp.body()?.items.orEmpty()
            val destinations = blogs.mapIndexed { idx, blog ->
                BlogDestinationEntity(
                    id = "dest_blogger_${blog.id}",
                    accountId = accountId,
                    platform = PlatformType.BLOGGER,
                    remoteBlogId = blog.id,
                    blogName = blog.name,
                    blogUrl = blog.url.orEmpty(),
                    isDefault = idx == 0
                )
            }
            if (destinations.isNotEmpty()) {
                accountDao.upsertDestinations(destinations)
            }
            destinations.map {
                BlogDestination(it.id, it.accountId, it.platform, it.remoteBlogId, it.blogName, it.blogUrl, it.isDefault)
            }
        }
    }

    suspend fun refreshBloggerBlogs(accountId: String): Result<List<BlogDestination>> = runCatching {
        val token = bloggerAuthManager.getValidAccessToken(accountId)
            ?: throw IllegalStateException("OAuth token unavailable. Please reconnect Google account.")
        val blogsResp = bloggerApiService.getUserBlogs("Bearer $token")
        if (!blogsResp.isSuccessful) {
            throw IllegalStateException("Blogger discovery failed (HTTP ${blogsResp.code()})")
        }
        val destinations = blogsResp.body()?.items.orEmpty().mapIndexed { idx, blog ->
            BlogDestinationEntity(
                id = "dest_blogger_${blog.id}",
                accountId = accountId,
                platform = PlatformType.BLOGGER,
                remoteBlogId = blog.id,
                blogName = blog.name,
                blogUrl = blog.url.orEmpty(),
                isDefault = idx == 0
            )
        }
        if (destinations.isNotEmpty()) accountDao.upsertDestinations(destinations)
        destinations.map {
            BlogDestination(it.id, it.accountId, it.platform, it.remoteBlogId, it.blogName, it.blogUrl, it.isDefault)
        }
    }

    suspend fun fetchBloggerPosts(accountId: String, remoteBlogId: String): Result<List<BloggerPostDto>> =
        runCatching {
            val token = bloggerAuthManager.getValidAccessToken(accountId)
                ?: throw IllegalStateException("Blogger OAuth token missing.")
            val resp = bloggerApiService.getPosts("Bearer $token", remoteBlogId)
            if (!resp.isSuccessful) {
                throw IllegalStateException("Failed to fetch posts (HTTP ${resp.code()})")
            }
            resp.body()?.items.orEmpty()
        }

    suspend fun connectWordPressSite(
        siteName: String,
        siteUrl: String,
        username: String,
        applicationPassword: String,
        seoEndpointPath: String = ""
    ): Result<BlogDestination> = runCatching {
        val base = WordPressAdapter.normalizeSiteBase(siteUrl)
        val cleanUser = username.trim()
        val cleanPass = applicationPassword.trim()
        require(cleanUser.isNotEmpty() && cleanPass.isNotEmpty()) {
            "Username and Application Password are required."
        }
        val basicAuth = WordPressAdapter.buildBasicAuth(cleanUser, cleanPass)
        val userResp = wordPressApiService.getCurrentUser("$base/wp-json/wp/v2/users/me", basicAuth)
        if (!userResp.isSuccessful) {
            throw IllegalStateException("WordPress authentication failed (HTTP ${userResp.code()}). Verify URL, username, and Application Password.")
        }
        val wpUser = userResp.body()
        val accountId = UuidUtils.newId()
        val destId = "dest_wp_${accountId}"

        credentialVault.saveWordPressCredential(
            accountId,
            WordPressCredential(cleanUser, cleanPass)
        )

        accountDao.upsertAccount(
            BlogAccountEntity(
                id = accountId,
                platform = PlatformType.WORDPRESS,
                displayName = siteName.ifBlank { base.removePrefix("https://") },
                emailOrUsername = wpUser?.name?.ifBlank { cleanUser } ?: cleanUser,
                baseUrl = base,
                isConnected = true,
                seoEndpointPath = seoEndpointPath.trim(),
                lastVerifiedAt = System.currentTimeMillis()
            )
        )

        val destEntity = BlogDestinationEntity(
            id = destId,
            accountId = accountId,
            platform = PlatformType.WORDPRESS,
            remoteBlogId = base,
            blogName = siteName.ifBlank { base.removePrefix("https://") },
            blogUrl = base,
            isDefault = false
        )
        accountDao.upsertDestinations(listOf(destEntity))

        // Sync initial categories and tags
        syncWordPressTaxonomy(accountId, destId, base, basicAuth)

        BlogDestination(
            id = destEntity.id,
            accountId = destEntity.accountId,
            platform = destEntity.platform,
            remoteBlogId = destEntity.remoteBlogId,
            blogName = destEntity.blogName,
            blogUrl = destEntity.blogUrl,
            isDefault = destEntity.isDefault
        )
    }

    suspend fun testAndRefreshWordPressSite(accountId: String): Result<String> = runCatching {
        val account = accountDao.getAccountById(accountId)
            ?: throw IllegalStateException("Account not found")
        val cred = credentialVault.getWordPressCredential(accountId)
            ?: throw IllegalStateException("Credentials missing")
        val base = WordPressAdapter.normalizeSiteBase(account.baseUrl)
        val basicAuth = WordPressAdapter.buildBasicAuth(cred.username, cred.applicationPassword)
        val resp = wordPressApiService.getCurrentUser("$base/wp-json/wp/v2/users/me", basicAuth)
        if (!resp.isSuccessful) {
            throw IllegalStateException("HTTP ${resp.code()} from $base")
        }
        val dest = accountDao.getDestinationsForAccount(accountId).firstOrNull()
        if (dest != null) {
            syncWordPressTaxonomy(accountId, dest.id, base, basicAuth)
        }
        accountDao.upsertAccount(account.copy(isConnected = true, lastVerifiedAt = System.currentTimeMillis()))
        "Connected as ${resp.body()?.name ?: cred.username}"
    }

    suspend fun fetchWordPressPosts(accountId: String): Result<List<WpPostDto>> = runCatching {
        val account = accountDao.getAccountById(accountId)
            ?: throw IllegalStateException("WordPress account not found")
        val cred = credentialVault.getWordPressCredential(accountId)
            ?: throw IllegalStateException("WordPress credentials missing")
        val base = WordPressAdapter.normalizeSiteBase(account.baseUrl)
        val basicAuth = WordPressAdapter.buildBasicAuth(cred.username, cred.applicationPassword)
        val resp = wordPressApiService.getPosts("$base/wp-json/wp/v2/posts?per_page=20&status=any", basicAuth)
        if (!resp.isSuccessful) {
            throw IllegalStateException("Failed to fetch WordPress posts (HTTP ${resp.code()})")
        }
        resp.body().orEmpty()
    }

    private suspend fun syncWordPressTaxonomy(
        accountId: String,
        destinationId: String,
        baseUrl: String,
        basicAuth: String
    ) {
        val cats = runCatching {
            wordPressApiService.getCategories("$baseUrl/wp-json/wp/v2/categories?per_page=100", basicAuth)
                .body().orEmpty()
        }.getOrDefault(emptyList())

        val tags = runCatching {
            wordPressApiService.getTags("$baseUrl/wp-json/wp/v2/tags?per_page=100", basicAuth)
                .body().orEmpty()
        }.getOrDefault(emptyList())

        accountDao.replaceTaxonomy(
            destinationId = destinationId,
            categories = cats.map {
                CategoryEntity(
                    id = "${destinationId}_cat_${it.id}",
                    destinationId = destinationId,
                    remoteId = it.id.toString(),
                    name = it.name,
                    slug = it.slug
                )
            },
            tags = tags.map {
                TagEntity(
                    id = "${destinationId}_tag_${it.id}",
                    destinationId = destinationId,
                    remoteId = it.id.toString(),
                    name = it.name,
                    slug = it.slug
                )
            }
        )
    }

    suspend fun disconnectAndRevokeAccount(accountId: String) {
        credentialVault.deleteCredential(accountId)
        accountDao.deleteAccountById(accountId)
    }
}

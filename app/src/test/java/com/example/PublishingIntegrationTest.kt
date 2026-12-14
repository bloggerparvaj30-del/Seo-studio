package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.SeoStudioDatabase
import com.example.core.database.entity.ArticleEntity
import com.example.core.database.entity.BlogAccountEntity
import com.example.core.database.entity.BlogDestinationEntity
import com.example.core.security.BloggerOAuthToken
import com.example.core.security.CredentialVault
import com.example.core.security.WordPressCredential
import com.example.data.remote.blogger.BloggerApiService
import com.example.data.remote.blogger.BloggerAuthManager
import com.example.data.remote.wordpress.WordPressApiService
import com.example.data.repository.AccountRepository
import com.example.data.repository.ArticleMapper
import com.example.domain.model.Article
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.PublishingDestination
import com.example.domain.model.PublishingStatus
import com.example.domain.publishing.BloggerAdapter
import com.example.domain.publishing.UnifiedPublishingManager
import com.example.domain.publishing.WordPressAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PublishingIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: SeoStudioDatabase
    private lateinit var mockServer: MockWebServer
    private lateinit var fakeVault: InMemoryCredentialVault
    private lateinit var bloggerApi: BloggerApiService
    private lateinit var wpApi: WordPressApiService
    private lateinit var publishingManager: UnifiedPublishingManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SeoStudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        mockServer = MockWebServer()
        mockServer.start()

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val mockHttpUrl = mockServer.url("/")
        val testClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val host = req.url.host
                if (host == "www.googleapis.com" || host == "oauth2.googleapis.com" || host == mockHttpUrl.host) {
                    val redirected = req.url.newBuilder()
                        .scheme(mockHttpUrl.scheme)
                        .host(mockHttpUrl.host)
                        .port(mockHttpUrl.port)
                        .build()
                    chain.proceed(req.newBuilder().url(redirected).build())
                } else {
                    chain.proceed(req)
                }
            }
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(mockHttpUrl)
            .client(testClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

        bloggerApi = retrofit.create(BloggerApiService::class.java)
        wpApi = retrofit.create(WordPressApiService::class.java)
        fakeVault = InMemoryCredentialVault()

        val authManager = BloggerAuthManager(context, bloggerApi, fakeVault)
        val bloggerAdapter = BloggerAdapter(bloggerApi, authManager)
        val wpAdapter = WordPressAdapter(context, wpApi, fakeVault, db.accountDao())

        publishingManager = UnifiedPublishingManager(
            bloggerAdapter = bloggerAdapter,
            wordPressAdapter = wpAdapter,
            publishingDao = db.publishingDao(),
            articleDao = db.articleDao()
        )
    }

    @After
    fun tearDown() {
        mockServer.shutdown()
        db.close()
    }

    @Test
    fun `wordpress authentication and taxonomy sync against mock server`() = runTest {
        mockServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val auth = request.getHeader("Authorization").orEmpty()
                return when {
                    path.contains("/wp-json/wp/v2/users/me") && auth.startsWith("Basic ") ->
                        MockResponse().setResponseCode(200).setBody("""{"id": 1, "name": "Admin", "slug": "admin"}""")
                    path.contains("/wp-json/wp/v2/categories") ->
                        MockResponse().setResponseCode(200).setBody("""[{"id": 10, "name": "SEO", "slug": "seo"}]""")
                    path.contains("/wp-json/wp/v2/tags") ->
                        MockResponse().setResponseCode(200).setBody("""[{"id": 20, "name": "Android", "slug": "android"}]""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val basicAuth = WordPressAdapter.buildBasicAuth("admin", "abcd-1234")
        val resp = wpApi.getCurrentUser(mockServer.url("/wp-json/wp/v2/users/me").toString(), basicAuth)
        assertTrue(resp.isSuccessful)
        assertEquals("Admin", resp.body()?.name)

        val catResp = wpApi.getCategories(mockServer.url("/wp-json/wp/v2/categories").toString(), basicAuth)
        assertTrue(catResp.isSuccessful)
        assertEquals("SEO", catResp.body()?.firstOrNull()?.name)
    }

    @Test
    fun `simultaneous publishing partial failure and retry without duplicate blogger post`() = runTest {
        val article = Article(
            id = "art-sync-1",
            title = "Simultaneous Publish Article",
            seoTitle = "Simultaneous Publish Article",
            metaDescription = "Testing Blogger + WordPress unified publishing",
            slug = "simultaneous-publish",
            htmlContent = "<p>Hello Blogger and WordPress!</p>"
        )
        db.articleDao().upsertArticle(ArticleMapper.toEntity(article))

        val wpBase = mockServer.url("/").toString().trimEnd('/')
        db.accountDao().upsertAccount(
            BlogAccountEntity("acc_blogger", PlatformType.BLOGGER, "My Google", "me@gmail.com", "https://blogger.com", true, "", 1L)
        )
        db.accountDao().upsertAccount(
            BlogAccountEntity("acc_wp", PlatformType.WORDPRESS, "My WP", "editor", wpBase, true, "", 1L)
        )
        fakeVault.saveBloggerToken("acc_blogger", BloggerOAuthToken(accessToken = "valid_oauth_token"))
        fakeVault.saveWordPressCredential("acc_wp", WordPressCredential("editor", "app-pass-xyz"))

        val wpAttempts = AtomicInteger(0)
        val wpUpdateCalls = AtomicInteger(0)
        val bloggerPostCreates = AtomicInteger(0)

        mockServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val auth = request.getHeader("Authorization").orEmpty()
                return when {
                    path.startsWith("/blogger/v3/blogs/blog-123/posts") && request.method == "POST" -> {
                        if (auth != "Bearer valid_oauth_token") {
                            MockResponse().setResponseCode(401).setBody("Unauthorized")
                        } else {
                            bloggerPostCreates.incrementAndGet()
                            MockResponse().setResponseCode(200).setBody(
                                """{"id": "blogger-post-501", "url": "https://myblog.blogspot.com/2026/12/simultaneous.html", "title": "Simultaneous Publish Article", "status": "LIVE"}"""
                            )
                        }
                    }
                    path.contains("/wp-json/wp/v2/tags") && request.method == "GET" ->
                        MockResponse().setResponseCode(200).setBody("""[{"id": 7, "name": "SEO", "slug": "seo"}]""")
                    path.endsWith("/wp-json/wp/v2/posts") && request.method == "POST" -> {
                        if (wpAttempts.getAndIncrement() == 0) {
                            MockResponse().setResponseCode(500).setBody("Temporary WP Server Error")
                        } else {
                            MockResponse().setResponseCode(201).setBody("""{"id": 901, "link": "$wpBase/simultaneous-publish", "status": "publish"}""")
                        }
                    }
                    path.endsWith("/wp-json/wp/v2/posts/901") && request.method == "POST" -> {
                        wpUpdateCalls.incrementAndGet()
                        MockResponse().setResponseCode(200).setBody("""{"id": 901, "link": "$wpBase/simultaneous-publish", "status": "publish"}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val bloggerDest = PublishingDestination(
            destinationId = "dest_blogger_1",
            accountId = "acc_blogger",
            platform = PlatformType.BLOGGER,
            remoteBlogId = "blog-123",
            blogName = "My Blogspot",
            blogUrl = "https://myblog.blogspot.com",
            selectedTagNames = listOf("SEO", "Android")
        )
        val wpDest = PublishingDestination(
            destinationId = "dest_wp_1",
            accountId = "acc_wp",
            platform = PlatformType.WORDPRESS,
            remoteBlogId = wpBase,
            blogName = "My WP",
            blogUrl = wpBase,
            selectedTagNames = listOf("SEO")
        )

        // 1. Simultaneous publish: Blogger succeeds (200), WordPress fails (500) -> PARTIAL_FAILED
        val firstBatch = publishingManager.publishToDestinations(
            article = article,
            destinations = listOf(bloggerDest, wpDest),
            targetStatus = PublishTargetStatus.PUBLISHED,
            batchId = "batch-1"
        )
        assertTrue(firstBatch.hasPartialSuccess)
        assertEquals(1, bloggerPostCreates.get())
        val bloggerResult = firstBatch.results.first { it.platform == PlatformType.BLOGGER }
        val wpFailedResult = firstBatch.results.first { it.platform == PlatformType.WORDPRESS }
        assertEquals(PublishingStatus.SUCCEEDED, bloggerResult.status)
        assertEquals("blogger-post-501", bloggerResult.remotePostId)
        assertEquals(PublishingStatus.FAILED, wpFailedResult.status)
        assertEquals(com.example.domain.model.ArticleStatus.PARTIAL_FAILED, db.articleDao().getArticleById(article.id)?.status)

        // 2. Retry failed WordPress destination ONLY -> succeeds with ID 901, Blogger is NOT called again (0 duplicates)
        val retryBatch = publishingManager.retryFailedDestinations(
            article = article,
            failedDestinations = listOf(wpDest),
            targetStatus = PublishTargetStatus.PUBLISHED
        )
        assertTrue(retryBatch.allSucceeded)
        assertEquals("901", retryBatch.results.first().remotePostId)
        assertEquals(1, bloggerPostCreates.get())
        assertEquals(com.example.domain.model.ArticleStatus.PUBLISHED, db.articleDao().getArticleById(article.id)?.status)

        // 3. Re-running with the EXACT same idempotency batchId returns cached result with 0 network calls
        val countBeforeIdemp = mockServer.requestCount
        val cachedBatch = publishingManager.publishToDestinations(
            article = article,
            destinations = listOf(bloggerDest),
            targetStatus = PublishTargetStatus.PUBLISHED,
            batchId = "batch-1"
        )
        assertEquals(countBeforeIdemp, mockServer.requestCount)
        assertEquals("blogger-post-501", cachedBatch.results.first().remotePostId)

        // 4. Publishing WP again with a NEW batchId resolves existingRemotePostId=901 and updates /posts/901 instead of creating duplicate
        val updateBatch = publishingManager.publishToDestinations(
            article = article,
            destinations = listOf(wpDest),
            targetStatus = PublishTargetStatus.PUBLISHED,
            batchId = "batch-update"
        )
        assertTrue(updateBatch.allSucceeded)
        assertEquals(1, wpUpdateCalls.get())
    }

    @Test
    fun `rich formatted and ai generated html publishes cleanly to blogger and wordpress with metadata`() = runTest {
        val richHtml = """
            <h2 style="text-align:center;">AI ও ম্যানুয়াল এডিটর গাইড</h2>
            <p>Learn <strong>technical</strong> <a href="https://example.com/seo">SEO</a> with <em>clarity</em>.</p>
            <blockquote><p>Helpful content wins search.</p></blockquote>
            <figure><img src="https://cdn.example.com/chart.webp" alt="SEO Growth Chart" /><figcaption>2026 Overview</figcaption></figure>
            <table><tr><th>Metric</th><th>Target</th></tr><tr><td>LCP</td><td>&lt; 2.5s</td></tr></table>
        """.trimIndent()

        val article = Article(
            id = "art-rich-pub-1",
            title = "AI ও ম্যানুয়াল এডিটর গাইড",
            seoTitle = "AI & Manual Editor Publishing Guide",
            metaDescription = "Verifies rich HTML formatting and metadata publishing to Blogger and WordPress.",
            focusKeyword = "SEO",
            slug = "ai-manual-editor-guide",
            tags = listOf("SEO", "Blogging"),
            htmlContent = richHtml
        )
        db.articleDao().upsertArticle(ArticleMapper.toEntity(article))

        val wpBase = mockServer.url("/").toString().trimEnd('/')
        db.accountDao().upsertAccount(
            BlogAccountEntity("acc_b2", PlatformType.BLOGGER, "Blogger", "user@gmail.com", "https://blogger.com", true, "", 1L)
        )
        db.accountDao().upsertAccount(
            BlogAccountEntity("acc_w2", PlatformType.WORDPRESS, "WordPress", "editor", wpBase, true, "", 1L)
        )
        fakeVault.saveBloggerToken("acc_b2", BloggerOAuthToken(accessToken = "tok_b2"))
        fakeVault.saveWordPressCredential("acc_w2", WordPressCredential("editor", "app_w2"))

        var capturedBloggerBody = ""
        var capturedWpBody = ""

        mockServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/blogger/v3/blogs/blog-2/posts") && request.method == "POST" -> {
                        capturedBloggerBody = request.body.readUtf8()
                        MockResponse().setResponseCode(200).setBody(
                            """{"id": "b-post-2", "url": "https://blog.blogspot.com/2026/12/guide.html", "title": "AI ও ম্যানুয়াল এডিটর গাইড", "status": "LIVE"}"""
                        )
                    }
                    path.contains("/wp-json/wp/v2/tags") && request.method == "GET" ->
                        MockResponse().setResponseCode(200).setBody("""[{"id": 5, "name": "SEO", "slug": "seo"}]""")
                    path.contains("/wp-json/wp/v2/tags") && request.method == "POST" ->
                        MockResponse().setResponseCode(201).setBody("""{"id": 6, "name": "Blogging", "slug": "blogging"}""")
                    path.endsWith("/wp-json/wp/v2/posts") && request.method == "POST" -> {
                        capturedWpBody = request.body.readUtf8()
                        MockResponse().setResponseCode(201).setBody("""{"id": 77, "link": "$wpBase/ai-manual-editor-guide", "status": "publish"}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val bloggerDest = PublishingDestination("d_b2", "acc_b2", PlatformType.BLOGGER, "blog-2", "Blog", "https://blog.blogspot.com", selectedTagNames = listOf("SEO", "Blogging"))
        val wpDest = PublishingDestination("d_w2", "acc_w2", PlatformType.WORDPRESS, wpBase, "WP", wpBase, selectedTagNames = listOf("SEO", "Blogging"))

        val batch = publishingManager.publishToDestinations(
            article = article,
            destinations = listOf(bloggerDest, wpDest),
            targetStatus = PublishTargetStatus.PUBLISHED,
            batchId = "batch-rich-1"
        )

        assertTrue(batch.allSucceeded)
        assertTrue(capturedBloggerBody.contains("SEO Growth Chart"))
        assertTrue(capturedBloggerBody.contains("blockquote"))
        assertTrue(capturedWpBody.contains("ai-manual-editor-guide"))
        assertTrue(capturedWpBody.contains("SEO Growth Chart"))
    }

    private class InMemoryCredentialVault : CredentialVault {
        private val bloggers = mutableMapOf<String, BloggerOAuthToken>()
        private val wps = mutableMapOf<String, WordPressCredential>()

        override suspend fun saveBloggerToken(accountId: String, token: BloggerOAuthToken) {
            bloggers[accountId] = token
        }

        override suspend fun getBloggerToken(accountId: String): BloggerOAuthToken? = bloggers[accountId]

        override suspend fun saveWordPressCredential(accountId: String, credential: WordPressCredential) {
            wps[accountId] = credential
        }

        override suspend fun getWordPressCredential(accountId: String): WordPressCredential? = wps[accountId]

        override suspend fun deleteCredential(accountId: String) {
            bloggers.remove(accountId)
            wps.remove(accountId)
        }
    }
}

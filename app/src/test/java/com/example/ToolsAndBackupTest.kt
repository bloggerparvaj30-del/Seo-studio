package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.ConnectivityObserver
import com.example.core.database.SeoStudioDatabase
import com.example.data.remote.audit.LiveSiteInspector
import com.example.data.repository.ArticleRepository
import com.example.data.repository.BackupRepository
import com.example.domain.model.Article
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import com.example.domain.tools.ImageSeoAnalyzer
import com.example.domain.tools.KeywordToolsEngine
import com.example.domain.tools.SchemaTemplateType
import com.example.domain.tools.TechnicalSeoEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ToolsAndBackupTest {

    private lateinit var context: Context
    private lateinit var db: SeoStudioDatabase
    private val textProcessor = MultilingualTextProcessor()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SeoStudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `technical seo schema generator and validator produce valid json-ld and catch syntax errors`() {
        val techEngine = TechnicalSeoEngine(textProcessor)
        val article = Article(
            id = "tech-1",
            title = "JSON-LD Guide",
            seoTitle = "Complete JSON-LD Schema Guide",
            metaDescription = "Step-by-step guide to structured data markup for blogs.",
            slug = "json-ld-guide",
            canonicalUrl = "https://example.com/json-ld-guide"
        )

        val articleScript = techEngine.generateSchemaMarkup(
            type = SchemaTemplateType.BLOG_POSTING,
            article = article,
            authorName = "Ayesha",
            publisherName = "SEO Studio"
        )
        val jsonBody = articleScript
            .substringAfter(">")
            .substringBeforeLast("</script>")
            .trim()
        assertNull(techEngine.validateJsonLd(jsonBody))

        val faqScript = techEngine.generateSchemaMarkup(SchemaTemplateType.FAQ_PAGE, article)
        val report = techEngine.analyzeOffline(
            article = article.copy(htmlContent = "<p>Structured data.</p>\n$faqScript")
        )
        assertTrue(report.jsonLdValid)
        assertEquals(1, report.jsonLdBlocks.size)

        val invalidErr = techEngine.validateJsonLd("""{"@type": "Article", broken}""")
        assertNotNull(invalidErr)
    }

    @Test
    fun `keyword tools engine measures exact density and placement in bengali and english`() {
        val kwEngine = KeywordToolsEngine(textProcessor)
        val article = Article(
            id = "kw-1",
            title = "Mobile SEO Guide",
            seoTitle = "Mobile SEO Guide for Publishers",
            metaDescription = "Learn Mobile SEO strategies that improve ranking.",
            focusKeyword = "Mobile SEO",
            secondaryKeywords = listOf("ranking", "সংবাদ"),
            slug = "mobile-seo-guide",
            htmlContent = """
                <h1>Mobile SEO Guide</h1>
                <p>Mobile SEO starts with fast loading pages and clean structure.</p>
                <h2>Core Mobile SEO Steps</h2>
                <p>Monitor ranking improvements and বাংলা সংবাদ কনটেন্ট অপ্টিমাইজেশন regularly.</p>
            """.trimIndent()
        )

        val report = kwEngine.analyzeKeywords(article)
        assertNotNull(report.focusKeyword)
        assertEquals(3, report.focusKeyword!!.exactCount)
        assertTrue(report.focusKeyword!!.inSeoTitle)
        assertTrue(report.focusKeyword!!.inFirstParagraph)
        assertTrue(report.focusKeyword!!.inHeadingsCount >= 2)
        assertEquals(2, report.secondaryKeywords.size)
        assertEquals(1, report.secondaryKeywords.first { it.keyword == "সংবাদ" }.exactCount)
    }

    @Test
    fun `image seo analyzer inspects jpeg png webp svg and flags missing alt`() {
        val imageAnalyzer = ImageSeoAnalyzer(context)
        val article = Article(
            id = "img-1",
            featuredImageUri = "https://example.com/hero-banner.webp",
            featuredImageAlt = "Hero diagram showing SEO metrics",
            htmlContent = """
                <p>Gallery:</p>
                <img src="https://example.com/IMG_20260101.jpg" alt="" />
                <img src="https://example.com/icon.svg" alt="Vector badge icon" />
                <img src="https://example.com/chart.png" alt="Score breakdown chart" />
            """.trimIndent()
        )

        val report = imageAnalyzer.analyzeArticleImages(article)
        assertEquals(4, report.totalImages)
        assertEquals(1, report.missingAltCount)
        val jpgItem = report.items.first { it.format == "JPEG" }
        assertFalse(jpgItem.hasAlt)
        assertTrue(jpgItem.filenameQualityNote.startsWith("Generic"))
        assertTrue(report.items.any { it.format == "SVG" })
        assertTrue(report.items.any { it.format == "PNG" })
        assertTrue(report.items.any { it.format == "WebP" })
    }

    @Test
    fun `backup repository exports json and html and restores deleted articles cleanly`() = runTest {
        val articleRepo = ArticleRepository(
            articleDao = db.articleDao(),
            seoReportDao = db.seoReportDao(),
            textProcessor = textProcessor,
            seoAnalyzerEngine = SeoAnalyzerEngine(textProcessor),
            imageSeoAnalyzer = ImageSeoAnalyzer(context)
        )
        val backupRepo = BackupRepository(db.articleDao(), db.seoReportDao())

        val article = Article(
            id = "bk-1",
            title = "Backup Restore Article",
            seoTitle = "Backup Restore Article",
            metaDescription = "Testing JSON export, HTML export, and full Room restore.",
            focusKeyword = "Backup",
            slug = "backup-restore",
            htmlContent = "<p>Backup restores articles, revisions, and SEO reports cleanly.</p>"
        )
        articleRepo.saveArticleAndAnalyze(article, saveRevision = true, revisionNote = "v1")

        val jsonBackup = backupRepo.exportFullBackupJson()
        val htmlExport = backupRepo.exportArticleAsHtmlDocument(article)
        assertTrue(htmlExport.contains("<title>Backup Restore Article</title>"))
        assertTrue(htmlExport.contains("<h1>Backup Restore Article</h1>"))

        // Delete article locally
        articleRepo.deleteArticle("bk-1")
        assertNull(articleRepo.getArticleById("bk-1"))

        // Preview and restore from backup
        val previewRes = backupRepo.previewBackupImport(jsonBackup).getOrThrow()
        assertEquals(1, previewRes.second.totalArticles)
        assertEquals(1, previewRes.second.newArticleCount)

        val restoredCount = backupRepo.applyBackupImport(previewRes.first, overwriteExisting = false)
        assertEquals(1, restoredCount)
        assertNotNull(articleRepo.getArticleById("bk-1"))

        val dirtyArticle = article.copy(
            canonicalUrl = "javascript:alert(1)",
            htmlContent = "<p>Hello</p><script>alert(2)</script><img src=\"https://ok.com/a.png\" onerror=\"alert(3)\" />"
        )
        val sanitizedExport = backupRepo.exportArticleAsHtmlDocument(dirtyArticle)
        assertFalse(sanitizedExport.contains("javascript:", ignoreCase = true))
        assertFalse(sanitizedExport.contains("<script", ignoreCase = true))
        assertFalse(sanitizedExport.contains("onerror", ignoreCase = true))
        assertTrue(sanitizedExport.contains("<p>Hello</p>"))
    }

    @Test
    fun `live site inspector blocks when offline and parses metadata sitemap and broken links online`() = runTest {
        val offlineInspector = LiveSiteInspector(
            okHttpClient = OkHttpClient(),
            connectivityObserver = object : ConnectivityObserver {
                override fun observe(): Flow<Boolean> = flowOf(false)
                override fun isCurrentlyOnline(): Boolean = false
            }
        )
        val offlineResult = offlineInspector.inspectWebsite("https://example.com")
        assertTrue(offlineResult.isFailure)

        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val mockHttpUrl = server.url("/")
            val testClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val redirected = req.url.newBuilder()
                        .scheme(mockHttpUrl.scheme)
                        .host(mockHttpUrl.host)
                        .port(mockHttpUrl.port)
                        .build()
                    chain.proceed(req.newBuilder().url(redirected).build())
                }
                .build()

            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path == "/" || path == "/blog" -> MockResponse().setResponseCode(200).setBody(
                            """
                            <html>
                              <head>
                                <title>Live Audit Demo</title>
                                <meta name="description" content="Audit description for verification" />
                                <link rel="canonical" href="https://example.com/blog" />
                                <meta property="og:title" content="Live Audit OG" />
                                <script type="application/ld+json">{"@context":"https://schema.org","@type":"Article"}</script>
                              </head>
                              <body>
                                <a href="$baseUrl/ok-page">OK</a>
                                <a href="$baseUrl/missing-page">Broken</a>
                              </body>
                            </html>
                            """.trimIndent()
                        )
                        path == "/robots.txt" -> MockResponse().setResponseCode(200).setBody("User-agent: *\nAllow: /")
                        path == "/sitemap.xml" -> MockResponse().setResponseCode(200).setBody("<urlset><url><loc>https://example.com/</loc></url></urlset>")
                        path == "/ok-page" -> MockResponse().setResponseCode(200)
                        path == "/missing-page" -> MockResponse().setResponseCode(404)
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }

            val onlineInspector = LiveSiteInspector(
                okHttpClient = testClient,
                connectivityObserver = object : ConnectivityObserver {
                    override fun observe(): Flow<Boolean> = flowOf(true)
                    override fun isCurrentlyOnline(): Boolean = true
                }
            )

            val audit = onlineInspector.inspectWebsite(baseUrl).getOrThrow()
            assertEquals(200, audit.httpStatusCode)
            assertEquals("Live Audit Demo", audit.pageTitle)
            assertEquals("Audit description for verification", audit.metaDescription)
            assertTrue(audit.robotsTxtPresent)
            assertTrue(audit.sitemapPresent)
            assertEquals(1, audit.sitemapUrlCount)
            assertEquals(1, audit.jsonLdCount)
            assertEquals(1, audit.brokenLinks.size)
            assertEquals(404, audit.brokenLinks.first().statusCode)
        } finally {
            server.shutdown()
        }
    }
}

package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.SeoStudioDatabase
import com.example.core.database.entity.AiGenerationHistoryEntity
import com.example.core.database.migration.DatabaseMigrations
import com.example.data.repository.ArticleRepository
import com.example.domain.model.Article
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import com.example.domain.tools.ImageSeoAnalyzer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseAndOfflineDraftTest {

    private lateinit var context: Context
    private lateinit var db: SeoStudioDatabase
    private lateinit var repository: ArticleRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SeoStudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val textProcessor = MultilingualTextProcessor()
        repository = ArticleRepository(
            articleDao = db.articleDao(),
            seoReportDao = db.seoReportDao(),
            textProcessor = textProcessor,
            seoAnalyzerEngine = SeoAnalyzerEngine(textProcessor),
            imageSeoAnalyzer = ImageSeoAnalyzer(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `offline draft saving persists article seo report and revision snapshot`() = runTest {
        val draft = Article(
            id = "offline-draft-1",
            title = "Offline Draft Test",
            seoTitle = "Offline Draft Test for Room Database",
            metaDescription = "Verifies that SEO Studio saves drafts, SEO reports, and revision checkpoints cleanly while completely offline.",
            focusKeyword = "Offline Draft",
            slug = "offline-draft-test",
            htmlContent = "<p>Offline Draft works seamlessly without internet access.</p>"
        )

        val (saved, report) = repository.saveArticleAndAnalyze(
            article = draft,
            saveRevision = true,
            revisionNote = "Checkpoint 1"
        )

        val loaded = repository.getArticleById(saved.id)
        assertNotNull(loaded)
        assertEquals(report.totalScore, loaded!!.lastSeoScore)

        val revisions = repository.observeRevisions(saved.id).first()
        assertEquals(1, revisions.size)
        assertEquals("Checkpoint 1", revisions.first().summaryNote)
    }

    @Test
    fun `ai generation history persists and deletes cleanly without affecting articles`() = runTest {
        val entry = AiGenerationHistoryEntity(
            id = "ai-hist-1",
            articleId = "art-1",
            topic = "বাংলায় ব্লগিং গাইড",
            focusKeyword = "ব্লগিং",
            secondaryKeywordsJson = """["এসইও","কন্টেন্ট"]""",
            language = "bn",
            targetWordCount = 1000,
            tone = "Informative",
            audience = "Beginners",
            writingStyle = "In-Depth Guide",
            providerMode = "FIREBASE_GEMINI",
            modelId = "gemini-4-hydrogen",
            generatedTitle = "বাংলায় ব্লগিং করার সম্পূর্ণ গাইড",
            generatedSeoTitle = "বাংলায় ব্লগিং গাইড ২০২৬",
            generatedMetaDescription = "বাংলায় ব্লগিং শুরু করার সহজ ও কার্যকর নিয়ম জানুন।",
            generatedSlug = "bangla-blogging-guide",
            generatedHtml = "<h2>শুরু করার ধাপ</h2><p>ব্লগিং একটি চমৎকার মাধ্যম।</p>",
            promptSummary = "Generate Article • 1000 words",
            seoScore = 84,
            wordCount = 920,
            createdAt = 123456L
        )
        db.aiHistoryDao().insertHistory(entry)

        val list = db.aiHistoryDao().observeHistory().first()
        assertEquals(1, list.size)
        assertEquals("বাংলায় ব্লগিং করার সম্পূর্ণ গাইড", list[0].generatedTitle)

        db.aiHistoryDao().deleteHistoryById("ai-hist-1")
        assertTrue(db.aiHistoryDao().observeHistory().first().isEmpty())
    }

    @Test
    fun `migration from v1 to v2 creates article_revisions table`() {
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(callback)
                .build()
        )
        val sqliteDb = helper.writableDatabase
        DatabaseMigrations.MIGRATION_1_2.migrate(sqliteDb)

        val cursor = sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='article_revisions'")
        assertTrue(cursor.moveToFirst())
        cursor.close()
        helper.close()
    }

    @Test
    fun `migration from v2 to v3 creates ai_generation_history table and preserves existing articles`() {
        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "INSERT INTO `articles` (`id`, `title`) VALUES ('existing-1', 'Existing Article')"
                )
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(callback)
                .build()
        )
        val sqliteDb = helper.writableDatabase
        DatabaseMigrations.MIGRATION_2_3.migrate(sqliteDb)

        val tableCursor = sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='ai_generation_history'")
        assertTrue(tableCursor.moveToFirst())
        tableCursor.close()

        val articleCursor = sqliteDb.query("SELECT title FROM articles WHERE id='existing-1'")
        assertTrue(articleCursor.moveToFirst())
        assertEquals("Existing Article", articleCursor.getString(0))
        articleCursor.close()

        helper.close()
    }
}

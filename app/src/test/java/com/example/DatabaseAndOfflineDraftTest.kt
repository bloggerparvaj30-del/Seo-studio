package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.SeoStudioDatabase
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
}

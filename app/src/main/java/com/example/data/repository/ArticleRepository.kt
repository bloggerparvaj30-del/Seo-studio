package com.example.data.repository

import com.example.core.common.UuidUtils
import com.example.core.database.dao.ArticleDao
import com.example.core.database.dao.SeoReportDao
import com.example.core.database.entity.ArticleEntity
import com.example.core.database.entity.ArticleRevisionEntity
import com.example.core.database.entity.KeywordEntity
import com.example.core.database.entity.MediaEntity
import com.example.core.database.entity.SeoCheckResultEntity
import com.example.core.database.entity.SeoReportEntity
import com.example.domain.model.Article
import com.example.domain.model.ArticleRevision
import com.example.domain.model.MultilingualTextMetrics
import com.example.domain.model.ScoringConfig
import com.example.domain.model.SeoCategoryBreakdown
import com.example.domain.model.SeoCheckResult
import com.example.domain.model.SeoReport
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import com.example.domain.tools.ImageSeoAnalyzer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

object ArticleMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun toDomain(entity: ArticleEntity): Article = Article(
        id = entity.id,
        title = entity.title,
        plainTextContent = entity.plainTextContent,
        htmlContent = entity.htmlContent,
        seoTitle = entity.seoTitle,
        metaDescription = entity.metaDescription,
        focusKeyword = entity.focusKeyword,
        secondaryKeywords = runCatching { json.decodeFromString<List<String>>(entity.secondaryKeywordsJson) }.getOrDefault(emptyList()),
        slug = entity.slug,
        canonicalUrl = entity.canonicalUrl,
        robotsMeta = entity.robotsMeta,
        categories = runCatching { json.decodeFromString<List<String>>(entity.categoriesJson) }.getOrDefault(emptyList()),
        tags = runCatching { json.decodeFromString<List<String>>(entity.tagsJson) }.getOrDefault(emptyList()),
        featuredImageUri = entity.featuredImageUri,
        featuredImageAlt = entity.featuredImageAlt,
        status = entity.status,
        lastEditorMode = entity.lastEditorMode,
        detectedLanguage = entity.detectedLanguage,
        wordCount = entity.wordCount,
        characterCount = entity.characterCount,
        lastSeoScore = entity.lastSeoScore,
        createdAt = entity.createdAt,
        updatedAt = entity.updatedAt
    )

    fun toEntity(domain: Article): ArticleEntity = ArticleEntity(
        id = domain.id,
        title = domain.title,
        plainTextContent = domain.plainTextContent,
        htmlContent = domain.htmlContent,
        seoTitle = domain.seoTitle,
        metaDescription = domain.metaDescription,
        focusKeyword = domain.focusKeyword,
        secondaryKeywordsJson = json.encodeToString(domain.secondaryKeywords),
        slug = domain.slug,
        canonicalUrl = domain.canonicalUrl,
        robotsMeta = domain.robotsMeta,
        categoriesJson = json.encodeToString(domain.categories),
        tagsJson = json.encodeToString(domain.tags),
        featuredImageUri = domain.featuredImageUri,
        featuredImageAlt = domain.featuredImageAlt,
        status = domain.status,
        lastEditorMode = domain.lastEditorMode,
        detectedLanguage = domain.detectedLanguage,
        wordCount = domain.wordCount,
        characterCount = domain.characterCount,
        lastSeoScore = domain.lastSeoScore,
        createdAt = domain.createdAt,
        updatedAt = domain.updatedAt
    )
}

@Singleton
class ArticleRepository @Inject constructor(
    private val articleDao: ArticleDao,
    private val seoReportDao: SeoReportDao,
    private val textProcessor: MultilingualTextProcessor,
    private val seoAnalyzerEngine: SeoAnalyzerEngine,
    private val imageSeoAnalyzer: ImageSeoAnalyzer
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeAllArticles(): Flow<List<Article>> =
        articleDao.observeAllArticles().map { list -> list.map(ArticleMapper::toDomain) }

    fun observeRecentArticles(limit: Int = 5): Flow<List<Article>> =
        articleDao.observeRecentArticles(limit).map { list -> list.map(ArticleMapper::toDomain) }

    fun observeArticle(id: String): Flow<Article?> =
        articleDao.observeArticleById(id).map { it?.let(ArticleMapper::toDomain) }

    suspend fun getArticleById(id: String): Article? =
        articleDao.getArticleById(id)?.let(ArticleMapper::toDomain)

    fun observeLatestReport(articleId: String): Flow<SeoReport?> =
        seoReportDao.observeLatestReportForArticle(articleId).map { rel ->
            rel?.let {
                SeoReport(
                    id = it.report.id,
                    articleId = it.report.articleId,
                    totalScore = it.report.totalScore,
                    maxScore = it.report.maxScore,
                    checks = it.checks.map { c ->
                        SeoCheckResult(
                            checkId = c.checkId,
                            checkName = c.checkName,
                            category = c.category,
                            description = c.description,
                            status = c.status,
                            earnedPoints = c.earnedPoints,
                            maxPoints = c.maxPoints,
                            suggestedImprovement = c.suggestedImprovement
                        )
                    },
                    categoryBreakdowns = runCatching {
                        json.decodeFromString<List<SeoCategoryBreakdown>>(it.report.categoryBreakdownsJson)
                    }.getOrDefault(emptyList()),
                    textMetrics = runCatching {
                        json.decodeFromString<MultilingualTextMetrics>(it.report.textMetricsJson)
                    }.getOrDefault(MultilingualTextMetrics()),
                    analyzedAt = it.report.analyzedAt
                )
            }
        }

    fun observeRevisions(articleId: String): Flow<List<ArticleRevision>> =
        articleDao.observeRevisionsForArticle(articleId).map { rows ->
            rows.map {
                ArticleRevision(
                    id = it.id,
                    articleId = it.articleId,
                    title = it.title,
                    htmlContent = it.htmlContent,
                    seoScore = it.seoScore,
                    summaryNote = it.summaryNote,
                    createdAt = it.createdAt
                )
            }
        }

    suspend fun saveArticleAndAnalyze(
        article: Article,
        scoringConfig: ScoringConfig = ScoringConfig(),
        saveRevision: Boolean = false,
        revisionNote: String = "Auto-saved snapshot"
    ): Pair<Article, SeoReport> {
        val plain = textProcessor.extractPlainTextFromHtml(article.htmlContent)
            .ifBlank { article.plainTextContent }
        val metrics = textProcessor.computeMetrics(
            htmlOrPlainText = if (article.htmlContent.contains("<")) article.htmlContent else plain,
            isHtml = article.htmlContent.contains("<")
        )
        val updatedDraft = article.copy(
            plainTextContent = plain,
            detectedLanguage = metrics.detectedLanguage,
            wordCount = metrics.wordCount,
            characterCount = metrics.characterCountWithSpaces,
            updatedAt = System.currentTimeMillis()
        )
        val report = seoAnalyzerEngine.analyze(updatedDraft, scoringConfig)
        val finalArticle = updatedDraft.copy(lastSeoScore = report.totalScore)

        articleDao.upsertArticle(ArticleMapper.toEntity(finalArticle))

        seoReportDao.saveFullReport(
            report = SeoReportEntity(
                id = report.id,
                articleId = finalArticle.id,
                totalScore = report.totalScore,
                maxScore = report.maxScore,
                categoryBreakdownsJson = json.encodeToString(report.categoryBreakdowns),
                textMetricsJson = json.encodeToString(report.textMetrics),
                analyzedAt = report.analyzedAt
            ),
            checks = report.checks.map { chk ->
                SeoCheckResultEntity(
                    id = UuidUtils.newId(),
                    reportId = report.id,
                    checkId = chk.checkId,
                    checkName = chk.checkName,
                    category = chk.category,
                    description = chk.description,
                    status = chk.status,
                    earnedPoints = chk.earnedPoints,
                    maxPoints = chk.maxPoints,
                    suggestedImprovement = chk.suggestedImprovement
                )
            }
        )

        // Update tracked keywords for article
        seoReportDao.deleteKeywordsForArticle(finalArticle.id)
        val keywordEntities = buildList {
            if (finalArticle.focusKeyword.isNotBlank()) {
                val count = textProcessor.countExactKeywordMatches(plain, finalArticle.focusKeyword)
                val density = if (metrics.wordCount > 0) {
                    ((count * 100.0) / metrics.wordCount * 100).roundToInt() / 100.0
                } else 0.0
                add(
                    KeywordEntity(
                        id = UuidUtils.newId(),
                        articleId = finalArticle.id,
                        keyword = finalArticle.focusKeyword,
                        isPrimary = true,
                        exactCount = count,
                        densityPercent = density,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
            finalArticle.secondaryKeywords.forEach { sec ->
                if (sec.isNotBlank()) {
                    val count = textProcessor.countExactKeywordMatches(plain, sec)
                    val density = if (metrics.wordCount > 0) {
                        ((count * 100.0) / metrics.wordCount * 100).roundToInt() / 100.0
                    } else 0.0
                    add(
                        KeywordEntity(
                            id = UuidUtils.newId(),
                            articleId = finalArticle.id,
                            keyword = sec,
                            isPrimary = false,
                            exactCount = count,
                            densityPercent = density,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
        if (keywordEntities.isNotEmpty()) {
            seoReportDao.upsertKeywords(keywordEntities)
        }

        // Track media inspection
        val mediaReport = imageSeoAnalyzer.analyzeArticleImages(finalArticle)
        if (mediaReport.items.isNotEmpty()) {
            seoReportDao.upsertMedia(
                mediaReport.items.map { item ->
                    MediaEntity(
                        id = UuidUtils.newId(),
                        articleId = finalArticle.id,
                        uriOrUrl = item.src,
                        altText = item.altText,
                        format = item.format,
                        widthPx = item.widthPx,
                        heightPx = item.heightPx,
                        fileSizeBytes = item.fileSizeBytes,
                        createdAt = System.currentTimeMillis()
                    )
                }
            )
        }

        if (saveRevision) {
            articleDao.insertRevision(
                ArticleRevisionEntity(
                    id = UuidUtils.newId(),
                    articleId = finalArticle.id,
                    title = finalArticle.title,
                    htmlContent = finalArticle.htmlContent,
                    seoScore = finalArticle.lastSeoScore,
                    summaryNote = revisionNote,
                    createdAt = System.currentTimeMillis()
                )
            )
        }

        return finalArticle to report
    }

    suspend fun deleteArticle(articleId: String) {
        articleDao.deleteArticleById(articleId)
    }

    suspend fun restoreRevision(revision: ArticleRevision, scoringConfig: ScoringConfig): Article? {
        val current = getArticleById(revision.articleId) ?: return null
        val restored = current.copy(
            title = revision.title,
            htmlContent = revision.htmlContent
        )
        return saveArticleAndAnalyze(
            article = restored,
            scoringConfig = scoringConfig,
            saveRevision = true,
            revisionNote = "Restored from revision"
        ).first
    }
}

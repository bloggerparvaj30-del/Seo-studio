package com.example.data.repository

import com.example.core.common.UuidUtils
import com.example.core.database.dao.ArticleDao
import com.example.core.database.dao.SeoReportDao
import com.example.core.database.entity.ArticleRevisionEntity
import com.example.core.database.entity.SeoCheckResultEntity
import com.example.core.database.entity.SeoReportEntity
import com.example.domain.editor.RichTextHtmlConverter
import com.example.domain.model.Article
import com.example.domain.model.ArticleRevision
import com.example.domain.model.BackupBundle
import com.example.domain.model.BackupImportPreview
import com.example.domain.model.MultilingualTextMetrics
import com.example.domain.model.SeoCategoryBreakdown
import com.example.domain.model.SeoCheckResult
import com.example.domain.model.SeoReport
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepository @Inject constructor(
    private val articleDao: ArticleDao,
    private val seoReportDao: SeoReportDao
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    suspend fun exportFullBackupJson(): String {
        val articles = articleDao.getAllArticlesOnce().map(ArticleMapper::toDomain)
        val reports = seoReportDao.getAllReportsWithChecksOnce().map { rel ->
            SeoReport(
                id = rel.report.id,
                articleId = rel.report.articleId,
                totalScore = rel.report.totalScore,
                maxScore = rel.report.maxScore,
                checks = rel.checks.map { c ->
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
                    json.decodeFromString<List<SeoCategoryBreakdown>>(rel.report.categoryBreakdownsJson)
                }.getOrDefault(emptyList()),
                textMetrics = runCatching {
                    json.decodeFromString<MultilingualTextMetrics>(rel.report.textMetricsJson)
                }.getOrDefault(MultilingualTextMetrics()),
                analyzedAt = rel.report.analyzedAt
            )
        }
        val revisions = articleDao.getAllRevisionsOnce().map {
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

        val bundle = BackupBundle(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            articles = articles,
            seoReports = reports,
            revisions = revisions
        )
        return json.encodeToString(bundle)
    }

    fun exportArticleAsHtmlDocument(article: Article): String {
        val title = escapeHtml(article.seoTitle.ifBlank { article.title })
        val desc = escapeHtml(article.metaDescription)
        val safeCanonicalRaw = RichTextHtmlConverter.sanitizeHrefUrl(article.canonicalUrl)
            ?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
            .orEmpty()
        val canonical = escapeHtml(safeCanonicalRaw)
        val robots = escapeHtml(article.robotsMeta.ifBlank { "index, follow" })
        val sanitizedBody = RichTextHtmlConverter.sanitizeForSafePreview(article.htmlContent)

        return """
            <!DOCTYPE html>
            <html lang="${if (article.detectedLanguage.name == "BENGALI") "bn" else "en"}">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$title</title>
              <meta name="description" content="$desc" />
              <meta name="robots" content="$robots" />
              ${if (canonical.isNotBlank()) """<link rel="canonical" href="$canonical" />""" else ""}
            </head>
            <body>
              <article>
                <h1>${escapeHtml(article.title)}</h1>
                $sanitizedBody
              </article>
            </body>
            </html>
        """.trimIndent()
    }

    suspend fun previewBackupImport(rawJson: String): Result<Pair<BackupBundle, BackupImportPreview>> =
        runCatching {
            val bundle = json.decodeFromString<BackupBundle>(rawJson)
            require(bundle.schemaVersion >= 1) { "Unsupported backup schema version." }
            val existingIds = articleDao.getAllArticlesOnce().map { it.id }.toSet()
            val conflicts = bundle.articles.map { it.id }.filter { it in existingIds }
            val preview = BackupImportPreview(
                schemaVersion = bundle.schemaVersion,
                exportedAt = bundle.exportedAt,
                totalArticles = bundle.articles.size,
                conflictingArticleIds = conflicts,
                newArticleCount = bundle.articles.size - conflicts.size,
                totalReports = bundle.seoReports.size
            )
            bundle to preview
        }

    suspend fun applyBackupImport(
        bundle: BackupBundle,
        overwriteExisting: Boolean
    ): Int {
        val existingIds = articleDao.getAllArticlesOnce().map { it.id }.toSet()
        val toInsert = if (overwriteExisting) {
            bundle.articles
        } else {
            bundle.articles.filter { it.id !in existingIds }
        }
        val insertedIds = toInsert.map { it.id }.toSet()
        if (toInsert.isNotEmpty()) {
            articleDao.upsertArticles(toInsert.map(ArticleMapper::toEntity))
        }

        for (report in bundle.seoReports) {
            if (report.articleId !in insertedIds) continue
            seoReportDao.saveFullReport(
                report = SeoReportEntity(
                    id = report.id,
                    articleId = report.articleId,
                    totalScore = report.totalScore,
                    maxScore = report.maxScore,
                    categoryBreakdownsJson = json.encodeToString(report.categoryBreakdowns),
                    textMetricsJson = json.encodeToString(report.textMetrics),
                    analyzedAt = report.analyzedAt
                ),
                checks = report.checks.map { c ->
                    SeoCheckResultEntity(
                        id = UuidUtils.newId(),
                        reportId = report.id,
                        checkId = c.checkId,
                        checkName = c.checkName,
                        category = c.category,
                        description = c.description,
                        status = c.status,
                        earnedPoints = c.earnedPoints,
                        maxPoints = c.maxPoints,
                        suggestedImprovement = c.suggestedImprovement
                    )
                }
            )
        }

        for (rev in bundle.revisions) {
            if (rev.articleId !in insertedIds) continue
            articleDao.insertRevision(
                ArticleRevisionEntity(
                    id = rev.id,
                    articleId = rev.articleId,
                    title = rev.title,
                    htmlContent = rev.htmlContent,
                    seoScore = rev.seoScore,
                    summaryNote = rev.summaryNote,
                    createdAt = rev.createdAt
                )
            )
        }
        return toInsert.size
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}

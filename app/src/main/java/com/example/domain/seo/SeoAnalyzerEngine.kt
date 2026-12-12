package com.example.domain.seo

import com.example.core.common.UuidUtils
import com.example.domain.model.Article
import com.example.domain.model.ScoringConfig
import com.example.domain.model.SeoCategory
import com.example.domain.model.SeoCategoryBreakdown
import com.example.domain.model.SeoCheckResult
import com.example.domain.model.SeoReport
import com.example.domain.text.MultilingualTextProcessor
import org.jsoup.Jsoup
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class SeoAnalyzerEngine @Inject constructor(
    private val textProcessor: MultilingualTextProcessor
) {
    private val analyzers: List<SeoAnalyzer> = listOf(
        TitleAnalyzer(),
        MetaDescriptionAnalyzer(),
        FocusKeywordAnalyzer(),
        KeywordDensityAnalyzer(),
        KeywordPlacementAnalyzer(),
        HeadingStructureAnalyzer(),
        ContentStructureAnalyzer(),
        ParagraphAnalyzer(),
        SentenceAnalyzer(),
        ReadabilityAnalyzer(),
        InternalLinkAnalyzer(),
        ExternalLinkAnalyzer(),
        ImageAltAnalyzer(),
        UrlSlugAnalyzer(),
        CanonicalUrlAnalyzer(),
        TechnicalSeoAnalyzer()
    )

    fun analyze(article: Article, config: ScoringConfig = ScoringConfig()): SeoReport {
        val html = article.htmlContent
        val plainText = textProcessor.extractPlainTextFromHtml(html)
            .ifBlank { textProcessor.normalize(article.plainTextContent) }
        val doc = Jsoup.parseBodyFragment(html)
        val metrics = textProcessor.computeMetrics(
            htmlOrPlainText = if (html.contains("<")) html else plainText,
            isHtml = html.contains("<")
        )
        val headings = textProcessor.extractHeadings(html)
        val paragraphs = textProcessor.detectParagraphs(
            if (html.contains("<")) html else plainText,
            isHtml = html.contains("<")
        )
        val sentences = textProcessor.segmentSentences(plainText)

        val ctx = AnalysisContext(
            article = article,
            config = config,
            plainText = plainText,
            document = doc,
            metrics = metrics,
            headings = headings,
            paragraphs = paragraphs,
            sentences = sentences
        )

        val rawChecks = analyzers.flatMap { it.analyze(ctx, textProcessor) }

        // Scale each category's raw check points proportionally to the user's configured category weight
        val scaledChecks = mutableListOf<SeoCheckResult>()
        val breakdowns = mutableListOf<SeoCategoryBreakdown>()

        for (category in SeoCategory.entries) {
            val categoryChecks = rawChecks.filter { it.category == category }
            val configuredWeight = config.weightFor(category).toDouble()
            val rawMax = categoryChecks.sumOf { it.maxPoints }

            val scaledCategoryChecks = if (rawMax > 0.0) {
                val factor = configuredWeight / rawMax
                categoryChecks.map { chk ->
                    chk.copy(
                        earnedPoints = ((chk.earnedPoints * factor) * 100.0).roundToInt() / 100.0,
                        maxPoints = ((chk.maxPoints * factor) * 100.0).roundToInt() / 100.0
                    )
                }
            } else {
                categoryChecks
            }
            scaledChecks.addAll(scaledCategoryChecks)
            val earnedCat = scaledCategoryChecks.sumOf { it.earnedPoints }
            breakdowns.add(
                SeoCategoryBreakdown(
                    category = category,
                    earnedPoints = (earnedCat * 10.0).roundToInt() / 10.0,
                    maxPoints = configuredWeight
                )
            )
        }

        val maxTotal = maxOf(1, config.totalWeight)
        val rawEarnedTotal = breakdowns.sumOf { it.earnedPoints }
        val normalizedScore = ((rawEarnedTotal / maxTotal) * 100.0).roundToInt().coerceIn(0, 100)

        return SeoReport(
            id = UuidUtils.newId(),
            articleId = article.id,
            totalScore = normalizedScore,
            maxScore = 100,
            checks = scaledChecks,
            categoryBreakdowns = breakdowns,
            textMetrics = metrics,
            analyzedAt = System.currentTimeMillis()
        )
    }
}

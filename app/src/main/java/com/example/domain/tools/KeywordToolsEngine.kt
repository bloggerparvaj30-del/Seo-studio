package com.example.domain.tools

import com.example.domain.model.Article
import com.example.domain.model.KeywordAnalysisReport
import com.example.domain.model.KeywordOccurrence
import com.example.domain.text.MultilingualTextProcessor
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class KeywordToolsEngine @Inject constructor(
    private val textProcessor: MultilingualTextProcessor
) {

    fun analyzeKeywords(article: Article): KeywordAnalysisReport {
        val plainText = textProcessor.extractPlainTextFromHtml(article.htmlContent)
            .ifBlank { article.plainTextContent }
        val totalWords = textProcessor.countWords(plainText)
        val paragraphs = textProcessor.detectParagraphs(
            if (article.htmlContent.contains("<")) article.htmlContent else plainText,
            isHtml = article.htmlContent.contains("<")
        )
        val headings = textProcessor.extractHeadings(article.htmlContent)
        val firstPara = paragraphs.firstOrNull().orEmpty()

        fun inspectKeyword(kw: String): KeywordOccurrence? {
            val trimmed = kw.trim()
            if (trimmed.isEmpty()) return null
            val exact = textProcessor.countExactKeywordMatches(plainText, trimmed)
            val partial = textProcessor.countPartialKeywordMatches(plainText, trimmed)
            val kwWordCount = maxOf(1, textProcessor.tokenize(trimmed).size)
            val density = if (totalWords > 0) {
                ((exact * kwWordCount * 100.0) / totalWords * 100).roundToInt() / 100.0
            } else 0.0

            // Split plainText into 4 quartiles for distribution reporting
            val tokens = textProcessor.tokenize(plainText)
            val buckets = if (tokens.isEmpty()) {
                listOf(0, 0, 0, 0)
            } else {
                val quarterSize = maxOf(1, tokens.size / 4)
                (0..3).map { q ->
                    val start = q * quarterSize
                    val end = if (q == 3) tokens.size else minOf(tokens.size, (q + 1) * quarterSize)
                    if (start >= end) 0 else {
                        val slice = tokens.subList(start, end).joinToString(" ") { it.text }
                        textProcessor.countExactKeywordMatches(slice, trimmed)
                    }
                }
            }

            return KeywordOccurrence(
                keyword = trimmed,
                exactCount = exact,
                partialCount = partial,
                densityPercent = density,
                inSeoTitle = textProcessor.countExactKeywordMatches(article.seoTitle, trimmed) > 0,
                inArticleTitle = textProcessor.countExactKeywordMatches(article.title, trimmed) > 0,
                inMetaDescription = textProcessor.countExactKeywordMatches(article.metaDescription, trimmed) > 0,
                inUrlSlug = textProcessor.countExactKeywordMatches(article.slug.replace('-', ' '), trimmed) > 0,
                inFirstParagraph = textProcessor.countExactKeywordMatches(firstPara, trimmed) > 0,
                inHeadingsCount = headings.count { textProcessor.countExactKeywordMatches(it.text, trimmed) > 0 },
                distributionBuckets = buckets
            )
        }

        val focus = inspectKeyword(article.focusKeyword)
        val secondary = article.secondaryKeywords.mapNotNull { inspectKeyword(it) }
        val topTerms = textProcessor.calculateKeywordFrequency(plainText, excludeStopwords = true).take(15)

        val notes = buildList {
            add("Offline analysis only. Search volume, CPC, and keyword difficulty are intentionally omitted when no supported external keyword API is connected.")
            if (focus != null && focus.exactCount == 0) {
                add("Focus keyword \"${focus.keyword}\" has 0 exact matches in the article body.")
            }
            if (focus != null && focus.distributionBuckets.count { it > 0 } <= 1 && focus.exactCount >= 2) {
                add("Focus keyword occurrences are clustered in one section; distribute topic references naturally across sections.")
            }
        }

        return KeywordAnalysisReport(
            focusKeyword = focus,
            secondaryKeywords = secondary,
            topTerms = topTerms,
            totalWords = totalWords,
            notes = notes
        )
    }
}

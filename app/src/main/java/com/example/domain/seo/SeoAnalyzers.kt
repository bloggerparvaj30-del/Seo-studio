package com.example.domain.seo

import com.example.domain.editor.RichTextHtmlConverter
import com.example.domain.model.Article
import com.example.domain.model.CheckStatus
import com.example.domain.model.MultilingualTextMetrics
import com.example.domain.model.ScoringConfig
import com.example.domain.model.SeoCategory
import com.example.domain.model.SeoCheckResult
import com.example.domain.text.HeadingNode
import com.example.domain.text.MultilingualTextProcessor
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI
import kotlin.math.roundToInt

data class AnalysisContext(
    val article: Article,
    val config: ScoringConfig,
    val plainText: String,
    val document: Document,
    val metrics: MultilingualTextMetrics,
    val headings: List<HeadingNode>,
    val paragraphs: List<String>,
    val sentences: List<String>
)

interface SeoAnalyzer {
    val id: String
    fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult>
}

// 1. Title Analyzer
class TitleAnalyzer : SeoAnalyzer {
    override val id = "title_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val effectiveTitle = ctx.article.seoTitle.ifBlank { ctx.article.title }.trim()
        val len = textProcessor.countGraphemeUnits(effectiveTitle)
        val kw = ctx.article.focusKeyword.trim()
        val results = mutableListOf<SeoCheckResult>()

        val lengthCheck = when {
            effectiveTitle.isEmpty() -> SeoCheckResult(
                checkId = "title_present",
                checkName = "SEO Title Presence & Length",
                category = SeoCategory.SEO_TITLE,
                description = "Checks if an article or SEO title is set and fits search snippet widths.",
                status = CheckStatus.ERROR,
                earnedPoints = 0.0,
                maxPoints = 6.0,
                suggestedImprovement = "Add a clear, descriptive SEO Title (${ctx.config.minTitleLength}–${ctx.config.maxTitleLength} characters)."
            )
            len in ctx.config.minTitleLength..ctx.config.maxTitleLength -> SeoCheckResult(
                checkId = "title_present",
                checkName = "SEO Title Presence & Length",
                category = SeoCategory.SEO_TITLE,
                description = "Checks if an article or SEO title is set and fits search snippet widths.",
                status = CheckStatus.PASS,
                earnedPoints = 6.0,
                maxPoints = 6.0,
                suggestedImprovement = "Title length ($len chars) fits search snippet guidelines well."
            )
            len < ctx.config.minTitleLength -> SeoCheckResult(
                checkId = "title_present",
                checkName = "SEO Title Presence & Length",
                category = SeoCategory.SEO_TITLE,
                description = "Checks if an article or SEO title is set and fits search snippet widths.",
                status = CheckStatus.WARNING,
                earnedPoints = 3.5,
                maxPoints = 6.0,
                suggestedImprovement = "Title is short ($len chars). Expand toward ${ctx.config.minTitleLength}–${ctx.config.maxTitleLength} characters for stronger context."
            )
            else -> SeoCheckResult(
                checkId = "title_present",
                checkName = "SEO Title Presence & Length",
                category = SeoCategory.SEO_TITLE,
                description = "Checks if an article or SEO title is set and fits search snippet widths.",
                status = CheckStatus.WARNING,
                earnedPoints = 4.0,
                maxPoints = 6.0,
                suggestedImprovement = "Title ($len chars) may be truncated in search results. Consider trimming under ${ctx.config.maxTitleLength} characters."
            )
        }
        results.add(lengthCheck)

        val kwCheck = if (kw.isBlank()) {
            SeoCheckResult(
                checkId = "title_keyword",
                checkName = "Topic Keyword in Title",
                category = SeoCategory.SEO_TITLE,
                description = "Checks whether the primary topic keyword appears naturally in the title.",
                status = CheckStatus.INFO,
                earnedPoints = 1.0,
                maxPoints = 4.0,
                suggestedImprovement = "Set a Focus Keyword to verify alignment with your SEO title."
            )
        } else if (textProcessor.countExactKeywordMatches(effectiveTitle, kw) > 0) {
            SeoCheckResult(
                checkId = "title_keyword",
                checkName = "Topic Keyword in Title",
                category = SeoCategory.SEO_TITLE,
                description = "Checks whether the primary topic keyword appears naturally in the title.",
                status = CheckStatus.PASS,
                earnedPoints = 4.0,
                maxPoints = 4.0,
                suggestedImprovement = "Primary keyword appears naturally in your SEO title."
            )
        } else {
            SeoCheckResult(
                checkId = "title_keyword",
                checkName = "Topic Keyword in Title",
                category = SeoCategory.SEO_TITLE,
                description = "Checks whether the primary topic keyword appears naturally in the title.",
                status = CheckStatus.WARNING,
                earnedPoints = 0.0,
                maxPoints = 4.0,
                suggestedImprovement = "Include \"$kw\" naturally in the SEO Title so readers immediately recognize the topic."
            )
        }
        results.add(kwCheck)
        return results
    }
}

// 2. Meta Description Analyzer
class MetaDescriptionAnalyzer : SeoAnalyzer {
    override val id = "meta_description_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val desc = ctx.article.metaDescription.trim()
        val len = textProcessor.countGraphemeUnits(desc)
        val kw = ctx.article.focusKeyword.trim()

        val lengthResult = when {
            desc.isEmpty() -> SeoCheckResult(
                checkId = "meta_desc_length",
                checkName = "Meta Description Presence & Length",
                category = SeoCategory.META_DESCRIPTION,
                description = "Evaluates meta description presence and summary length (${ctx.config.minMetaDescLength}–${ctx.config.maxMetaDescLength} chars).",
                status = CheckStatus.ERROR,
                earnedPoints = 0.0,
                maxPoints = 7.0,
                suggestedImprovement = "Write a compelling meta description summarizing the article in ${ctx.config.minMetaDescLength}–${ctx.config.maxMetaDescLength} characters."
            )
            len in ctx.config.minMetaDescLength..ctx.config.maxMetaDescLength -> SeoCheckResult(
                checkId = "meta_desc_length",
                checkName = "Meta Description Presence & Length",
                category = SeoCategory.META_DESCRIPTION,
                description = "Evaluates meta description presence and summary length (${ctx.config.minMetaDescLength}–${ctx.config.maxMetaDescLength} chars).",
                status = CheckStatus.PASS,
                earnedPoints = 7.0,
                maxPoints = 7.0,
                suggestedImprovement = "Meta description length ($len chars) is concise and informative."
            )
            len < ctx.config.minMetaDescLength -> SeoCheckResult(
                checkId = "meta_desc_length",
                checkName = "Meta Description Presence & Length",
                category = SeoCategory.META_DESCRIPTION,
                description = "Evaluates meta description presence and summary length.",
                status = CheckStatus.WARNING,
                earnedPoints = 4.0,
                maxPoints = 7.0,
                suggestedImprovement = "Meta description ($len chars) is brief. Aim for ${ctx.config.minMetaDescLength}–${ctx.config.maxMetaDescLength} characters."
            )
            else -> SeoCheckResult(
                checkId = "meta_desc_length",
                checkName = "Meta Description Presence & Length",
                category = SeoCategory.META_DESCRIPTION,
                description = "Evaluates meta description presence and summary length.",
                status = CheckStatus.WARNING,
                earnedPoints = 4.5,
                maxPoints = 7.0,
                suggestedImprovement = "Meta description ($len chars) exceeds ${ctx.config.maxMetaDescLength} chars and may clip in snippets."
            )
        }

        val kwResult = if (kw.isBlank()) {
            SeoCheckResult(
                checkId = "meta_desc_keyword",
                checkName = "Topic Alignment in Meta Description",
                category = SeoCategory.META_DESCRIPTION,
                description = "Checks if the summary reflects the focus topic.",
                status = CheckStatus.INFO,
                earnedPoints = 1.0,
                maxPoints = 3.0,
                suggestedImprovement = "Set a Focus Keyword to check summary topic alignment."
            )
        } else if (textProcessor.countExactKeywordMatches(desc, kw) > 0) {
            SeoCheckResult(
                checkId = "meta_desc_keyword",
                checkName = "Topic Alignment in Meta Description",
                category = SeoCategory.META_DESCRIPTION,
                description = "Checks if the summary reflects the focus topic.",
                status = CheckStatus.PASS,
                earnedPoints = 3.0,
                maxPoints = 3.0,
                suggestedImprovement = "Meta description clearly references the focus topic."
            )
        } else {
            SeoCheckResult(
                checkId = "meta_desc_keyword",
                checkName = "Topic Alignment in Meta Description",
                category = SeoCategory.META_DESCRIPTION,
                description = "Checks if the summary reflects the focus topic.",
                status = CheckStatus.WARNING,
                earnedPoints = 0.5,
                maxPoints = 3.0,
                suggestedImprovement = "Mention \"$kw\" naturally in the meta description to improve snippet clarity."
            )
        }
        return listOf(lengthResult, kwResult)
    }
}

// 3. Focus Keyword Analyzer
class FocusKeywordAnalyzer : SeoAnalyzer {
    override val id = "focus_keyword_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val kw = ctx.article.focusKeyword.trim()
        val kwTokens = textProcessor.tokenize(kw)
        val result = when {
            kw.isEmpty() -> SeoCheckResult(
                checkId = "focus_keyword_defined",
                checkName = "Focus Keyword Defined",
                category = SeoCategory.FOCUS_KEYWORD,
                description = "Checks whether a primary topic keyword is configured for editorial focus.",
                status = CheckStatus.ERROR,
                earnedPoints = 0.0,
                maxPoints = 8.0,
                suggestedImprovement = "Add a clear Focus Keyword (English or Bengali phrase) representing your core topic."
            )
            kwTokens.size >= 2 -> SeoCheckResult(
                checkId = "focus_keyword_defined",
                checkName = "Focus Keyword Defined",
                category = SeoCategory.FOCUS_KEYWORD,
                description = "Checks whether a primary topic keyword is configured for editorial focus.",
                status = CheckStatus.PASS,
                earnedPoints = 8.0,
                maxPoints = 8.0,
                suggestedImprovement = "Specific multi-word focus topic (\"$kw\") provides clear editorial focus."
            )
            else -> SeoCheckResult(
                checkId = "focus_keyword_defined",
                checkName = "Focus Keyword Defined",
                category = SeoCategory.FOCUS_KEYWORD,
                description = "Checks whether a primary topic keyword is configured for editorial focus.",
                status = CheckStatus.PASS,
                earnedPoints = 7.0,
                maxPoints = 8.0,
                suggestedImprovement = "Focus keyword \"$kw\" is set. Consider a 2–4 word phrase if targeting a narrower topic."
            )
        }
        return listOf(result)
    }
}

// 4. Keyword Density Analyzer (non-stuffing advisory, explicitly avoids rigid density dogma)
class KeywordDensityAnalyzer : SeoAnalyzer {
    override val id = "keyword_density_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val kw = ctx.article.focusKeyword.trim()
        if (kw.isEmpty() || ctx.metrics.wordCount == 0) {
            return listOf(
                SeoCheckResult(
                    checkId = "keyword_balance",
                    checkName = "Natural Keyword Usage",
                    category = SeoCategory.FOCUS_KEYWORD,
                    description = "Monitors topic coverage without encouraging keyword stuffing.",
                    status = CheckStatus.INFO,
                    earnedPoints = 0.0,
                    maxPoints = 7.0,
                    suggestedImprovement = "Add article text and a focus keyword to evaluate natural topic coverage."
                )
            )
        }
        val exact = textProcessor.countExactKeywordMatches(ctx.plainText, kw)
        val kwWordCount = maxOf(1, textProcessor.tokenize(kw).size)
        val density = (exact * kwWordCount * 100.0) / ctx.metrics.wordCount
        val rounded = (density * 100).roundToInt() / 100.0

        val res = when {
            exact == 0 -> SeoCheckResult(
                checkId = "keyword_balance",
                checkName = "Natural Keyword Usage",
                category = SeoCategory.FOCUS_KEYWORD,
                description = "Monitors topic coverage without encouraging keyword stuffing.",
                status = CheckStatus.ERROR,
                earnedPoints = 0.0,
                maxPoints = 7.0,
                suggestedImprovement = "The focus keyword \"$kw\" does not appear in the article body. Use it naturally where relevant."
            )
            density > 3.5 && exact >= 5 -> SeoCheckResult(
                checkId = "keyword_balance",
                checkName = "Natural Keyword Usage",
                category = SeoCategory.FOCUS_KEYWORD,
                description = "Monitors topic coverage without encouraging keyword stuffing.",
                status = CheckStatus.WARNING,
                earnedPoints = 3.5,
                maxPoints = 7.0,
                suggestedImprovement = "Keyword appears $exact times (~$rounded%). Ensure phrasing reads naturally for humans and avoid repetition."
            )
            else -> SeoCheckResult(
                checkId = "keyword_balance",
                checkName = "Natural Keyword Usage",
                category = SeoCategory.FOCUS_KEYWORD,
                description = "Monitors topic coverage without encouraging keyword stuffing.",
                status = CheckStatus.PASS,
                earnedPoints = 7.0,
                maxPoints = 7.0,
                suggestedImprovement = "Natural topic usage ($exact exact matches, ~$rounded% of words) with no signs of over-repetition."
            )
        }
        return listOf(res)
    }
}

// 5. Keyword Placement Analyzer
class KeywordPlacementAnalyzer : SeoAnalyzer {
    override val id = "keyword_placement_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val kw = ctx.article.focusKeyword.trim()
        if (kw.isEmpty()) {
            return listOf(
                SeoCheckResult(
                    checkId = "keyword_placement_intro",
                    checkName = "Keyword in Introduction & Headings",
                    category = SeoCategory.KEYWORD_PLACEMENT,
                    description = "Checks natural keyword presence in the opening paragraph, subheadings, and URL slug.",
                    status = CheckStatus.INFO,
                    earnedPoints = 0.0,
                    maxPoints = 10.0,
                    suggestedImprovement = "Set a Focus Keyword to check placement across intro, headings, and slug."
                )
            )
        }

        val firstPara = ctx.paragraphs.firstOrNull().orEmpty()
        val inIntro = textProcessor.countExactKeywordMatches(firstPara, kw) > 0
        val inHeadings = ctx.headings.any { textProcessor.countExactKeywordMatches(it.text, kw) > 0 }
        val slugNormalized = ctx.article.slug.replace('-', ' ')
        val inSlug = textProcessor.countExactKeywordMatches(slugNormalized, kw) > 0 ||
            (textProcessor.containsBengali(kw) && ctx.article.slug.isNotBlank())

        val introCheck = SeoCheckResult(
            checkId = "keyword_in_intro",
            checkName = "Keyword in Opening Paragraph",
            category = SeoCategory.KEYWORD_PLACEMENT,
            description = "Checks if the topic is introduced early in the first paragraph.",
            status = if (inIntro) CheckStatus.PASS else CheckStatus.WARNING,
            earnedPoints = if (inIntro) 4.0 else 0.0,
            maxPoints = 4.0,
            suggestedImprovement = if (inIntro) "Opening paragraph clearly introduces \"$kw\"." else "Introduce \"$kw\" naturally in your opening paragraph."
        )

        val headingCheck = SeoCheckResult(
            checkId = "keyword_in_headings",
            checkName = "Keyword in Subheadings",
            category = SeoCategory.KEYWORD_PLACEMENT,
            description = "Checks if at least one H1–H3 heading references the main topic.",
            status = if (inHeadings) CheckStatus.PASS else CheckStatus.WARNING,
            earnedPoints = if (inHeadings) 3.0 else 0.0,
            maxPoints = 3.0,
            suggestedImprovement = if (inHeadings) "Subheadings reinforce the main topic." else "Include \"$kw\" or a close variation in a relevant H2/H3 heading."
        )

        val slugCheck = SeoCheckResult(
            checkId = "keyword_in_slug",
            checkName = "Topic Reflected in URL Slug",
            category = SeoCategory.KEYWORD_PLACEMENT,
            description = "Checks if the URL slug aligns with the focus topic.",
            status = if (inSlug) CheckStatus.PASS else CheckStatus.INFO,
            earnedPoints = if (inSlug) 3.0 else 1.0,
            maxPoints = 3.0,
            suggestedImprovement = if (inSlug) "URL slug reflects the article topic cleanly." else "Align your URL slug with the focus keyword where appropriate."
        )
        return listOf(introCheck, headingCheck, slugCheck)
    }
}

// 6. Heading Structure Analyzer
class HeadingStructureAnalyzer : SeoAnalyzer {
    override val id = "heading_structure_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val h1Count = ctx.headings.count { it.level == 1 }
        val subheadingsCount = ctx.headings.count { it.level in 2..3 }
        val hasHierarchySkip = ctx.headings.zipWithNext().any { (a, b) -> b.level - a.level > 1 }

        val subheadingCheck = when {
            subheadingsCount >= 2 -> SeoCheckResult(
                checkId = "heading_subheadings",
                checkName = "Section Subheadings (H2/H3)",
                category = SeoCategory.HEADING_STRUCTURE,
                description = "Checks for H2/H3 sections that organize long-form content.",
                status = CheckStatus.PASS,
                earnedPoints = 6.0,
                maxPoints = 6.0,
                suggestedImprovement = "Found $subheadingsCount H2/H3 subheadings creating clear content sections."
            )
            subheadingsCount == 1 -> SeoCheckResult(
                checkId = "heading_subheadings",
                checkName = "Section Subheadings (H2/H3)",
                category = SeoCategory.HEADING_STRUCTURE,
                description = "Checks for H2/H3 sections that organize long-form content.",
                status = CheckStatus.WARNING,
                earnedPoints = 3.5,
                maxPoints = 6.0,
                suggestedImprovement = "Add more H2/H3 subheadings to break your article into scannable sections."
            )
            else -> SeoCheckResult(
                checkId = "heading_subheadings",
                checkName = "Section Subheadings (H2/H3)",
                category = SeoCategory.HEADING_STRUCTURE,
                description = "Checks for H2/H3 sections that organize long-form content.",
                status = CheckStatus.ERROR,
                earnedPoints = 0.0,
                maxPoints = 6.0,
                suggestedImprovement = "Add H2 and H3 headings to structure your content for readers and crawlers."
            )
        }

        val hierarchyCheck = when {
            h1Count > 1 -> SeoCheckResult(
                checkId = "heading_hierarchy",
                checkName = "Heading Hierarchy Integrity",
                category = SeoCategory.HEADING_STRUCTURE,
                description = "Checks for single/no duplicate H1 inside body and sequential heading levels.",
                status = CheckStatus.WARNING,
                earnedPoints = 2.0,
                maxPoints = 4.0,
                suggestedImprovement = "Multiple H1 headings ($h1Count) detected in body. Use H2/H3 for sub-sections since the post title typically renders as H1."
            )
            hasHierarchySkip -> SeoCheckResult(
                checkId = "heading_hierarchy",
                checkName = "Heading Hierarchy Integrity",
                category = SeoCategory.HEADING_STRUCTURE,
                description = "Checks for sequential heading levels without skipped tiers (e.g. H2 -> H4).",
                status = CheckStatus.WARNING,
                earnedPoints = 2.5,
                maxPoints = 4.0,
                suggestedImprovement = "Avoid skipping heading levels (e.g., jumping from H1 directly to H3 or H2 to H4)."
            )
            else -> SeoCheckResult(
                checkId = "heading_hierarchy",
                checkName = "Heading Hierarchy Integrity",
                category = SeoCategory.HEADING_STRUCTURE,
                description = "Checks for clean sequential heading levels.",
                status = CheckStatus.PASS,
                earnedPoints = 4.0,
                maxPoints = 4.0,
                suggestedImprovement = "Heading hierarchy is sequential and well-structured."
            )
        }
        return listOf(subheadingCheck, hierarchyCheck)
    }
}

// 7. Content Structure Analyzer
class ContentStructureAnalyzer : SeoAnalyzer {
    override val id = "content_structure_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val words = ctx.metrics.wordCount
        val minRec = ctx.config.minRecommendedWords
        val hasListsOrTables = ctx.document.select("ul, ol, table, blockquote").isNotEmpty()

        val depthCheck = when {
            words == 0 -> SeoCheckResult(
                checkId = "content_depth",
                checkName = "Article Content Depth",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Measures article word count against configured editorial baseline ($minRec+ words).",
                status = CheckStatus.ERROR,
                earnedPoints = 0.0,
                maxPoints = 4.0,
                suggestedImprovement = "Write article content (recommended $minRec+ words for thorough topic coverage)."
            )
            words >= minRec -> SeoCheckResult(
                checkId = "content_depth",
                checkName = "Article Content Depth",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Measures article word count against configured editorial baseline ($minRec+ words).",
                status = CheckStatus.PASS,
                earnedPoints = 4.0,
                maxPoints = 4.0,
                suggestedImprovement = "Article has $words words, meeting the $minRec-word editorial depth guideline."
            )
            words >= minRec / 2 -> SeoCheckResult(
                checkId = "content_depth",
                checkName = "Article Content Depth",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Measures article word count against configured editorial baseline.",
                status = CheckStatus.WARNING,
                earnedPoints = 2.5,
                maxPoints = 4.0,
                suggestedImprovement = "Current word count is $words. Consider expanding toward $minRec+ words with helpful detail."
            )
            else -> SeoCheckResult(
                checkId = "content_depth",
                checkName = "Article Content Depth",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Measures article word count against configured editorial baseline.",
                status = CheckStatus.ERROR,
                earnedPoints = 1.0,
                maxPoints = 4.0,
                suggestedImprovement = "Content is thin ($words words). Expand to at least $minRec words to cover user intent."
            )
        }

        val formattingCheck = if (hasListsOrTables) {
            SeoCheckResult(
                checkId = "content_formatting",
                checkName = "Structured Elements (Lists/Tables/Quotes)",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Checks for scannable elements like bullet lists, numbered steps, quotes, or tables.",
                status = CheckStatus.PASS,
                earnedPoints = 2.0,
                maxPoints = 2.0,
                suggestedImprovement = "Structured elements improve visual scannability."
            )
        } else {
            SeoCheckResult(
                checkId = "content_formatting",
                checkName = "Structured Elements (Lists/Tables/Quotes)",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Checks for scannable elements like bullet lists, numbered steps, quotes, or tables.",
                status = CheckStatus.INFO,
                earnedPoints = 0.5,
                maxPoints = 2.0,
                suggestedImprovement = "Consider adding a bulleted list, numbered steps, or summary table for easier scanning."
            )
        }
        return listOf(depthCheck, formattingCheck)
    }
}

// 8. Paragraph Analyzer
class ParagraphAnalyzer : SeoAnalyzer {
    override val id = "paragraph_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val longParagraphs = ctx.paragraphs.count { textProcessor.countWords(it) > 150 }
        val res = when {
            ctx.paragraphs.isEmpty() -> SeoCheckResult(
                checkId = "paragraph_length",
                checkName = "Paragraph Digestibility",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Detects overly dense paragraphs (>150 words).",
                status = CheckStatus.ERROR,
                earnedPoints = 0.0,
                maxPoints = 3.0,
                suggestedImprovement = "Add structured paragraphs to your article."
            )
            longParagraphs > 0 -> SeoCheckResult(
                checkId = "paragraph_length",
                checkName = "Paragraph Digestibility",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Detects overly dense paragraphs (>150 words).",
                status = CheckStatus.WARNING,
                earnedPoints = 1.5,
                maxPoints = 3.0,
                suggestedImprovement = "$longParagraphs paragraph(s) exceed 150 words. Split long blocks into shorter paragraphs for mobile readers."
            )
            else -> SeoCheckResult(
                checkId = "paragraph_length",
                checkName = "Paragraph Digestibility",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Detects overly dense paragraphs (>150 words).",
                status = CheckStatus.PASS,
                earnedPoints = 3.0,
                maxPoints = 3.0,
                suggestedImprovement = "All ${ctx.paragraphs.size} paragraphs are concise and mobile-friendly."
            )
        }
        return listOf(res)
    }
}

// 9. Sentence Analyzer
class SentenceAnalyzer : SeoAnalyzer {
    override val id = "sentence_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val sentences = ctx.sentences
        if (sentences.isEmpty()) {
            return listOf(
                SeoCheckResult(
                    checkId = "sentence_clarity",
                    checkName = "Sentence Length Balance",
                    category = SeoCategory.CONTENT_STRUCTURE,
                    description = "Measures ratio of overly long sentences (>25 words).",
                    status = CheckStatus.INFO,
                    earnedPoints = 0.0,
                    maxPoints = 3.0,
                    suggestedImprovement = "Add sentences to analyze pacing."
                )
            )
        }
        val longCount = sentences.count { textProcessor.countWords(it) > 25 }
        val ratio = longCount.toDouble() / sentences.size
        val pct = (ratio * 100).roundToInt()

        val res = when {
            ratio <= 0.25 -> SeoCheckResult(
                checkId = "sentence_clarity",
                checkName = "Sentence Length Balance",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Measures ratio of overly long sentences (>25 words).",
                status = CheckStatus.PASS,
                earnedPoints = 3.0,
                maxPoints = 3.0,
                suggestedImprovement = "Sentence pacing is crisp ($pct% long sentences)."
            )
            ratio <= 0.45 -> SeoCheckResult(
                checkId = "sentence_clarity",
                checkName = "Sentence Length Balance",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Measures ratio of overly long sentences (>25 words).",
                status = CheckStatus.WARNING,
                earnedPoints = 1.5,
                maxPoints = 3.0,
                suggestedImprovement = "$pct% of sentences exceed 25 words. Shorten complex sentences for clarity."
            )
            else -> SeoCheckResult(
                checkId = "sentence_clarity",
                checkName = "Sentence Length Balance",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Measures ratio of overly long sentences (>25 words).",
                status = CheckStatus.WARNING,
                earnedPoints = 0.5,
                maxPoints = 3.0,
                suggestedImprovement = "Over $pct% of sentences exceed 25 words. Break long sentences into clearer statements."
            )
        }
        return listOf(res)
    }
}

// 10. Readability Analyzer
class ReadabilityAnalyzer : SeoAnalyzer {
    override val id = "readability_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val score = ctx.metrics.readabilityScore
        val label = ctx.metrics.readabilityLabel
        val res = when {
            ctx.metrics.wordCount == 0 -> SeoCheckResult(
                checkId = "readability_score",
                checkName = "Multilingual Readability (${ctx.metrics.detectedLanguage.name})",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Evaluates readability for Bengali and English prose.",
                status = CheckStatus.INFO,
                earnedPoints = 0.0,
                maxPoints = 3.0,
                suggestedImprovement = "Write article content to compute multilingual readability."
            )
            score >= 50.0 -> SeoCheckResult(
                checkId = "readability_score",
                checkName = "Multilingual Readability (${ctx.metrics.detectedLanguage.name})",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Evaluates readability for Bengali and English prose.",
                status = CheckStatus.PASS,
                earnedPoints = 3.0,
                maxPoints = 3.0,
                suggestedImprovement = "Readability score $score ($label) is accessible for general readers."
            )
            else -> SeoCheckResult(
                checkId = "readability_score",
                checkName = "Multilingual Readability (${ctx.metrics.detectedLanguage.name})",
                category = SeoCategory.CONTENT_STRUCTURE,
                description = "Evaluates readability for Bengali and English prose.",
                status = CheckStatus.WARNING,
                earnedPoints = 1.5,
                maxPoints = 3.0,
                suggestedImprovement = "Readability score is $score ($label). Use shorter sentences and simpler phrasing where possible."
            )
        }
        return listOf(res)
    }
}

// 11. Internal Link Analyzer
class InternalLinkAnalyzer : SeoAnalyzer {
    override val id = "internal_link_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val canonicalHost = runCatching { URI(ctx.article.canonicalUrl).host.orEmpty().lowercase() }.getOrDefault("")
        val anchors = ctx.document.select("a[href]")
        val internalCount = anchors.count { a ->
            val href = a.attr("href").trim()
            href.startsWith("/") || href.startsWith("#") ||
                (canonicalHost.isNotEmpty() && href.lowercase().contains(canonicalHost))
        }

        val res = if (internalCount > 0) {
            SeoCheckResult(
                checkId = "internal_links",
                checkName = "Internal Linking",
                category = SeoCategory.LINK_OPTIMIZATION,
                description = "Checks for internal/relative links connecting related content.",
                status = CheckStatus.PASS,
                earnedPoints = 5.0,
                maxPoints = 5.0,
                suggestedImprovement = "Found $internalCount internal link(s) supporting site navigation."
            )
        } else {
            SeoCheckResult(
                checkId = "internal_links",
                checkName = "Internal Linking",
                category = SeoCategory.LINK_OPTIMIZATION,
                description = "Checks for internal/relative links connecting related content.",
                status = CheckStatus.WARNING,
                earnedPoints = 0.0,
                maxPoints = 5.0,
                suggestedImprovement = "Add at least 1 internal link to a related article or category on your blog."
            )
        }
        return listOf(res)
    }
}

// 12. External Link Analyzer
class ExternalLinkAnalyzer : SeoAnalyzer {
    override val id = "external_link_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val canonicalHost = runCatching { URI(ctx.article.canonicalUrl).host.orEmpty().lowercase() }.getOrDefault("")
        val anchors = ctx.document.select("a[href]")
        val externalLinks = anchors.filter { a ->
            val href = a.attr("href").trim().lowercase()
            (href.startsWith("https://") || href.startsWith("http://")) &&
                (canonicalHost.isEmpty() || !href.contains(canonicalHost))
        }
        val emptyAnchorText = anchors.count { it.text().isBlank() }

        val res = when {
            externalLinks.isEmpty() -> SeoCheckResult(
                checkId = "external_links",
                checkName = "External Reference Links",
                category = SeoCategory.LINK_OPTIMIZATION,
                description = "Checks for credible outbound citations with descriptive anchor text.",
                status = CheckStatus.INFO,
                earnedPoints = 1.5,
                maxPoints = 5.0,
                suggestedImprovement = "Consider linking to 1–2 authoritative external sources to back up facts."
            )
            emptyAnchorText > 0 -> SeoCheckResult(
                checkId = "external_links",
                checkName = "External Reference Links",
                category = SeoCategory.LINK_OPTIMIZATION,
                description = "Checks for credible outbound citations with descriptive anchor text.",
                status = CheckStatus.WARNING,
                earnedPoints = 3.0,
                maxPoints = 5.0,
                suggestedImprovement = "Found ${externalLinks.size} external link(s), but $emptyAnchorText link(s) lack descriptive anchor text."
            )
            else -> SeoCheckResult(
                checkId = "external_links",
                checkName = "External Reference Links",
                category = SeoCategory.LINK_OPTIMIZATION,
                description = "Checks for credible outbound citations with descriptive anchor text.",
                status = CheckStatus.PASS,
                earnedPoints = 5.0,
                maxPoints = 5.0,
                suggestedImprovement = "Found ${externalLinks.size} external reference link(s) with descriptive anchor text."
            )
        }
        return listOf(res)
    }
}

// 13. Image ALT Analyzer
class ImageAltAnalyzer : SeoAnalyzer {
    override val id = "image_alt_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val images = ctx.document.select("img")
        val hasFeatured = ctx.article.featuredImageUri.isNotBlank()
        val featuredHasAlt = ctx.article.featuredImageAlt.isNotBlank()
        val totalImages = images.size + if (hasFeatured) 1 else 0

        if (totalImages == 0) {
            return listOf(
                SeoCheckResult(
                    checkId = "image_presence_alt",
                    checkName = "Images & ALT Attributes",
                    category = SeoCategory.IMAGE_OPTIMIZATION,
                    description = "Checks for visual media and accessible descriptive ALT text.",
                    status = CheckStatus.WARNING,
                    earnedPoints = 2.0,
                    maxPoints = 10.0,
                    suggestedImprovement = "Add a featured image or inline image with descriptive ALT text."
                )
            )
        }

        val missingInlineAlt = images.count { it.attr("alt").isBlank() }
        val missingFeaturedAlt = if (hasFeatured && !featuredHasAlt) 1 else 0
        val totalMissing = missingInlineAlt + missingFeaturedAlt

        val res = if (totalMissing == 0) {
            SeoCheckResult(
                checkId = "image_presence_alt",
                checkName = "Images & ALT Attributes",
                category = SeoCategory.IMAGE_OPTIMIZATION,
                description = "Checks for visual media and accessible descriptive ALT text.",
                status = CheckStatus.PASS,
                earnedPoints = 10.0,
                maxPoints = 10.0,
                suggestedImprovement = "All $totalImages image(s) include descriptive ALT text for accessibility and image search."
            )
        } else {
            SeoCheckResult(
                checkId = "image_presence_alt",
                checkName = "Images & ALT Attributes",
                category = SeoCategory.IMAGE_OPTIMIZATION,
                description = "Checks for visual media and accessible descriptive ALT text.",
                status = CheckStatus.ERROR,
                earnedPoints = 3.0,
                maxPoints = 10.0,
                suggestedImprovement = "$totalMissing of $totalImages image(s) are missing ALT text. Describe each image clearly."
            )
        }
        return listOf(res)
    }
}

// 14. URL Slug Analyzer
class UrlSlugAnalyzer : SeoAnalyzer {
    override val id = "url_slug_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val slug = ctx.article.slug.trim()
        val isClean = slug.isNotEmpty() && !slug.contains(' ') && !slug.contains("--") && slug.length <= 75
        val res = when {
            slug.isEmpty() -> SeoCheckResult(
                checkId = "url_slug",
                checkName = "Clean URL Slug",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Validates URL slug readability, length, and hyphen formatting.",
                status = CheckStatus.ERROR,
                earnedPoints = 0.0,
                maxPoints = 4.0,
                suggestedImprovement = "Set a concise, hyphen-separated URL slug (e.g., seo-guide-android)."
            )
            isClean -> SeoCheckResult(
                checkId = "url_slug",
                checkName = "Clean URL Slug",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Validates URL slug readability, length, and hyphen formatting.",
                status = CheckStatus.PASS,
                earnedPoints = 4.0,
                maxPoints = 4.0,
                suggestedImprovement = "URL slug \"/$slug\" is clean and concise."
            )
            else -> SeoCheckResult(
                checkId = "url_slug",
                checkName = "Clean URL Slug",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Validates URL slug readability, length, and hyphen formatting.",
                status = CheckStatus.WARNING,
                earnedPoints = 2.0,
                maxPoints = 4.0,
                suggestedImprovement = "Remove spaces or extra hyphens and keep slug under 75 characters."
            )
        }
        return listOf(res)
    }
}

// 15. Canonical URL Analyzer
class CanonicalUrlAnalyzer : SeoAnalyzer {
    override val id = "canonical_url_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val canonical = ctx.article.canonicalUrl.trim()
        val res = when {
            canonical.isEmpty() -> SeoCheckResult(
                checkId = "canonical_url",
                checkName = "Canonical URL",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Checks if a valid HTTPS canonical URL is configured when cross-posting.",
                status = CheckStatus.INFO,
                earnedPoints = 2.0,
                maxPoints = 3.0,
                suggestedImprovement = "Optional: Set an HTTPS canonical URL if cross-posting across Blogger and WordPress."
            )
            canonical.startsWith("https://") && runCatching { URI(canonical).host != null }.getOrDefault(false) -> SeoCheckResult(
                checkId = "canonical_url",
                checkName = "Canonical URL",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Checks if a valid HTTPS canonical URL is configured.",
                status = CheckStatus.PASS,
                earnedPoints = 3.0,
                maxPoints = 3.0,
                suggestedImprovement = "Valid HTTPS canonical URL configured."
            )
            else -> SeoCheckResult(
                checkId = "canonical_url",
                checkName = "Canonical URL",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Checks if a valid HTTPS canonical URL is configured.",
                status = CheckStatus.WARNING,
                earnedPoints = 1.0,
                maxPoints = 3.0,
                suggestedImprovement = "Canonical URL should be a full https:// address."
            )
        }
        return listOf(res)
    }
}

// 16. Technical SEO Analyzer
class TechnicalSeoAnalyzer : SeoAnalyzer {
    override val id = "technical_seo_analyzer"
    override fun analyze(ctx: AnalysisContext, textProcessor: MultilingualTextProcessor): List<SeoCheckResult> {
        val robots = ctx.article.robotsMeta.lowercase().trim()
        val validation = RichTextHtmlConverter.validateHtml(ctx.article.htmlContent)

        val res = when {
            robots.contains("noindex") -> SeoCheckResult(
                checkId = "technical_robots_html",
                checkName = "Robots Meta & HTML Validity",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Checks robots indexability directive and valid HTML tag structure.",
                status = CheckStatus.WARNING,
                earnedPoints = 1.0,
                maxPoints = 3.0,
                suggestedImprovement = "Robots meta contains 'noindex'. Remove 'noindex' if you want search engines to index this article."
            )
            !validation.isValid -> SeoCheckResult(
                checkId = "technical_robots_html",
                checkName = "Robots Meta & HTML Validity",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Checks robots indexability directive and valid HTML tag structure.",
                status = CheckStatus.ERROR,
                earnedPoints = 1.0,
                maxPoints = 3.0,
                suggestedImprovement = "HTML markup issue: ${validation.errors.firstOrNull() ?: "Check unclosed tags in HTML mode."}"
            )
            else -> SeoCheckResult(
                checkId = "technical_robots_html",
                checkName = "Robots Meta & HTML Validity",
                category = SeoCategory.TECHNICAL_SEO,
                description = "Checks robots indexability directive and valid HTML tag structure.",
                status = CheckStatus.PASS,
                earnedPoints = 3.0,
                maxPoints = 3.0,
                suggestedImprovement = "Indexable robots setting and valid HTML markup confirmed."
            )
        }
        return listOf(res)
    }
}

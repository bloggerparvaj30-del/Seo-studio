package com.example.domain.tools

import com.example.domain.model.Article
import com.example.domain.model.ScoringConfig
import com.example.domain.model.TechnicalSeoReport
import com.example.domain.seo.AnalysisContext
import com.example.domain.seo.CanonicalUrlAnalyzer
import com.example.domain.seo.TechnicalSeoAnalyzer
import com.example.domain.seo.UrlSlugAnalyzer
import com.example.domain.text.MultilingualTextProcessor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jsoup.Jsoup
import javax.inject.Inject
import javax.inject.Singleton

enum class SchemaTemplateType(val label: String) {
    ARTICLE("Article"),
    BLOG_POSTING("BlogPosting"),
    FAQ_PAGE("FAQPage"),
    HOW_TO("HowTo")
}

@Singleton
class TechnicalSeoEngine @Inject constructor(
    private val textProcessor: MultilingualTextProcessor
) {
    private val json = Json { ignoreUnknownKeys = false }

    fun analyzeOffline(article: Article, rawFullHtml: String = article.htmlContent): TechnicalSeoReport {
        val doc = Jsoup.parse(rawFullHtml)
        val plain = textProcessor.extractPlainTextFromHtml(article.htmlContent)
        val metrics = textProcessor.computeMetrics(article.htmlContent, isHtml = true)
        val ctx = AnalysisContext(
            article = article,
            config = ScoringConfig(),
            plainText = plain,
            document = doc,
            metrics = metrics,
            headings = textProcessor.extractHeadings(article.htmlContent),
            paragraphs = textProcessor.detectParagraphs(article.htmlContent, isHtml = true),
            sentences = textProcessor.segmentSentences(plain)
        )

        val slugCheck = UrlSlugAnalyzer().analyze(ctx, textProcessor).first()
        val canonicalCheck = CanonicalUrlAnalyzer().analyze(ctx, textProcessor).first()
        val robotsCheck = TechnicalSeoAnalyzer().analyze(ctx, textProcessor).first()

        val ogTags = linkedMapOf<String, String>()
        val twitterTags = linkedMapOf<String, String>()
        val metaTags = linkedMapOf<String, String>()

        doc.select("meta").forEach { meta ->
            val prop = meta.attr("property").trim()
            val name = meta.attr("name").trim()
            val content = meta.attr("content").trim()
            if (prop.startsWith("og:", ignoreCase = true)) {
                ogTags[prop] = content
            } else if (name.startsWith("twitter:", ignoreCase = true)) {
                twitterTags[name] = content
            } else if (name.isNotEmpty()) {
                metaTags[name] = content
            }
        }

        val jsonLdBlocks = doc.select("script[type=application/ld+json]")
            .map { it.data().trim() }
            .filter { it.isNotEmpty() }

        val jsonLdErrors = mutableListOf<String>()
        jsonLdBlocks.forEachIndexed { idx, block ->
            val validation = validateJsonLd(block)
            if (validation != null) {
                jsonLdErrors.add("Block #${idx + 1}: $validation")
            }
        }

        return TechnicalSeoReport(
            slugCheck = slugCheck,
            canonicalCheck = canonicalCheck,
            robotsCheck = robotsCheck,
            openGraphTags = ogTags,
            twitterCardTags = twitterTags,
            jsonLdBlocks = jsonLdBlocks,
            jsonLdValid = jsonLdErrors.isEmpty(),
            jsonLdErrors = jsonLdErrors,
            metaTagsFound = metaTags
        )
    }

    fun validateJsonLd(rawJsonLd: String): String? {
        if (rawJsonLd.isBlank()) return "JSON-LD block is empty."
        return try {
            val element = json.parseToJsonElement(rawJsonLd)
            when (element) {
                is JsonObject -> {
                    if (!element.containsKey("@context")) return "Missing '@context' property."
                    if (!element.containsKey("@type")) return "Missing '@type' property."
                    null
                }
                is JsonArray -> {
                    if (element.isEmpty()) "JSON-LD array is empty." else null
                }
                else -> "JSON-LD root must be a JSON object or array."
            }
        } catch (e: Exception) {
            "Invalid JSON syntax: ${e.message ?: "Parse error"}"
        }
    }

    fun generateSchemaMarkup(
        type: SchemaTemplateType,
        article: Article,
        authorName: String = "Author",
        publisherName: String = "Publisher"
    ): String {
        val headline = escapeJson(article.seoTitle.ifBlank { article.title }.ifBlank { "Article Title" })
        val desc = escapeJson(article.metaDescription.ifBlank { "Article summary" })
        val url = escapeJson(article.canonicalUrl.ifBlank { "https://example.com/${article.slug}" })
        val image = escapeJson(article.featuredImageUri)

        return when (type) {
            SchemaTemplateType.ARTICLE, SchemaTemplateType.BLOG_POSTING -> """
                <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "${if (type == SchemaTemplateType.BLOG_POSTING) "BlogPosting" else "Article"}",
                  "headline": "$headline",
                  "description": "$desc",
                  "mainEntityOfPage": {
                    "@type": "WebPage",
                    "@id": "$url"
                  },
                  ${if (image.isNotBlank()) "\"image\": \"$image\"," else ""}
                  "author": {
                    "@type": "Person",
                    "name": "${escapeJson(authorName)}"
                  },
                  "publisher": {
                    "@type": "Organization",
                    "name": "${escapeJson(publisherName)}"
                  }
                }
                </script>
            """.trimIndent()
            SchemaTemplateType.FAQ_PAGE -> """
                <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "FAQPage",
                  "mainEntity": [
                    {
                      "@type": "Question",
                      "name": "$headline",
                      "acceptedAnswer": {
                        "@type": "Answer",
                        "text": "$desc"
                      }
                    }
                  ]
                }
                </script>
            """.trimIndent()
            SchemaTemplateType.HOW_TO -> """
                <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "HowTo",
                  "name": "$headline",
                  "description": "$desc",
                  "step": [
                    {
                      "@type": "HowToStep",
                      "name": "Step 1",
                      "text": "Describe the first actionable step."
                    }
                  ]
                }
                </script>
            """.trimIndent()
        }
    }

    private fun escapeJson(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
}

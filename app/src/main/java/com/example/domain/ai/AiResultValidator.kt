package com.example.domain.ai

import com.example.core.common.SlugUtils
import com.example.domain.editor.RichTextHtmlConverter
import com.example.domain.text.MultilingualTextProcessor
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiResultValidator @Inject constructor(
    private val textProcessor: MultilingualTextProcessor
) {

    fun parseAndValidateStructuredArticle(
        rawJsonOrText: String,
        fallbackTopic: String,
        fallbackKeyword: String,
        modelUsed: String,
        requestedWordCount: Int? = null
    ): AiGeneratedArticle {
        val cleaned = unwrapCodeFenceIfPresent(rawJsonOrText.trim())
        if (cleaned.isBlank()) {
            throw AiProviderException.InvalidResponse("AI returned an empty article response.")
        }

        val jsonCandidate = extractJsonObjectBounds(cleaned) ?: cleaned
        val json = runCatching { JSONObject(jsonCandidate) }.getOrElse { parseErr ->
            recoverTruncatedStructuredJson(
                candidate = jsonCandidate,
                fallbackTopic = fallbackTopic,
                fallbackKeyword = fallbackKeyword,
                modelUsed = modelUsed,
                requestedWordCount = requestedWordCount
            )?.let { return it }

            if (cleaned.contains("<h2") || cleaned.contains("<p>")) {
                return validateAndSanitizeFields(
                    title = fallbackTopic.ifBlank { "Generated Article" },
                    seoTitle = fallbackTopic.take(60),
                    metaDescription = "",
                    slug = SlugUtils.toSlug(fallbackTopic),
                    secondaryKeywords = emptyList(),
                    htmlContent = cleaned,
                    modelUsed = modelUsed,
                    requestedWordCount = requestedWordCount
                )
            }
            throw AiProviderException.InvalidResponse(
                "AI response was not valid structured JSON: ${parseErr.message}",
                parseErr
            )
        }

        val title = json.optString("title").trim().ifBlank { fallbackTopic.trim() }
        val seoTitle = json.optString("seoTitle").trim().ifBlank { title }.take(65)
        val metaDescription = json.optString("metaDescription").trim().take(165)
        val rawSlug = json.optString("slug").trim()
        val slug = SlugUtils.toSlug(rawSlug.ifBlank { fallbackKeyword.ifBlank { title } })
        val secArray = json.optJSONArray("secondaryKeywords")
        val secondaryKeywords = buildList {
            if (secArray != null) {
                for (i in 0 until secArray.length()) {
                    val kw = secArray.optString(i).trim()
                    if (kw.isNotEmpty()) add(kw)
                }
            }
        }.distinct()
        val htmlRaw = json.optString("htmlContent").trim()

        return validateAndSanitizeFields(
            title = title,
            seoTitle = seoTitle,
            metaDescription = metaDescription,
            slug = slug,
            secondaryKeywords = secondaryKeywords,
            htmlContent = htmlRaw,
            modelUsed = modelUsed,
            requestedWordCount = requestedWordCount
        )
    }

    fun validateAndSanitizeFields(
        title: String,
        seoTitle: String,
        metaDescription: String,
        slug: String,
        secondaryKeywords: List<String>,
        htmlContent: String,
        modelUsed: String,
        requestedWordCount: Int? = null
    ): AiGeneratedArticle {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            throw AiProviderException.InvalidResponse("Generated article is missing a title.")
        }
        val unwrappedHtml = unwrapCodeFenceIfPresent(htmlContent.trim())
        val normalizedHtml = if (unwrappedHtml.contains("<")) {
            RichTextHtmlConverter.sanitizeForSafePreview(unwrappedHtml)
        } else {
            unwrappedHtml.split(Regex("\\n\\s*\\n"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n") { "<p>$it</p>" }
        }

        val plain = textProcessor.extractPlainTextFromHtml(normalizedHtml)
        if (plain.isBlank()) {
            throw AiProviderException.InvalidResponse("Generated article body is empty after sanitization.")
        }

        val finalMeta = metaDescription.ifBlank {
            plain.replace(Regex("\\s+"), " ").take(155).trim()
        }

        return AiGeneratedArticle(
            title = cleanTitle,
            seoTitle = seoTitle.ifBlank { cleanTitle }.take(65),
            metaDescription = finalMeta,
            slug = SlugUtils.toSlug(slug.ifBlank { cleanTitle }),
            secondaryKeywords = secondaryKeywords,
            htmlContent = normalizedHtml,
            plainText = plain,
            modelUsed = modelUsed,
            requestedWordCount = requestedWordCount
        )
    }

    fun validateHtmlFragment(raw: String): String {
        val cleaned = unwrapCodeFenceIfPresent(raw.trim())
        if (cleaned.isBlank()) {
            throw AiProviderException.InvalidResponse("AI returned empty content.")
        }
        return if (cleaned.contains("<")) {
            RichTextHtmlConverter.sanitizeForSafePreview(cleaned)
        } else {
            cleaned.split(Regex("\\n\\s*\\n"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n") { "<p>$it</p>" }
        }
    }

    fun validatePlainResult(raw: String): String {
        val cleaned = unwrapCodeFenceIfPresent(raw.trim())
            .removeSurrounding("\"")
            .trim()
        if (cleaned.isBlank()) {
            throw AiProviderException.InvalidResponse("AI returned an empty text result.")
        }
        return cleaned
    }

    private fun unwrapCodeFenceIfPresent(input: String): String {
        val trimmed = input.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline < 0) return trimmed.removePrefix("```").removeSuffix("```").trim()
        val body = trimmed.substring(firstNewline + 1)
        return body.removeSuffix("```").trim()
    }

    private fun extractJsonObjectBounds(input: String): String? {
        val start = input.indexOf('{')
        val end = input.lastIndexOf('}')
        if (start < 0) return null
        return if (end > start) input.substring(start, end + 1) else input.substring(start)
    }

    private fun recoverTruncatedStructuredJson(
        candidate: String,
        fallbackTopic: String,
        fallbackKeyword: String,
        modelUsed: String,
        requestedWordCount: Int?
    ): AiGeneratedArticle? {
        val htmlKeyIdx = candidate.indexOf("\"htmlContent\"")
        if (htmlKeyIdx < 0) return null
        val colonIdx = candidate.indexOf(':', htmlKeyIdx)
        val openQuote = if (colonIdx >= 0) candidate.indexOf('"', colonIdx + 1) else -1
        if (openQuote < 0 || openQuote + 1 >= candidate.length) return null

        val rawHtmlSlice = buildString {
            var i = openQuote + 1
            while (i < candidate.length) {
                val ch = candidate[i]
                if (ch == '\\' && i + 1 < candidate.length) {
                    when (val next = candidate[i + 1]) {
                        'n' -> append('\n')
                        'r' -> append('\r')
                        't' -> append('\t')
                        '"' -> append('"')
                        '\\' -> append('\\')
                        '/' -> append('/')
                        else -> append(next)
                    }
                    i += 2
                    continue
                }
                if (ch == '"') break
                append(ch)
                i++
            }
        }.trim()

        if (rawHtmlSlice.isBlank() || (!rawHtmlSlice.contains("<p") && !rawHtmlSlice.contains("<h2"))) {
            return null
        }

        val recoveredTitle = Regex("\"title\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"")
            .find(candidate)?.groupValues?.getOrNull(1)
            ?.replace("\\\"", "\"")?.trim()
            ?.ifBlank { null }
            ?: fallbackTopic.trim().ifBlank { "Generated Article" }
        val recoveredSeoTitle = Regex("\"seoTitle\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"")
            .find(candidate)?.groupValues?.getOrNull(1)
            ?.replace("\\\"", "\"")?.trim()
            ?.ifBlank { null }
            ?: recoveredTitle
        val recoveredMeta = Regex("\"metaDescription\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"")
            .find(candidate)?.groupValues?.getOrNull(1)
            ?.replace("\\\"", "\"")?.trim()
            .orEmpty()
        val recoveredSlug = Regex("\"slug\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"")
            .find(candidate)?.groupValues?.getOrNull(1)
            ?.trim().orEmpty()

        return runCatching {
            validateAndSanitizeFields(
                title = recoveredTitle,
                seoTitle = recoveredSeoTitle.take(65),
                metaDescription = recoveredMeta.take(165),
                slug = SlugUtils.toSlug(recoveredSlug.ifBlank { fallbackKeyword.ifBlank { recoveredTitle } }),
                secondaryKeywords = emptyList(),
                htmlContent = rawHtmlSlice,
                modelUsed = modelUsed,
                requestedWordCount = requestedWordCount
            )
        }.getOrNull()
    }
}

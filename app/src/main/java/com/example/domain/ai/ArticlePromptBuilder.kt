package com.example.domain.ai

import org.jsoup.Jsoup
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ArticlePromptBuilder @Inject constructor() {

    fun buildArticleSystemInstruction(language: AiLanguage): String = when (language) {
        AiLanguage.BENGALI -> """
            You are an experienced Bengali SEO editor and subject-matter writer.
            Write natural, fluent, standard Bengali (প্রমিত বাংলা) with accurate spelling and punctuation (দাঁড়ি `।`, কমা, ইত্যাদি).
            Requirements:
            - Produce original, genuinely helpful content tailored to the reader and topic.
            - Integrate the focus keyword naturally without keyword stuffing or repetitive phrasing.
            - Use clean semantic HTML tags only: <h2>, <h3>, <p>, <ul>, <ol>, <li>, <strong>, <em>, <blockquote>, <table>.
            - Do NOT include an <h1> tag inside htmlContent (the article title is handled separately).
            - Never invent fake statistics, fabricated studies, or false claims.
            - Avoid generic AI filler paragraphs; keep every section concrete and informative.
            - Adapt the structure organically to the topic rather than forcing an identical rigid template.
        """.trimIndent()

        AiLanguage.ENGLISH -> """
            You are a senior editorial writer and SEO strategist.
            Write clear, engaging, publication-grade English with crisp grammar and natural flow.
            Requirements:
            - Produce original, genuinely helpful content tailored to the topic and audience.
            - Integrate the focus keyword naturally without keyword stuffing or repetitive phrasing.
            - Use clean semantic HTML tags only: <h2>, <h3>, <p>, <ul>, <ol>, <li>, <strong>, <em>, <blockquote>, <table>.
            - Do NOT include an <h1> tag inside htmlContent (the article title is returned in its own field).
            - Never invent fake statistics, fabricated quotes, or unverified claims.
            - Avoid generic filler; make every heading and paragraph substantive and actionable.
            - Adapt the structure organically to the topic rather than forcing an identical rigid template.
        """.trimIndent()
    }

    fun buildStructuredArticlePrompt(request: AiArticleRequest): String {
        val langLabel = if (request.language == AiLanguage.BENGALI) "Bengali (বাংলা)" else "English"
        val secondary = if (request.secondaryKeywords.isNotEmpty()) {
            request.secondaryKeywords.joinToString(", ")
        } else {
            "Suggest 3-5 relevant natural secondary keywords"
        }
        val audience = request.audience.ifBlank { "General readers interested in the topic" }
        val extra = request.additionalInstructions.ifBlank { "None" }
        val wordCount = request.targetWordCount.coerceIn(250, 5000)

        if (request.action == AiGenerationAction.EXPAND_ARTICLE && request.existingHtml.isNotBlank()) {
            val outline = extractOutlineSummary(request.existingHtml)
            val tailExcerpt = extractTailHtmlContext(request.existingHtml, maxChars = 3200)
            val existingDraftForExpansion = if (request.existingHtml.length <= 7500) {
                request.existingHtml
            } else {
                "Existing Outline:\n$outline\n\nOpening & Ending Sections:\n${request.existingHtml.take(2000)}\n...\n$tailExcerpt"
            }

            return """
                Expand and enrich the following $langLabel article so it reaches approximately $wordCount words while keeping high editorial quality and zero fluff.

                Article Title: ${request.existingTitle.ifBlank { request.topic }}
                Primary Focus Keyword: ${request.primaryKeyword.ifBlank { request.topic }}
                Secondary Keywords: $secondary
                Tone: ${request.tone.displayName}
                Writing Style: ${request.writingStyle.displayName}
                Target Audience: $audience
                Additional Instructions: $extra

                Expansion rules:
                - Preserve the existing topic direction and strong points, and deepen under-explained sections with concrete examples, actionable steps, comparisons, or helpful lists (<ul>/<ol>).
                - Add logical new <h2> / <h3> sections or FAQs where appropriate without repeating existing paragraphs verbatim.
                - Meet the target word count (~$wordCount words) naturally without padding or fabricated stats.

                Current Article HTML:
                $existingDraftForExpansion

                Also return:
                - title, seoTitle, metaDescription, slug, secondaryKeywords, htmlContent
            """.trimIndent()
        }

        return """
            Create a complete, original, SEO-ready article in $langLabel.

            Topic: ${request.topic}
            Primary Focus Keyword: ${request.primaryKeyword.ifBlank { request.topic }}
            Secondary Keywords: $secondary
            Target Word Count: approximately $wordCount words (stay close to this target)
            Tone: ${request.tone.displayName}
            Writing Style: ${request.writingStyle.displayName}
            Target Audience: $audience
            Additional Instructions: $extra

            Include in the article body (htmlContent):
            - An engaging introduction mentioning the core topic naturally
            - Logical <h2> headings and relevant <h3> subheadings
            - Detailed, helpful paragraphs with concrete examples
            - Bullet (<ul>) or numbered (<ol>) lists where useful
            - A practical conclusion
            - A concise Frequently Asked Questions (FAQ) section tailored to the topic

            Also return:
            - title: Compelling article headline in $langLabel
            - seoTitle: Concise SEO title (50-60 characters ideally)
            - metaDescription: Persuasive meta description (135-158 characters)
            - slug: Clean lowercase URL slug using ASCII hyphens
            - secondaryKeywords: 3 to 6 relevant secondary keywords
        """.trimIndent()
    }

    fun buildSectionActionPrompt(request: AiArticleRequest): String {
        val langLabel = if (request.language == AiLanguage.BENGALI) "Bengali (বাংলা)" else "English"
        val focus = request.primaryKeyword.ifBlank { request.topic }
        val outlineSummary = extractOutlineSummary(request.existingHtml)
        val tailHtmlContext = extractTailHtmlContext(request.existingHtml, maxChars = 4200)
        val headSnippet = request.existingHtml.take(2500)

        return when (request.action) {
            AiGenerationAction.GENERATE_OUTLINE -> """
                Generate a clear, SEO-structured article outline in $langLabel for the topic "${request.topic}" (Focus keyword: "$focus", Tone: ${request.tone.displayName}, Style: ${request.writingStyle.displayName}).
                Return clean HTML using <h2>, <h3>, <ul><li>, and short <p> notes explaining what each section should cover.
            """.trimIndent()

            AiGenerationAction.CONTINUE_WRITING -> """
                Continue writing the following $langLabel article seamlessly in ${request.tone.displayName} tone (Focus keyword: "$focus").
                CRITICAL CONTINUATION RULES:
                - Do NOT repeat, rewrite, or summarize sections already covered in the outline below.
                - Continue directly after the ending excerpt shown below, maintaining consistent voice, structure, and formatting.
                - Add the next logical <h2> section(s), <h3> subheadings if useful, and detailed paragraphs in clean HTML (<p>, <h2>, <h3>, <ul>, <ol>).

                Article Title: ${request.existingTitle.ifBlank { request.topic }}
                Covered Outline:
                ${outlineSummary.ifBlank { "(No headings yet)" }}

                Actual Ending Section(s) to Continue From:
                $tailHtmlContext
            """.trimIndent()

            AiGenerationAction.EXPAND_SECTION -> """
                Expand the following section in $langLabel with deeper explanation, concrete examples, and practical detail while preserving the original meaning and ${request.tone.displayName} tone.
                Return clean HTML only.
                Target section:
                ${request.selectedExcerpt.ifBlank { tailHtmlContext }}
            """.trimIndent()

            AiGenerationAction.SHORTEN_SECTION -> """
                Condense the following $langLabel content so it stays clear, concise, and impactful without losing key information.
                Return clean HTML only.
                Target section:
                ${request.selectedExcerpt.ifBlank { tailHtmlContext }}
            """.trimIndent()

            AiGenerationAction.REWRITE_SECTION -> """
                Rewrite the following $langLabel content to improve clarity, flow, and readability while keeping the same core facts and ${request.tone.displayName} tone.
                Return clean HTML only.
                Target section:
                ${request.selectedExcerpt.ifBlank { tailHtmlContext }}
            """.trimIndent()

            AiGenerationAction.IMPROVE_INTRO -> """
                Write an engaging, high-retention opening introduction (1-2 <p> paragraphs) in $langLabel for "${request.existingTitle.ifBlank { request.topic }}" including the focus keyword "$focus" naturally.
                Return clean HTML (<p> tags) only.
            """.trimIndent()

            AiGenerationAction.GENERATE_CONCLUSION -> """
                Write a thoughtful conclusion section in $langLabel (<h2> heading + concise summary <p> paragraphs) based on this article.
                Return clean HTML only.
                Article Title: ${request.existingTitle.ifBlank { request.topic }}
                Article Outline:
                ${outlineSummary.ifBlank { "(Direct summary)" }}

                Ending Context:
                $tailHtmlContext
            """.trimIndent()

            AiGenerationAction.GENERATE_FAQ -> """
                Generate 4-5 helpful Frequently Asked Questions and concise answers in $langLabel relevant to "${request.existingTitle.ifBlank { request.topic }}" (Focus keyword: "$focus").
                Return clean HTML with an <h2> FAQ heading, <h3> questions, and <p> answers.
            """.trimIndent()

            AiGenerationAction.GENERATE_SEO_TITLE -> """
                Generate a concise, compelling SEO title (under 60 characters) in $langLabel for topic "${request.existingTitle.ifBlank { request.topic }}" using focus keyword "$focus".
                Return ONLY the single SEO title text on one line without quotes or HTML tags.
            """.trimIndent()

            AiGenerationAction.GENERATE_META_DESCRIPTION -> """
                Generate an informative meta description (135-158 characters) in $langLabel for "${request.existingTitle.ifBlank { request.topic }}" naturally including "$focus".
                Return ONLY the plain meta description text without quotes or HTML tags.
            """.trimIndent()

            AiGenerationAction.GENERATE_ARTICLE,
            AiGenerationAction.REGENERATE_ARTICLE,
            AiGenerationAction.EXPAND_ARTICLE -> buildStructuredArticlePrompt(request.copy(existingHtml = request.existingHtml.ifBlank { headSnippet }))
        }
    }

    fun extractOutlineSummary(html: String): String {
        if (html.isBlank()) return ""
        val doc = Jsoup.parseBodyFragment(html)
        return doc.select("h1, h2, h3")
            .map { el ->
                val text = el.text().trim()
                if (text.isNotEmpty()) "- <${el.tagName().lowercase()}> $text" else ""
            }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    fun extractTailHtmlContext(html: String, maxChars: Int = 4200): String {
        val clean = html.trim()
        if (clean.isEmpty()) return ""
        if (clean.length <= maxChars) return clean

        val doc = Jsoup.parseBodyFragment(clean)
        val children = doc.body().children()
        if (children.isEmpty()) {
            return clean.takeLast(maxChars)
        }
        val selected = mutableListOf<String>()
        var totalLen = 0
        for (idx in children.indices.reversed()) {
            val outer = children[idx].outerHtml()
            if (totalLen + outer.length > maxChars && selected.isNotEmpty()) {
                break
            }
            selected.add(outer)
            totalLen += outer.length + 1
        }
        return if (selected.isEmpty()) {
            clean.takeLast(maxChars)
        } else {
            selected.reversed().joinToString("\n")
        }
    }

    fun buildAssistantSystemInstruction(): String = """
        You are a bilingual Bengali and English editorial writing assistant inside a rich text editor.
        Follow these strict rules:
        - Preserve factual meaning unless asked to expand or translate.
        - Never invent statistics or fake citations.
        - Maintain natural Bengali (বাংলা) or English grammar, idioms, and punctuation.
        - Return ONLY the transformed text ready to insert into the editor, with no preamble, no explanations, and no markdown code fences.
    """.trimIndent()

    fun buildAssistantPrompt(request: AiAssistRequest): String {
        val directive = when (request.action) {
            AiAssistantAction.REWRITE_SELECTION -> "Rewrite this passage to improve flow, clarity, and impact while preserving its meaning."
            AiAssistantAction.IMPROVE_WRITING -> "Polish and elevate the writing quality, word choice, and readability of this passage."
            AiAssistantAction.EXPAND_SELECTION -> "Expand this passage with helpful explanation and concrete detail while keeping the same language and tone."
            AiAssistantAction.SHORTEN_SELECTION -> "Shorten this passage to be concise and crisp while keeping all core points."
            AiAssistantAction.FIX_GRAMMAR -> "Fix grammar, spelling, and punctuation errors in this passage without changing its voice."
            AiAssistantAction.TRANSLATE_BN_TO_EN -> "Translate this Bengali passage into natural, idiomatic English."
            AiAssistantAction.TRANSLATE_EN_TO_BN -> "Translate this English passage into natural, fluent standard Bengali (বাংলা)."
            AiAssistantAction.MAKE_PROFESSIONAL -> "Rewrite this passage in a polished, authoritative, professional tone."
            AiAssistantAction.SIMPLIFY_LANGUAGE -> "Simplify the vocabulary and sentence structure so it is easy for anyone to read."
        }
        val articleContext = if (request.articleTitle.isNotBlank()) "Article title: ${request.articleTitle}\n" else ""
        val kwContext = if (request.focusKeyword.isNotBlank()) "Focus keyword: ${request.focusKeyword}\n" else ""
        val surround = if (request.surroundingContext.isNotBlank()) "Context:\n${request.surroundingContext.take(600)}\n" else ""

        return """
            $directive
            $articleContext$kwContext$surround
            Passage:
            ${request.selectedText}
        """.trimIndent()
    }
}

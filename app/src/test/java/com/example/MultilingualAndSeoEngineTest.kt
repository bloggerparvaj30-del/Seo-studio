package com.example

import com.example.domain.model.Article
import com.example.domain.model.CheckStatus
import com.example.domain.model.ContentLanguage
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultilingualAndSeoEngineTest {

    private val processor = MultilingualTextProcessor()
    private val engine = SeoAnalyzerEngine(processor)

    @Test
    fun `bengali article tokenization handles conjuncts unicode normalization and seo checks`() {
        val bengaliText = """
            <h1>বাংলা ব্লগিং এবং এসইও গাইড</h1>
            <p>বাংলা ভাষায় এসইও অপ্টিমাইজেশন শেখা খুবই গুরুত্বপূর্ণ। সঠিক কীওয়ার্ড ব্যবহার করলে পাঠকেরা সহজেই আর্টিকেল খুঁজে পান।</p>
            <h2>কীভাবে বাংলায় ভালো আর্টিকেল লিখবেন</h2>
            <p>বাক্যগুলো ছোট ও প্রাঞ্জল রাখুন। যুক্তবর্ণ যেমন ক্ষ, জ্ঞ, ত্র সঠিকভাবে প্রদর্শন হওয়া উচিত।</p>
            <h2>অভ্যন্তরীণ ও বাহ্যিক লিংক</h2>
            <p>আপনার সাইটের <a href="/bangla-guide">অন্যান্য গাইড</a> এবং <a href="https://example.org/reference">তথ্যসূত্র</a> যুক্ত করুন।</p>
            <img src="https://example.com/bangla-seo.webp" alt="বাংলা এসইও গাইড চার্ট" />
        """.trimIndent()

        val article = Article(
            id = "bn-1",
            title = "বাংলা ব্লগিং এবং এসইও গাইড",
            seoTitle = "বাংলা ব্লগিং এবং এসইও গাইড — সম্পূর্ণ বাংলা টিউটোরিয়াল",
            metaDescription = "বাংলা ব্লগিং এবং এসইও গাইড শিখুন সহজ ভাষায়। বাংলা কনটেন্ট রাইটিং, কীওয়ার্ড প্লেসমেন্ট ও অন-পেজ অপ্টিমাইজেশনের সম্পূর্ণ নিয়ম।",
            focusKeyword = "এসইও গাইড",
            slug = "bangla-seo-guide",
            canonicalUrl = "https://example.com/bangla-seo-guide",
            htmlContent = bengaliText
        )

        val report = engine.analyze(article)
        assertEquals(ContentLanguage.BENGALI, report.textMetrics.detectedLanguage)
        assertTrue(report.textMetrics.bengaliWordCount > 25)
        assertTrue(report.textMetrics.sentenceCount >= 4)
        assertTrue(report.totalScore >= 55)
        assertTrue(processor.countExactKeywordMatches(processor.extractPlainTextFromHtml(bengaliText), "এসইও গাইড") >= 1)
    }

    @Test
    fun `english article analysis produces valid score and metrics`() {
        val body = buildString {
            append("<p>Technical SEO helps search engines crawl and understand your Android and web guides efficiently. ")
            append("In this article we explain structured headings, internal links, and clear metadata.</p>")
            append("<h2>Why Technical SEO Matters</h2>")
            append("<p>Clean URL slugs and descriptive image alt text improve accessibility and indexing. ")
            append("Read our <a href=\"/checklist\">full checklist</a> or visit <a href=\"https://schema.org\">Schema.org</a>.</p>")
            append("<h2>Core On-Page Elements</h2>")
            append("<ul><li>Readable title tags</li><li>Accurate meta descriptions</li></ul>")
            append("<img src=\"https://example.com/tech-seo.webp\" alt=\"Technical SEO architecture diagram\" />")
        }

        val article = Article(
            id = "en-1",
            title = "Technical SEO Guide for Modern Blogs",
            seoTitle = "Technical SEO Guide for Modern Blogs and Writers",
            metaDescription = "Learn practical technical SEO steps including clean URL slugs, heading hierarchy, internal links, and schema readiness for blogs.",
            focusKeyword = "Technical SEO",
            slug = "technical-seo-guide",
            canonicalUrl = "https://example.com/technical-seo-guide",
            htmlContent = body
        )

        val report = engine.analyze(article)
        assertEquals(ContentLanguage.ENGLISH, report.textMetrics.detectedLanguage)
        assertTrue(report.totalScore >= 70)
        assertTrue(report.checks.any { it.checkId == "title_keyword" && it.status == CheckStatus.PASS })
    }

    @Test
    fun `mixed bengali english content is detected accurately`() {
        val mixed = """
            <p>Android ডেভেলপমেন্ট এবং Kotlin Compose দিয়ে আধুনিক SEO Studio তৈরি করা হয়েছে।</p>
            <p>WordPress REST API এবং Blogger API v3 ব্যবহার করে সহজেই পোস্ট পাবলিশ করা যায়।</p>
        """.trimIndent()
        val lang = processor.detectLanguage(processor.extractPlainTextFromHtml(mixed))
        assertEquals(ContentLanguage.MIXED, lang)
    }

    @Test
    fun `empty article and missing metadata return error statuses`() {
        val emptyArticle = Article(id = "empty-1")
        val report = engine.analyze(emptyArticle)
        assertTrue(report.totalScore < 20)
        assertEquals(CheckStatus.ERROR, report.checks.first { it.checkId == "title_present" }.status)
        assertEquals(CheckStatus.ERROR, report.checks.first { it.checkId == "meta_desc_length" }.status)
        assertEquals(CheckStatus.ERROR, report.checks.first { it.checkId == "focus_keyword_defined" }.status)
    }

    @Test
    fun `missing image alt and invalid html are flagged accurately`() {
        val article = Article(
            id = "bad-html",
            title = "Broken HTML & Image Test",
            seoTitle = "Broken HTML and Missing Image ALT Test Article",
            metaDescription = "Testing deterministic SEO validation when image alt attributes are missing and HTML tags are left unclosed in the source editor.",
            focusKeyword = "HTML",
            slug = "broken-html-test",
            htmlContent = "<p>Missing closing tag here <img src=\"https://example.com/pic.jpg\" />"
        )
        val report = engine.analyze(article)
        assertEquals(CheckStatus.ERROR, report.checks.first { it.checkId == "image_presence_alt" }.status)
        assertEquals(CheckStatus.ERROR, report.checks.first { it.checkId == "technical_robots_html" }.status)
    }
}

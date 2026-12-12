package com.example.domain.text

import com.example.domain.model.ContentLanguage
import com.example.domain.model.MultilingualTextMetrics
import org.jsoup.Jsoup
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.roundToInt

data class TextToken(
    val text: String,
    val normalizedLower: String,
    val isBengali: Boolean,
    val isEnglish: Boolean,
    val startIndex: Int,
    val endIndex: Int
)

data class HeadingNode(
    val level: Int,
    val text: String
)

@Singleton
class MultilingualTextProcessor @Inject constructor() {

    companion object {
        private val BENGALI_CHAR_REGEX = Regex("[\\u0980-\\u09FF]")
        private val ENGLISH_CHAR_REGEX = Regex("[A-Za-z]")
        // Matches Bengali words (base chars + matras/virama/marks + ZWJ/ZWNJ + Bengali digits)
        // or Latin alphanumeric words including internal apostrophes/hyphens
        private val TOKEN_REGEX = Regex(
            "(?:[\\u0980-\\u09FF\\u200C\\u200D]+(?:-[\\u0980-\\u09FF\\u200C\\u200D]+)*)" +
                "|(?:[A-Za-z0-9]+(?:['’\\-][A-Za-z0-9]+)*)"
        )
        private val SENTENCE_SPLIT_REGEX = Regex("[।॥.!?]+(?:\\s+|$)|\\n+")
        private val BENGALI_STOPWORDS = setOf(
            "এবং", "ও", "আর", "কিন্তু", "তবে", "যদি", "তাহলে", "কারণ", "যে", "এই", "সেই",
            "একটি", "একটা", "হয়", "হয়েছে", "হবে", "করে", "করা", "করতে", "থেকে", "জন্য",
            "সাথে", "দিয়ে", "নিয়ে", "মধ্যে", "উপর", "না", "নয়", "কি", "কী", "বা"
        )
        private val ENGLISH_STOPWORDS = setOf(
            "the", "and", "for", "that", "this", "with", "from", "your", "have", "are",
            "was", "were", "will", "can", "not", "but", "into", "about", "more", "when",
            "which", "what", "how", "who", "you", "they", "their", "our", "all", "its"
        )
    }

    fun normalize(input: String): String {
        if (input.isEmpty()) return ""
        return Normalizer.normalize(input, Normalizer.Form.NFC)
    }

    fun containsBengali(text: String): Boolean = BENGALI_CHAR_REGEX.containsMatchIn(normalize(text))

    fun containsEnglish(text: String): Boolean = ENGLISH_CHAR_REGEX.containsMatchIn(normalize(text))

    fun detectLanguage(text: String): ContentLanguage {
        val tokens = tokenize(text)
        if (tokens.isEmpty()) {
            return when {
                containsBengali(text) && containsEnglish(text) -> ContentLanguage.MIXED
                containsBengali(text) -> ContentLanguage.BENGALI
                else -> ContentLanguage.ENGLISH
            }
        }
        val bnCount = tokens.count { it.isBengali }
        val enCount = tokens.count { it.isEnglish }
        return when {
            bnCount > 0 && enCount > 0 && minOf(bnCount, enCount).toDouble() / tokens.size >= 0.12 ->
                ContentLanguage.MIXED
            bnCount >= enCount -> ContentLanguage.BENGALI
            else -> ContentLanguage.ENGLISH
        }
    }

    fun tokenize(input: String): List<TextToken> {
        val normalized = normalize(input)
        if (normalized.isBlank()) return emptyList()
        return TOKEN_REGEX.findAll(normalized)
            .mapNotNull { match ->
                val raw = match.value.trim('-', '\u200C', '\u200D')
                if (raw.isEmpty()) return@mapNotNull null
                // Filter out standalone Bengali dari/punctuation if accidentally in range
                if (raw == "।" || raw == "॥") return@mapNotNull null
                val hasBn = BENGALI_CHAR_REGEX.containsMatchIn(raw)
                val hasEn = ENGLISH_CHAR_REGEX.containsMatchIn(raw)
                TextToken(
                    text = raw,
                    normalizedLower = raw.lowercase(Locale.ENGLISH),
                    isBengali = hasBn,
                    isEnglish = hasEn && !hasBn,
                    startIndex = match.range.first,
                    endIndex = match.range.last + 1
                )
            }
            .toList()
    }

    fun countWords(input: String): Int = tokenize(input).size

    fun countCharacters(input: String, includeSpaces: Boolean = true): Int {
        val normalized = normalize(input)
        if (includeSpaces) return countGraphemeUnits(normalized)
        return countGraphemeUnits(normalized.replace(Regex("\\s+"), ""))
    }

    /**
     * Counts Unicode grapheme-like units without splitting Bengali vowel signs / virama conjuncts awkwardly.
     */
    fun countGraphemeUnits(input: String): Int {
        val normalized = normalize(input)
        var count = 0
        var i = 0
        while (i < normalized.length) {
            val ch = normalized[i]
            val type = Character.getType(ch)
            if (type != Character.NON_SPACING_MARK.toInt() &&
                type != Character.COMBINING_SPACING_MARK.toInt() &&
                ch != '\u200C' && ch != '\u200D'
            ) {
                count++
            }
            i++
        }
        return count
    }

    fun segmentSentences(input: String): List<String> {
        val normalized = normalize(input).trim()
        if (normalized.isEmpty()) return emptyList()
        return SENTENCE_SPLIT_REGEX.split(normalized)
            .map { it.trim() }
            .filter { sentence -> tokenize(sentence).isNotEmpty() }
    }

    fun detectParagraphs(htmlOrPlainText: String, isHtml: Boolean = true): List<String> {
        val normalized = normalize(htmlOrPlainText)
        if (normalized.isBlank()) return emptyList()
        if (isHtml && normalized.contains("<")) {
            val doc = Jsoup.parseBodyFragment(normalized)
            val blocks = doc.body().select("p, h1, h2, h3, h4, h5, h6, li, blockquote")
                .map { normalize(it.text()).trim() }
                .filter { it.isNotBlank() }
            if (blocks.isNotEmpty()) return blocks
        }
        return normalized.split(Regex("\\n\\s*\\n|\\r\\n\\s*\\r\\n"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    fun extractPlainTextFromHtml(html: String): String {
        if (html.isBlank()) return ""
        val doc = Jsoup.parseBodyFragment(normalize(html))
        doc.select("br").append("\\n")
        doc.select("p, h1, h2, h3, h4, h5, h6, li, blockquote, tr").append("\\n")
        return normalize(doc.text().replace("\\n", "\n"))
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun extractHeadings(html: String): List<HeadingNode> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parseBodyFragment(normalize(html))
        return doc.select("h1, h2, h3, h4, h5, h6").mapNotNull { el ->
            val level = el.tagName().drop(1).toIntOrNull() ?: return@mapNotNull null
            val text = normalize(el.text()).trim()
            if (text.isBlank()) null else HeadingNode(level, text)
        }
    }

    fun countExactKeywordMatches(text: String, keyword: String): Int {
        val kwTokens = tokenize(keyword).map { it.normalizedLower }
        if (kwTokens.isEmpty()) return 0
        val textTokens = tokenize(text).map { it.normalizedLower }
        if (textTokens.size < kwTokens.size) return 0

        var matches = 0
        var i = 0
        while (i <= textTokens.size - kwTokens.size) {
            var allMatch = true
            for (j in kwTokens.indices) {
                if (textTokens[i + j] != kwTokens[j]) {
                    allMatch = false
                    break
                }
            }
            if (allMatch) {
                matches++
                i += kwTokens.size
            } else {
                i++
            }
        }
        return matches
    }

    fun countPartialKeywordMatches(text: String, keyword: String): Int {
        val kwTokens = tokenize(keyword).map { it.normalizedLower }.distinct()
            .filter { it.length >= 2 }
        if (kwTokens.size <= 1) return countExactKeywordMatches(text, keyword)
        val textTokens = tokenize(text).map { it.normalizedLower }
        val exact = countExactKeywordMatches(text, keyword)
        val matchedIndividual = kwTokens.sumOf { kw -> textTokens.count { it == kw } }
        return maxOf(0, (matchedIndividual / kwTokens.size) - exact)
    }

    fun calculateKeywordFrequency(text: String, excludeStopwords: Boolean = true): List<Pair<String, Int>> {
        val tokens = tokenize(text)
        val counts = linkedMapOf<String, Int>()
        for (token in tokens) {
            val key = token.normalizedLower
            if (key.length < 2) continue
            if (excludeStopwords && (key in ENGLISH_STOPWORDS || key in BENGALI_STOPWORDS)) continue
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts.entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    fun computeMetrics(htmlOrPlainText: String, isHtml: Boolean = true): MultilingualTextMetrics {
        val plainText = if (isHtml) extractPlainTextFromHtml(htmlOrPlainText) else normalize(htmlOrPlainText)
        val tokens = tokenize(plainText)
        val wordCount = tokens.size
        val bnWords = tokens.count { it.isBengali }
        val enWords = tokens.count { it.isEnglish }
        val charsWithSpaces = countCharacters(plainText, includeSpaces = true)
        val charsWithoutSpaces = countCharacters(plainText, includeSpaces = false)
        val sentences = segmentSentences(plainText)
        val paragraphs = detectParagraphs(htmlOrPlainText, isHtml = isHtml)
        val avgSentenceLen = if (sentences.isNotEmpty()) wordCount.toDouble() / sentences.size else 0.0
        val avgParagraphLen = if (paragraphs.isNotEmpty()) wordCount.toDouble() / paragraphs.size else 0.0
        val readingTime = if (wordCount == 0) 0 else maxOf(1, ceil(wordCount / 200.0).toInt())
        val language = detectLanguage(plainText)
        val (readability, label) = computeReadability(tokens, sentences.size, language)

        return MultilingualTextMetrics(
            wordCount = wordCount,
            characterCountWithSpaces = charsWithSpaces,
            characterCountWithoutSpaces = charsWithoutSpaces,
            bengaliWordCount = bnWords,
            englishWordCount = enWords,
            sentenceCount = sentences.size,
            paragraphCount = paragraphs.size,
            averageSentenceLengthWords = (avgSentenceLen * 10).roundToInt() / 10.0,
            averageParagraphLengthWords = (avgParagraphLen * 10).roundToInt() / 10.0,
            estimatedReadingTimeMinutes = readingTime,
            detectedLanguage = language,
            readabilityScore = readability,
            readabilityLabel = label
        )
    }

    private fun computeReadability(
        tokens: List<TextToken>,
        sentenceCount: Int,
        language: ContentLanguage
    ): Pair<Double, String> {
        if (tokens.isEmpty() || sentenceCount == 0) return 0.0 to "No Content"
        val avgSentenceWords = tokens.size.toDouble() / sentenceCount
        val score = when (language) {
            ContentLanguage.ENGLISH -> {
                val totalSyllables = tokens.sumOf { countEnglishSyllables(it.normalizedLower) }
                val avgSyllablesPerWord = totalSyllables.toDouble() / tokens.size
                (206.835 - 1.015 * avgSentenceWords - 84.6 * avgSyllablesPerWord).coerceIn(0.0, 100.0)
            }
            ContentLanguage.BENGALI, ContentLanguage.MIXED -> {
                // Bengali readability: accounts for average sentence length and conjunct/long-word ratio
                val complexWords = tokens.count { tok ->
                    tok.text.contains('\u09CD') || countGraphemeUnits(tok.text) >= 6
                }
                val complexRatio = (complexWords.toDouble() / tokens.size) * 100.0
                (100.0 - (avgSentenceWords * 2.1) - (complexRatio * 0.7)).coerceIn(0.0, 100.0)
            }
        }
        val rounded = (score * 10).roundToInt() / 10.0
        val label = when {
            rounded >= 70.0 -> "Easy to Read"
            rounded >= 50.0 -> "Standard"
            rounded >= 30.0 -> "Moderately Dense"
            else -> "Complex"
        }
        return rounded to label
    }

    private fun countEnglishSyllables(word: String): Int {
        val clean = word.lowercase(Locale.ENGLISH).replace(Regex("[^a-z]"), "")
        if (clean.isEmpty()) return 1
        if (clean.length <= 3) return 1
        val vowels = setOf('a', 'e', 'i', 'o', 'u', 'y')
        var count = 0
        var prevVowel = false
        for (ch in clean) {
            val isVowel = ch in vowels
            if (isVowel && !prevVowel) count++
            prevVowel = isVowel
        }
        if (clean.endsWith("e") && !clean.endsWith("le") && count > 1) {
            count--
        }
        return maxOf(1, count)
    }
}

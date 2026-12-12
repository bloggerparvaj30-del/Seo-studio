package com.example.data.remote.firebase

import androidx.annotation.Keep
import com.example.domain.model.Article
import com.example.domain.model.ArticleStatus
import com.example.domain.model.ContentLanguage
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreArticle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val seoTitle: String = "",
    val metaDescription: String = "",
    val focusKeyword: String = "",
    val slug: String = "",
    val canonicalUrl: String = "",
    val htmlContent: String = "",
    val status: String = ArticleStatus.DRAFT.name,
    val language: String = ContentLanguage.ENGLISH.name,
    val lastSeoScore: Long = 0L,
    val wordCount: Long = 0L,
    val secondaryKeywords: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toLocalArticle(): Article {
        val parsedStatus = enumValues<ArticleStatus>().firstOrNull { it.name == status } ?: ArticleStatus.DRAFT
        val parsedLang = enumValues<ContentLanguage>().firstOrNull { it.name == language } ?: ContentLanguage.ENGLISH
        val createdMs = createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val updatedMs = updatedAt?.toDate()?.time ?: createdMs
        return Article(
            id = id,
            title = title,
            seoTitle = seoTitle,
            metaDescription = metaDescription,
            focusKeyword = focusKeyword,
            secondaryKeywords = secondaryKeywords,
            slug = slug,
            canonicalUrl = canonicalUrl,
            htmlContent = htmlContent,
            status = parsedStatus,
            detectedLanguage = parsedLang,
            lastSeoScore = lastSeoScore.toInt().coerceIn(0, 100),
            wordCount = wordCount.toInt().coerceAtLeast(0),
            createdAt = createdMs,
            updatedAt = updatedMs
        )
    }

    companion object {
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

        fun isValidDocId(id: String): Boolean =
            id.isNotBlank() && id.length <= 128 && VALID_ID_REGEX.matches(id)

        fun toCreateMap(article: Article, userId: String): Map<String, Any> {
            return mapOf(
                "userId" to userId.take(128),
                "title" to article.title.take(300),
                "seoTitle" to article.seoTitle.take(300),
                "metaDescription" to article.metaDescription.take(600),
                "focusKeyword" to article.focusKeyword.take(150),
                "slug" to article.slug.take(250),
                "canonicalUrl" to article.canonicalUrl.take(500),
                "htmlContent" to article.htmlContent.take(500_000),
                "status" to article.status.name,
                "language" to article.detectedLanguage.name,
                "lastSeoScore" to article.lastSeoScore.coerceIn(0, 100).toLong(),
                "wordCount" to article.wordCount.coerceIn(0, 200_000).toLong(),
                "secondaryKeywords" to article.secondaryKeywords.map { it.trim() }.filter { it.isNotEmpty() }.take(20),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        fun toUpdateMap(article: Article): Map<String, Any> {
            return mapOf(
                "title" to article.title.take(300),
                "seoTitle" to article.seoTitle.take(300),
                "metaDescription" to article.metaDescription.take(600),
                "focusKeyword" to article.focusKeyword.take(150),
                "slug" to article.slug.take(250),
                "canonicalUrl" to article.canonicalUrl.take(500),
                "htmlContent" to article.htmlContent.take(500_000),
                "status" to article.status.name,
                "language" to article.detectedLanguage.name,
                "lastSeoScore" to article.lastSeoScore.coerceIn(0, 100).toLong(),
                "wordCount" to article.wordCount.coerceIn(0, 200_000).toLong(),
                "secondaryKeywords" to article.secondaryKeywords.map { it.trim() }.filter { it.isNotEmpty() }.take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

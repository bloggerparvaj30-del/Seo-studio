package com.example

import com.example.data.remote.firebase.FirestoreArticle
import com.example.domain.model.Article
import com.example.domain.model.ArticleStatus
import com.example.domain.model.ContentLanguage
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreModelAndParityTest {

    @Test
    fun `firestore create and update maps match security rules keysets and exclude document id`() {
        val article = Article(
            id = "art_123-abc",
            title = "বাংলা SEO গাইড",
            seoTitle = "বাংলা SEO গাইড",
            metaDescription = "Offline SEO guide synced to Firestore",
            focusKeyword = "SEO",
            secondaryKeywords = listOf("Blogger", "WordPress"),
            slug = "bangla-seo-guide",
            canonicalUrl = "https://example.com/bangla-seo-guide",
            htmlContent = "<p>Hello</p>",
            status = ArticleStatus.READY,
            detectedLanguage = ContentLanguage.BENGALI,
            lastSeoScore = 88,
            wordCount = 12
        )

        val createMap = FirestoreArticle.toCreateMap(article, "uid_alice")
        assertFalse(createMap.containsKey("id"))
        assertEquals(15, createMap.size)
        assertEquals("uid_alice", createMap["userId"])
        assertEquals("READY", createMap["status"])
        assertEquals("BENGALI", createMap["language"])
        assertEquals(88L, createMap["lastSeoScore"])
        assertEquals(12L, createMap["wordCount"])
        assertEquals(FieldValue.serverTimestamp(), createMap["createdAt"])
        assertEquals(FieldValue.serverTimestamp(), createMap["updatedAt"])

        val updateMap = FirestoreArticle.toUpdateMap(article)
        assertFalse(updateMap.containsKey("id"))
        assertFalse(updateMap.containsKey("userId"))
        assertFalse(updateMap.containsKey("createdAt"))
        assertEquals(13, updateMap.size)
        assertEquals(FieldValue.serverTimestamp(), updateMap["updatedAt"])
    }

    @Test
    fun `firestore document id validator enforces rules regex`() {
        assertTrue(FirestoreArticle.isValidDocId("550e8400-e29b-41d4-a716-446655440000"))
        assertTrue(FirestoreArticle.isValidDocId("art_123"))
        assertFalse(FirestoreArticle.isValidDocId(""))
        assertFalse(FirestoreArticle.isValidDocId("bad/id"))
        assertFalse(FirestoreArticle.isValidDocId("bad id"))
    }
}

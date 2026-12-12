package com.example.data.remote.firebase

import android.content.Context
import com.example.R
import com.example.domain.model.Article
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirestoreSyncRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Cloud Firestore.")
    }

    fun observeCloudArticles(userId: String): Flow<List<FirestoreArticle>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/articles"
        emitAll(
            db.collection("users").document(userId).collection("articles")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreArticle::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncArticleToCloud(article: Article): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/articles/${article.id}"
        return try {
            val uid = requireUserId()
            require(FirestoreArticle.isValidDocId(article.id)) {
                "Article ID must contain only letters, digits, '-' or '_' (max 128 chars)."
            }
            val docRef = db.collection("users").document(uid)
                .collection("articles").document(article.id)
            docPath = docRef.path

            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(FirestoreArticle.toUpdateMap(article)).await()
            } else {
                docRef.set(FirestoreArticle.toCreateMap(article, uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncAllArticlesToCloud(articles: List<Article>): Result<Int> {
        return try {
            requireUserId()
            var synced = 0
            for (article in articles) {
                syncArticleToCloud(article).getOrThrow()
                synced++
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCloudArticle(articleId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/articles/$articleId"
        return try {
            val uid = requireUserId()
            require(FirestoreArticle.isValidDocId(articleId)) { "Invalid article ID for cloud deletion." }
            val docRef = db.collection("users").document(uid)
                .collection("articles").document(articleId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}

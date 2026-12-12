package com.example.feature.backup

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.firebase.FirestoreArticle
import com.example.data.remote.firebase.FirestoreSyncRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.model.Article
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudArticlesUiState {
    data object Loading : CloudArticlesUiState
    data class Success(val articles: List<FirestoreArticle>) : CloudArticlesUiState
    data class Error(val message: String) : CloudArticlesUiState
}

class CloudSyncViewModel(
    private val syncRepository: FirestoreSyncRepository,
    private val articleRepository: ArticleRepository,
    private val currentUserId: String
) : ViewModel() {

    val cloudArticlesState: StateFlow<CloudArticlesUiState> = syncRepository
        .observeCloudArticles(currentUserId)
        .map<List<FirestoreArticle>, CloudArticlesUiState> { CloudArticlesUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing cloud articles", rootError)
            emit(CloudArticlesUiState.Error(rootError.message ?: "Failed to observe Cloud Firestore"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = CloudArticlesUiState.Loading
        )

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun syncLocalArticlesToCloud(localArticles: List<Article>) {
        if (localArticles.isEmpty()) {
            _syncMessage.value = "No local articles to sync yet."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            syncRepository.syncAllArticlesToCloud(localArticles)
                .onSuccess { count ->
                    _syncMessage.value = "Synced $count local article(s) to Cloud Firestore."
                }
                .onFailure { err ->
                    _syncMessage.value = "Cloud sync failed: ${err.localizedMessage ?: "Unknown error"}"
                }
            _isSyncing.value = false
        }
    }

    fun restoreCloudArticlesToLocal(cloudArticles: List<FirestoreArticle>) {
        if (cloudArticles.isEmpty()) return
        viewModelScope.launch {
            _isSyncing.value = true
            runCatching {
                for (cloud in cloudArticles) {
                    val local = cloud.toLocalArticle()
                    articleRepository.saveArticleAndAnalyze(
                        article = local,
                        saveRevision = true,
                        revisionNote = "Restored from Cloud Firestore"
                    )
                }
            }.onSuccess {
                _syncMessage.value = "Restored ${cloudArticles.size} cloud article(s) to offline Room storage."
            }.onFailure { err ->
                _syncMessage.value = "Restore failed: ${err.localizedMessage ?: "Unknown error"}"
            }
            _isSyncing.value = false
        }
    }

    fun deleteFromCloud(articleId: String) {
        viewModelScope.launch {
            syncRepository.deleteCloudArticle(articleId)
                .onSuccess {
                    _syncMessage.value = "Removed article from Cloud Firestore."
                }
                .onFailure { err ->
                    _syncMessage.value = "Cloud delete failed: ${err.localizedMessage ?: "Unknown error"}"
                }
        }
    }

    private companion object {
        const val TAG = "CloudSyncVM"
    }
}

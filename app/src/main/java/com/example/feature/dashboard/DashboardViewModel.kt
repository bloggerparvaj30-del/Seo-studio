package com.example.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.ConnectivityObserver
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.AccountRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.model.Article
import com.example.domain.model.ArticleStatus
import com.example.domain.model.BlogAccount
import com.example.domain.model.BlogDestination
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishingHistoryItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.math.roundToInt

data class DashboardUiState(
    val isLoading: Boolean = true,
    val isOnline: Boolean = false,
    val totalArticles: Int = 0,
    val draftArticles: Int = 0,
    val publishedArticles: Int = 0,
    val averageSeoScore: Int = 0,
    val connectedBloggerCount: Int = 0,
    val connectedWordPressCount: Int = 0,
    val accounts: List<BlogAccount> = emptyList(),
    val destinations: List<BlogDestination> = emptyList(),
    val recentArticles: List<Article> = emptyList(),
    val recentActivity: List<PublishingHistoryItem> = emptyList(),
    val isBengaliUi: Boolean = false
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    articleRepository: ArticleRepository,
    accountRepository: AccountRepository,
    connectivityObserver: ConnectivityObserver,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        articleRepository.observeAllArticles(),
        accountRepository.observeAllAccounts(),
        accountRepository.observeAllDestinations(),
        accountRepository.observeRecentHistory(5),
        connectivityObserver.observe(),
        preferencesRepository.preferences
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val articles = values[0] as List<Article>
        @Suppress("UNCHECKED_CAST")
        val accounts = values[1] as List<BlogAccount>
        @Suppress("UNCHECKED_CAST")
        val destinations = values[2] as List<BlogDestination>
        @Suppress("UNCHECKED_CAST")
        val history = values[3] as List<PublishingHistoryItem>
        val online = values[4] as Boolean
        val prefs = values[5] as com.example.core.preferences.UserPreferences

        val drafts = articles.count { it.status == ArticleStatus.DRAFT || it.status == ArticleStatus.READY }
        val published = articles.count { it.status == ArticleStatus.PUBLISHED || it.status == ArticleStatus.PARTIAL_FAILED }
        val avgScore = if (articles.isNotEmpty()) {
            articles.map { it.lastSeoScore }.average().roundToInt()
        } else 0

        DashboardUiState(
            isLoading = false,
            isOnline = online,
            totalArticles = articles.size,
            draftArticles = drafts,
            publishedArticles = published,
            averageSeoScore = avgScore,
            connectedBloggerCount = accounts.count { it.platform == PlatformType.BLOGGER && it.isConnected },
            connectedWordPressCount = accounts.count { it.platform == PlatformType.WORDPRESS && it.isConnected },
            accounts = accounts,
            destinations = destinations,
            recentArticles = articles.take(4),
            recentActivity = history,
            isBengaliUi = prefs.appLanguage.code == "bn"
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState()
    )
}

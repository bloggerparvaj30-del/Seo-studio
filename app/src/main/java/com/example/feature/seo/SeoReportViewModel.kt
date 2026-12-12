package com.example.feature.seo

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.model.Article
import com.example.domain.model.CheckStatus
import com.example.domain.model.ScoringConfig
import com.example.domain.model.SeoReport
import com.example.domain.seo.SeoAnalyzerEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeoReportUiState(
    val isLoading: Boolean = true,
    val article: Article? = null,
    val report: SeoReport? = null,
    val selectedFilter: CheckStatus? = null,
    val scoringConfig: ScoringConfig = ScoringConfig()
)

@HiltViewModel
class SeoReportViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val articleRepository: ArticleRepository,
    private val seoAnalyzerEngine: SeoAnalyzerEngine,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val articleId: String = savedStateHandle.get<String>("articleId").orEmpty()
    private val selectedFilter = MutableStateFlow<CheckStatus?>(null)

    val uiState: StateFlow<SeoReportUiState> = combine(
        articleRepository.observeArticle(articleId),
        articleRepository.observeLatestReport(articleId),
        selectedFilter,
        preferencesRepository.preferences
    ) { article, storedReport, filter, prefs ->
        val effectiveReport = storedReport ?: article?.let {
            seoAnalyzerEngine.analyze(it, prefs.scoringConfig)
        }
        SeoReportUiState(
            isLoading = false,
            article = article,
            report = effectiveReport,
            selectedFilter = filter,
            scoringConfig = prefs.scoringConfig
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SeoReportUiState()
    )

    fun setFilter(status: CheckStatus?) {
        selectedFilter.value = status
    }

    fun reAnalyze() {
        viewModelScope.launch {
            val article = uiState.value.article ?: return@launch
            articleRepository.saveArticleAndAnalyze(article, uiState.value.scoringConfig)
        }
    }

    fun updateScoringConfig(config: ScoringConfig) {
        viewModelScope.launch {
            preferencesRepository.setScoringConfig(config)
            val article = uiState.value.article ?: return@launch
            articleRepository.saveArticleAndAnalyze(article, config)
        }
    }
}

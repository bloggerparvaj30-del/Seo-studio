package com.example.feature.articles

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.core.design.components.ConfirmationDialog
import com.example.core.design.components.EmptyStateCard
import com.example.core.design.components.SeoCard
import com.example.core.design.components.SeoScoreRing
import com.example.data.repository.ArticleRepository
import com.example.domain.model.Article
import com.example.domain.model.ArticleStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ArticlesUiState(
    val articles: List<Article> = emptyList(),
    val query: String = "",
    val statusFilter: ArticleStatus? = null
)

@HiltViewModel
class ArticlesViewModel @Inject constructor(
    private val articleRepository: ArticleRepository
) : ViewModel() {
    private val queryFlow = MutableStateFlow("")
    private val filterFlow = MutableStateFlow<ArticleStatus?>(null)

    val uiState: StateFlow<ArticlesUiState> = combine(
        articleRepository.observeAllArticles(),
        queryFlow,
        filterFlow
    ) { all, q, status ->
        val filtered = all.filter { art ->
            val matchesQuery = q.isBlank() ||
                art.title.contains(q, ignoreCase = true) ||
                art.focusKeyword.contains(q, ignoreCase = true)
            val matchesStatus = status == null || art.status == status
            matchesQuery && matchesStatus
        }
        ArticlesUiState(articles = filtered, query = q, statusFilter = status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArticlesUiState())

    fun setQuery(q: String) { queryFlow.value = q }
    fun setStatusFilter(s: ArticleStatus?) { filterFlow.value = s }
    fun deleteArticle(id: String) {
        viewModelScope.launch { articleRepository.deleteArticle(id) }
    }
}

@Composable
fun ArticlesScreen(
    onNewArticle: () -> Unit,
    onOpenEditor: (String) -> Unit,
    onOpenSeoReport: (String) -> Unit,
    onOpenHistory: (String) -> Unit,
    onOpenPublishing: (String) -> Unit,
    viewModel: ArticlesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewArticle,
                modifier = Modifier.testTag("articles_fab_new")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New Article")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text("Articles", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                placeholder = { Text("Search title or focus keyword...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.statusFilter == null,
                    onClick = { viewModel.setStatusFilter(null) },
                    label = { Text("All") }
                )
                ArticleStatus.entries.forEach { st ->
                    FilterChip(
                        selected = state.statusFilter == st,
                        onClick = { viewModel.setStatusFilter(st) },
                        label = { Text(st.name) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (state.articles.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.Article,
                    title = "No Matching Articles",
                    message = "Tap + to start a new SEO-ready Bengali or English article.",
                    actionLabel = "Create Article",
                    onAction = onNewArticle
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.articles, key = { it.id }) { article ->
                        SeoCard(
                            onClick = { onOpenEditor(article.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("article_card_${article.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SeoScoreRing(score = article.lastSeoScore, size = 50.dp, strokeWidth = 4.5.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = article.title.ifBlank { "Untitled Draft" },
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${article.wordCount} words • ${article.detectedLanguage.name} • ${article.status.name}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (article.focusKeyword.isNotBlank()) {
                                            Text(
                                                text = "Keyword: ${article.focusKeyword}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(onClick = { onOpenSeoReport(article.id) }) {
                                        Icon(Icons.Rounded.Analytics, contentDescription = "SEO Report")
                                    }
                                    IconButton(onClick = { onOpenHistory(article.id) }) {
                                        Icon(Icons.Rounded.History, contentDescription = "Article History")
                                    }
                                    IconButton(onClick = { onOpenPublishing(article.id) }) {
                                        Icon(Icons.Rounded.Publish, contentDescription = "Publish Article")
                                    }
                                    IconButton(onClick = { pendingDeleteId = article.id }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Article")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteId?.let { delId ->
        ConfirmationDialog(
            title = "Delete Article?",
            message = "This removes the local article, SEO reports, and revision history from this device.",
            confirmText = "Delete",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteArticle(delId)
                pendingDeleteId = null
            },
            onDismiss = { pendingDeleteId = null }
        )
    }
}

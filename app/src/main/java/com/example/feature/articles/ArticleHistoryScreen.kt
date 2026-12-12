package com.example.feature.articles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.core.design.components.ConfirmationDialog
import com.example.core.design.components.EmptyStateCard
import com.example.core.design.components.SeoCard
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.model.ArticleRevision
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class ArticleHistoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val articleRepository: ArticleRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val articleId: String = savedStateHandle.get<String>("articleId").orEmpty()

    val revisions: StateFlow<List<ArticleRevision>> =
        articleRepository.observeRevisions(articleId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restore(revision: ArticleRevision, onDone: () -> Unit) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            articleRepository.restoreRevision(revision, prefs.scoringConfig)
            onDone()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleHistoryScreen(
    onBack: () -> Unit,
    viewModel: ArticleHistoryViewModel = hiltViewModel()
) {
    val revisions by viewModel.revisions.collectAsStateWithLifecycle()
    var pendingRestore by remember { mutableStateOf<ArticleRevision?>(null) }
    val fmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Article Revision History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (revisions.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
            ) {
                EmptyStateCard(
                    icon = Icons.Rounded.History,
                    title = "No Revision Snapshots Yet",
                    message = "Tap the Save Snapshot icon in the Editor toolbar to store versioned article checkpoints."
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(revisions, key = { it.id }) { rev ->
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rev.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall)
                            Text("SEO ${rev.seoScore}/100", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("${rev.summaryNote} • ${fmt.format(Date(rev.createdAt))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { pendingRestore = rev }) {
                            Text("Restore This Version")
                        }
                    }
                }
            }
        }
    }

    pendingRestore?.let { rev ->
        ConfirmationDialog(
            title = "Restore Snapshot?",
            message = "This replaces the current article title and HTML content with the selected revision and saves a restore checkpoint.",
            confirmText = "Restore",
            onConfirm = {
                viewModel.restore(rev) {
                    pendingRestore = null
                    onBack()
                }
            },
            onDismiss = { pendingRestore = null }
        )
    }
}

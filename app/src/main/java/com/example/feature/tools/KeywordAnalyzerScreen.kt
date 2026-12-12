package com.example.feature.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.EmptyStateCard
import com.example.core.design.components.SeoCard
import com.example.domain.model.KeywordOccurrence
import com.example.ui.theme.SeoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeywordAnalyzerScreen(
    onBack: () -> Unit,
    viewModel: SeoToolsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Keyword Analyzer (Offline)") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        val report = state.keywordReport
        if (state.selectedArticle == null || report == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
            ) {
                EmptyStateCard(
                    icon = Icons.Rounded.Key,
                    title = "No Article Available",
                    message = "Create an article first to inspect keyword frequency, placement, and distribution."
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.articles.size > 1) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.articles.forEach { art ->
                            FilterChip(
                                selected = art.id == state.selectedArticle?.id,
                                onClick = { viewModel.selectArticle(art.id) },
                                label = { Text(art.title.ifBlank { "Untitled" }.take(22)) }
                            )
                        }
                    }
                }
            }

            report.focusKeyword?.let { focus ->
                item { KeywordOccurrenceCard(title = "Focus Keyword", item = focus) }
            } ?: item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No Focus Keyword configured on this article. Set one in Editor Metadata.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            if (report.secondaryKeywords.isNotEmpty()) {
                item {
                    Text("Secondary Keyword Comparison", style = MaterialTheme.typography.titleMedium)
                }
                items(report.secondaryKeywords, key = { it.keyword }) { kw ->
                    KeywordOccurrenceCard(title = "Related Keyword", item = kw)
                }
            }

            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Top Terms Frequency (Total words: ${report.totalWords})", style = MaterialTheme.typography.titleMedium)
                        if (report.topTerms.isEmpty()) {
                            Text("Not enough content words yet.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            report.topTerms.forEach { (term, count) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(term, style = MaterialTheme.typography.bodyMedium)
                                    Text("$count×", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Analysis Notes", style = MaterialTheme.typography.titleSmall)
                        report.notes.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeywordOccurrenceCard(title: String, item: KeywordOccurrence) {
    val semantic = SeoTheme.semantic
    SeoCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(item.keyword, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "${item.exactCount} exact • ${item.densityPercent}%",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.pass
                )
            }
            Text(
                text = "Partial matches: ${item.partialCount} • In Headings: ${item.inHeadingsCount}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "Placement: SEO Title=${yn(item.inSeoTitle)} | Title=${yn(item.inArticleTitle)} | Meta=${yn(item.inMetaDescription)} | Slug=${yn(item.inUrlSlug)} | Intro=${yn(item.inFirstParagraph)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Distribution (Q1→Q4): ${item.distributionBuckets.joinToString(" | ")}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun yn(v: Boolean): String = if (v) "Yes" else "No"

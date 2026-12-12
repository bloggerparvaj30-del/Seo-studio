package com.example.feature.seo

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.SeoCard
import com.example.core.design.components.SeoScoreRing
import com.example.core.design.components.StatusBadge
import com.example.domain.model.CheckStatus
import com.example.domain.model.ScoringConfig
import com.example.ui.theme.SeoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeoReportScreen(
    onBack: () -> Unit,
    viewModel: SeoReportViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic
    var showRulesDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SEO Analysis Report") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showRulesDialog = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Configure Scoring Weights")
                    }
                    IconButton(onClick = viewModel::reAnalyze) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Re-analyze")
                    }
                }
            )
        }
    ) { padding ->
        val report = state.report
        if (report == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No article selected for SEO report.", style = MaterialTheme.typography.titleMedium)
            }
            return@Scaffold
        }

        val filteredChecks = if (state.selectedFilter == null) {
            report.checks
        } else {
            report.checks.filter { it.status == state.selectedFilter }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Score Hero Card
            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SeoScoreRing(score = report.totalScore, size = 86.dp, strokeWidth = 8.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = state.article?.title?.ifBlank { "Untitled Draft" } ?: "Article Report",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${report.textMetrics.wordCount} words • ${report.textMetrics.sentenceCount} sentences • ${report.textMetrics.detectedLanguage.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Readability: ${report.textMetrics.readabilityScore} (${report.textMetrics.readabilityLabel}) • ${report.textMetrics.estimatedReadingTimeMinutes} min read",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = report.disclaimer,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 9-Category Breakdown
            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Category Breakdown (100 Points)", style = MaterialTheme.typography.titleMedium)
                        report.categoryBreakdowns.forEach { cat ->
                            val pct = if (cat.maxPoints > 0) (cat.earnedPoints / cat.maxPoints).toFloat().coerceIn(0f, 1f) else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(cat.category.displayName, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "${cat.earnedPoints} / ${cat.maxPoints.toInt()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                    color = if (pct >= 0.75f) semantic.pass else if (pct >= 0.45f) semantic.warning else semantic.error
                                )
                            }
                        }
                    }
                }
            }

            // Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.selectedFilter == null,
                        onClick = { viewModel.setFilter(null) },
                        label = { Text("All (${report.checks.size})") }
                    )
                    CheckStatus.entries.forEach { status ->
                        val count = report.checks.count { it.status == status }
                        FilterChip(
                            selected = state.selectedFilter == status,
                            onClick = { viewModel.setFilter(status) },
                            label = { Text("${status.name} ($count)") }
                        )
                    }
                }
            }

            // Checks List
            items(filteredChecks, key = { it.checkId }) { check ->
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = check.checkName,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            StatusBadge(status = check.status)
                        }
                        Text(
                            text = check.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Action: ${check.suggestedImprovement}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Points: ${check.earnedPoints} / ${check.maxPoints} • ${check.category.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showRulesDialog) {
        ScoringRulesDialog(
            current = state.scoringConfig,
            onDismiss = { showRulesDialog = false },
            onSave = { updated ->
                viewModel.updateScoringConfig(updated)
                showRulesDialog = false
            }
        )
    }
}

@Composable
private fun ScoringRulesDialog(
    current: ScoringConfig,
    onDismiss: () -> Unit,
    onSave: (ScoringConfig) -> Unit
) {
    var minWords by remember { mutableStateOf(current.minRecommendedWords.toString()) }
    var titleWeight by remember { mutableStateOf(current.seoTitleWeight.toString()) }
    var metaWeight by remember { mutableStateOf(current.metaDescriptionWeight.toString()) }
    var kwWeight by remember { mutableStateOf(current.focusKeywordWeight.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure SEO Rules") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = minWords,
                    onValueChange = { minWords = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Min Recommended Words") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = titleWeight,
                    onValueChange = { titleWeight = it.filter { ch -> ch.isDigit() } },
                    label = { Text("SEO Title Weight") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = metaWeight,
                    onValueChange = { metaWeight = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Meta Description Weight") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = kwWeight,
                    onValueChange = { kwWeight = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Focus Keyword Weight") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    current.copy(
                        minRecommendedWords = minWords.toIntOrNull()?.coerceIn(50, 5000) ?: current.minRecommendedWords,
                        seoTitleWeight = titleWeight.toIntOrNull()?.coerceIn(1, 50) ?: current.seoTitleWeight,
                        metaDescriptionWeight = metaWeight.toIntOrNull()?.coerceIn(1, 50) ?: current.metaDescriptionWeight,
                        focusKeywordWeight = kwWeight.toIntOrNull()?.coerceIn(1, 50) ?: current.focusKeywordWeight
                    )
                )
            }) { Text("Save Rules") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

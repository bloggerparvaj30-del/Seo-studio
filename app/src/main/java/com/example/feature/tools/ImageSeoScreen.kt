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
import androidx.compose.material.icons.rounded.ImageSearch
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
import com.example.ui.theme.SeoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageSeoScreen(
    onBack: () -> Unit,
    viewModel: SeoToolsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Image SEO Inspector") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        val report = state.imageReport
        if (report == null || report.totalImages == 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.articles.size > 1) {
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
                EmptyStateCard(
                    icon = Icons.Rounded.ImageSearch,
                    title = "No Images Found",
                    message = "Add a Featured Image or inline images in the Editor to inspect ALT attributes, dimensions, formats (JPEG/PNG/WebP/SVG), and filenames."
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
            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total Images: ${report.totalImages}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Missing ALT: ${report.missingAltCount}",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (report.missingAltCount == 0) semantic.pass else semantic.error
                        )
                    }
                }
            }

            items(report.items) { img ->
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = img.src.take(72),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Format: ${img.format} • Link Valid: ${if (img.isLinkValidFormat) "Yes" else "Check URL"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (img.widthPx != null && img.heightPx != null) {
                            val sizeKb = img.fileSizeBytes?.let { "${it / 1024} KB" } ?: "N/A"
                            Text(
                                text = "Dimensions: ${img.widthPx}×${img.heightPx}px • File Size: $sizeKb",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = "ALT: ${img.altText.ifBlank { "(Missing)" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (img.hasAlt) semantic.pass else semantic.error
                        )
                        Text(
                            text = img.filenameQualityNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        img.recommendations.forEach { rec ->
                            Text("• $rec", style = MaterialTheme.typography.labelMedium, color = semantic.warning)
                        }
                    }
                }
            }
        }
    }
}

package com.example.feature.publishing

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.ConfirmationDialog
import com.example.core.design.components.ConnectivityPill
import com.example.core.design.components.EmptyStateCard
import com.example.core.design.components.SeoCard
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.PublishingStatus
import com.example.ui.theme.SeoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublishingManagerScreen(
    onBack: () -> Unit,
    onOpenBloggerAccounts: () -> Unit,
    onOpenWordPressAccounts: () -> Unit,
    viewModel: PublishingManagerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Unified Publishing Manager") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    ConnectivityPill(isOnline = state.isOnline, modifier = Modifier.padding(end = 12.dp))
                }
            )
        }
    ) { padding ->
        val article = state.article
        if (article == null) {
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                Text("Article not found.", style = MaterialTheme.typography.titleMedium)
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
            // Article SEO Preview Summary
            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Content & Snippet Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(article.seoTitle.ifBlank { article.title.ifBlank { "Untitled" } }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(article.metaDescription.ifBlank { "No meta description configured." }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Slug: /${article.slug} • Words: ${article.wordCount} • SEO Score: ${article.lastSeoScore}/100", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            state.statusBanner?.let { banner ->
                item {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.fillMaxWidth().padding(12.dp)
                        )
                    }
                }
            }

            // Destination Selection
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Select Blogs & Websites", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onOpenBloggerAccounts) { Text("+ Blogger") }
                        OutlinedButton(onClick = onOpenWordPressAccounts) { Text("+ WP") }
                    }
                }
            }

            if (state.destinations.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Publish,
                        title = "No Destinations Connected",
                        message = "Connect a Google Blogger account or WordPress website first to publish simultaneously.",
                        actionLabel = "Connect Blogger",
                        onAction = onOpenBloggerAccounts
                    )
                }
            } else {
                items(state.destinations, key = { it.id }) { dest ->
                    val checked = dest.id in state.selectedDestinationIds
                    val cats = state.availableWpCategories[dest.id].orEmpty()
                    val selectedCatIds = state.selectedWpCategoryIds[dest.id].orEmpty()

                    SeoCard(
                        onClick = { viewModel.toggleDestination(dest.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = checked, onCheckedChange = { viewModel.toggleDestination(dest.id) })
                                Icon(
                                    imageVector = if (dest.platform == PlatformType.BLOGGER) Icons.Rounded.RssFeed else Icons.Rounded.Language,
                                    contentDescription = dest.platform.name,
                                    tint = if (dest.platform == PlatformType.BLOGGER) semantic.warning else semantic.info
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dest.blogName, style = MaterialTheme.typography.titleSmall)
                                    Text("${dest.platform.name} • ${dest.blogUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (checked && dest.platform == PlatformType.WORDPRESS && cats.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(start = 12.dp, top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    cats.forEach { cat ->
                                        FilterChip(
                                            selected = cat.remoteId in selectedCatIds,
                                            onClick = { viewModel.toggleWpCategory(dest.id, cat.remoteId) },
                                            label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Status & Tags/Labels Mapping
            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Publishing Options", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PublishTargetStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = state.targetStatus == st,
                                    onClick = { viewModel.setTargetStatus(st) },
                                    label = { Text(if (st == PublishTargetStatus.DRAFT) "Save as Draft" else "Publish Live") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = state.tagsOrLabelsCsv,
                            onValueChange = viewModel::updateTagsCsv,
                            label = { Text("Tags (WordPress) / Labels (Blogger)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }
            }

            // Primary Publish CTA
            item {
                Button(
                    onClick = viewModel::requestPublishConfirmation,
                    enabled = !state.isPublishing && state.selectedDestinationIds.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("publish_confirm_trigger_button")
                ) {
                    if (state.isPublishing) {
                        CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            if (state.isOnline) "Publish to ${state.selectedDestinationIds.size} Selected Destination(s)"
                            else "Queue for Background Sync (${state.selectedDestinationIds.size})"
                        )
                    }
                }
            }

            // Per-destination live batch results + Retry Failed Only
            if (state.results.isNotEmpty()) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Batch Results", style = MaterialTheme.typography.titleMedium)
                        if (state.results.any { it.status == PublishingStatus.FAILED }) {
                            OutlinedButton(
                                onClick = viewModel::retryFailedOnly,
                                modifier = Modifier.testTag("publish_retry_failed_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Retry Failed Only")
                            }
                        }
                    }
                }
                items(state.results, key = { it.destinationId }) { res ->
                    val ok = res.status == PublishingStatus.SUCCEEDED
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = res.status.name,
                                tint = if (ok) semantic.pass else semantic.error
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${res.blogName} (${res.platform.name})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (ok) "Remote ID: ${res.remotePostId ?: "OK"} ${res.remotePostUrl ?: ""}"
                                    else "${res.errorType.name}: ${res.errorMessage ?: "Failed"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) semantic.pass else semantic.error
                                )
                            }
                        }
                    }
                }
            }

            // Historical Publishing Log for this article
            if (state.history.isNotEmpty()) {
                item {
                    Text("Publishing History", style = MaterialTheme.typography.titleMedium)
                }
                items(state.history.take(10), key = { it.id }) { h ->
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${h.platform.name} • ${h.destinationName} • ${h.status.name}", style = MaterialTheme.typography.labelLarge)
                            if (!h.remotePostUrl.isNullOrBlank()) {
                                Text(h.remotePostUrl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (!h.errorMessage.isNullOrBlank()) {
                                Text(h.errorMessage, style = MaterialTheme.typography.bodySmall, color = semantic.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showConfirmDialog) {
        ConfirmationDialog(
            title = if (state.targetStatus == PublishTargetStatus.PUBLISHED) "Confirm Live Publishing" else "Confirm Draft Upload",
            message = "This will send \"${state.article?.title?.ifBlank { "Untitled" } ?: "Untitled"}\" as ${state.targetStatus.name} to ${state.selectedDestinationIds.size} destination(s). Previously published destinations will update in place to prevent duplicates.",
            confirmText = if (state.isOnline) "Publish Now" else "Queue Sync",
            onConfirm = viewModel::executePublish,
            onDismiss = viewModel::dismissConfirmation
        )
    }
}

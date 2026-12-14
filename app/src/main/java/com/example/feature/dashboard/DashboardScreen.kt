package com.example.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.ConnectivityPill
import com.example.core.design.components.EmptyStateCard
import com.example.core.design.components.MetricCard
import com.example.core.design.components.SectionHeader
import com.example.core.design.components.SeoCard
import com.example.core.design.components.SeoScoreRing
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishingStatus
import com.example.ui.theme.SeoTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    onNewArticle: () -> Unit,
    onOpenAiWriter: () -> Unit = {},
    onOpenArticle: (String) -> Unit,
    onOpenSeoAudit: () -> Unit,
    onOpenKeywordTools: () -> Unit,
    onOpenBloggerAccounts: () -> Unit,
    onOpenWordPressAccounts: () -> Unit,
    onViewAllArticles: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic
    val bn = state.isBengaliUi

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcome Header & Connection Status
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (bn) "এসইও স্টুডিও" else "SEO Studio",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (bn) "অফলাইন এসইও ও প্রকাশনা কেন্দ্র" else "Offline-First Content & Publishing Workspace",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            )
                        }
                        ConnectivityPill(isOnline = state.isOnline)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onNewArticle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_new_article_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (bn) "নতুন" else "New")
                        }
                        FilledTonalButton(
                            onClick = onOpenAiWriter,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_ai_writer_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (bn) "AI রাইটার" else "AI Writer")
                        }
                        FilledTonalButton(
                            onClick = onOpenSeoAudit,
                            modifier = Modifier.testTag("dashboard_seo_audit_shortcut")
                        ) {
                            Icon(Icons.Rounded.Analytics, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (bn) "অডিট" else "Audit")
                        }
                    }
                }
            }
        }

        // Database Stats Grid (2x2)
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth >= 600.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            title = if (bn) "মোট আর্টিকেল" else "Total Articles",
                            value = "${state.totalArticles}",
                            icon = Icons.AutoMirrored.Rounded.Article,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = if (bn) "খসড়া" else "Drafts",
                            value = "${state.draftArticles}",
                            icon = Icons.Rounded.EditNote,
                            tint = semantic.warning,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = if (bn) "প্রকাশিত" else "Published",
                            value = "${state.publishedArticles}",
                            icon = Icons.Rounded.Publish,
                            tint = semantic.info,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = if (bn) "গড় এসইও স্কোর" else "Avg SEO Score",
                            value = "${state.averageSeoScore}/100",
                            icon = Icons.Rounded.Analytics,
                            tint = semantic.pass,
                            subtitle = if (state.totalArticles == 0) "No data" else "Local engine",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricCard(
                                title = if (bn) "মোট আর্টিকেল" else "Total Articles",
                                value = "${state.totalArticles}",
                                icon = Icons.AutoMirrored.Rounded.Article,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCard(
                                title = if (bn) "খসড়া" else "Drafts",
                                value = "${state.draftArticles}",
                                icon = Icons.Rounded.EditNote,
                                tint = semantic.warning,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricCard(
                                title = if (bn) "প্রকাশিত" else "Published",
                                value = "${state.publishedArticles}",
                                icon = Icons.Rounded.Publish,
                                tint = semantic.info,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCard(
                                title = if (bn) "গড় এসইও স্কোর" else "Avg SEO Score",
                                value = "${state.averageSeoScore}/100",
                                icon = Icons.Rounded.Analytics,
                                tint = semantic.pass,
                                subtitle = if (state.totalArticles == 0) "No data" else "Local engine",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Shortcuts & Connected Accounts
        item {
            SectionHeader(title = if (bn) "দ্রুত শর্টকাট ও অ্যাকাউন্ট" else "Quick Tools & Connected Platforms")
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SeoCard(
                    onClick = onOpenKeywordTools,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_keyword_shortcut")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Key,
                            contentDescription = "Keyword Tools",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = if (bn) "কীওয়ার্ড টুলস" else "Keyword Tools",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "BN / EN Offline",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                SeoCard(
                    onClick = onOpenSeoAudit,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Public,
                            contentDescription = "Website Audit",
                            tint = semantic.info
                        )
                        Column {
                            Text(
                                text = if (bn) "ওয়েবসাইট অডিট" else "Website Audit",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (state.isOnline) "Live HTTP ready" else "Needs internet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SeoCard(
                    onClick = onOpenBloggerAccounts,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_blogger_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.RssFeed,
                            contentDescription = "Blogger Accounts",
                            tint = semantic.warning
                        )
                        Column {
                            Text("Blogger", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${state.connectedBloggerCount} connected",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                SeoCard(
                    onClick = onOpenWordPressAccounts,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_wordpress_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Language,
                            contentDescription = "WordPress Sites",
                            tint = semantic.info
                        )
                        Column {
                            Text("WordPress", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${state.connectedWordPressCount} site(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Recent Articles
        item {
            SectionHeader(
                title = if (bn) "সাম্প্রতিক আর্টিকেল" else "Recent Articles",
                actionLabel = if (state.recentArticles.isNotEmpty()) (if (bn) "সব দেখুন" else "View All") else null,
                onActionClick = onViewAllArticles
            )
        }

        if (state.recentArticles.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.EditNote,
                    title = if (bn) "কোনো আর্টিকেল নেই" else "No Articles Yet",
                    message = if (bn) "বাংলা বা ইংরেজিতে প্রথম আর্টিকেল লিখে অফলাইন এসইও বিশ্লেষণ শুরু করুন।" else "Create your first Bengali or English article to run deterministic offline SEO checks.",
                    actionLabel = if (bn) "আর্টিকেল তৈরি করুন" else "Create First Article",
                    onAction = onNewArticle
                )
            }
        } else {
            items(state.recentArticles, key = { it.id }) { article ->
                SeoCard(
                    onClick = { onOpenArticle(article.id) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SeoScoreRing(
                            score = article.lastSeoScore,
                            size = 54.dp,
                            strokeWidth = 5.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = article.title.ifBlank { "Untitled Draft" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "${article.wordCount} words • ${article.detectedLanguage.name} • ${article.status.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Recent Publishing Activity
        item {
            SectionHeader(title = if (bn) "সাম্প্রতিক প্রকাশনা কার্যক্রম" else "Recent Publishing Activity")
        }

        if (state.recentActivity.isEmpty()) {
            item {
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (bn) "এখনও কোনো প্রকাশনা রেকর্ড নেই।" else "No Blogger or WordPress publishing activity recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(state.recentActivity, key = { it.id }) { item ->
                val ok = item.status == PublishingStatus.SUCCEEDED
                val badgeBg = if (ok) semantic.passContainer else semantic.errorContainer
                val badgeFg = if (ok) semantic.pass else semantic.error
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = item.status.name,
                                tint = badgeFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.articleTitle.ifBlank { "Untitled" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${if (item.platform == PlatformType.BLOGGER) "Blogger" else "WordPress"} • ${item.destinationName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!ok && !item.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = item.errorMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeBg
                        ) {
                            Text(
                                text = if (ok) "SENT" else "FAILED",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = if (bn) {
                    "নোট: ১৬-পয়েন্ট এসইও স্কোর স্থানীয়ভাবে অফলাইনে গণনা করা হয়; ঐচ্ছিক AI রাইটার/অ্যাসিস্ট্যান্ট কেবল আপনার সম্মতিতে চলে। এগুলো গুগলের অফিসিয়াল র‍্যাঙ্কিং সিগন্যাল নয়।"
                } else {
                    "Note: 16-point deterministic SEO scoring runs locally & offline; optional AI Writer & Assistant runs only on your explicit action with consent. Scores are not official Google ranking signals."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
        }
    }
}

package com.example.feature.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.ConnectivityPill
import com.example.core.design.components.SeoCard
import com.example.ui.theme.SeoTheme

@Composable
fun SeoToolsHubScreen(
    onOpenAiWriter: (String?) -> Unit = {},
    onOpenKeywordAnalyzer: (String?) -> Unit,
    onOpenImageSeo: (String?) -> Unit,
    onOpenTechnicalSeo: (String?) -> Unit,
    onOpenWebsiteAudit: () -> Unit,
    viewModel: SeoToolsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic
    val activeId = state.selectedArticle?.id

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SEO Tools",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Offline analyzers & live HTTP site inspection",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ConnectivityPill(isOnline = state.isOnline)
            }
        }

        item {
            ToolHubCard(
                icon = Icons.Rounded.AutoAwesome,
                tint = MaterialTheme.colorScheme.primary,
                title = "AI Article Writer",
                subtitle = "Generate bilingual (বাংলা/English) articles, outlines, FAQs & metadata with Gemini or backend AI",
                badge = "AI WRITER",
                testTag = "tools_ai_writer_card",
                onClick = { onOpenAiWriter(activeId) }
            )
        }

        item {
            ToolHubCard(
                icon = Icons.Rounded.Key,
                tint = MaterialTheme.colorScheme.primary,
                title = "Keyword Analyzer",
                subtitle = "Offline frequency, density, placement, BN/EN distribution & exact matches",
                badge = "OFFLINE",
                testTag = "tools_keyword_card",
                onClick = { onOpenKeywordAnalyzer(activeId) }
            )
        }

        item {
            ToolHubCard(
                icon = Icons.Rounded.ImageSearch,
                tint = semantic.warning,
                title = "Image SEO Inspector",
                subtitle = "ALT text audit, filename hygiene, dimensions, file size & JPEG/PNG/WebP/SVG check",
                badge = "OFFLINE",
                testTag = "tools_image_card",
                onClick = { onOpenImageSeo(activeId) }
            )
        }

        item {
            ToolHubCard(
                icon = Icons.Rounded.Code,
                tint = semantic.info,
                title = "Technical SEO & Schema",
                subtitle = "URL slug, canonical, robots, Open Graph, Twitter Card & JSON-LD generator/validator",
                badge = "OFFLINE",
                testTag = "tools_technical_card",
                onClick = { onOpenTechnicalSeo(activeId) }
            )
        }

        item {
            ToolHubCard(
                icon = Icons.Rounded.Public,
                tint = semantic.pass,
                title = "Live Website Audit",
                subtitle = "Inspect HTTP status, redirects, robots.txt, sitemap.xml, meta tags & broken links",
                badge = if (state.isOnline) "ONLINE READY" else "NEEDS INTERNET",
                testTag = "tools_website_audit_card",
                onClick = onOpenWebsiteAudit
            )
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (state.selectedArticle != null) {
                    "Active article context: ${state.selectedArticle?.title?.ifBlank { "Untitled Draft" }}"
                } else {
                    "Create an article in the Editor to run article-specific offline keyword, image, and schema tools."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ToolHubCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    badge: String,
    testTag: String,
    onClick: () -> Unit
) {
    SeoCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = tint,
                modifier = Modifier.size(30.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

package com.example.feature.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.ConnectivityPill
import com.example.core.design.components.SeoCard
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SeoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebsiteAuditScreen(
    onBack: () -> Unit,
    viewModel: SeoToolsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Live Website Audit (Online)") },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.isOnline) {
                Surface(color = semantic.warningContainer, shape = MaterialTheme.shapes.small) {
                    Text(
                        text = "You are currently offline. Live HTTP checks (redirects, sitemap.xml, robots.txt, and broken links) require an internet connection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.warning,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = state.auditUrlInput,
                onValueChange = viewModel::updateAuditUrl,
                label = { Text("Website or Page URL (https://...)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("website_audit_url_input")
            )

            Button(
                onClick = viewModel::runLiveWebsiteAudit,
                enabled = state.isOnline && !state.isAuditingLive,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("website_audit_run_button")
            ) {
                if (state.isAuditingLive) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Inspect Live Website")
                }
            }

            state.liveAuditError?.let { err ->
                Surface(color = semantic.errorContainer, shape = MaterialTheme.shapes.small) {
                    Text(err, color = semantic.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
            }

            state.liveAuditResult?.let { res ->
                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("HTTP Response & Redirects", style = MaterialTheme.typography.titleMedium)
                        Text("Status: HTTP ${res.httpStatusCode} • ${res.responseTimeMs} ms", fontWeight = FontWeight.SemiBold)
                        Text("Final URL: ${res.finalUrl}", style = MaterialTheme.typography.bodySmall)
                        Text("Redirects (${res.redirectChain.size} hops): ${res.redirectChain.joinToString(" → ")}", style = MaterialTheme.typography.bodySmall)
                    }
                }

                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Live Metadata Inspection", style = MaterialTheme.typography.titleMedium)
                        Text("Title: ${res.pageTitle.ifBlank { "(Missing)" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Description: ${res.metaDescription.ifBlank { "(Missing)" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Canonical: ${res.canonicalUrl.ifBlank { "(Missing)" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Robots: ${res.robotsMeta.ifBlank { "(Default)" }}", style = MaterialTheme.typography.bodySmall)
                        Text("OG Tags: ${res.openGraphTags.size} • Twitter Tags: ${res.twitterTags.size} • JSON-LD: ${res.jsonLdCount}", style = MaterialTheme.typography.bodySmall)
                    }
                }

                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Crawl Files & Links", style = MaterialTheme.typography.titleMedium)
                        Text("robots.txt: ${if (res.robotsTxtPresent) "Found" else "Not Found"}", style = MaterialTheme.typography.bodySmall)
                        Text("sitemap.xml: ${if (res.sitemapPresent) "Found (${res.sitemapUrlCount} URLs)" else "Not Found"}", style = MaterialTheme.typography.bodySmall)
                        Text("Checked Links: ${res.checkedLinksCount} • Broken/Restricted: ${res.brokenLinks.size}", style = MaterialTheme.typography.bodySmall)
                        if (res.robotsTxtPreview.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(res.robotsTxtPreview, style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily)
                        }
                        res.brokenLinks.forEach { broken ->
                            Text("• ${broken.url} → ${broken.message}", style = MaterialTheme.typography.bodySmall, color = semantic.error)
                        }
                    }
                }
            }
        }
    }
}

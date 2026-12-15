package com.example.feature.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.design.components.EmptyStateCard
import com.example.core.design.components.SeoCard
import com.example.core.design.components.StatusBadge
import com.example.domain.tools.SchemaTemplateType
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TechnicalSeoScreen(
    onBack: () -> Unit,
    viewModel: SeoToolsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Technical SEO & Schema (Offline)") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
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

            if (state.selectedArticle == null) {
                EmptyStateCard(
                    icon = Icons.Rounded.Code,
                    title = "No Article Selected",
                    message = "Create or open an article to inspect slug, canonical, robots, and generate JSON-LD schema templates."
                )
            }

            state.technicalReport?.let { tech ->
                listOf(tech.slugCheck, tech.canonicalCheck, tech.robotsCheck).forEach { chk ->
                    SeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(chk.checkName, style = MaterialTheme.typography.titleSmall)
                                StatusBadge(chk.status)
                            }
                            Text(chk.suggestedImprovement, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                SeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Detected HTML Meta & Social Tags", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Open Graph tags: ${tech.openGraphTags.size} • Twitter Card tags: ${tech.twitterCardTags.size} • JSON-LD blocks: ${tech.jsonLdBlocks.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            SeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Schema Markup Generator (JSON-LD)", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SchemaTemplateType.entries.forEach { type ->
                            FilterChip(
                                selected = state.selectedSchemaType == type,
                                enabled = state.selectedArticle != null,
                                onClick = { viewModel.generateSchema(type) },
                                label = { Text(type.label) },
                                modifier = Modifier.testTag("schema_chip_${type.name.lowercase()}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.jsonLdValidationInput,
                        onValueChange = viewModel::updateJsonLdInput,
                        label = { Text("JSON-LD Validator Input") },
                        minLines = 5,
                        maxLines = 12,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("technical_jsonld_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = viewModel::validateJsonLdInput,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("technical_validate_jsonld_btn")
                        ) {
                            Text("Validate JSON-LD")
                        }
                        val copyPayload = state.generatedSchema.ifBlank { state.jsonLdValidationInput }
                        if (copyPayload.isNotBlank()) {
                            OutlinedButton(
                                onClick = { clipboard.setText(AnnotatedString(copyPayload)) },
                                modifier = Modifier.testTag("technical_copy_schema_btn")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy")
                            }
                        }
                    }

                    state.jsonLdValidationResult?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("technical_validation_result")
                        )
                    }
                }
            }
        }
    }
}

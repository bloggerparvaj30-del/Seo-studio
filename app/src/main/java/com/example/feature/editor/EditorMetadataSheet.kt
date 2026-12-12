package com.example.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.Article
import com.example.domain.model.ArticleStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorMetadataSheet(
    article: Article,
    onDismiss: () -> Unit,
    onUpdateSeoTitle: (String) -> Unit,
    onUpdateMetaDesc: (String) -> Unit,
    onUpdateFocusKeyword: (String) -> Unit,
    onUpdateSecondaryKeywords: (String) -> Unit,
    onUpdateSlug: (String) -> Unit,
    onUpdateCanonical: (String) -> Unit,
    onUpdateRobots: (String) -> Unit,
    onUpdateCategories: (String) -> Unit,
    onUpdateTags: (String) -> Unit,
    onUpdateFeaturedImage: (String, String?) -> Unit,
    onUpdateFeaturedAlt: (String) -> Unit,
    onUpdateStatus: (ArticleStatus) -> Unit
) {
    var secKwText by remember(article.id) { mutableStateOf(article.secondaryKeywords.joinToString(", ")) }
    var catText by remember(article.id) { mutableStateOf(article.categories.joinToString(", ")) }
    var tagText by remember(article.id) { mutableStateOf(article.tags.joinToString(", ")) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateFeaturedImage(uri.toString(), null)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "SEO & Publishing Metadata",
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = article.seoTitle,
                onValueChange = onUpdateSeoTitle,
                label = { Text("SEO Title (${article.seoTitle.length}/60)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meta_seo_title_input"),
                singleLine = true
            )

            OutlinedTextField(
                value = article.metaDescription,
                onValueChange = onUpdateMetaDesc,
                label = { Text("Meta Description (${article.metaDescription.length}/160)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meta_description_input"),
                minLines = 2,
                maxLines = 4
            )

            OutlinedTextField(
                value = article.focusKeyword,
                onValueChange = onUpdateFocusKeyword,
                label = { Text("Focus Keyword (BN or EN)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meta_focus_keyword_input"),
                singleLine = true
            )

            OutlinedTextField(
                value = secKwText,
                onValueChange = {
                    secKwText = it
                    onUpdateSecondaryKeywords(it)
                },
                label = { Text("Secondary Keywords (comma separated)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = article.slug,
                onValueChange = onUpdateSlug,
                label = { Text("URL Slug") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meta_slug_input"),
                singleLine = true
            )

            OutlinedTextField(
                value = article.canonicalUrl,
                onValueChange = onUpdateCanonical,
                label = { Text("Canonical URL (https://...)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = article.robotsMeta,
                onValueChange = onUpdateRobots,
                label = { Text("Robots Meta (e.g. index, follow)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = catText,
                onValueChange = {
                    catText = it
                    onUpdateCategories(it)
                },
                label = { Text("Categories (comma separated)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = tagText,
                onValueChange = {
                    tagText = it
                    onUpdateTags(it)
                },
                label = { Text("Tags / Blogger Labels (comma separated)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Text("Featured Image", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = article.featuredImageUri,
                    onValueChange = { onUpdateFeaturedImage(it, null) },
                    label = { Text("Image URI or HTTPS URL") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedButton(
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "Pick image")
                    Spacer(Modifier.width(4.dp))
                    Text("Pick")
                }
            }

            OutlinedTextField(
                value = article.featuredImageAlt,
                onValueChange = onUpdateFeaturedAlt,
                label = { Text("Featured Image ALT Text") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Text("Local Publication Status", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ArticleStatus.DRAFT, ArticleStatus.READY, ArticleStatus.PUBLISHED).forEach { st ->
                    FilterChip(
                        selected = article.status == st,
                        onClick = { onUpdateStatus(st) },
                        label = { Text(st.name) }
                    )
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Done")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

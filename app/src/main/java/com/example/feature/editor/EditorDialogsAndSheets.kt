package com.example.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ai.AiAssistantAction
import com.example.domain.editor.RichTextHtmlConverter
import com.example.ui.theme.SeoTheme

@Composable
fun InsertLinkDialog(
    initialUrl: String,
    selectionLabel: String,
    onDismiss: () -> Unit,
    onApply: (String?) -> Unit
) {
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var urlError by remember(initialUrl) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Hyperlink") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = selectionLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        urlError = null
                    },
                    label = { Text("URL (https://, http://, mailto:, /slug, or #anchor)") },
                    singleLine = true,
                    isError = urlError != null,
                    supportingText = urlError?.let { err -> { Text(err) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_link_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = urlInput.trim()
                    if (trimmed.isEmpty()) {
                        onApply(null)
                    } else {
                        val safe = RichTextHtmlConverter.sanitizeHrefUrl(trimmed)
                        if (safe == null) {
                            urlError = "Enter a valid https://, http://, mailto:, /path, or #anchor URL."
                        } else {
                            onApply(safe)
                        }
                    }
                },
                modifier = Modifier.testTag("editor_link_apply_button")
            ) { Text("Apply") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialUrl.isNotBlank()) {
                    TextButton(onClick = { onApply(null) }) { Text("Remove") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun InsertOrEditImageDialog(
    initialUrl: String = "",
    initialAlt: String = "",
    initialCaption: String = "",
    isEdit: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (url: String, alt: String, caption: String) -> Unit
) {
    var imageUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var imageAlt by remember(initialAlt) { mutableStateOf(initialAlt) }
    var imageCaption by remember(initialCaption) { mutableStateOf(initialCaption) }
    var imageError by remember(initialUrl) { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            imageUrl = uri.toString()
            imageError = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Edit Image Details" else "Insert Image") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = imageUrl,
                        onValueChange = {
                            imageUrl = it
                            imageError = null
                        },
                        label = { Text("Image URL or URI") },
                        singleLine = true,
                        isError = imageError != null,
                        supportingText = imageError?.let { err -> { Text(err) } },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Rounded.Image, contentDescription = "Pick from gallery")
                    }
                }
                OutlinedTextField(
                    value = imageAlt,
                    onValueChange = { imageAlt = it },
                    label = { Text("ALT Text (SEO & Accessibility)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = imageCaption,
                    onValueChange = { imageCaption = it },
                    label = { Text("Caption (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeSrc = RichTextHtmlConverter.sanitizeImageSrc(imageUrl)
                    if (safeSrc.isBlank()) {
                        imageError = "Enter a valid https://, http://, content://, or /path image source."
                    } else {
                        onConfirm(safeSrc, imageAlt.trim(), imageCaption.trim())
                    }
                },
                enabled = imageUrl.isNotBlank()
            ) { Text(if (isEdit) "Update" else "Insert") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun EditorFindReplaceDialog(
    modeLabel: String,
    onDismiss: () -> Unit,
    onReplaceFirst: (find: String, replace: String) -> Unit,
    onReplaceAll: (find: String, replace: String) -> Unit
) {
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Find & Replace ($modeLabel)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = findText,
                    onValueChange = { findText = it },
                    label = { Text("Find") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("find_replace_find_input")
                )
                OutlinedTextField(
                    value = replaceText,
                    onValueChange = { replaceText = it },
                    label = { Text("Replace with") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("find_replace_replace_input")
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onReplaceFirst(findText, replaceText)
                        onDismiss()
                    },
                    enabled = findText.isNotEmpty()
                ) { Text("Replace 1") }
                Button(
                    onClick = {
                        onReplaceAll(findText, replaceText)
                        onDismiss()
                    },
                    enabled = findText.isNotEmpty(),
                    modifier = Modifier.testTag("find_replace_all_button")
                ) { Text("Replace All") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InEditorAiAssistantSheet(
    assistState: AiAssistUiState,
    hasSelectionRange: Boolean,
    focusedTextPreview: String,
    providerLabel: String,
    onDismiss: () -> Unit,
    onRunAction: (AiAssistantAction) -> Unit,
    onGrantConsent: () -> Unit,
    onCancelGeneration: () -> Unit,
    onReplaceSelection: () -> Unit,
    onInsertBelow: () -> Unit,
    onCopyResult: (String) -> Unit,
    onOpenFullAiWriter: () -> Unit
) {
    val semantic = SeoTheme.semantic
    ModalBottomSheet(onDismissRequest = {
        onCancelGeneration()
        onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "AI Writing Assistant",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$providerLabel • ${if (hasSelectionRange) "Selected text target" else "Focused paragraph target"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = {
                    onDismiss()
                    onOpenFullAiWriter()
                }) {
                    Text("Full AI Writer")
                }
            }

            if (focusedTextPreview.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Target: \"${focusedTextPreview.take(140)}${if (focusedTextPreview.length > 140) "…" else ""}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Action Grid
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiAssistantAction.entries.forEach { action ->
                    FilterChip(
                        selected = assistState.selectedAction == action,
                        onClick = { onRunAction(action) },
                        enabled = !assistState.isLoading,
                        label = { Text(action.displayName, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("ai_assist_action_${action.name.lowercase()}")
                    )
                }
            }

            if (assistState.requiresConsent) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantic.warningContainer,
                    border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val serviceLabel = assistState.consentServiceName.ifBlank { providerLabel }
                        val hostLine = assistState.consentDestinationHost.takeIf { it.isNotBlank() }
                        Text(
                            text = "AI Data Sharing Consent",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildString {
                                append("Only the ${if (hasSelectionRange) "selected text" else "focused block"} and brief article title/keyword context will be sent to $serviceLabel")
                                if (hostLine != null) append(" (host: $hostLine)")
                                append(" when you run an AI action. Changing provider or endpoint requires fresh consent, and you can revoke it anytime in Settings.")
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = onGrantConsent,
                            modifier = Modifier.testTag("ai_assist_consent_button")
                        ) {
                            Text("Allow & Continue")
                        }
                    }
                }
            }

            if (assistState.isLoading) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "${assistState.selectedAction?.displayName ?: "Processing"}...",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            TextButton(onClick = onCancelGeneration) {
                                Text("Cancel")
                            }
                        }
                        if (assistState.streamingPreview.isNotBlank()) {
                            Text(
                                text = assistState.streamingPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            assistState.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantic.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.error,
                            modifier = Modifier.weight(1f)
                        )
                        assistState.selectedAction?.let { act ->
                            IconButton(onClick = { onRunAction(act) }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = semantic.error)
                            }
                        }
                    }
                }
            }

            assistState.generatedResult?.let { result ->
                HorizontalDivider()
                Text(
                    text = "Preview Suggestion (Your document has not been modified yet)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    Text(
                        text = result,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                            .testTag("ai_assist_result_preview")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onReplaceSelection,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_assist_replace_btn")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (hasSelectionRange) "Replace Selection" else "Replace Block")
                    }
                    OutlinedButton(
                        onClick = onInsertBelow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_assist_insert_below_btn")
                    ) {
                        Text("Insert Below")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { onCopyResult(result) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    TextButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

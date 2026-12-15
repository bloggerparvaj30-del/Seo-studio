package com.example.feature.aiwriter

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.example.core.database.entity.AiGenerationHistoryEntity
import com.example.core.preferences.AiProviderMode
import com.example.domain.ai.AiDestinationConsent
import com.example.domain.ai.AiModelCatalog
import com.example.domain.ai.AiProviderException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiConsentDialog(
    providerMode: AiProviderMode,
    backendEndpointUrl: String = "",
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val serviceName = AiDestinationConsent.destinationServiceName(providerMode)
    val hostLabel = AiDestinationConsent.destinationHostLabel(providerMode, backendEndpointUrl)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Enable AI Writing Services?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Only the article topic, prompt instructions, and selected text you explicitly submit will be sent to $serviceName (destination: $hostLabel).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Changing your AI provider or backend host invalidates consent and asks again. SEO Studio never transmits Blogger/WordPress tokens, private credentials, or background drafts. You can revoke AI consent anytime in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                modifier = Modifier.testTag("ai_writer_consent_accept")
            ) { Text("I Agree & Enable AI") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiProviderSettingsSheet(
    currentMode: AiProviderMode,
    currentEndpointUrl: String,
    currentModelId: String,
    consentGranted: Boolean = false,
    isTestingConnection: Boolean = false,
    connectionTestMessage: String? = null,
    connectionTestError: Boolean = false,
    saveErrorMessage: String? = null,
    onTestConnection: (AiProviderMode, String, String) -> Unit = { _, _, _ -> },
    onClearFeedback: () -> Unit = {},
    onRevokeConsent: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (AiProviderMode, String, String) -> Unit
) {
    var mode by remember(currentMode) { mutableStateOf(currentMode) }
    var endpoint by remember(currentEndpointUrl) { mutableStateOf(currentEndpointUrl) }
    var model by remember(currentModelId) { mutableStateOf(currentModelId) }
    var endpointError by remember { mutableStateOf<String?>(null) }
    var modelError by remember { mutableStateOf<String?>(null) }
    val catalog = AiModelCatalog.modelsFor(mode)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "AI Provider & Model Configuration",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Use built-in Gemini (Firebase AI Logic) with zero API keys, or point to your authenticated HTTPS backend proxy for Gemini/OpenAI.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AiProviderMode.entries.forEach { option ->
                    val label = when (option) {
                        AiProviderMode.FIREBASE_GEMINI -> "Gemini — Firebase AI Logic (Built-in)"
                        AiProviderMode.BACKEND_GEMINI -> "Gemini — Secure Backend Proxy"
                        AiProviderMode.BACKEND_OPENAI -> "OpenAI — Secure Backend Proxy"
                    }
                    FilterChip(
                        selected = mode == option,
                        onClick = {
                            mode = option
                            model = AiModelCatalog.defaultModelFor(option)
                            modelError = null
                            endpointError = null
                            onClearFeedback()
                        },
                        label = { Text(label) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (mode != AiProviderMode.FIREBASE_GEMINI) {
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = {
                        endpoint = it
                        endpointError = null
                        onClearFeedback()
                    },
                    label = { Text("HTTPS Backend Proxy Endpoint URL") },
                    placeholder = { Text("https://api.yourdomain.com/v1/ai/generate") },
                    singleLine = true,
                    isError = endpointError != null,
                    supportingText = endpointError?.let { err -> { Text(err) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_backend_endpoint_input")
                )
            }

            Text(
                text = "Supported Models for ${mode.displayName}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                catalog.forEach { spec ->
                    FilterChip(
                        selected = model.equals(spec.id, ignoreCase = true),
                        onClick = {
                            model = spec.id
                            modelError = null
                            onClearFeedback()
                        },
                        label = { Text(spec.displayName, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            OutlinedTextField(
                value = model,
                onValueChange = {
                    model = it
                    modelError = null
                    onClearFeedback()
                },
                label = { Text("Validated Model ID") },
                singleLine = true,
                isError = modelError != null,
                supportingText = modelError?.let { err -> { Text(err) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_model_id_input")
            )

            saveErrorMessage?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            connectionTestMessage?.let { msg ->
                Surface(
                    color = if (connectionTestError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_provider_test_status")
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (connectionTestError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    val validEndpoint = if (mode == AiProviderMode.FIREBASE_GEMINI) {
                        endpoint.trim()
                    } else {
                        try {
                            AiModelCatalog.validateHttpsBackendEndpoint(endpoint)
                        } catch (e: AiProviderException) {
                            endpointError = e.message
                            return@OutlinedButton
                        }
                    }
                    val validModel = try {
                        AiModelCatalog.validateModel(mode, model)
                    } catch (e: AiProviderException) {
                        modelError = e.message
                        return@OutlinedButton
                    }
                    onTestConnection(mode, validEndpoint, validModel)
                },
                enabled = !isTestingConnection,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_provider_test_btn")
            ) {
                if (isTestingConnection) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Testing Connection...")
                } else {
                    Text("Test Connection")
                }
            }

            if (consentGranted) {
                OutlinedButton(
                    onClick = onRevokeConsent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_revoke_consent_btn")
                ) {
                    Text("Revoke Active AI Data Consent")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val validEndpoint = if (mode == AiProviderMode.FIREBASE_GEMINI) {
                            endpoint.trim()
                        } else {
                            try {
                                AiModelCatalog.validateHttpsBackendEndpoint(endpoint)
                            } catch (e: AiProviderException) {
                                endpointError = e.message
                                return@Button
                            }
                        }
                        val validModel = try {
                            AiModelCatalog.validateModel(mode, model)
                        } catch (e: AiProviderException) {
                            modelError = e.message
                            return@Button
                        }
                        onSave(mode, validEndpoint, validModel)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_provider_save_btn")
                ) {
                    Text("Save Config")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiGenerationHistorySheet(
    history: List<AiGenerationHistoryEntity>,
    onDismiss: () -> Unit,
    onSelect: (AiGenerationHistoryEntity) -> Unit,
    onDelete: (String) -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Saved AI Generation History (${history.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (history.isEmpty()) {
                Text(
                    text = "No AI-generated articles saved yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history, key = { it.id }) { item ->
                        Surface(
                            onClick = { onSelect(item) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = item.generatedTitle.ifBlank { item.topic },
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.wordCount} words • SEO ${item.seoScore}/100 • ${item.language.uppercase()} • ${formatter.format(Date(item.createdAt))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDelete(item.id) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete history entry",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun InsertOverwriteConfirmationDialog(
    articleTitle: String,
    onReplace: () -> Unit,
    onAppend: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert into Existing Article?") },
        text = {
            Text(
                text = "\"${articleTitle.ifBlank { "Current Draft" }}\" already has content. Choose whether to append the AI output below existing paragraphs or replace the draft.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onAppend) { Text("Append Below") }
                Button(onClick = onReplace) { Text("Replace") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

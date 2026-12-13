package com.example.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.design.components.ConfirmationDialog
import com.example.core.design.components.SeoScoreRing
import com.example.domain.editor.BlockType
import com.example.domain.editor.RichBlock
import com.example.domain.model.EditorMode
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SeoTheme
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    onOpenSeoReport: (String) -> Unit,
    onOpenPublishing: (String) -> Unit,
    viewModel: EditorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic
    val scope = rememberCoroutineScope()

    var showMetadataSheet by remember { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var showFindReplaceDialog by remember { mutableStateOf(false) }
    var showImageInsertDialog by remember { mutableStateOf(false) }
    var showViewModeMenu by remember { mutableStateOf(false) }
    var isTitleFocused by remember { mutableStateOf(false) }

    val hasPendingSeoMeta = state.article.focusKeyword.isBlank() || state.article.metaDescription.isBlank()
    val readMinutes = maxOf(1, (state.article.wordCount + 199) / 200)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Premium Blogger-style Top Header with subtle gradient atmosphere
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                            Color.Transparent
                        )
                    )
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    val saved = viewModel.saveNow()
                                    onOpenSeoReport(saved.id)
                                }
                            }
                            .testTag("editor_seo_score_badge")
                            .padding(2.dp)
                    ) {
                        SeoScoreRing(
                            score = state.article.lastSeoScore,
                            size = 42.dp,
                            strokeWidth = 4.dp
                        )
                    }

                    // Premium View Mode Switcher Pill (Compose / HTML)
                    Box {
                        Surface(
                            onClick = { showViewModeMenu = true },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag(
                                if (state.editorMode == EditorMode.RICH_TEXT) "editor_mode_rich" else "editor_mode_html"
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.editorMode == EditorMode.RICH_TEXT) Icons.Rounded.Edit else Icons.Rounded.Code,
                                    contentDescription = "Editor View Mode",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (state.editorMode == EditorMode.RICH_TEXT) "Compose" else "HTML",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showViewModeMenu,
                            onDismissRequest = { showViewModeMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Compose view") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                trailingIcon = if (state.editorMode == EditorMode.RICH_TEXT) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showViewModeMenu = false
                                    if (state.showLivePreview) viewModel.toggleLivePreview()
                                    viewModel.requestModeSwitch(EditorMode.RICH_TEXT)
                                },
                                modifier = Modifier.testTag("editor_mode_rich_option")
                            )
                            DropdownMenuItem(
                                text = { Text("HTML view") },
                                leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null) },
                                trailingIcon = if (state.editorMode == EditorMode.HTML_SOURCE) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showViewModeMenu = false
                                    if (state.showLivePreview) viewModel.toggleLivePreview()
                                    viewModel.requestModeSwitch(EditorMode.HTML_SOURCE)
                                },
                                modifier = Modifier.testTag("editor_mode_html_option")
                            )
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // Tactile Preview Emulator Toggle
                    Surface(
                        onClick = { viewModel.toggleLivePreview() },
                        shape = RoundedCornerShape(10.dp),
                        color = if (state.showLivePreview) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        border = if (state.showLivePreview) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        } else null,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("editor_mode_preview")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = "Preview Post",
                                tint = if (state.showLivePreview) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.saveManualRevision() },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("editor_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = "Save Draft Snapshot",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Prominent Blogger-style Publish Pill
                    Button(
                        onClick = {
                            scope.launch {
                                val saved = viewModel.saveNow()
                                onOpenPublishing(saved.id)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("editor_publish_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Publish Post",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Publish",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Editorial Underlined Title Sheet
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 8.dp)
                    ) {
                        if (state.article.title.isEmpty()) {
                            Text(
                                text = "Title (English or বাংলা)",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                        BasicTextField(
                            value = state.article.title,
                            onValueChange = viewModel::updateTitle,
                            textStyle = MaterialTheme.typography.headlineSmall.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isTitleFocused = it.isFocused }
                                .testTag("editor_title_input")
                        )
                    }

                    val underlineColor by animateColorAsState(
                        targetValue = if (isTitleFocused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        },
                        animationSpec = spring(),
                        label = "title_underline"
                    )
                    HorizontalDivider(
                        thickness = if (isTitleFocused) 1.5.dp else 1.dp,
                        color = underlineColor
                    )
                }

                // Telemetry & Quick Action Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${state.article.wordCount} words • ${state.article.characterCount} chars • ~${readMinutes}m • ${state.article.detectedLanguage.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (state.article.focusKeyword.isNotBlank()) {
                            Surface(
                                onClick = { showMetadataSheet = true },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = state.article.focusKeyword,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isSaving) semantic.warning else semantic.pass)
                            )
                            Text(
                                text = if (state.isSaving) "Saving" else if (state.lastSavedTimestamp != null) "Saved" else "Draft",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isSaving) semantic.warning else semantic.pass,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Surface(
                            onClick = {
                                scope.launch {
                                    val saved = viewModel.saveNow()
                                    onOpenSeoReport(saved.id)
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.testTag("editor_full_seo_report_btn")
                        ) {
                            Text(
                                text = "SEO Report",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            }
        }

        AnimatedVisibility(
            visible = state.statusMessage != null,
            enter = fadeIn(animationSpec = spring()),
            exit = fadeOut(animationSpec = spring())
        ) {
            state.statusMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearStatusMessage() }) {
                            Text("OK")
                        }
                    }
                }
            }
        }

        // Main Editor Canvas or Live Preview Emulator
        when {
            state.showLivePreview -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    NativeHtmlPreview(
                        title = state.article.title,
                        html = state.htmlSource,
                        slug = state.article.slug,
                        tags = state.article.tags.ifEmpty { state.article.categories },
                        featuredImageUri = state.article.featuredImageUri,
                        featuredImageAlt = state.article.featuredImageAlt,
                        wordCount = state.article.wordCount
                    )
                }
            }
            state.editorMode == EditorMode.RICH_TEXT -> {
                RichTextEditorPane(
                    state = state,
                    hasPendingSeoMeta = hasPendingSeoMeta,
                    onOpenSettings = { showMetadataSheet = true },
                    onFocusBlock = viewModel::setFocusedBlock,
                    onConsumedAutoFocus = viewModel::clearPendingFocus,
                    onBlockTextChange = viewModel::updateBlockText,
                    onRemoveBlock = viewModel::removeBlock,
                    onChangeBlockType = viewModel::changeFocusedBlockType,
                    onToggleStyle = viewModel::toggleFocusedStyle,
                    onOpenLinkDialog = { showLinkDialog = true },
                    onOpenImageDialog = { showImageInsertDialog = true },
                    onInsertTable = {
                        viewModel.insertBlockAfterFocused(
                            type = BlockType.TABLE,
                            tableRows = listOf(
                                listOf("Header 1", "Header 2"),
                                listOf("Value 1", "Value 2")
                            )
                        )
                    },
                    onInsertDivider = { viewModel.insertBlockAfterFocused(BlockType.DIVIDER) },
                    onInsertParagraph = { viewModel.insertBlockAfterFocused(BlockType.PARAGRAPH) },
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    modifier = Modifier.weight(1f)
                )
            }
            else -> {
                HtmlSourceEditorPane(
                    state = state,
                    hasPendingSeoMeta = hasPendingSeoMeta,
                    onOpenSettings = { showMetadataSheet = true },
                    onHtmlChange = viewModel::updateHtmlSource,
                    onFormat = viewModel::formatHtmlDocument,
                    onOpenFindReplace = { showFindReplaceDialog = true },
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showMetadataSheet) {
        EditorMetadataSheet(
            article = state.article,
            onDismiss = { showMetadataSheet = false },
            onUpdateSeoTitle = viewModel::updateSeoTitle,
            onUpdateMetaDesc = viewModel::updateMetaDescription,
            onUpdateFocusKeyword = viewModel::updateFocusKeyword,
            onUpdateSecondaryKeywords = viewModel::updateSecondaryKeywords,
            onUpdateSlug = viewModel::updateSlug,
            onUpdateCanonical = viewModel::updateCanonicalUrl,
            onUpdateRobots = viewModel::updateRobotsMeta,
            onUpdateCategories = viewModel::updateCategories,
            onUpdateTags = viewModel::updateTags,
            onUpdateFeaturedImage = viewModel::updateFeaturedImage,
            onUpdateFeaturedAlt = viewModel::updateFeaturedImageAlt,
            onUpdateStatus = viewModel::updateStatus
        )
    }

    if (showLinkDialog) {
        val currentLink = state.richBlocks.firstOrNull { it.id == state.focusedBlockId }?.style?.linkUrl.orEmpty()
        var urlInput by remember { mutableStateOf(currentLink) }
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Hyperlink Block") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("URL (https://... or /slug)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setLinkOnFocusedBlock(urlInput)
                    showLinkDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showImageInsertDialog) {
        InsertImageDialog(
            onDismiss = { showImageInsertDialog = false },
            onInsert = { url, alt ->
                viewModel.insertBlockAfterFocused(BlockType.IMAGE, imageUrl = url, imageAlt = alt)
                showImageInsertDialog = false
            }
        )
    }

    if (showFindReplaceDialog) {
        var findText by remember { mutableStateOf("") }
        var replaceText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFindReplaceDialog = false },
            title = { Text("Search & Replace in HTML") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = findText,
                        onValueChange = { findText = it },
                        label = { Text("Find") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = replaceText,
                        onValueChange = { replaceText = it },
                        label = { Text("Replace with") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.replaceInHtml(findText, replaceText, replaceAll = true)
                    showFindReplaceDialog = false
                }) { Text("Replace All") }
            },
            dismissButton = {
                TextButton(onClick = { showFindReplaceDialog = false }) { Text("Cancel") }
            }
        )
    }

    state.pendingModeSwitchConfirmation?.let {
        ConfirmationDialog(
            title = "Switch to Compose Mode?",
            message = "Your HTML source contains unclosed tags or custom HTML elements. Unsupported tags will be preserved as raw HTML blocks, or you can cancel to inspect HTML first.",
            confirmText = "Switch Safely",
            onConfirm = viewModel::confirmModeSwitch,
            onDismiss = viewModel::dismissModeSwitchConfirmation
        )
    }
}

private fun blockTypeShortLabel(type: BlockType?): String = when (type) {
    BlockType.H1 -> "H1"
    BlockType.H2 -> "H2"
    BlockType.H3 -> "H3"
    BlockType.BLOCKQUOTE -> "Quote"
    BlockType.UNORDERED_LIST_ITEM -> "Bullets"
    BlockType.ORDERED_LIST_ITEM -> "Numbered"
    else -> "Normal"
}

@Composable
private fun RichTextEditorPane(
    state: EditorUiState,
    hasPendingSeoMeta: Boolean,
    onOpenSettings: () -> Unit,
    onFocusBlock: (String) -> Unit,
    onConsumedAutoFocus: () -> Unit,
    onBlockTextChange: (String, String) -> Unit,
    onRemoveBlock: (String) -> Unit,
    onChangeBlockType: (BlockType) -> Unit,
    onToggleStyle: (bold: Boolean, italic: Boolean, underline: Boolean, strikethrough: Boolean) -> Unit,
    onOpenLinkDialog: () -> Unit,
    onOpenImageDialog: () -> Unit,
    onInsertTable: () -> Unit,
    onInsertDivider: () -> Unit,
    onInsertParagraph: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusedBlock = state.richBlocks.firstOrNull { it.id == state.focusedBlockId }
    var showTextStyleMenu by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Sleek Blogger-style Formatting Ribbon + Pinned Settings Gear
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ToolbarIconButton(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        enabled = state.canUndo,
                        onClick = onUndo
                    )
                    ToolbarIconButton(
                        icon = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        enabled = state.canRedo,
                        onClick = onRedo
                    )

                    VerticalDivider(
                        modifier = Modifier
                            .height(22.dp)
                            .padding(horizontal = 3.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )

                    // Paragraph / Heading selector dropdown
                    Box {
                        Surface(
                            onClick = { showTextStyleMenu = true },
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = blockTypeShortLabel(focusedBlock?.type),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Text Style",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showTextStyleMenu,
                            onDismissRequest = { showTextStyleMenu = false }
                        ) {
                            listOf(
                                Triple(BlockType.PARAGRAPH, "Normal", MaterialTheme.typography.bodyMedium),
                                Triple(BlockType.H1, "Major heading", MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)),
                                Triple(BlockType.H2, "Heading", MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)),
                                Triple(BlockType.H3, "Subheading", MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)),
                                Triple(BlockType.BLOCKQUOTE, "Blockquote", MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic))
                            ).forEach { (type, title, previewStyle) ->
                                DropdownMenuItem(
                                    text = { Text(title, style = previewStyle) },
                                    trailingIcon = if (focusedBlock?.type == type) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                    } else null,
                                    onClick = {
                                        showTextStyleMenu = false
                                        onChangeBlockType(type)
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(2.dp))

                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatBold,
                        contentDescription = "Bold",
                        selected = focusedBlock?.style?.bold == true,
                        onClick = { onToggleStyle(true, false, false, false) }
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatItalic,
                        contentDescription = "Italic",
                        selected = focusedBlock?.style?.italic == true,
                        onClick = { onToggleStyle(false, true, false, false) }
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatUnderlined,
                        contentDescription = "Underline",
                        selected = focusedBlock?.style?.underline == true,
                        onClick = { onToggleStyle(false, false, true, false) }
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatStrikethrough,
                        contentDescription = "Strikethrough",
                        selected = focusedBlock?.style?.strikethrough == true,
                        onClick = { onToggleStyle(false, false, false, true) }
                    )

                    VerticalDivider(
                        modifier = Modifier
                            .height(22.dp)
                            .padding(horizontal = 3.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )

                    ToolbarIconButton(
                        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "Bulleted list",
                        selected = focusedBlock?.type == BlockType.UNORDERED_LIST_ITEM,
                        onClick = { onChangeBlockType(BlockType.UNORDERED_LIST_ITEM) }
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatListNumbered,
                        contentDescription = "Numbered list",
                        selected = focusedBlock?.type == BlockType.ORDERED_LIST_ITEM,
                        onClick = { onChangeBlockType(BlockType.ORDERED_LIST_ITEM) }
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatQuote,
                        contentDescription = "Quote",
                        selected = focusedBlock?.type == BlockType.BLOCKQUOTE,
                        onClick = { onChangeBlockType(BlockType.BLOCKQUOTE) }
                    )

                    VerticalDivider(
                        modifier = Modifier
                            .height(22.dp)
                            .padding(horizontal = 3.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )

                    ToolbarIconButton(
                        icon = Icons.Rounded.Link,
                        contentDescription = "Insert link",
                        selected = !focusedBlock?.style?.linkUrl.isNullOrBlank(),
                        onClick = onOpenLinkDialog
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.Image,
                        contentDescription = "Insert image",
                        onClick = onOpenImageDialog
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.TableChart,
                        contentDescription = "Insert table",
                        onClick = onInsertTable
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.HorizontalRule,
                        contentDescription = "Insert horizontal line",
                        onClick = onInsertDivider
                    )
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(24.dp)
                        .padding(horizontal = 4.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                )

                // Pinned Post Settings Gear with subtle attention dot if SEO meta incomplete
                Box(modifier = Modifier.testTag("editor_meta_button")) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Post & SEO Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (hasPendingSeoMeta) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(SeoTheme.semantic.warning)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

        // Seamless Editorial Writing Sheet
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(state.richBlocks, key = { _, block -> block.id }) { index, block ->
                    val orderedNumber = if (block.type == BlockType.ORDERED_LIST_ITEM) {
                        var count = 1
                        var cursor = index - 1
                        while (cursor >= 0 && state.richBlocks[cursor].type == BlockType.ORDERED_LIST_ITEM) {
                            count++
                            cursor--
                        }
                        count
                    } else 1

                    BloggerCanvasBlockRow(
                        block = block,
                        isFirstBlock = index == 0,
                        orderedNumber = orderedNumber,
                        isFocused = block.id == state.focusedBlockId,
                        shouldAutoFocus = block.id == state.pendingFocusBlockId,
                        canRemove = state.richBlocks.size > 1,
                        onFocus = { onFocusBlock(block.id) },
                        onConsumedAutoFocus = onConsumedAutoFocus,
                        onTextChange = { onBlockTextChange(block.id, it) },
                        onRemove = { onRemoveBlock(block.id) }
                    )
                }

                item {
                    // Tapping open canvas area continues writing seamlessly
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onInsertParagraph()
                            }
                            .padding(top = 14.dp)
                    ) {
                        Surface(
                            onClick = onInsertParagraph,
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("editor_add_block_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "New Paragraph",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            Color.Transparent
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        } else null,
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun BloggerCanvasBlockRow(
    block: RichBlock,
    isFirstBlock: Boolean,
    orderedNumber: Int,
    isFocused: Boolean,
    shouldAutoFocus: Boolean,
    canRemove: Boolean,
    onFocus: () -> Unit,
    onConsumedAutoFocus: () -> Unit,
    onTextChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val semantic = SeoTheme.semantic
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(shouldAutoFocus) {
        if (shouldAutoFocus) {
            runCatching { focusRequester.requestFocus() }
            onConsumedAutoFocus()
        }
    }

    val topBreathing = when (block.type) {
        BlockType.H1 -> 10.dp
        BlockType.H2 -> 8.dp
        BlockType.H3 -> 6.dp
        else -> 2.dp
    }

    val textStyle = when (block.type) {
        BlockType.H1 -> MaterialTheme.typography.headlineMedium.copy(lineHeight = 34.sp)
        BlockType.H2 -> MaterialTheme.typography.headlineSmall.copy(lineHeight = 30.sp)
        BlockType.H3 -> MaterialTheme.typography.titleLarge.copy(lineHeight = 28.sp)
        BlockType.BLOCKQUOTE -> MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic, lineHeight = 26.sp)
        else -> MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp)
    }.copy(
        fontWeight = if (block.style.bold || block.type in listOf(BlockType.H1, BlockType.H2, BlockType.H3)) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (block.style.italic || block.type == BlockType.BLOCKQUOTE) FontStyle.Italic else FontStyle.Normal,
        textDecoration = when {
            block.style.underline && block.style.strikethrough -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
            block.style.underline -> TextDecoration.Underline
            block.style.strikethrough -> TextDecoration.LineThrough
            else -> TextDecoration.None
        },
        color = MaterialTheme.colorScheme.onBackground
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topBreathing, bottom = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Subtle editorial cursor-margin indicator without boxing the writing flow
        Box(
            modifier = Modifier
                .padding(end = 8.dp, top = 6.dp)
                .width(2.5.dp)
                .height(if (isFocused) 18.dp else 0.dp)
                .clip(CircleShape)
                .background(if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent)
        )

        when (block.type) {
            BlockType.DIVIDER -> {
                HorizontalDivider(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline
                )
            }
            BlockType.IMAGE -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    AsyncImage(
                        model = block.imageUrl,
                        contentDescription = block.imageAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (block.imageAlt.isNotBlank()) semantic.passContainer else semantic.warningContainer,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = if (block.imageAlt.isNotBlank()) "ALT: ${block.imageAlt}" else "Missing ALT text",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (block.imageAlt.isNotBlank()) semantic.pass else semantic.warning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            BlockType.TABLE -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Table (${block.tableRows.size} rows)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    block.tableRows.forEach { row ->
                        Text(row.joinToString("  |  "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            BlockType.RAW_HTML_PRESERVED -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(10.dp)
                ) {
                    Text("Custom HTML Block", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(block.rawHtml.take(180), style = MaterialTheme.typography.bodySmall, fontFamily = MonoFontFamily)
                }
            }
            else -> {
                if (block.type == BlockType.BLOCKQUOTE) {
                    Box(
                        modifier = Modifier
                            .padding(end = 10.dp, top = 4.dp)
                            .width(3.dp)
                            .height(22.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                    )
                } else if (block.type == BlockType.UNORDERED_LIST_ITEM || block.type == BlockType.ORDERED_LIST_ITEM) {
                    Text(
                        text = if (block.type == BlockType.UNORDERED_LIST_ITEM) "•" else "$orderedNumber.",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 2.dp, end = 10.dp)
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    if (block.text.isEmpty()) {
                        val placeholder = when {
                            block.type == BlockType.H1 -> "Major heading..."
                            block.type == BlockType.H2 -> "Heading..."
                            block.type == BlockType.H3 -> "Subheading..."
                            block.type == BlockType.BLOCKQUOTE -> "Quote text..."
                            block.type == BlockType.UNORDERED_LIST_ITEM || block.type == BlockType.ORDERED_LIST_ITEM -> "List item..."
                            isFirstBlock -> "Start writing your post..."
                            else -> ""
                        }
                        if (placeholder.isNotEmpty()) {
                            Text(
                                text = placeholder,
                                style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                            )
                        }
                    }
                    BasicTextField(
                        value = block.text,
                        onValueChange = onTextChange,
                        textStyle = textStyle,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { if (it.isFocused) onFocus() }
                            .testTag(if (isFocused) "editor_focused_block_input" else "editor_block_input_${block.id}")
                    )
                }
            }
        }

        val showDelete = canRemove && (isFocused || block.type in listOf(
            BlockType.IMAGE, BlockType.TABLE, BlockType.DIVIDER, BlockType.RAW_HTML_PRESERVED
        ))
        if (showDelete) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove block",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun HtmlSourceEditorPane(
    state: EditorUiState,
    hasPendingSeoMeta: Boolean,
    onOpenSettings: () -> Unit,
    onHtmlChange: (String) -> Unit,
    onFormat: () -> Unit,
    onOpenFindReplace: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = SeoTheme.semantic
    val visualTransformation = remember(semantic) {
        HtmlSyntaxVisualTransformation(
            tagColor = semantic.codeTag,
            attrColor = semantic.codeAttr,
            stringColor = semantic.codeString,
            commentColor = semantic.codeComment
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ToolbarIconButton(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo HTML",
                    enabled = state.canUndo,
                    onClick = onUndo
                )
                ToolbarIconButton(
                    icon = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo HTML",
                    enabled = state.canRedo,
                    onClick = onRedo
                )
                IconButton(
                    onClick = onFormat,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("html_format_button")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Format HTML", modifier = Modifier.size(19.dp))
                }
                IconButton(
                    onClick = onOpenFindReplace,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("html_find_replace_button")
                ) {
                    Icon(Icons.Rounded.FindReplace, contentDescription = "Search and Replace", modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (state.htmlValidation.isValid) semantic.passContainer else semantic.errorContainer
                ) {
                    Text(
                        text = if (state.htmlValidation.isValid) "Valid HTML" else "${state.htmlValidation.errors.size} Error(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.htmlValidation.isValid) semantic.pass else semantic.error,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Box(modifier = Modifier.testTag("editor_meta_button")) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "Post & SEO Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (hasPendingSeoMeta) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(semantic.warning)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

        if (!state.htmlValidation.isValid) {
            Surface(color = semantic.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = state.htmlValidation.errors.firstOrNull().orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.error,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        val lines = remember(state.htmlSource) { maxOf(1, state.htmlSource.count { it == '\n' } + 1) }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(34.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (ln in 1..lines) {
                    Text(
                        text = "$ln",
                        style = TextStyle(
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = state.htmlSource,
                onValueChange = onHtmlChange,
                visualTransformation = visualTransformation,
                textStyle = TextStyle(
                    fontFamily = MonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onBackground
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp)
                    .testTag("html_source_input")
            )
        }
    }
}

@Composable
private fun InsertImageDialog(
    onDismiss: () -> Unit,
    onInsert: (url: String, alt: String) -> Unit
) {
    var imageUrl by remember { mutableStateOf("") }
    var imageAlt by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) imageUrl = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Image") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = imageUrl,
                        onValueChange = { imageUrl = it },
                        label = { Text("Image URL or URI") },
                        singleLine = true,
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
                    label = { Text("ALT Text (Required for Image SEO)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (imageUrl.isNotBlank()) onInsert(imageUrl.trim(), imageAlt.trim()) },
                enabled = imageUrl.isNotBlank()
            ) { Text("Insert") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

package com.example.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatClear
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.design.components.ConfirmationDialog
import com.example.core.design.components.SeoScoreRing
import com.example.core.preferences.AiProviderMode
import com.example.domain.editor.BlockType
import com.example.domain.editor.RichBlock
import com.example.domain.editor.TextAlignment
import com.example.domain.model.EditorMode
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SeoTheme
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    onOpenSeoReport: (String) -> Unit,
    onOpenPublishing: (String) -> Unit,
    onOpenAiWriter: (String?) -> Unit = {},
    viewModel: EditorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = SeoTheme.semantic
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var showMetadataSheet by remember { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var showFindReplaceDialog by remember { mutableStateOf(false) }
    var showImageInsertDialog by remember { mutableStateOf(false) }
    var editingImageBlock by remember { mutableStateOf<RichBlock?>(null) }
    var showAiAssistantSheet by remember { mutableStateOf(false) }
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
        // Premium Blogger-style Top Header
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

                    // View Mode Switcher Pill (Compose / HTML)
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

                    // AI Article Writer Shortcut Pill
                    Surface(
                        onClick = {
                            scope.launch {
                                val saved = viewModel.saveNow()
                                onOpenAiWriter(saved.id)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("editor_open_ai_writer_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Open AI Article Writer",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "AI",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Preview Emulator Toggle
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

        if (state.hasPreservedRawHtmlWarning && state.editorMode == EditorMode.RICH_TEXT) {
            Surface(color = semantic.warningContainer, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Custom HTML elements were preserved safely as HTML blocks to prevent data loss.",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.warning,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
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
                    onSelectionChange = viewModel::updateBlockSelection,
                    onConsumedAutoFocus = viewModel::clearPendingFocus,
                    onBlockTextChange = viewModel::updateBlockText,
                    onRemoveBlock = viewModel::removeBlock,
                    onChangeBlockType = viewModel::changeFocusedBlockType,
                    onToggleStyle = viewModel::toggleFocusedStyle,
                    onCycleAlignment = viewModel::cycleFocusedAlignment,
                    onIndentList = { viewModel.adjustFocusedListIndent(+1) },
                    onOutdentList = { viewModel.adjustFocusedListIndent(-1) },
                    onClearFormatting = viewModel::clearFormattingOnSelection,
                    onOpenLinkDialog = { showLinkDialog = true },
                    onOpenImageDialog = { showImageInsertDialog = true },
                    onEditImageBlock = { editingImageBlock = it },
                    onInsertTable = {
                        viewModel.insertBlockAfterFocused(
                            type = BlockType.TABLE,
                            tableRows = listOf(
                                listOf("Header 1", "Header 2"),
                                listOf("Value 1", "Value 2")
                            )
                        )
                    },
                    onUpdateTableCell = viewModel::updateTableCell,
                    onAddTableRow = viewModel::addTableRow,
                    onRemoveTableRow = viewModel::removeLastTableRow,
                    onAddTableColumn = viewModel::addTableColumn,
                    onInsertDivider = { viewModel.insertBlockAfterFocused(BlockType.DIVIDER) },
                    onInsertParagraph = { viewModel.insertBlockAfterFocused(BlockType.PARAGRAPH) },
                    onOpenFindReplace = { showFindReplaceDialog = true },
                    onOpenAiAssistant = { showAiAssistantSheet = true },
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
        val currentLink = state.activeToolbarStyle.linkUrl.orEmpty()
        val selLabel = if (state.hasNonEmptySelection) {
            "Applying link strictly to selected text."
        } else {
            "No range selected — link applies to the current block."
        }
        InsertLinkDialog(
            initialUrl = currentLink,
            selectionLabel = selLabel,
            onDismiss = { showLinkDialog = false },
            onApply = { url ->
                if (viewModel.setLinkOnFocusedBlock(url)) {
                    showLinkDialog = false
                }
            }
        )
    }

    if (showImageInsertDialog) {
        InsertOrEditImageDialog(
            isEdit = false,
            onDismiss = { showImageInsertDialog = false },
            onConfirm = { url, alt, caption ->
                viewModel.insertBlockAfterFocused(
                    type = BlockType.IMAGE,
                    imageUrl = url,
                    imageAlt = alt,
                    imageCaption = caption
                )
                showImageInsertDialog = false
            }
        )
    }

    editingImageBlock?.let { imgBlock ->
        InsertOrEditImageDialog(
            initialUrl = imgBlock.imageUrl,
            initialAlt = imgBlock.imageAlt,
            initialCaption = imgBlock.imageCaption,
            isEdit = true,
            onDismiss = { editingImageBlock = null },
            onConfirm = { url, alt, caption ->
                viewModel.updateImageBlockMeta(imgBlock.id, url, alt, caption)
                editingImageBlock = null
            }
        )
    }

    if (showFindReplaceDialog) {
        EditorFindReplaceDialog(
            modeLabel = if (state.editorMode == EditorMode.HTML_SOURCE) "HTML" else "Compose",
            onDismiss = { showFindReplaceDialog = false },
            onReplaceFirst = { find, replace -> viewModel.replaceInEditor(find, replace, replaceAll = false) },
            onReplaceAll = { find, replace -> viewModel.replaceInEditor(find, replace, replaceAll = true) }
        )
    }

    if (showAiAssistantSheet) {
        val focusedBlock = state.richBlocks.firstOrNull { it.id == state.focusedBlockId }
        val sel = state.focusedSelection
        val previewText = if (focusedBlock != null && !sel.collapsed) {
            val s = minOf(sel.start, sel.end).coerceIn(0, focusedBlock.text.length)
            val e = maxOf(sel.start, sel.end).coerceIn(s, focusedBlock.text.length)
            focusedBlock.text.substring(s, e)
        } else {
            focusedBlock?.text.orEmpty()
        }
        val providerLabel = when (state.aiProviderMode) {
            AiProviderMode.FIREBASE_GEMINI -> "Gemini (Firebase AI Logic)"
            AiProviderMode.BACKEND_GEMINI -> "Gemini (Backend Proxy)"
            AiProviderMode.BACKEND_OPENAI -> "OpenAI (Backend Proxy)"
        }

        InEditorAiAssistantSheet(
            assistState = state.aiAssist,
            hasSelectionRange = !sel.collapsed,
            focusedTextPreview = previewText,
            providerLabel = providerLabel,
            onDismiss = {
                viewModel.dismissAiAssistantPreview()
                showAiAssistantSheet = false
            },
            onRunAction = viewModel::runAiAssistantAction,
            onGrantConsent = viewModel::grantAiConsentAndRetry,
            onCancelGeneration = viewModel::cancelAiAssistant,
            onReplaceSelection = {
                if (viewModel.applyAiAssistantReplaceSelection()) {
                    showAiAssistantSheet = false
                }
            },
            onInsertBelow = {
                viewModel.applyAiAssistantInsertBelow()
                showAiAssistantSheet = false
            },
            onCopyResult = { result ->
                clipboardManager.setText(AnnotatedString(result))
                showAiAssistantSheet = false
            },
            onOpenFullAiWriter = {
                showAiAssistantSheet = false
                scope.launch {
                    val saved = viewModel.saveNow()
                    onOpenAiWriter(saved.id)
                }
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
    onSelectionChange: (String, TextRange) -> Unit,
    onConsumedAutoFocus: () -> Unit,
    onBlockTextChange: (String, String, TextRange) -> Unit,
    onRemoveBlock: (String) -> Unit,
    onChangeBlockType: (BlockType) -> Unit,
    onToggleStyle: (bold: Boolean, italic: Boolean, underline: Boolean, strikethrough: Boolean) -> Unit,
    onCycleAlignment: () -> Unit,
    onIndentList: () -> Unit,
    onOutdentList: () -> Unit,
    onClearFormatting: () -> Unit,
    onOpenLinkDialog: () -> Unit,
    onOpenImageDialog: () -> Unit,
    onEditImageBlock: (RichBlock) -> Unit,
    onInsertTable: () -> Unit,
    onUpdateTableCell: (String, Int, Int, String) -> Unit,
    onAddTableRow: (String) -> Unit,
    onRemoveTableRow: (String) -> Unit,
    onAddTableColumn: (String) -> Unit,
    onInsertDivider: () -> Unit,
    onInsertParagraph: () -> Unit,
    onOpenFindReplace: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusedBlock = state.richBlocks.firstOrNull { it.id == state.focusedBlockId }
    val activeStyle = state.activeToolbarStyle
    val focusedListBlock = focusedBlock?.takeIf {
        it.type == BlockType.UNORDERED_LIST_ITEM || it.type == BlockType.ORDERED_LIST_ITEM
    }
    var showTextStyleMenu by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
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
                        onClick = onUndo,
                        testTag = "toolbar_undo"
                    )
                    ToolbarIconButton(
                        icon = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        enabled = state.canRedo,
                        onClick = onRedo,
                        testTag = "toolbar_redo"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.AutoAwesome,
                        contentDescription = "AI Writing Assistant",
                        selected = false,
                        onClick = onOpenAiAssistant,
                        testTag = "editor_ai_assistant_button"
                    )

                    VerticalDivider(
                        modifier = Modifier
                            .height(22.dp)
                            .padding(horizontal = 3.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )

                    Box {
                        Surface(
                            onClick = { showTextStyleMenu = true },
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("toolbar_block_type")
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
                                Triple(BlockType.H1, "Heading 1", MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)),
                                Triple(BlockType.H2, "Heading 2", MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)),
                                Triple(BlockType.H3, "Heading 3", MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)),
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
                        selected = activeStyle.bold,
                        onClick = { onToggleStyle(true, false, false, false) },
                        testTag = "toolbar_bold"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatItalic,
                        contentDescription = "Italic",
                        selected = activeStyle.italic,
                        onClick = { onToggleStyle(false, true, false, false) },
                        testTag = "toolbar_italic"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatUnderlined,
                        contentDescription = "Underline",
                        selected = activeStyle.underline,
                        onClick = { onToggleStyle(false, false, true, false) },
                        testTag = "toolbar_underline"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatStrikethrough,
                        contentDescription = "Strikethrough",
                        selected = activeStyle.strikethrough,
                        onClick = { onToggleStyle(false, false, false, true) },
                        testTag = "toolbar_strikethrough"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatClear,
                        contentDescription = "Clear formatting",
                        onClick = onClearFormatting,
                        testTag = "toolbar_clear_format"
                    )

                    VerticalDivider(
                        modifier = Modifier
                            .height(22.dp)
                            .padding(horizontal = 3.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )

                    val alignIcon = when (focusedBlock?.alignment) {
                        TextAlignment.CENTER -> Icons.Rounded.FormatAlignCenter
                        TextAlignment.END -> Icons.AutoMirrored.Rounded.FormatAlignRight
                        TextAlignment.JUSTIFY -> Icons.Rounded.FormatAlignJustify
                        else -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                    }
                    ToolbarIconButton(
                        icon = alignIcon,
                        contentDescription = "Text Alignment (${focusedBlock?.alignment?.name ?: "START"})",
                        selected = focusedBlock?.alignment != null && focusedBlock.alignment != TextAlignment.START,
                        onClick = onCycleAlignment,
                        testTag = "toolbar_alignment"
                    )
                    ToolbarIconButton(
                        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "Bulleted list",
                        selected = focusedBlock?.type == BlockType.UNORDERED_LIST_ITEM,
                        onClick = { onChangeBlockType(BlockType.UNORDERED_LIST_ITEM) },
                        testTag = "toolbar_bullet_list"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatListNumbered,
                        contentDescription = "Numbered list",
                        selected = focusedBlock?.type == BlockType.ORDERED_LIST_ITEM,
                        onClick = { onChangeBlockType(BlockType.ORDERED_LIST_ITEM) },
                        testTag = "toolbar_numbered_list"
                    )
                    ToolbarIconButton(
                        icon = Icons.AutoMirrored.Rounded.FormatIndentIncrease,
                        contentDescription = "Indent list item",
                        enabled = focusedListBlock != null && focusedListBlock.listNestLevel < 2,
                        onClick = onIndentList
                    )
                    ToolbarIconButton(
                        icon = Icons.AutoMirrored.Rounded.FormatIndentDecrease,
                        contentDescription = "Outdent list item",
                        enabled = focusedListBlock != null && focusedListBlock.listNestLevel > 0,
                        onClick = onOutdentList
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FormatQuote,
                        contentDescription = "Blockquote",
                        selected = focusedBlock?.type == BlockType.BLOCKQUOTE,
                        onClick = {
                            onChangeBlockType(
                                if (focusedBlock?.type == BlockType.BLOCKQUOTE) BlockType.PARAGRAPH else BlockType.BLOCKQUOTE
                            )
                        },
                        testTag = "toolbar_blockquote"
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
                        selected = !activeStyle.linkUrl.isNullOrBlank(),
                        onClick = onOpenLinkDialog,
                        testTag = "toolbar_link"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.Image,
                        contentDescription = "Insert image",
                        onClick = onOpenImageDialog,
                        testTag = "toolbar_image"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.TableChart,
                        contentDescription = "Insert table",
                        onClick = onInsertTable,
                        testTag = "toolbar_table"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.HorizontalRule,
                        contentDescription = "Horizontal divider",
                        onClick = onInsertDivider,
                        testTag = "toolbar_divider"
                    )
                    ToolbarIconButton(
                        icon = Icons.Rounded.FindReplace,
                        contentDescription = "Find & Replace",
                        onClick = onOpenFindReplace,
                        testTag = "toolbar_find_replace"
                    )
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(24.dp)
                        .padding(horizontal = 4.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                )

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
                        while (cursor >= 0 &&
                            state.richBlocks[cursor].type == BlockType.ORDERED_LIST_ITEM &&
                            state.richBlocks[cursor].listNestLevel >= block.listNestLevel
                        ) {
                            if (state.richBlocks[cursor].listNestLevel == block.listNestLevel) count++
                            cursor--
                        }
                        count
                    } else 1

                    val blockSelection = state.blockSelections[block.id] ?: TextRange(block.text.length)

                    BloggerCanvasBlockRow(
                        block = block,
                        selection = blockSelection,
                        isFirstBlock = index == 0,
                        orderedNumber = orderedNumber,
                        isFocused = block.id == state.focusedBlockId,
                        shouldAutoFocus = block.id == state.pendingFocusBlockId,
                        canRemove = state.richBlocks.size > 1,
                        onFocus = { onFocusBlock(block.id) },
                        onSelectionChange = { onSelectionChange(block.id, it) },
                        onConsumedAutoFocus = onConsumedAutoFocus,
                        onTextChange = { text, sel -> onBlockTextChange(block.id, text, sel) },
                        onEditImage = { onEditImageBlock(block) },
                        onUpdateTableCell = { r, c, v -> onUpdateTableCell(block.id, r, c, v) },
                        onAddTableRow = { onAddTableRow(block.id) },
                        onRemoveTableRow = { onRemoveTableRow(block.id) },
                        onAddTableColumn = { onAddTableColumn(block.id) },
                        onRemove = { onRemoveBlock(block.id) }
                    )
                }

                item {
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
    testTag: String? = null,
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
        modifier = Modifier
            .size(36.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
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
    selection: TextRange,
    isFirstBlock: Boolean,
    orderedNumber: Int,
    isFocused: Boolean,
    shouldAutoFocus: Boolean,
    canRemove: Boolean,
    onFocus: () -> Unit,
    onSelectionChange: (TextRange) -> Unit,
    onConsumedAutoFocus: () -> Unit,
    onTextChange: (String, TextRange) -> Unit,
    onEditImage: () -> Unit,
    onUpdateTableCell: (row: Int, col: Int, value: String) -> Unit,
    onAddTableRow: () -> Unit,
    onRemoveTableRow: () -> Unit,
    onAddTableColumn: () -> Unit,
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

    val align = when (block.alignment) {
        TextAlignment.START -> TextAlign.Start
        TextAlignment.CENTER -> TextAlign.Center
        TextAlignment.END -> TextAlign.End
        TextAlignment.JUSTIFY -> TextAlign.Justify
    }

    val baseTextStyle = when (block.type) {
        BlockType.H1 -> MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 34.sp)
        BlockType.H2 -> MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, lineHeight = 30.sp)
        BlockType.H3 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
        BlockType.BLOCKQUOTE -> MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic, lineHeight = 26.sp)
        else -> MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp)
    }.copy(
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = align
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topBreathing, bottom = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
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
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .clickable { onEditImage() }
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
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
                                text = if (block.imageAlt.isNotBlank()) "ALT: ${block.imageAlt}" else "Missing ALT text (Tap to edit)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (block.imageAlt.isNotBlank()) semantic.pass else semantic.warning,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (block.imageCaption.isNotBlank()) {
                        Text(
                            text = "Caption: ${block.imageCaption}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                    }
                }
            }
            BlockType.TABLE -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Table (${block.tableRows.size}×${block.tableRows.firstOrNull()?.size ?: 0})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = onAddTableRow, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                                Text("+Row", style = MaterialTheme.typography.labelSmall)
                            }
                            if (block.tableRows.size > 1) {
                                TextButton(onClick = onRemoveTableRow, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                                    Text("-Row", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            TextButton(onClick = onAddTableColumn, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                                Text("+Col", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    block.tableRows.forEachIndexed { rIdx, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            row.forEachIndexed { cIdx, cell ->
                                BasicTextField(
                                    value = cell,
                                    onValueChange = { onUpdateTableCell(rIdx, cIdx, it) },
                                    textStyle = (if (rIdx == 0) MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    else MaterialTheme.typography.bodySmall).copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                )
                            }
                        }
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
                    Text(
                        "Preserved Custom HTML Block",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        block.rawHtml.take(220),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = MonoFontFamily
                    )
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
                        text = if (block.type == BlockType.UNORDERED_LIST_ITEM) {
                            if (block.listNestLevel == 0) "•" else "◦"
                        } else "$orderedNumber.",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            start = (2 + block.listNestLevel * 18).dp,
                            end = 10.dp
                        )
                    )
                }

                val primaryColor = MaterialTheme.colorScheme.primary
                val styledAnnotated = remember(block.text, block.inlineSpans, block.style, primaryColor) {
                    buildStyledAnnotatedString(block, primaryColor)
                }
                var localComposition by remember(block.id) { mutableStateOf<TextRange?>(null) }

                val tfv = TextFieldValue(
                    annotatedString = styledAnnotated,
                    selection = TextRange(
                        selection.start.coerceIn(0, styledAnnotated.text.length),
                        selection.end.coerceIn(0, styledAnnotated.text.length)
                    ),
                    composition = localComposition?.takeIf {
                        it.start >= 0 && it.end <= styledAnnotated.text.length
                    }
                )

                Box(modifier = Modifier.weight(1f)) {
                    if (block.text.isEmpty()) {
                        val placeholder = when {
                            block.type == BlockType.H1 -> "Heading 1..."
                            block.type == BlockType.H2 -> "Heading 2..."
                            block.type == BlockType.H3 -> "Heading 3..."
                            block.type == BlockType.BLOCKQUOTE -> "Blockquote..."
                            block.type == BlockType.UNORDERED_LIST_ITEM || block.type == BlockType.ORDERED_LIST_ITEM -> "List item..."
                            isFirstBlock -> "Start writing your post (English or বাংলা)..."
                            else -> ""
                        }
                        if (placeholder.isNotEmpty()) {
                            Text(
                                text = placeholder,
                                style = baseTextStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    BasicTextField(
                        value = tfv,
                        onValueChange = { next ->
                            localComposition = next.composition
                            if (next.text == block.text) {
                                onSelectionChange(next.selection)
                            } else {
                                onTextChange(next.text, next.selection)
                            }
                        },
                        textStyle = baseTextStyle,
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

package com.example.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.SlugUtils
import com.example.core.common.UuidUtils
import com.example.core.preferences.AiProviderMode
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.ai.AiAssistRequest
import com.example.domain.ai.AiAssistantAction
import com.example.domain.ai.AiDestinationConsent
import com.example.domain.ai.AiModelCatalog
import com.example.domain.ai.AiProviderConfig
import com.example.domain.ai.AiProviderException
import com.example.domain.ai.AiWritingAssistant
import com.example.domain.editor.BlockType
import com.example.domain.editor.HtmlValidationResult
import com.example.domain.editor.InlineStyleSpan
import com.example.domain.editor.RichBlock
import com.example.domain.editor.RichTextHtmlConverter
import com.example.domain.editor.TextAlignment
import com.example.domain.editor.TextSpanRange
import com.example.domain.model.Article
import com.example.domain.model.ArticleStatus
import com.example.domain.model.EditorMode
import com.example.domain.model.ScoringConfig
import com.example.domain.model.SeoReport
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AiAssistUiState(
    val isLoading: Boolean = false,
    val selectedAction: AiAssistantAction? = null,
    val targetBlockId: String = "",
    val targetRange: TextRange = TextRange.Zero,
    val originalText: String = "",
    val targetBlockTextSnapshot: String = "",
    val contentRevision: Long = 0L,
    val streamingPreview: String = "",
    val generatedResult: String? = null,
    val errorMessage: String? = null,
    val requiresConsent: Boolean = false,
    val consentDestinationHost: String = "",
    val consentServiceName: String = ""
)

data class EditorUiState(
    val isLoading: Boolean = true,
    val article: Article = Article(id = UuidUtils.newId()),
    val editorMode: EditorMode = EditorMode.RICH_TEXT,
    val showLivePreview: Boolean = false,
    val richBlocks: List<RichBlock> = listOf(RichBlock()),
    val focusedBlockId: String = "",
    val pendingFocusBlockId: String? = null,
    val blockSelections: Map<String, TextRange> = emptyMap(),
    val activeToolbarStyle: InlineStyleSpan = InlineStyleSpan(),
    val htmlSource: String = "",
    val htmlValidation: HtmlValidationResult = HtmlValidationResult(true, emptyList(), emptyList()),
    val hasPreservedRawHtmlWarning: Boolean = false,
    val pendingModeSwitchConfirmation: EditorMode? = null,
    val liveSeoReport: SeoReport? = null,
    val isSaving: Boolean = false,
    val lastSavedTimestamp: Long? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusMessage: String? = null,
    val aiAssist: AiAssistUiState = AiAssistUiState(),
    val aiConsentGranted: Boolean = false,
    val aiConsentDestinationKey: String = "",
    val aiProviderMode: AiProviderMode = AiProviderMode.FIREBASE_GEMINI,
    val aiBackendEndpointUrl: String = "",
    val aiModelId: String = "",
    val contentRevision: Long = 0L
) {
    val focusedSelection: TextRange
        get() = blockSelections[focusedBlockId] ?: TextRange.Zero

    val hasNonEmptySelection: Boolean
        get() = !focusedSelection.collapsed
}

@HiltViewModel
class EditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val articleRepository: ArticleRepository,
    private val seoAnalyzerEngine: SeoAnalyzerEngine,
    private val textProcessor: MultilingualTextProcessor,
    private val preferencesRepository: UserPreferencesRepository,
    private val aiWritingAssistant: AiWritingAssistant
) : ViewModel() {

    private val initialArticleId: String? = savedStateHandle.get<String>("articleId")

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var autoSaveJob: Job? = null
    private var aiAssistJob: Job? = null
    private var scoringConfig: ScoringConfig = ScoringConfig()
    private var autoSaveIntervalMs: Long = 5_000L
    private var pendingTypingStyle: InlineStyleSpan? = null

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            scoringConfig = prefs.scoringConfig
            autoSaveIntervalMs = prefs.autoSaveIntervalSeconds * 1000L

            val loaded = if (!initialArticleId.isNullOrBlank()) {
                articleRepository.getArticleById(initialArticleId)
            } else {
                null
            }

            val article = loaded ?: Article(
                id = initialArticleId ?: UuidUtils.newId(),
                lastEditorMode = prefs.defaultEditorMode
            )
            val (blocks, preserved) = RichTextHtmlConverter.htmlToBlocks(article.htmlContent)
            val html = article.htmlContent.ifBlank { RichTextHtmlConverter.blocksToHtml(blocks) }
            val report = seoAnalyzerEngine.analyze(article.copy(htmlContent = html), scoringConfig)
            val firstBlock = blocks.firstOrNull()

            _uiState.update {
                it.copy(
                    isLoading = false,
                    article = article.copy(htmlContent = html, lastSeoScore = report.totalScore),
                    editorMode = article.lastEditorMode,
                    richBlocks = blocks,
                    focusedBlockId = firstBlock?.id.orEmpty(),
                    activeToolbarStyle = firstBlock?.style ?: InlineStyleSpan(),
                    htmlSource = html,
                    htmlValidation = RichTextHtmlConverter.validateHtml(html),
                    hasPreservedRawHtmlWarning = preserved,
                    liveSeoReport = report,
                    lastSavedTimestamp = if (loaded != null) loaded.updatedAt else null,
                    aiConsentGranted = prefs.hasValidAiConsentForActiveDestination,
                    aiConsentDestinationKey = prefs.aiConsentDestinationKey,
                    aiProviderMode = prefs.aiProviderMode,
                    aiBackendEndpointUrl = prefs.aiBackendEndpointUrl,
                    aiModelId = prefs.aiModelId
                )
            }
        }

        // Keep AI consent / provider preferences synced live if changed elsewhere
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        aiConsentGranted = prefs.hasValidAiConsentForActiveDestination,
                        aiConsentDestinationKey = prefs.aiConsentDestinationKey,
                        aiProviderMode = prefs.aiProviderMode,
                        aiBackendEndpointUrl = prefs.aiBackendEndpointUrl,
                        aiModelId = prefs.aiModelId
                    )
                }
            }
        }
    }

    fun updateTitle(title: String) {
        val current = _uiState.value.article
        val nextSlug = if (current.slug.isBlank() || current.slug == SlugUtils.toSlug(current.title)) {
            SlugUtils.toSlug(title)
        } else current.slug
        updateArticleMeta(current.copy(title = title, slug = nextSlug))
    }

    fun updateSeoTitle(seoTitle: String) =
        updateArticleMeta(_uiState.value.article.copy(seoTitle = seoTitle))

    fun updateMetaDescription(desc: String) =
        updateArticleMeta(_uiState.value.article.copy(metaDescription = desc))

    fun updateFocusKeyword(kw: String) =
        updateArticleMeta(_uiState.value.article.copy(focusKeyword = kw))

    fun updateSecondaryKeywords(rawCsv: String) {
        val list = rawCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        updateArticleMeta(_uiState.value.article.copy(secondaryKeywords = list))
    }

    fun updateSlug(slug: String) =
        updateArticleMeta(_uiState.value.article.copy(slug = SlugUtils.toSlug(slug)))

    fun updateCanonicalUrl(url: String) =
        updateArticleMeta(_uiState.value.article.copy(canonicalUrl = url.trim()))

    fun updateRobotsMeta(robots: String) =
        updateArticleMeta(_uiState.value.article.copy(robotsMeta = robots))

    fun updateCategories(rawCsv: String) {
        val list = rawCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        updateArticleMeta(_uiState.value.article.copy(categories = list))
    }

    fun updateTags(rawCsv: String) {
        val list = rawCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        updateArticleMeta(_uiState.value.article.copy(tags = list))
    }

    fun updateFeaturedImage(uri: String, alt: String? = null) {
        val cur = _uiState.value.article
        updateArticleMeta(
            cur.copy(
                featuredImageUri = uri,
                featuredImageAlt = alt ?: cur.featuredImageAlt
            )
        )
    }

    fun updateFeaturedImageAlt(alt: String) =
        updateArticleMeta(_uiState.value.article.copy(featuredImageAlt = alt))

    fun updateStatus(status: ArticleStatus) =
        updateArticleMeta(_uiState.value.article.copy(status = status))

    private fun updateArticleMeta(updated: Article) {
        val report = seoAnalyzerEngine.analyze(updated, scoringConfig)
        _uiState.update {
            it.copy(
                article = updated.copy(
                    wordCount = report.textMetrics.wordCount,
                    characterCount = report.textMetrics.characterCountWithSpaces,
                    detectedLanguage = report.textMetrics.detectedLanguage,
                    lastSeoScore = report.totalScore
                ),
                liveSeoReport = report
            )
        }
        scheduleAutoSave()
    }

    fun setFocusedBlock(blockId: String) {
        pendingTypingStyle = null
        val block = _uiState.value.richBlocks.firstOrNull { it.id == blockId }
        val sel = _uiState.value.blockSelections[blockId]
            ?: TextRange((block?.text?.length ?: 0))
        val style = if (block != null) {
            RichTextHtmlConverter.styleAtRange(block, sel.start, sel.end)
        } else InlineStyleSpan()

        _uiState.update {
            it.copy(
                focusedBlockId = blockId,
                activeToolbarStyle = style
            )
        }
    }

    fun updateBlockSelection(blockId: String, selection: TextRange) {
        val block = _uiState.value.richBlocks.firstOrNull { it.id == blockId } ?: return
        val clamped = TextRange(
            selection.start.coerceIn(0, block.text.length),
            selection.end.coerceIn(0, block.text.length)
        )
        pendingTypingStyle = null
        val styleAtCursor = RichTextHtmlConverter.styleAtRange(block, clamped.start, clamped.end)
        _uiState.update {
            it.copy(
                focusedBlockId = blockId,
                blockSelections = it.blockSelections + (blockId to clamped),
                activeToolbarStyle = styleAtCursor
            )
        }
    }

    fun clearPendingFocus() {
        _uiState.update { it.copy(pendingFocusBlockId = null) }
    }

    fun updateBlockText(blockId: String, newText: String, newSelection: TextRange? = null) {
        val currentBlocks = _uiState.value.richBlocks
        val targetIndex = currentBlocks.indexOfFirst { it.id == blockId }
        if (targetIndex < 0) return
        val targetBlock = currentBlocks[targetIndex]

        if (targetBlock.text == newText) {
            if (newSelection != null) {
                updateBlockSelection(blockId, newSelection)
            }
            return
        }

        pushUndoSnapshot()

        // Split on Enter/newline into natural Paragraph flow for headings/quotes/lists
        if (newText.contains('\n') && (newText.length - targetBlock.text.length) >= 1) {
            val nlIndex = findInsertedNewlineIndex(targetBlock.text, newText)
            val headText = newText.substring(0, nlIndex)
            val tailText = newText.substring(nlIndex + 1)

            val fullSpans = RichTextHtmlConverter.normalizedSpansForBlock(targetBlock)
            val headSpans = RichTextHtmlConverter.normalizeSpans(fullSpans, headText.length)
            val shiftedTailRaw = fullSpans.mapNotNull { span ->
                val s = span.start - nlIndex
                val e = span.end - nlIndex
                if (e > 0 && s < tailText.length) {
                    span.copy(start = s.coerceIn(0, tailText.length), end = e.coerceIn(0, tailText.length))
                } else null
            }
            val tailSpans = RichTextHtmlConverter.normalizeSpans(shiftedTailRaw, tailText.length)

            when (targetBlock.type) {
                BlockType.H1, BlockType.H2, BlockType.H3, BlockType.BLOCKQUOTE -> {
                    val mutable = currentBlocks.toMutableList()
                    mutable[targetIndex] = targetBlock.copy(
                        text = headText,
                        style = RichTextHtmlConverter.blockStyleSummary(headSpans, headText.length),
                        inlineSpans = headSpans,
                        preservedInnerHtml = ""
                    )
                    val nextParagraph = RichBlock(
                        type = BlockType.PARAGRAPH,
                        text = tailText,
                        style = RichTextHtmlConverter.blockStyleSummary(tailSpans, tailText.length),
                        inlineSpans = tailSpans
                    )
                    mutable.add(targetIndex + 1, nextParagraph)
                    val nextSelections = _uiState.value.blockSelections.toMutableMap().apply {
                        put(targetBlock.id, TextRange(headText.length))
                        put(nextParagraph.id, TextRange(0))
                    }
                    pendingTypingStyle = null
                    applyRichBlocks(
                        blocks = mutable,
                        newFocusId = nextParagraph.id,
                        pendingAutoFocusId = nextParagraph.id,
                        updatedSelections = nextSelections
                    )
                    return
                }
                BlockType.UNORDERED_LIST_ITEM, BlockType.ORDERED_LIST_ITEM -> {
                    val mutable = currentBlocks.toMutableList()
                    pendingTypingStyle = null
                    if (headText.isBlank() && tailText.isBlank()) {
                        mutable[targetIndex] = targetBlock.copy(
                            type = BlockType.PARAGRAPH,
                            text = "",
                            style = InlineStyleSpan(),
                            inlineSpans = emptyList(),
                            listNestLevel = 0,
                            preservedInnerHtml = ""
                        )
                        val nextSel = _uiState.value.blockSelections + (targetBlock.id to TextRange.Zero)
                        applyRichBlocks(
                            blocks = mutable,
                            newFocusId = targetBlock.id,
                            pendingAutoFocusId = targetBlock.id,
                            updatedSelections = nextSel
                        )
                    } else {
                        mutable[targetIndex] = targetBlock.copy(
                            text = headText,
                            style = RichTextHtmlConverter.blockStyleSummary(headSpans, headText.length),
                            inlineSpans = headSpans,
                            preservedInnerHtml = ""
                        )
                        val nextItem = RichBlock(
                            type = targetBlock.type,
                            text = tailText,
                            style = RichTextHtmlConverter.blockStyleSummary(tailSpans, tailText.length),
                            inlineSpans = tailSpans,
                            listNestLevel = targetBlock.listNestLevel
                        )
                        mutable.add(targetIndex + 1, nextItem)
                        val nextSelections = _uiState.value.blockSelections.toMutableMap().apply {
                            put(targetBlock.id, TextRange(headText.length))
                            put(nextItem.id, TextRange(0))
                        }
                        applyRichBlocks(
                            blocks = mutable,
                            newFocusId = nextItem.id,
                            pendingAutoFocusId = nextItem.id,
                            updatedSelections = nextSelections
                        )
                    }
                    return
                }
                else -> Unit
            }
        }

        // Preserve existing inline spans across character insertions / deletions / pastes (Bengali & English safe)
        val oldSpans = RichTextHtmlConverter.normalizedSpansForBlock(targetBlock)
        var adjustedSpans = RichTextHtmlConverter.adjustSpansForTextEdit(
            oldText = targetBlock.text,
            newText = newText,
            existingSpans = oldSpans
        )

        // If the user toggled an inline style while cursor was collapsed, apply it strictly to newly inserted range
        val activeTyping = pendingTypingStyle
        if (activeTyping != null && newText.length > targetBlock.text.length) {
            val (insStart, insEnd) = computeInsertedRange(targetBlock.text, newText)
            if (insEnd > insStart) {
                val extraSpan = TextSpanRange(
                    start = insStart,
                    end = insEnd,
                    bold = activeTyping.bold,
                    italic = activeTyping.italic,
                    underline = activeTyping.underline,
                    strikethrough = activeTyping.strikethrough,
                    linkUrl = activeTyping.linkUrl
                )
                val withoutRange = adjustedSpans.flatMap { span ->
                    if (span.end <= insStart || span.start >= insEnd) {
                        listOf(span)
                    } else {
                        buildList {
                            if (span.start < insStart) add(span.copy(end = insStart))
                            if (span.end > insEnd) add(span.copy(start = insEnd))
                        }
                    }
                }
                adjustedSpans = RichTextHtmlConverter.normalizeSpans(
                    if (extraSpan.hasAnyStyle()) withoutRange + extraSpan else withoutRange,
                    newText.length
                )
            }
        }

        val updatedBlocks = currentBlocks.map { block ->
            if (block.id == blockId) {
                block.copy(
                    text = newText,
                    inlineSpans = adjustedSpans,
                    style = if (adjustedSpans.size == 1 && adjustedSpans[0].start == 0 && adjustedSpans[0].end == newText.length) {
                        InlineStyleSpan(
                            bold = adjustedSpans[0].bold,
                            italic = adjustedSpans[0].italic,
                            underline = adjustedSpans[0].underline,
                            strikethrough = adjustedSpans[0].strikethrough,
                            linkUrl = adjustedSpans[0].linkUrl
                        )
                    } else if (newText.isEmpty()) {
                        activeTyping ?: InlineStyleSpan()
                    } else {
                        InlineStyleSpan(
                            bold = adjustedSpans.any { it.bold },
                            italic = adjustedSpans.any { it.italic },
                            underline = adjustedSpans.any { it.underline },
                            strikethrough = adjustedSpans.any { it.strikethrough },
                            linkUrl = adjustedSpans.firstOrNull { !it.linkUrl.isNullOrBlank() }?.linkUrl
                        )
                    },
                    preservedInnerHtml = ""
                )
            } else block
        }

        val clampedSel = newSelection?.let {
            TextRange(it.start.coerceIn(0, newText.length), it.end.coerceIn(0, newText.length))
        } ?: TextRange(newText.length)
        val updatedSelections = _uiState.value.blockSelections + (blockId to clampedSel)
        applyRichBlocks(updatedBlocks, updatedSelections = updatedSelections)
    }

    fun changeFocusedBlockType(type: BlockType) {
        val targetId = _uiState.value.focusedBlockId
        if (targetId.isBlank()) return
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == targetId) {
                val nextNest = if (type == BlockType.UNORDERED_LIST_ITEM || type == BlockType.ORDERED_LIST_ITEM) {
                    b.listNestLevel
                } else 0
                b.copy(type = type, listNestLevel = nextNest, preservedInnerHtml = "")
            } else b
        }
        applyRichBlocks(updated)
    }

    fun toggleFocusedStyle(
        bold: Boolean = false,
        italic: Boolean = false,
        underline: Boolean = false,
        strikethrough: Boolean = false
    ) {
        val targetId = _uiState.value.focusedBlockId
        if (targetId.isBlank()) return
        val block = _uiState.value.richBlocks.firstOrNull { it.id == targetId } ?: return
        val selection = _uiState.value.blockSelections[targetId] ?: TextRange.Zero
        val start = minOf(selection.start, selection.end).coerceIn(0, block.text.length)
        val end = maxOf(selection.start, selection.end).coerceIn(0, block.text.length)

        if (end > start) {
            pushUndoSnapshot()
            val updatedBlock = RichTextHtmlConverter.toggleInlineStyleInRange(
                block = block,
                selectionStart = start,
                selectionEnd = end,
                toggleBold = bold,
                toggleItalic = italic,
                toggleUnderline = underline,
                toggleStrikethrough = strikethrough
            )
            val updatedBlocks = _uiState.value.richBlocks.map { if (it.id == targetId) updatedBlock else it }
            applyRichBlocks(updatedBlocks)
        } else if (block.text.isEmpty()) {
            pushUndoSnapshot()
            val updatedBlock = RichTextHtmlConverter.toggleInlineStyleInRange(
                block = block,
                selectionStart = 0,
                selectionEnd = 0,
                toggleBold = bold,
                toggleItalic = italic,
                toggleUnderline = underline,
                toggleStrikethrough = strikethrough
            )
            pendingTypingStyle = updatedBlock.style
            val updatedBlocks = _uiState.value.richBlocks.map { if (it.id == targetId) updatedBlock else it }
            applyRichBlocks(updatedBlocks)
        } else {
            // Collapsed cursor inside non-empty paragraph: toggle active typing style at cursor (never mutating whole paragraph!)
            val base = pendingTypingStyle ?: RichTextHtmlConverter.styleAtRange(block, start, end)
            val next = base.copy(
                bold = if (bold) !base.bold else base.bold,
                italic = if (italic) !base.italic else base.italic,
                underline = if (underline) !base.underline else base.underline,
                strikethrough = if (strikethrough) !base.strikethrough else base.strikethrough
            )
            pendingTypingStyle = next
            _uiState.update { it.copy(activeToolbarStyle = next) }
        }
    }

    fun setLinkOnFocusedBlock(url: String?): Boolean {
        val targetId = _uiState.value.focusedBlockId
        if (targetId.isBlank()) return false
        val block = _uiState.value.richBlocks.firstOrNull { it.id == targetId } ?: return false
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isNotEmpty() && RichTextHtmlConverter.sanitizeHrefUrl(trimmed) == null) {
            _uiState.update {
                it.copy(statusMessage = "Rejected unsafe link URL. Use https://, http://, mailto:, /path, or #anchor.")
            }
            return false
        }
        val selection = _uiState.value.blockSelections[targetId] ?: TextRange(0, block.text.length)
        val start = minOf(selection.start, selection.end).coerceIn(0, block.text.length)
        val end = maxOf(selection.start, selection.end).coerceIn(0, block.text.length)

        pushUndoSnapshot()
        val updatedBlock = if (end > start) {
            RichTextHtmlConverter.applyLinkInRange(block, start, end, trimmed.ifBlank { null })
        } else {
            RichTextHtmlConverter.applyLinkInRange(block, 0, block.text.length, trimmed.ifBlank { null })
        }
        val updatedBlocks = _uiState.value.richBlocks.map { if (it.id == targetId) updatedBlock else it }
        applyRichBlocks(updatedBlocks)
        return true
    }

    fun clearFormattingOnSelection() {
        val targetId = _uiState.value.focusedBlockId
        if (targetId.isBlank()) return
        val block = _uiState.value.richBlocks.firstOrNull { it.id == targetId } ?: return
        val selection = _uiState.value.blockSelections[targetId] ?: TextRange.Zero
        val start = minOf(selection.start, selection.end).coerceIn(0, block.text.length)
        val end = maxOf(selection.start, selection.end).coerceIn(0, block.text.length)

        pushUndoSnapshot()
        pendingTypingStyle = InlineStyleSpan()
        val updatedBlock = RichTextHtmlConverter.clearFormattingInRange(
            block = block,
            selectionStart = if (end > start) start else 0,
            selectionEnd = if (end > start) end else block.text.length
        )
        val updatedBlocks = _uiState.value.richBlocks.map { if (it.id == targetId) updatedBlock else it }
        applyRichBlocks(updatedBlocks)
    }

    fun cycleFocusedAlignment() {
        val targetId = _uiState.value.focusedBlockId
        val block = _uiState.value.richBlocks.firstOrNull { it.id == targetId } ?: return
        val order = TextAlignment.entries
        val next = order[(order.indexOf(block.alignment) + 1) % order.size]
        setFocusedAlignment(next)
    }

    fun setFocusedAlignment(alignment: TextAlignment) {
        val targetId = _uiState.value.focusedBlockId
        if (targetId.isBlank()) return
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == targetId) b.copy(alignment = alignment, preservedInnerHtml = "") else b
        }
        applyRichBlocks(updated)
    }

    fun adjustFocusedListIndent(delta: Int) {
        val targetId = _uiState.value.focusedBlockId
        val block = _uiState.value.richBlocks.firstOrNull { it.id == targetId } ?: return
        if (block.type != BlockType.UNORDERED_LIST_ITEM && block.type != BlockType.ORDERED_LIST_ITEM) return
        val nextLevel = (block.listNestLevel + delta).coerceIn(0, 2)
        if (nextLevel == block.listNestLevel) return
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == targetId) b.copy(listNestLevel = nextLevel, preservedInnerHtml = "") else b
        }
        applyRichBlocks(updated)
    }

    fun updateTableCell(blockId: String, rowIndex: Int, colIndex: Int, value: String) {
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == blockId && b.type == BlockType.TABLE) {
                val mutableRows = b.tableRows.mapIndexed { r, row ->
                    if (r == rowIndex) {
                        row.mapIndexed { c, cell -> if (c == colIndex) value else cell }
                    } else row
                }
                b.copy(tableRows = mutableRows)
            } else b
        }
        applyRichBlocks(updated)
    }

    fun addTableRow(blockId: String) {
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == blockId && b.type == BlockType.TABLE) {
                val cols = b.tableRows.firstOrNull()?.size ?: 2
                b.copy(tableRows = b.tableRows + listOf(List(cols) { "" }))
            } else b
        }
        applyRichBlocks(updated)
    }

    fun removeLastTableRow(blockId: String) {
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == blockId && b.type == BlockType.TABLE && b.tableRows.size > 1) {
                b.copy(tableRows = b.tableRows.dropLast(1))
            } else b
        }
        applyRichBlocks(updated)
    }

    fun addTableColumn(blockId: String) {
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == blockId && b.type == BlockType.TABLE) {
                val nextCols = (b.tableRows.firstOrNull()?.size ?: 2) + 1
                val nextRows = b.tableRows.mapIndexed { r, row ->
                    row + if (r == 0) "Header $nextCols" else ""
                }
                b.copy(tableRows = nextRows)
            } else b
        }
        applyRichBlocks(updated)
    }

    fun updateImageBlockMeta(blockId: String, url: String, alt: String, caption: String) {
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == blockId && b.type == BlockType.IMAGE) {
                b.copy(imageUrl = url.trim(), imageAlt = alt.trim(), imageCaption = caption.trim())
            } else b
        }
        applyRichBlocks(updated)
    }

    fun insertBlockAfterFocused(
        type: BlockType,
        imageUrl: String = "",
        imageAlt: String = "",
        imageCaption: String = "",
        tableRows: List<List<String>> = emptyList()
    ) {
        pushUndoSnapshot()
        val blocks = _uiState.value.richBlocks.toMutableList()
        val idx = blocks.indexOfFirst { it.id == _uiState.value.focusedBlockId }
        val newBlock = RichBlock(
            type = type,
            imageUrl = imageUrl.trim(),
            imageAlt = imageAlt.trim(),
            imageCaption = imageCaption.trim(),
            tableRows = tableRows
        )
        val insertAt = if (idx >= 0) idx + 1 else blocks.size
        blocks.add(insertAt, newBlock)
        pendingTypingStyle = null
        applyRichBlocks(blocks, newFocusId = newBlock.id, pendingAutoFocusId = newBlock.id)
    }

    fun removeBlock(blockId: String) {
        if (_uiState.value.richBlocks.size <= 1) return
        pushUndoSnapshot()
        val remaining = _uiState.value.richBlocks.filterNot { it.id == blockId }
        val nextFocus = remaining.lastOrNull()?.id.orEmpty()
        applyRichBlocks(
            blocks = remaining,
            newFocusId = nextFocus,
            updatedSelections = _uiState.value.blockSelections - blockId
        )
    }

    fun updateHtmlSource(newHtml: String) {
        pushUndoSnapshot()
        applyHtmlSource(newHtml)
    }

    fun formatHtmlDocument() {
        pushUndoSnapshot()
        val formatted = RichTextHtmlConverter.formatHtml(_uiState.value.htmlSource)
        applyHtmlSource(formatted)
        _uiState.update { it.copy(statusMessage = "HTML formatted.") }
    }

    fun replaceInHtml(find: String, replace: String, replaceAll: Boolean) {
        if (find.isEmpty()) return
        val current = _uiState.value.htmlSource
        if (!current.contains(find)) {
            _uiState.update { it.copy(statusMessage = "No matches found for \"$find\".") }
            return
        }
        pushUndoSnapshot()
        val updated = if (replaceAll) current.replace(find, replace) else current.replaceFirst(find, replace)
        applyHtmlSource(updated)
        _uiState.update { it.copy(statusMessage = "Replaced match(es) in HTML.") }
    }

    fun replaceInEditor(find: String, replace: String, replaceAll: Boolean) {
        if (find.isEmpty()) return
        if (_uiState.value.editorMode == EditorMode.HTML_SOURCE) {
            replaceInHtml(find, replace, replaceAll)
            return
        }

        val currentBlocks = _uiState.value.richBlocks
        var totalReplaced = 0
        val updatedBlocks = currentBlocks.map { block ->
            if (!block.text.contains(find) || (!replaceAll && totalReplaced > 0)) {
                block
            } else {
                val nextText = if (replaceAll) {
                    val count = Regex.escape(find).toRegex().findAll(block.text).count()
                    totalReplaced += count
                    block.text.replace(find, replace)
                } else {
                    totalReplaced++
                    block.text.replaceFirst(find, replace)
                }
                val adjustedSpans = RichTextHtmlConverter.adjustSpansForTextEdit(
                    oldText = block.text,
                    newText = nextText,
                    existingSpans = RichTextHtmlConverter.normalizedSpansForBlock(block)
                )
                block.copy(text = nextText, inlineSpans = adjustedSpans, preservedInnerHtml = "")
            }
        }
        if (totalReplaced == 0) {
            _uiState.update { it.copy(statusMessage = "No matches found for \"$find\".") }
            return
        }
        pushUndoSnapshot()
        applyRichBlocks(updatedBlocks)
        _uiState.update { it.copy(statusMessage = "Replaced $totalReplaced match(es).") }
    }

    // In-Editor Contextual AI Writing Assistant
    fun grantAiConsentAndRetry() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val expectedDest = AiDestinationConsent.signatureFor(prefs.aiProviderMode, prefs.aiBackendEndpointUrl)
            preferencesRepository.grantAiConsentForCurrentDestination()
            val pending = _uiState.value.aiAssist
            _uiState.update {
                it.copy(
                    aiConsentGranted = true,
                    aiConsentDestinationKey = expectedDest,
                    aiAssist = it.aiAssist.copy(requiresConsent = false, errorMessage = null)
                )
            }
            pending.selectedAction?.let { runAiAssistantAction(it) }
        }
    }

    fun runAiAssistantAction(action: AiAssistantAction) {
        val state = _uiState.value
        val focusedBlock = state.richBlocks.firstOrNull { it.id == state.focusedBlockId }
        if (focusedBlock == null || focusedBlock.text.isBlank()) {
            _uiState.update {
                it.copy(
                    aiAssist = AiAssistUiState(
                        selectedAction = action,
                        errorMessage = "Focus a non-empty paragraph or select text first."
                    )
                )
            }
            return
        }

        val sel = state.blockSelections[focusedBlock.id] ?: TextRange.Zero
        val start = minOf(sel.start, sel.end).coerceIn(0, focusedBlock.text.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, focusedBlock.text.length)
        val hasRange = end > start
        val targetText = if (hasRange) focusedBlock.text.substring(start, end) else focusedBlock.text
        val surrounding = state.richBlocks
            .filter { it.text.isNotBlank() && it.id != focusedBlock.id }
            .take(3)
            .joinToString("\n") { it.text }
        val destinationHost = AiModelCatalog.extractHostOrEmpty(state.aiBackendEndpointUrl)
        val serviceName = when (state.aiProviderMode) {
            AiProviderMode.FIREBASE_GEMINI -> "Firebase AI Logic (Gemini)"
            AiProviderMode.BACKEND_GEMINI -> "Configured AI Backend Proxy (Gemini)"
            AiProviderMode.BACKEND_OPENAI -> "Configured AI Backend Proxy (OpenAI)"
        }

        if (!state.aiConsentGranted) {
            _uiState.update {
                it.copy(
                    aiAssist = AiAssistUiState(
                        selectedAction = action,
                        targetBlockId = focusedBlock.id,
                        targetRange = if (hasRange) TextRange(start, end) else TextRange(0, focusedBlock.text.length),
                        originalText = targetText,
                        targetBlockTextSnapshot = focusedBlock.text,
                        contentRevision = state.contentRevision,
                        requiresConsent = true,
                        consentDestinationHost = destinationHost,
                        consentServiceName = serviceName
                    )
                )
            }
            return
        }

        aiAssistJob?.cancel()
        _uiState.update {
            it.copy(
                aiAssist = AiAssistUiState(
                    isLoading = true,
                    selectedAction = action,
                    targetBlockId = focusedBlock.id,
                    targetRange = if (hasRange) TextRange(start, end) else TextRange(0, focusedBlock.text.length),
                    originalText = targetText,
                    targetBlockTextSnapshot = focusedBlock.text,
                    contentRevision = state.contentRevision,
                    streamingPreview = "",
                    generatedResult = null,
                    errorMessage = null,
                    requiresConsent = false,
                    consentDestinationHost = destinationHost,
                    consentServiceName = serviceName
                )
            )
        }
        aiAssistJob = viewModelScope.launch {
            try {
                val prefs = preferencesRepository.preferences.first()
                val config = AiProviderConfig(
                    mode = prefs.aiProviderMode,
                    backendEndpointUrl = prefs.aiBackendEndpointUrl,
                    modelId = prefs.aiModelId,
                    consentGranted = prefs.hasValidAiConsentForActiveDestination,
                    consentedDestinationKey = prefs.aiConsentDestinationKey
                )
                val result = aiWritingAssistant.transformSelection(
                    request = AiAssistRequest(
                        action = action,
                        selectedText = targetText,
                        surroundingContext = surrounding,
                        articleTitle = state.article.title,
                        focusKeyword = state.article.focusKeyword
                    ),
                    overrideConfig = config,
                    onStreamProgress = { chunk ->
                        _uiState.update {
                            it.copy(aiAssist = it.aiAssist.copy(streamingPreview = chunk))
                        }
                    }
                )
                _uiState.update {
                    it.copy(
                        aiAssist = it.aiAssist.copy(
                            isLoading = false,
                            generatedResult = result,
                            errorMessage = null
                        )
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(aiAssist = it.aiAssist.copy(isLoading = false))
                }
                throw e
            } catch (e: AiProviderException.ConsentRequired) {
                _uiState.update {
                    it.copy(
                        aiAssist = it.aiAssist.copy(
                            isLoading = false,
                            requiresConsent = true,
                            errorMessage = null
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        aiAssist = it.aiAssist.copy(
                            isLoading = false,
                            errorMessage = e.localizedMessage ?: "AI Assistant failed. Please retry."
                        )
                    )
                }
            }
        }
    }

    fun cancelAiAssistant() {
        aiAssistJob?.cancel()
        _uiState.update { it.copy(aiAssist = AiAssistUiState()) }
    }

    fun applyAiAssistantReplaceSelection(): Boolean {
        val currentState = _uiState.value
        val assist = currentState.aiAssist
        val replacement = assist.generatedResult ?: return false
        val block = currentState.richBlocks.firstOrNull { it.id == assist.targetBlockId }
        val start = assist.targetRange.start
        val end = assist.targetRange.end
        val isStale = block == null ||
            currentState.contentRevision != assist.contentRevision ||
            block.text != assist.targetBlockTextSnapshot ||
            start < 0 ||
            end < start ||
            end > block.text.length ||
            block.text.substring(start, end) != assist.originalText

        if (isStale) {
            _uiState.update {
                it.copy(
                    aiAssist = it.aiAssist.copy(
                        errorMessage = "Selection changed while AI was generating. Your draft was left untouched — review/copy the suggestion or reselect and retry."
                    )
                )
            }
            return false
        }

        val targetBlock = block
        val updatedText = buildString {
            append(targetBlock.text.substring(0, start))
            append(replacement)
            append(targetBlock.text.substring(end))
        }
        val nextCursor = (start + replacement.length).coerceIn(0, updatedText.length)
        pendingTypingStyle = null
        updateBlockText(targetBlock.id, updatedText, TextRange(nextCursor))
        _uiState.update {
            it.copy(
                aiAssist = AiAssistUiState(),
                statusMessage = "AI suggestion applied to selection."
            )
        }
        return true
    }

    fun applyAiAssistantInsertBelow() {
        val assist = _uiState.value.aiAssist
        val generated = assist.generatedResult ?: return
        pushUndoSnapshot()
        val blocks = _uiState.value.richBlocks.toMutableList()
        val idx = blocks.indexOfFirst { it.id == assist.targetBlockId }
        val insertAt = if (idx >= 0) idx + 1 else blocks.size
        val newBlock = RichBlock(type = BlockType.PARAGRAPH, text = generated)
        blocks.add(insertAt, newBlock)
        applyRichBlocks(
            blocks = blocks,
            newFocusId = newBlock.id,
            pendingAutoFocusId = newBlock.id,
            updatedSelections = _uiState.value.blockSelections + (newBlock.id to TextRange(generated.length))
        )
        _uiState.update {
            it.copy(
                aiAssist = AiAssistUiState(),
                statusMessage = "AI text inserted as a new paragraph below."
            )
        }
    }

    fun dismissAiAssistantPreview() {
        _uiState.update { it.copy(aiAssist = AiAssistUiState()) }
    }

    fun requestModeSwitch(targetMode: EditorMode) {
        val current = _uiState.value
        if (current.editorMode == targetMode) return

        if (current.editorMode == EditorMode.HTML_SOURCE && targetMode == EditorMode.RICH_TEXT) {
            val validation = RichTextHtmlConverter.validateHtml(current.htmlSource)
            val (_, hasPreserved) = RichTextHtmlConverter.htmlToBlocks(current.htmlSource)
            if (!validation.isValid || hasPreserved) {
                _uiState.update { it.copy(pendingModeSwitchConfirmation = targetMode) }
                return
            }
        }
        executeModeSwitch(targetMode)
    }

    fun confirmModeSwitch() {
        val pending = _uiState.value.pendingModeSwitchConfirmation ?: return
        _uiState.update { it.copy(pendingModeSwitchConfirmation = null) }
        executeModeSwitch(pending)
    }

    fun dismissModeSwitchConfirmation() {
        _uiState.update { it.copy(pendingModeSwitchConfirmation = null) }
    }

    private fun executeModeSwitch(targetMode: EditorMode) {
        val current = _uiState.value
        when (targetMode) {
            EditorMode.HTML_SOURCE -> {
                val html = if (current.editorMode == EditorMode.RICH_TEXT) {
                    RichTextHtmlConverter.blocksToHtml(current.richBlocks)
                } else current.htmlSource
                _uiState.update {
                    it.copy(
                        editorMode = EditorMode.HTML_SOURCE,
                        showLivePreview = false,
                        htmlSource = html,
                        htmlValidation = RichTextHtmlConverter.validateHtml(html),
                        article = it.article.copy(lastEditorMode = EditorMode.HTML_SOURCE)
                    )
                }
            }
            EditorMode.RICH_TEXT -> {
                val (blocks, preserved) = RichTextHtmlConverter.htmlToBlocks(current.htmlSource)
                _uiState.update {
                    it.copy(
                        editorMode = EditorMode.RICH_TEXT,
                        showLivePreview = false,
                        richBlocks = blocks,
                        focusedBlockId = blocks.firstOrNull()?.id.orEmpty(),
                        hasPreservedRawHtmlWarning = preserved,
                        article = it.article.copy(lastEditorMode = EditorMode.RICH_TEXT)
                    )
                }
            }
        }
        scheduleAutoSave()
    }

    fun toggleLivePreview() {
        val cur = _uiState.value
        val latestHtml = if (cur.editorMode == EditorMode.RICH_TEXT) {
            RichTextHtmlConverter.blocksToHtml(cur.richBlocks)
        } else cur.htmlSource
        _uiState.update {
            it.copy(
                showLivePreview = !it.showLivePreview,
                htmlSource = latestHtml
            )
        }
    }

    fun undo() {
        val prevHtml = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.htmlSource)
        restoreFromHtmlSnapshot(prevHtml)
    }

    fun redo() {
        val nextHtml = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.htmlSource)
        restoreFromHtmlSnapshot(nextHtml)
    }

    private fun pushUndoSnapshot() {
        val currentHtml = _uiState.value.htmlSource
        if (undoStack.lastOrNull() != currentHtml) {
            if (undoStack.size >= 40) undoStack.removeFirst()
            undoStack.addLast(currentHtml)
            redoStack.clear()
        }
    }

    private fun restoreFromHtmlSnapshot(html: String) {
        val (blocks, preserved) = RichTextHtmlConverter.htmlToBlocks(html)
        val updatedArticle = _uiState.value.article.copy(
            htmlContent = html,
            plainTextContent = textProcessor.extractPlainTextFromHtml(html)
        )
        val report = seoAnalyzerEngine.analyze(updatedArticle, scoringConfig)
        pendingTypingStyle = null
        val focusId = _uiState.value.focusedBlockId.takeIf { id -> blocks.any { it.id == id } }
            ?: blocks.firstOrNull()?.id.orEmpty()
        _uiState.update {
            it.copy(
                richBlocks = blocks,
                focusedBlockId = focusId,
                htmlSource = html,
                htmlValidation = RichTextHtmlConverter.validateHtml(html),
                hasPreservedRawHtmlWarning = preserved,
                article = updatedArticle.copy(
                    wordCount = report.textMetrics.wordCount,
                    characterCount = report.textMetrics.characterCountWithSpaces,
                    detectedLanguage = report.textMetrics.detectedLanguage,
                    lastSeoScore = report.totalScore
                ),
                liveSeoReport = report,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                contentRevision = it.contentRevision + 1
            )
        }
        scheduleAutoSave()
    }

    private fun applyRichBlocks(
        blocks: List<RichBlock>,
        newFocusId: String? = null,
        pendingAutoFocusId: String? = null,
        updatedSelections: Map<String, TextRange>? = null
    ) {
        val html = RichTextHtmlConverter.blocksToHtml(blocks)
        val updatedArticle = _uiState.value.article.copy(
            htmlContent = html,
            plainTextContent = textProcessor.extractPlainTextFromHtml(html)
        )
        val report = seoAnalyzerEngine.analyze(updatedArticle, scoringConfig)
        val effectiveFocus = newFocusId ?: _uiState.value.focusedBlockId
        val effectiveSelections = updatedSelections ?: _uiState.value.blockSelections
        val focusedBlock = blocks.firstOrNull { it.id == effectiveFocus }
        val focusedSel = effectiveSelections[effectiveFocus] ?: TextRange.Zero
        val toolbarStyle = if (pendingTypingStyle != null && focusedSel.collapsed) {
            pendingTypingStyle!!
        } else if (focusedBlock != null) {
            RichTextHtmlConverter.styleAtRange(focusedBlock, focusedSel.start, focusedSel.end)
        } else InlineStyleSpan()

        _uiState.update {
            it.copy(
                richBlocks = blocks,
                focusedBlockId = effectiveFocus,
                pendingFocusBlockId = pendingAutoFocusId ?: it.pendingFocusBlockId,
                blockSelections = effectiveSelections,
                activeToolbarStyle = toolbarStyle,
                htmlSource = html,
                htmlValidation = RichTextHtmlConverter.validateHtml(html),
                article = updatedArticle.copy(
                    wordCount = report.textMetrics.wordCount,
                    characterCount = report.textMetrics.characterCountWithSpaces,
                    detectedLanguage = report.textMetrics.detectedLanguage,
                    lastSeoScore = report.totalScore
                ),
                liveSeoReport = report,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                contentRevision = it.contentRevision + 1
            )
        }
        scheduleAutoSave()
    }

    private fun applyHtmlSource(html: String) {
        val updatedArticle = _uiState.value.article.copy(
            htmlContent = html,
            plainTextContent = textProcessor.extractPlainTextFromHtml(html)
        )
        val report = seoAnalyzerEngine.analyze(updatedArticle, scoringConfig)
        _uiState.update {
            it.copy(
                htmlSource = html,
                htmlValidation = RichTextHtmlConverter.validateHtml(html),
                article = updatedArticle.copy(
                    wordCount = report.textMetrics.wordCount,
                    characterCount = report.textMetrics.characterCountWithSpaces,
                    detectedLanguage = report.textMetrics.detectedLanguage,
                    lastSeoScore = report.totalScore
                ),
                liveSeoReport = report,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                contentRevision = it.contentRevision + 1
            )
        }
        scheduleAutoSave()
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(autoSaveIntervalMs)
            saveNow(createRevision = false, note = "Auto-saved")
        }
    }

    fun saveManualRevision() {
        viewModelScope.launch {
            saveNow(createRevision = true, note = "Manual save snapshot")
            _uiState.update { it.copy(statusMessage = "Saved draft & revision snapshot locally.") }
        }
    }

    suspend fun saveNow(createRevision: Boolean = false, note: String = "Auto-saved"): Article {
        _uiState.update { it.copy(isSaving = true) }
        val state = _uiState.value
        val latestHtml = if (state.editorMode == EditorMode.RICH_TEXT) {
            RichTextHtmlConverter.blocksToHtml(state.richBlocks)
        } else {
            state.htmlSource
        }
        val toSave = state.article.copy(
            htmlContent = latestHtml,
            lastEditorMode = state.editorMode
        )
        val (saved, report) = articleRepository.saveArticleAndAnalyze(
            article = toSave,
            scoringConfig = scoringConfig,
            saveRevision = createRevision,
            revisionNote = note
        )
        _uiState.update {
            it.copy(
                isSaving = false,
                article = saved,
                liveSeoReport = report,
                lastSavedTimestamp = saved.updatedAt
            )
        }
        return saved
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun findInsertedNewlineIndex(oldText: String, newText: String): Int {
        var i = 0
        val limit = minOf(oldText.length, newText.length)
        while (i < limit && oldText[i] == newText[i]) {
            if (newText[i] == '\n') return i
            i++
        }
        return newText.indexOf('\n').coerceAtLeast(0)
    }

    private fun computeInsertedRange(oldText: String, newText: String): Pair<Int, Int> {
        var prefix = 0
        val minLen = minOf(oldText.length, newText.length)
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }
        var oldSuffix = oldText.length
        var newSuffix = newText.length
        while (oldSuffix > prefix && newSuffix > prefix && oldText[oldSuffix - 1] == newText[newSuffix - 1]) {
            oldSuffix--
            newSuffix--
        }
        return prefix to newSuffix
    }
}

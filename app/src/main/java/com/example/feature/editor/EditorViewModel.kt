package com.example.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.SlugUtils
import com.example.core.common.UuidUtils
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.editor.BlockType
import com.example.domain.editor.HtmlValidationResult
import com.example.domain.editor.InlineStyleSpan
import com.example.domain.editor.RichBlock
import com.example.domain.editor.RichTextHtmlConverter
import com.example.domain.model.Article
import com.example.domain.model.ArticleStatus
import com.example.domain.model.EditorMode
import com.example.domain.model.ScoringConfig
import com.example.domain.model.SeoReport
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditorUiState(
    val isLoading: Boolean = true,
    val article: Article = Article(id = UuidUtils.newId()),
    val editorMode: EditorMode = EditorMode.RICH_TEXT,
    val showLivePreview: Boolean = false,
    val richBlocks: List<RichBlock> = listOf(RichBlock()),
    val focusedBlockId: String = "",
    val pendingFocusBlockId: String? = null,
    val htmlSource: String = "",
    val htmlValidation: HtmlValidationResult = HtmlValidationResult(true, emptyList(), emptyList()),
    val hasPreservedRawHtmlWarning: Boolean = false,
    val pendingModeSwitchConfirmation: EditorMode? = null,
    val liveSeoReport: SeoReport? = null,
    val isSaving: Boolean = false,
    val lastSavedTimestamp: Long? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusMessage: String? = null
)

@HiltViewModel
class EditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val articleRepository: ArticleRepository,
    private val seoAnalyzerEngine: SeoAnalyzerEngine,
    private val textProcessor: MultilingualTextProcessor,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val initialArticleId: String? = savedStateHandle.get<String>("articleId")

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var autoSaveJob: Job? = null
    private var scoringConfig: ScoringConfig = ScoringConfig()
    private var autoSaveIntervalMs: Long = 5_000L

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

            _uiState.update {
                it.copy(
                    isLoading = false,
                    article = article.copy(htmlContent = html, lastSeoScore = report.totalScore),
                    editorMode = article.lastEditorMode,
                    richBlocks = blocks,
                    focusedBlockId = blocks.firstOrNull()?.id.orEmpty(),
                    htmlSource = html,
                    htmlValidation = RichTextHtmlConverter.validateHtml(html),
                    hasPreservedRawHtmlWarning = preserved,
                    liveSeoReport = report,
                    lastSavedTimestamp = if (loaded != null) loaded.updatedAt else null
                )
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
        _uiState.update { it.copy(focusedBlockId = blockId) }
    }

    fun clearPendingFocus() {
        _uiState.update { it.copy(pendingFocusBlockId = null) }
    }

    fun updateBlockText(blockId: String, newText: String) {
        pushUndoSnapshot()
        val currentBlocks = _uiState.value.richBlocks
        val targetIndex = currentBlocks.indexOfFirst { it.id == blockId }
        if (targetIndex < 0) return
        val targetBlock = currentBlocks[targetIndex]

        if (newText.contains('\n')) {
            val headText = newText.substringBefore('\n')
            val tailText = newText.substringAfter('\n')
            when (targetBlock.type) {
                BlockType.H1, BlockType.H2, BlockType.H3, BlockType.BLOCKQUOTE -> {
                    val mutable = currentBlocks.toMutableList()
                    mutable[targetIndex] = targetBlock.copy(text = headText, preservedInnerHtml = "")
                    val nextParagraph = RichBlock(type = BlockType.PARAGRAPH, text = tailText)
                    mutable.add(targetIndex + 1, nextParagraph)
                    applyRichBlocks(mutable, newFocusId = nextParagraph.id, pendingAutoFocusId = nextParagraph.id)
                    return
                }
                BlockType.UNORDERED_LIST_ITEM, BlockType.ORDERED_LIST_ITEM -> {
                    val mutable = currentBlocks.toMutableList()
                    if (headText.isBlank() && tailText.isBlank()) {
                        mutable[targetIndex] = targetBlock.copy(
                            type = BlockType.PARAGRAPH,
                            text = "",
                            preservedInnerHtml = ""
                        )
                        applyRichBlocks(mutable, newFocusId = targetBlock.id, pendingAutoFocusId = targetBlock.id)
                    } else {
                        mutable[targetIndex] = targetBlock.copy(text = headText, preservedInnerHtml = "")
                        val nextItem = RichBlock(type = targetBlock.type, text = tailText)
                        mutable.add(targetIndex + 1, nextItem)
                        applyRichBlocks(mutable, newFocusId = nextItem.id, pendingAutoFocusId = nextItem.id)
                    }
                    return
                }
                else -> Unit
            }
        }

        val updatedBlocks = currentBlocks.map { block ->
            if (block.id == blockId) {
                block.copy(text = newText, preservedInnerHtml = "")
            } else block
        }
        applyRichBlocks(updatedBlocks)
    }

    fun changeFocusedBlockType(type: BlockType) {
        val targetId = _uiState.value.focusedBlockId
        if (targetId.isBlank()) return
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == targetId) b.copy(type = type, preservedInnerHtml = "") else b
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
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == targetId) {
                val s = b.style
                b.copy(
                    style = s.copy(
                        bold = if (bold) !s.bold else s.bold,
                        italic = if (italic) !s.italic else s.italic,
                        underline = if (underline) !s.underline else s.underline,
                        strikethrough = if (strikethrough) !s.strikethrough else s.strikethrough
                    ),
                    preservedInnerHtml = ""
                )
            } else b
        }
        applyRichBlocks(updated)
    }

    fun setLinkOnFocusedBlock(url: String?) {
        val targetId = _uiState.value.focusedBlockId
        if (targetId.isBlank()) return
        pushUndoSnapshot()
        val updated = _uiState.value.richBlocks.map { b ->
            if (b.id == targetId) {
                b.copy(style = b.style.copy(linkUrl = url?.trim()?.ifBlank { null }), preservedInnerHtml = "")
            } else b
        }
        applyRichBlocks(updated)
    }

    fun insertBlockAfterFocused(type: BlockType, imageUrl: String = "", imageAlt: String = "", tableRows: List<List<String>> = emptyList()) {
        pushUndoSnapshot()
        val blocks = _uiState.value.richBlocks.toMutableList()
        val idx = blocks.indexOfFirst { it.id == _uiState.value.focusedBlockId }
        val newBlock = RichBlock(
            type = type,
            imageUrl = imageUrl,
            imageAlt = imageAlt,
            tableRows = tableRows
        )
        val insertAt = if (idx >= 0) idx + 1 else blocks.size
        blocks.add(insertAt, newBlock)
        applyRichBlocks(blocks, newFocusId = newBlock.id, pendingAutoFocusId = newBlock.id)
    }

    fun removeBlock(blockId: String) {
        if (_uiState.value.richBlocks.size <= 1) return
        pushUndoSnapshot()
        val remaining = _uiState.value.richBlocks.filterNot { it.id == blockId }
        applyRichBlocks(remaining, newFocusId = remaining.lastOrNull()?.id.orEmpty())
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

    fun requestModeSwitch(targetMode: EditorMode) {
        val current = _uiState.value
        if (current.editorMode == targetMode) return

        if (current.editorMode == EditorMode.HTML_SOURCE && targetMode == EditorMode.RICH_TEXT) {
            val validation = RichTextHtmlConverter.validateHtml(current.htmlSource)
            val (_, hasPreserved) = RichTextHtmlConverter.htmlToBlocks(current.htmlSource)
            if (!validation.isValid || hasPreserved) {
                // Ask user before switching so unsupported/invalid HTML is never silently lost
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
            if (undoStack.size >= 30) undoStack.removeFirst()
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
        _uiState.update {
            it.copy(
                richBlocks = blocks,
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
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    private fun applyRichBlocks(
        blocks: List<RichBlock>,
        newFocusId: String? = null,
        pendingAutoFocusId: String? = null
    ) {
        val html = RichTextHtmlConverter.blocksToHtml(blocks)
        val updatedArticle = _uiState.value.article.copy(
            htmlContent = html,
            plainTextContent = textProcessor.extractPlainTextFromHtml(html)
        )
        val report = seoAnalyzerEngine.analyze(updatedArticle, scoringConfig)
        _uiState.update {
            it.copy(
                richBlocks = blocks,
                focusedBlockId = newFocusId ?: it.focusedBlockId,
                pendingFocusBlockId = pendingAutoFocusId ?: it.pendingFocusBlockId,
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
                canRedo = redoStack.isNotEmpty()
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
                canRedo = redoStack.isNotEmpty()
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
}

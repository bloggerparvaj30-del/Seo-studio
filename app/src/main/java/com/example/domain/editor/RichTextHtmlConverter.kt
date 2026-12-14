package com.example.domain.editor

import com.example.core.common.UuidUtils
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.safety.Safelist

enum class BlockType {
    PARAGRAPH,
    H1,
    H2,
    H3,
    BLOCKQUOTE,
    UNORDERED_LIST_ITEM,
    ORDERED_LIST_ITEM,
    DIVIDER,
    IMAGE,
    TABLE,
    RAW_HTML_PRESERVED
}

enum class TextAlignment {
    START,
    CENTER,
    END,
    JUSTIFY
}

data class InlineStyleSpan(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val linkUrl: String? = null
)

data class TextSpanRange(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val linkUrl: String? = null
) {
    fun hasAnyStyle(): Boolean =
        bold || italic || underline || strikethrough || !linkUrl.isNullOrBlank()

    fun sameStyleAs(other: TextSpanRange): Boolean =
        bold == other.bold &&
            italic == other.italic &&
            underline == other.underline &&
            strikethrough == other.strikethrough &&
            linkUrl == other.linkUrl
}

data class RichBlock(
    val id: String = UuidUtils.newId(),
    val type: BlockType = BlockType.PARAGRAPH,
    val text: String = "",
    val style: InlineStyleSpan = InlineStyleSpan(),
    val inlineSpans: List<TextSpanRange> = emptyList(),
    val alignment: TextAlignment = TextAlignment.START,
    val imageUrl: String = "",
    val imageAlt: String = "",
    val imageCaption: String = "",
    val tableRows: List<List<String>> = emptyList(),
    val listNestLevel: Int = 0,
    val rawHtml: String = "",
    val preservedInnerHtml: String = ""
)

data class HtmlValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)

object RichTextHtmlConverter {

    private val VOID_TAGS = setOf("br", "hr", "img", "meta", "link", "input", "source", "wbr")

    fun normalizedSpansForBlock(block: RichBlock): List<TextSpanRange> {
        val len = block.text.length
        if (len == 0) return emptyList()
        val raw = if (block.inlineSpans.isNotEmpty()) {
            block.inlineSpans
        } else if (
            block.style.bold || block.style.italic || block.style.underline ||
            block.style.strikethrough || !block.style.linkUrl.isNullOrBlank()
        ) {
            listOf(
                TextSpanRange(
                    start = 0,
                    end = len,
                    bold = block.style.bold,
                    italic = block.style.italic,
                    underline = block.style.underline,
                    strikethrough = block.style.strikethrough,
                    linkUrl = block.style.linkUrl
                )
            )
        } else {
            emptyList()
        }
        return normalizeSpans(raw, len)
    }

    fun normalizeSpans(spans: List<TextSpanRange>, textLength: Int): List<TextSpanRange> {
        if (textLength <= 0 || spans.isEmpty()) return emptyList()
        val clamped = spans.mapNotNull { s ->
            val a = s.start.coerceIn(0, textLength)
            val b = s.end.coerceIn(0, textLength)
            if (b > a && s.hasAnyStyle()) s.copy(start = a, end = b) else null
        }
        if (clamped.isEmpty()) return emptyList()

        val boundaries = sortedSetOf(0, textLength)
        clamped.forEach {
            boundaries.add(it.start)
            boundaries.add(it.end)
        }
        val pts = boundaries.toList()
        val merged = mutableListOf<TextSpanRange>()
        for (i in 0 until pts.size - 1) {
            val segStart = pts[i]
            val segEnd = pts[i + 1]
            if (segEnd <= segStart) continue
            val covering = clamped.filter { it.start <= segStart && it.end >= segEnd }
            if (covering.isEmpty()) continue
            val span = TextSpanRange(
                start = segStart,
                end = segEnd,
                bold = covering.any { it.bold },
                italic = covering.any { it.italic },
                underline = covering.any { it.underline },
                strikethrough = covering.any { it.strikethrough },
                linkUrl = covering.lastOrNull { !it.linkUrl.isNullOrBlank() }?.linkUrl
            )
            if (!span.hasAnyStyle()) continue
            val prev = merged.lastOrNull()
            if (prev != null && prev.end == span.start && prev.sameStyleAs(span)) {
                merged[merged.lastIndex] = prev.copy(end = span.end)
            } else {
                merged.add(span)
            }
        }
        return merged
    }

    fun toggleInlineStyleInRange(
        block: RichBlock,
        selectionStart: Int,
        selectionEnd: Int,
        toggleBold: Boolean = false,
        toggleItalic: Boolean = false,
        toggleUnderline: Boolean = false,
        toggleStrikethrough: Boolean = false
    ): RichBlock {
        val len = block.text.length
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, len)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, len)
        if (len == 0 || start == end) {
            val s = block.style
            val nextStyle = s.copy(
                bold = if (toggleBold) !s.bold else s.bold,
                italic = if (toggleItalic) !s.italic else s.italic,
                underline = if (toggleUnderline) !s.underline else s.underline,
                strikethrough = if (toggleStrikethrough) !s.strikethrough else s.strikethrough
            )
            val fullSpans = if (len > 0) {
                applyStylePatchToRange(
                    existing = normalizedSpansForBlock(block),
                    textLength = len,
                    rangeStart = 0,
                    rangeEnd = len,
                    toggleBold = toggleBold,
                    toggleItalic = toggleItalic,
                    toggleUnderline = toggleUnderline,
                    toggleStrikethrough = toggleStrikethrough
                )
            } else emptyList()
            return block.copy(style = nextStyle, inlineSpans = fullSpans, preservedInnerHtml = "")
        }

        val updatedSpans = applyStylePatchToRange(
            existing = normalizedSpansForBlock(block),
            textLength = len,
            rangeStart = start,
            rangeEnd = end,
            toggleBold = toggleBold,
            toggleItalic = toggleItalic,
            toggleUnderline = toggleUnderline,
            toggleStrikethrough = toggleStrikethrough
        )
        return block.copy(
            style = blockStyleSummary(updatedSpans, len, block.style),
            inlineSpans = updatedSpans,
            preservedInnerHtml = ""
        )
    }

    fun applyLinkInRange(
        block: RichBlock,
        selectionStart: Int,
        selectionEnd: Int,
        url: String?
    ): RichBlock {
        val cleanUrl = sanitizeHrefUrl(url)
        val len = block.text.length
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, len)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, len)

        if (len == 0 || start == end) {
            val nextSpans = if (len > 0) {
                patchRange(normalizedSpansForBlock(block), len, 0, len) { it.copy(linkUrl = cleanUrl) }
            } else emptyList()
            return block.copy(
                style = block.style.copy(linkUrl = cleanUrl),
                inlineSpans = nextSpans,
                preservedInnerHtml = ""
            )
        }

        val updatedSpans = patchRange(normalizedSpansForBlock(block), len, start, end) {
            it.copy(linkUrl = cleanUrl)
        }
        return block.copy(
            style = blockStyleSummary(updatedSpans, len, block.style),
            inlineSpans = updatedSpans,
            preservedInnerHtml = ""
        )
    }

    fun clearFormattingInRange(
        block: RichBlock,
        selectionStart: Int,
        selectionEnd: Int
    ): RichBlock {
        val len = block.text.length
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, len)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, len)
        if (len == 0 || start == end) {
            return block.copy(
                style = InlineStyleSpan(),
                inlineSpans = emptyList(),
                preservedInnerHtml = ""
            )
        }
        val updatedSpans = patchRange(normalizedSpansForBlock(block), len, start, end) {
            TextSpanRange(it.start, it.end)
        }
        return block.copy(
            style = blockStyleSummary(updatedSpans, len, InlineStyleSpan()),
            inlineSpans = updatedSpans,
            preservedInnerHtml = ""
        )
    }

    fun styleAtRange(
        block: RichBlock,
        selectionStart: Int,
        selectionEnd: Int
    ): InlineStyleSpan {
        val len = block.text.length
        if (len == 0) return block.style
        val spans = normalizedSpansForBlock(block)
        if (spans.isEmpty()) return block.style
        val a = minOf(selectionStart, selectionEnd).coerceIn(0, len)
        val b = maxOf(selectionStart, selectionEnd).coerceIn(0, len)
        return if (a == b) {
            val probe = (a - 1).coerceIn(0, len - 1)
            val hit = spans.firstOrNull { probe >= it.start && probe < it.end }
            if (hit != null) {
                InlineStyleSpan(hit.bold, hit.italic, hit.underline, hit.strikethrough, hit.linkUrl)
            } else InlineStyleSpan()
        } else {
            val covering = spans.filter { it.end > a && it.start < b }
            if (covering.isEmpty()) InlineStyleSpan()
            else {
                val coveredCharsBold = covering.filter { it.bold }.sumOf { minOf(it.end, b) - maxOf(it.start, a) }
                val coveredCharsItalic = covering.filter { it.italic }.sumOf { minOf(it.end, b) - maxOf(it.start, a) }
                val coveredCharsUnderline = covering.filter { it.underline }.sumOf { minOf(it.end, b) - maxOf(it.start, a) }
                val coveredCharsStrike = covering.filter { it.strikethrough }.sumOf { minOf(it.end, b) - maxOf(it.start, a) }
                val selLen = b - a
                InlineStyleSpan(
                    bold = coveredCharsBold == selLen,
                    italic = coveredCharsItalic == selLen,
                    underline = coveredCharsUnderline == selLen,
                    strikethrough = coveredCharsStrike == selLen,
                    linkUrl = covering.firstOrNull { !it.linkUrl.isNullOrBlank() }?.linkUrl
                )
            }
        }
    }

    fun adjustSpansForTextEdit(
        oldText: String,
        newText: String,
        existingSpans: List<TextSpanRange>
    ): List<TextSpanRange> {
        if (newText.isEmpty()) return emptyList()
        if (existingSpans.isEmpty()) return emptyList()
        if (oldText == newText) return normalizeSpans(existingSpans, newText.length)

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

        val removedCount = oldSuffix - prefix
        val insertedCount = newSuffix - prefix
        val delta = insertedCount - removedCount

        val adjusted = existingSpans.mapNotNull { span ->
            val s = span.start
            val e = span.end
            val nextStart = when {
                e <= prefix -> s
                s >= oldSuffix -> s + delta
                s < prefix -> s
                else -> prefix
            }
            val nextEnd = when {
                e <= prefix -> e
                e >= oldSuffix -> e + delta
                else -> prefix + insertedCount
            }
            val clampedStart = nextStart.coerceIn(0, newText.length)
            val clampedEnd = nextEnd.coerceIn(0, newText.length)
            if (clampedEnd > clampedStart && span.hasAnyStyle()) {
                span.copy(start = clampedStart, end = clampedEnd)
            } else {
                null
            }
        }
        return normalizeSpans(adjusted, newText.length)
    }

    private fun applyStylePatchToRange(
        existing: List<TextSpanRange>,
        textLength: Int,
        rangeStart: Int,
        rangeEnd: Int,
        toggleBold: Boolean,
        toggleItalic: Boolean,
        toggleUnderline: Boolean,
        toggleStrikethrough: Boolean
    ): List<TextSpanRange> {
        val selLen = rangeEnd - rangeStart
        val covering = existing.filter { it.end > rangeStart && it.start < rangeEnd }
        val allBold = covering.filter { it.bold }.sumOf { minOf(it.end, rangeEnd) - maxOf(it.start, rangeStart) } == selLen
        val allItalic = covering.filter { it.italic }.sumOf { minOf(it.end, rangeEnd) - maxOf(it.start, rangeStart) } == selLen
        val allUnderline = covering.filter { it.underline }.sumOf { minOf(it.end, rangeEnd) - maxOf(it.start, rangeStart) } == selLen
        val allStrike = covering.filter { it.strikethrough }.sumOf { minOf(it.end, rangeEnd) - maxOf(it.start, rangeStart) } == selLen

        return patchRange(existing, textLength, rangeStart, rangeEnd) { seg ->
            seg.copy(
                bold = if (toggleBold) !allBold else seg.bold,
                italic = if (toggleItalic) !allItalic else seg.italic,
                underline = if (toggleUnderline) !allUnderline else seg.underline,
                strikethrough = if (toggleStrikethrough) !allStrike else seg.strikethrough
            )
        }
    }

    private fun patchRange(
        existing: List<TextSpanRange>,
        textLength: Int,
        rangeStart: Int,
        rangeEnd: Int,
        transform: (TextSpanRange) -> TextSpanRange
    ): List<TextSpanRange> {
        val pts = sortedSetOf(0, textLength, rangeStart, rangeEnd)
        existing.forEach {
            pts.add(it.start.coerceIn(0, textLength))
            pts.add(it.end.coerceIn(0, textLength))
        }
        val sortedPts = pts.toList()
        val rebuilt = mutableListOf<TextSpanRange>()
        for (i in 0 until sortedPts.size - 1) {
            val a = sortedPts[i]
            val b = sortedPts[i + 1]
            if (b <= a) continue
            val covering = existing.filter { it.start <= a && it.end >= b }
            val base = TextSpanRange(
                start = a,
                end = b,
                bold = covering.any { it.bold },
                italic = covering.any { it.italic },
                underline = covering.any { it.underline },
                strikethrough = covering.any { it.strikethrough },
                linkUrl = covering.lastOrNull { !it.linkUrl.isNullOrBlank() }?.linkUrl
            )
            val result = if (a >= rangeStart && b <= rangeEnd) transform(base) else base
            if (result.hasAnyStyle()) rebuilt.add(result)
        }
        return normalizeSpans(rebuilt, textLength)
    }

    fun blockStyleSummary(
        spans: List<TextSpanRange>,
        textLength: Int,
        fallback: InlineStyleSpan = InlineStyleSpan()
    ): InlineStyleSpan {
        if (textLength <= 0 || spans.isEmpty()) return InlineStyleSpan()
        if (spans.size == 1 && spans.first().start == 0 && spans.first().end == textLength) {
            val s = spans.first()
            return InlineStyleSpan(s.bold, s.italic, s.underline, s.strikethrough, s.linkUrl)
        }
        return InlineStyleSpan(
            bold = spans.any { it.bold },
            italic = spans.any { it.italic },
            underline = spans.any { it.underline },
            strikethrough = spans.any { it.strikethrough },
            linkUrl = spans.firstOrNull { !it.linkUrl.isNullOrBlank() }?.linkUrl ?: fallback.linkUrl
        )
    }

    fun blocksToHtml(blocks: List<RichBlock>): String {
        if (blocks.isEmpty()) return ""
        val sb = StringBuilder()
        var i = 0
        while (i < blocks.size) {
            val block = blocks[i]
            when (block.type) {
                BlockType.UNORDERED_LIST_ITEM, BlockType.ORDERED_LIST_ITEM -> {
                    val endIdx = findListRunEnd(blocks, i)
                    appendListRun(sb, blocks.subList(i, endIdx))
                    i = endIdx
                    continue
                }
                BlockType.H1 -> sb.appendLine("<h1${alignmentAttr(block.alignment)}>${formatInline(block)}</h1>")
                BlockType.H2 -> sb.appendLine("<h2${alignmentAttr(block.alignment)}>${formatInline(block)}</h2>")
                BlockType.H3 -> sb.appendLine("<h3${alignmentAttr(block.alignment)}>${formatInline(block)}</h3>")
                BlockType.BLOCKQUOTE -> sb.appendLine("<blockquote${alignmentAttr(block.alignment)}><p>${formatInline(block)}</p></blockquote>")
                BlockType.DIVIDER -> sb.appendLine("<hr />")
                BlockType.IMAGE -> {
                    val safeSrc = escapeAttr(sanitizeImageSrc(block.imageUrl))
                    val safeAlt = escapeAttr(block.imageAlt)
                    val captionHtml = if (block.imageCaption.isNotBlank()) {
                        "<figcaption>${escapeHtml(block.imageCaption)}</figcaption>"
                    } else ""
                    sb.appendLine("""<figure><img src="$safeSrc" alt="$safeAlt" />$captionHtml</figure>""")
                }
                BlockType.TABLE -> {
                    sb.appendLine("<table>")
                    block.tableRows.forEachIndexed { rowIdx, row ->
                        sb.appendLine("  <tr>")
                        val cellTag = if (rowIdx == 0) "th" else "td"
                        row.forEach { cell ->
                            sb.appendLine("    <$cellTag>${escapeHtml(cell)}</$cellTag>")
                        }
                        sb.appendLine("  </tr>")
                    }
                    sb.appendLine("</table>")
                }
                BlockType.RAW_HTML_PRESERVED -> {
                    val safeRaw = sanitizeForSafePreview(block.rawHtml).trim()
                    if (safeRaw.isNotBlank()) {
                        sb.appendLine(safeRaw)
                    }
                }
                BlockType.PARAGRAPH -> {
                    if (block.text.isNotBlank() || block.preservedInnerHtml.isNotBlank()) {
                        sb.appendLine("<p${alignmentAttr(block.alignment)}>${formatInline(block)}</p>")
                    }
                }
            }
            i++
        }
        return sb.toString().trim()
    }

    private fun findListRunEnd(blocks: List<RichBlock>, start: Int): Int {
        var idx = start
        while (idx < blocks.size && (blocks[idx].type == BlockType.UNORDERED_LIST_ITEM || blocks[idx].type == BlockType.ORDERED_LIST_ITEM)) {
            idx++
        }
        return idx
    }

    private fun appendListRun(sb: StringBuilder, run: List<RichBlock>) {
        if (run.isEmpty()) return
        var idx = 0
        while (idx < run.size) {
            val baseType = run[idx].type
            val baseLevel = run[idx].listNestLevel
            val tag = if (baseType == BlockType.ORDERED_LIST_ITEM) "ol" else "ul"
            val indent = "  ".repeat(baseLevel.coerceIn(0, 3))
            sb.appendLine("$indent<$tag>")
            while (idx < run.size && run[idx].type == baseType && run[idx].listNestLevel == baseLevel) {
                val itemHtml = formatInline(run[idx])
                if (idx + 1 < run.size && run[idx + 1].listNestLevel > baseLevel) {
                    val childStart = idx + 1
                    var childEnd = childStart
                    while (childEnd < run.size && run[childEnd].listNestLevel > baseLevel) {
                        childEnd++
                    }
                    sb.appendLine("$indent  <li>$itemHtml")
                    appendListRun(sb, run.subList(childStart, childEnd))
                    sb.appendLine("$indent  </li>")
                    idx = childEnd
                } else {
                    sb.appendLine("$indent  <li>$itemHtml</li>")
                    idx++
                }
            }
            sb.appendLine("$indent</$tag>")
        }
    }

    private fun alignmentAttr(alignment: TextAlignment): String = when (alignment) {
        TextAlignment.START -> ""
        TextAlignment.CENTER -> """ style="text-align:center;""""
        TextAlignment.END -> """ style="text-align:right;""""
        TextAlignment.JUSTIFY -> """ style="text-align:justify;""""
    }

    private fun formatInline(block: RichBlock): String {
        if (block.preservedInnerHtml.isNotBlank() && block.preservedInnerHtmlPlainMatches(block.text)) {
            return sanitizeForSafePreview(block.preservedInnerHtml)
        }
        val text = block.text
        if (text.isEmpty()) return ""
        val spans = normalizedSpansForBlock(block)
        if (spans.isEmpty()) return escapeHtml(text)

        val sb = StringBuilder()
        var cursor = 0
        for (span in spans) {
            if (span.start > cursor) {
                sb.append(escapeHtml(text.substring(cursor, span.start)))
            }
            var segment = escapeHtml(text.substring(span.start, span.end))
            if (span.bold) segment = "<strong>$segment</strong>"
            if (span.italic) segment = "<em>$segment</em>"
            if (span.underline) segment = "<u>$segment</u>"
            if (span.strikethrough) segment = "<s>$segment</s>"
            val safeHref = sanitizeHrefUrl(span.linkUrl)
            if (!safeHref.isNullOrBlank()) {
                segment = """<a href="${escapeAttr(safeHref)}">$segment</a>"""
            }
            sb.append(segment)
            cursor = span.end
        }
        if (cursor < text.length) {
            sb.append(escapeHtml(text.substring(cursor)))
        }
        return sb.toString()
    }

    private fun RichBlock.preservedInnerHtmlPlainMatches(currentText: String): Boolean {
        val stripped = Jsoup.parseBodyFragment(preservedInnerHtml).text()
        return stripped == currentText
    }

    fun htmlToBlocks(html: String): Pair<List<RichBlock>, Boolean> {
        if (html.isBlank()) {
            return listOf(RichBlock(type = BlockType.PARAGRAPH, text = "")) to false
        }
        val doc = Jsoup.parseBodyFragment(html)
        val blocks = mutableListOf<RichBlock>()
        var hadUnsupportedPreserved = false

        for (node in doc.body().childNodes()) {
            when (node) {
                is TextNode -> {
                    val trimmed = node.wholeText.trim()
                    if (trimmed.isNotEmpty()) {
                        blocks.add(RichBlock(type = BlockType.PARAGRAPH, text = trimmed))
                    }
                }
                is Element -> {
                    when (node.tagName().lowercase()) {
                        "h1" -> blocks.add(parseTextElement(BlockType.H1, node))
                        "h2" -> blocks.add(parseTextElement(BlockType.H2, node))
                        "h3" -> blocks.add(parseTextElement(BlockType.H3, node))
                        "p" -> {
                            val img = node.selectFirst("img")
                            if (img != null && node.text().isBlank()) {
                                blocks.add(
                                    RichBlock(
                                        type = BlockType.IMAGE,
                                        imageUrl = sanitizeImageSrc(img.attr("src")),
                                        imageAlt = img.attr("alt")
                                    )
                                )
                            } else {
                                blocks.add(parseTextElement(BlockType.PARAGRAPH, node))
                            }
                        }
                        "blockquote" -> {
                            val innerP = node.selectFirst("> p")
                            val targetEl = if (innerP != null && node.children().size == 1) innerP else node
                            val parsed = parseTextElement(BlockType.BLOCKQUOTE, targetEl)
                            blocks.add(parsed.copy(alignment = parseAlignment(node).takeIf { it != TextAlignment.START } ?: parsed.alignment))
                        }
                        "ul" -> {
                            val parsedAny = parseListElement(node, BlockType.UNORDERED_LIST_ITEM, nestLevel = 0, out = blocks)
                            if (!parsedAny) {
                                val safeHtml = sanitizeForSafePreview(node.outerHtml())
                                if (safeHtml.isNotBlank()) {
                                    hadUnsupportedPreserved = true
                                    blocks.add(RichBlock(type = BlockType.RAW_HTML_PRESERVED, rawHtml = safeHtml))
                                }
                            }
                        }
                        "ol" -> {
                            val parsedAny = parseListElement(node, BlockType.ORDERED_LIST_ITEM, nestLevel = 0, out = blocks)
                            if (!parsedAny) {
                                val safeHtml = sanitizeForSafePreview(node.outerHtml())
                                if (safeHtml.isNotBlank()) {
                                    hadUnsupportedPreserved = true
                                    blocks.add(RichBlock(type = BlockType.RAW_HTML_PRESERVED, rawHtml = safeHtml))
                                }
                            }
                        }
                        "hr" -> blocks.add(RichBlock(type = BlockType.DIVIDER))
                        "img" -> blocks.add(
                            RichBlock(
                                type = BlockType.IMAGE,
                                imageUrl = sanitizeImageSrc(node.attr("src")),
                                imageAlt = node.attr("alt")
                            )
                        )
                        "figure" -> {
                            val img = node.selectFirst("img")
                            val caption = node.selectFirst("figcaption")?.text().orEmpty()
                            if (img != null) {
                                blocks.add(
                                    RichBlock(
                                        type = BlockType.IMAGE,
                                        imageUrl = sanitizeImageSrc(img.attr("src")),
                                        imageAlt = img.attr("alt"),
                                        imageCaption = caption
                                    )
                                )
                            } else {
                                val safeHtml = sanitizeForSafePreview(node.outerHtml())
                                if (safeHtml.isNotBlank()) {
                                    hadUnsupportedPreserved = true
                                    blocks.add(RichBlock(type = BlockType.RAW_HTML_PRESERVED, rawHtml = safeHtml))
                                }
                            }
                        }
                        "table" -> {
                            val rows = node.select("tr").map { tr ->
                                tr.select("th, td").map { it.text() }
                            }.filter { it.isNotEmpty() }
                            if (rows.isNotEmpty()) {
                                blocks.add(RichBlock(type = BlockType.TABLE, tableRows = rows))
                            } else {
                                val safeHtml = sanitizeForSafePreview(node.outerHtml())
                                if (safeHtml.isNotBlank()) {
                                    hadUnsupportedPreserved = true
                                    blocks.add(RichBlock(type = BlockType.RAW_HTML_PRESERVED, rawHtml = safeHtml))
                                }
                            }
                        }
                        else -> {
                            val safeHtml = sanitizeForSafePreview(node.outerHtml())
                            if (safeHtml.isNotBlank()) {
                                hadUnsupportedPreserved = true
                                blocks.add(
                                    RichBlock(
                                        type = BlockType.RAW_HTML_PRESERVED,
                                        rawHtml = safeHtml
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (blocks.isEmpty()) {
            blocks.add(RichBlock(type = BlockType.PARAGRAPH, text = ""))
        }
        return blocks to hadUnsupportedPreserved
    }

    private fun parseListElement(
        listEl: Element,
        itemType: BlockType,
        nestLevel: Int,
        out: MutableList<RichBlock>
    ): Boolean {
        val items = listEl.select("> li")
        if (items.isEmpty()) return false
        for (li in items) {
            val liClone = li.clone()
            val nestedLists = liClone.select("> ul, > ol")
            nestedLists.remove()
            out.add(parseTextElement(itemType, liClone).copy(listNestLevel = nestLevel.coerceIn(0, 2)))
            for (nested in li.select("> ul, > ol")) {
                val nestedType = if (nested.tagName().equals("ol", ignoreCase = true)) {
                    BlockType.ORDERED_LIST_ITEM
                } else {
                    BlockType.UNORDERED_LIST_ITEM
                }
                parseListElement(nested, nestedType, nestLevel + 1, out)
            }
        }
        return true
    }

    private fun parseAlignment(el: Element): TextAlignment {
        val styleAttr = el.attr("style").lowercase()
        return when {
            styleAttr.contains("text-align") && styleAttr.contains("center") -> TextAlignment.CENTER
            styleAttr.contains("text-align") && (styleAttr.contains("right") || styleAttr.contains("end")) -> TextAlignment.END
            styleAttr.contains("text-align") && styleAttr.contains("justify") -> TextAlignment.JUSTIFY
            else -> TextAlignment.START
        }
    }

    private fun parseTextElement(type: BlockType, el: Element): RichBlock {
        val innerHtml = el.html()
        val textBuilder = StringBuilder()
        val rawSpans = mutableListOf<TextSpanRange>()

        fun walk(node: Node, activeStyle: InlineStyleSpan) {
            when (node) {
                is TextNode -> {
                    val content = node.wholeText.replace(Regex("\\s+"), " ")
                    val toAppend = if (textBuilder.isEmpty()) content.trimStart() else content
                    if (toAppend.isNotEmpty()) {
                        val start = textBuilder.length
                        textBuilder.append(toAppend)
                        val end = textBuilder.length
                        if (activeStyle.bold || activeStyle.italic || activeStyle.underline ||
                            activeStyle.strikethrough || !activeStyle.linkUrl.isNullOrBlank()
                        ) {
                            rawSpans.add(
                                TextSpanRange(
                                    start = start,
                                    end = end,
                                    bold = activeStyle.bold,
                                    italic = activeStyle.italic,
                                    underline = activeStyle.underline,
                                    strikethrough = activeStyle.strikethrough,
                                    linkUrl = activeStyle.linkUrl
                                )
                            )
                        }
                    }
                }
                is Element -> {
                    val tag = node.tagName().lowercase()
                    if (tag == "br") {
                        textBuilder.append("\n")
                        return
                    }
                    val nextStyle = when (tag) {
                        "strong", "b" -> activeStyle.copy(bold = true)
                        "em", "i" -> activeStyle.copy(italic = true)
                        "u" -> activeStyle.copy(underline = true)
                        "s", "del", "strike" -> activeStyle.copy(strikethrough = true)
                        "a" -> {
                            val safeHref = sanitizeHrefUrl(node.attr("href"))
                            activeStyle.copy(linkUrl = safeHref ?: activeStyle.linkUrl)
                        }
                        else -> activeStyle
                    }
                    for (child in node.childNodes()) {
                        walk(child, nextStyle)
                    }
                }
            }
        }

        for (child in el.childNodes()) {
            walk(child, InlineStyleSpan())
        }

        val finalText = textBuilder.toString().trimEnd()
        val normalized = normalizeSpans(rawSpans, finalText.length)
        val summary = blockStyleSummary(normalized, finalText.length, InlineStyleSpan())
        val hasUnsupportedInlineChildren = el.select("*").any { child ->
            child.tagName().lowercase() !in setOf("strong", "b", "em", "i", "u", "s", "del", "strike", "a", "br")
        }

        val sanitizedInner = if (hasUnsupportedInlineChildren && innerHtml.isNotBlank()) {
            sanitizeForSafePreview(innerHtml)
        } else ""

        return RichBlock(
            type = type,
            text = finalText,
            style = summary,
            inlineSpans = normalized,
            alignment = parseAlignment(el),
            preservedInnerHtml = sanitizedInner
        )
    }

    fun formatHtml(html: String): String {
        if (html.isBlank()) return ""
        val doc = Jsoup.parseBodyFragment(html)
        doc.outputSettings()
            .prettyPrint(true)
            .indentAmount(2)
            .outline(false)
            .charset(Charsets.UTF_8)
        return doc.body().html().trim()
    }

    fun validateHtml(html: String): HtmlValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        if (html.isBlank()) {
            return HtmlValidationResult(isValid = true, errors = emptyList(), warnings = listOf("Document is empty."))
        }

        val tagPattern = Regex("<(/?)([a-zA-Z][a-zA-Z0-9]*)([^>]*)>")
        val stack = ArrayDeque<String>()
        for (match in tagPattern.findAll(html)) {
            val isClosing = match.groupValues[1] == "/"
            val tagName = match.groupValues[2].lowercase()
            val attrs = match.groupValues[3]
            val isSelfClosing = attrs.trimEnd().endsWith("/") || tagName in VOID_TAGS

            if (!isClosing && !isSelfClosing) {
                stack.addLast(tagName)
            } else if (isClosing) {
                if (stack.isEmpty()) {
                    errors.add("Unexpected closing tag </$tagName> without matching opening tag.")
                } else if (stack.last() != tagName) {
                    val idx = stack.lastIndexOf(tagName)
                    if (idx >= 0) {
                        val unclosed = stack.last()
                        errors.add("Mismatched tag: expected </$unclosed> before </$tagName>.")
                        while (stack.size > idx) stack.removeLast()
                    } else {
                        errors.add("Closing tag </$tagName> has no matching opening tag.")
                    }
                } else {
                    stack.removeLast()
                }
            }
        }
        while (stack.isNotEmpty()) {
            errors.add("Unclosed tag <${stack.removeLast()}>.")
        }

        val doc = Jsoup.parseBodyFragment(html)
        if (doc.select("script, iframe[src^=javascript]").isNotEmpty()) {
            warnings.add("Potentially unsafe <script> or javascript: URI detected; publishing platforms may strip these.")
        }
        val missingAltImgs = doc.select("img").count { it.attr("alt").isBlank() }
        if (missingAltImgs > 0) {
            warnings.add("$missingAltImgs image(s) missing alt attribute.")
        }

        return HtmlValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }

    fun sanitizeHrefUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val compact = trimmed.filterNot { it.isWhitespace() || it.isISOControl() }.lowercase()
        if (compact.startsWith("javascript:") ||
            compact.startsWith("data:") ||
            compact.startsWith("vbscript:") ||
            compact.startsWith("file:")
        ) {
            return null
        }
        return when {
            compact.startsWith("https://") ||
                compact.startsWith("http://") ||
                compact.startsWith("mailto:") ||
                trimmed.startsWith("/") ||
                trimmed.startsWith("#") -> trimmed
            else -> null
        }
    }

    fun sanitizeImageSrc(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val compact = trimmed.filterNot { it.isWhitespace() || it.isISOControl() }.lowercase()
        if (compact.startsWith("javascript:") || compact.startsWith("vbscript:")) {
            return ""
        }
        if (compact.startsWith("data:")) {
            val safeDataImage = Regex("^data:image/(png|jpeg|jpg|webp|gif);base64,[a-z0-9+/=]+$")
            return if (safeDataImage.matches(compact)) trimmed else ""
        }
        return when {
            compact.startsWith("https://") ||
                compact.startsWith("http://") ||
                compact.startsWith("content://") ||
                compact.startsWith("file://") ||
                trimmed.startsWith("/") -> trimmed
            else -> ""
        }
    }

    fun sanitizeForSafePreview(html: String): String {
        if (html.isBlank()) return ""
        val safelist = Safelist.relaxed()
            .addTags("figure", "figcaption", "s", "del", "hr")
            .addAttributes(":all", "class")
            .addAttributes("img", "src", "alt", "title", "width", "height")
            .addAttributes("a", "href", "rel", "target")
            .addAttributes("p", "style")
            .addAttributes("h1", "style")
            .addAttributes("h2", "style")
            .addAttributes("h3", "style")
            .addAttributes("blockquote", "style")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addProtocols("img", "src", "http", "https", "content", "file")
        val cleaned = Jsoup.clean(html, "", safelist, Document.OutputSettings().prettyPrint(false))
        val doc = Jsoup.parseBodyFragment(cleaned)
        doc.select("a[href]").forEach { a ->
            val safe = sanitizeHrefUrl(a.attr("href"))
            if (safe == null) {
                a.removeAttr("href")
            } else {
                a.attr("href", safe)
            }
        }
        doc.select("img[src]").forEach { img ->
            val safe = sanitizeImageSrc(img.attr("src"))
            if (safe.isBlank()) {
                img.removeAttr("src")
            } else {
                img.attr("src", safe)
            }
        }
        return doc.body().html()
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun escapeAttr(text: String): String = escapeHtml(text).replace("\"", "&quot;")
}

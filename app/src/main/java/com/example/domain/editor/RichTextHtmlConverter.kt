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

data class InlineStyleSpan(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val linkUrl: String? = null
)

data class RichBlock(
    val id: String = UuidUtils.newId(),
    val type: BlockType = BlockType.PARAGRAPH,
    val text: String = "",
    val style: InlineStyleSpan = InlineStyleSpan(),
    val imageUrl: String = "",
    val imageAlt: String = "",
    val tableRows: List<List<String>> = emptyList(),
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

    fun blocksToHtml(blocks: List<RichBlock>): String {
        if (blocks.isEmpty()) return ""
        val sb = StringBuilder()
        var i = 0
        while (i < blocks.size) {
            val block = blocks[i]
            when (block.type) {
                BlockType.UNORDERED_LIST_ITEM -> {
                    sb.appendLine("<ul>")
                    while (i < blocks.size && blocks[i].type == BlockType.UNORDERED_LIST_ITEM) {
                        sb.appendLine("  <li>${formatInline(blocks[i])}</li>")
                        i++
                    }
                    sb.appendLine("</ul>")
                    continue
                }
                BlockType.ORDERED_LIST_ITEM -> {
                    sb.appendLine("<ol>")
                    while (i < blocks.size && blocks[i].type == BlockType.ORDERED_LIST_ITEM) {
                        sb.appendLine("  <li>${formatInline(blocks[i])}</li>")
                        i++
                    }
                    sb.appendLine("</ol>")
                    continue
                }
                BlockType.H1 -> sb.appendLine("<h1>${formatInline(block)}</h1>")
                BlockType.H2 -> sb.appendLine("<h2>${formatInline(block)}</h2>")
                BlockType.H3 -> sb.appendLine("<h3>${formatInline(block)}</h3>")
                BlockType.BLOCKQUOTE -> sb.appendLine("<blockquote><p>${formatInline(block)}</p></blockquote>")
                BlockType.DIVIDER -> sb.appendLine("<hr />")
                BlockType.IMAGE -> {
                    val safeSrc = escapeAttr(block.imageUrl)
                    val safeAlt = escapeAttr(block.imageAlt)
                    sb.appendLine("""<figure><img src="$safeSrc" alt="$safeAlt" /></figure>""")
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
                    if (block.rawHtml.isNotBlank()) {
                        sb.appendLine(block.rawHtml.trim())
                    }
                }
                BlockType.PARAGRAPH -> {
                    if (block.text.isNotBlank() || block.preservedInnerHtml.isNotBlank()) {
                        sb.appendLine("<p>${formatInline(block)}</p>")
                    }
                }
            }
            i++
        }
        return sb.toString().trim()
    }

    private fun formatInline(block: RichBlock): String {
        val base = if (block.preservedInnerHtml.isNotBlank() && block.preservedInnerHtmlPlainMatches(block.text)) {
            block.preservedInnerHtml
        } else {
            var content = escapeHtml(block.text)
            if (block.style.bold) content = "<strong>$content</strong>"
            if (block.style.italic) content = "<em>$content</em>"
            if (block.style.underline) content = "<u>$content</u>"
            if (block.style.strikethrough) content = "<s>$content</s>"
            if (!block.style.linkUrl.isNullOrBlank()) {
                content = """<a href="${escapeAttr(block.style.linkUrl)}">$content</a>"""
            }
            content
        }
        return base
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
                                        imageUrl = img.attr("src"),
                                        imageAlt = img.attr("alt")
                                    )
                                )
                            } else {
                                blocks.add(parseTextElement(BlockType.PARAGRAPH, node))
                            }
                        }
                        "blockquote" -> blocks.add(parseTextElement(BlockType.BLOCKQUOTE, node))
                        "ul" -> {
                            val items = node.select("> li")
                            if (items.isEmpty()) {
                                hadUnsupportedPreserved = true
                                blocks.add(RichBlock(type = BlockType.RAW_HTML_PRESERVED, rawHtml = node.outerHtml()))
                            } else {
                                items.forEach { li -> blocks.add(parseTextElement(BlockType.UNORDERED_LIST_ITEM, li)) }
                            }
                        }
                        "ol" -> {
                            val items = node.select("> li")
                            if (items.isEmpty()) {
                                hadUnsupportedPreserved = true
                                blocks.add(RichBlock(type = BlockType.RAW_HTML_PRESERVED, rawHtml = node.outerHtml()))
                            } else {
                                items.forEach { li -> blocks.add(parseTextElement(BlockType.ORDERED_LIST_ITEM, li)) }
                            }
                        }
                        "hr" -> blocks.add(RichBlock(type = BlockType.DIVIDER))
                        "img" -> blocks.add(
                            RichBlock(
                                type = BlockType.IMAGE,
                                imageUrl = node.attr("src"),
                                imageAlt = node.attr("alt")
                            )
                        )
                        "figure" -> {
                            val img = node.selectFirst("img")
                            if (img != null) {
                                blocks.add(
                                    RichBlock(
                                        type = BlockType.IMAGE,
                                        imageUrl = img.attr("src"),
                                        imageAlt = img.attr("alt")
                                    )
                                )
                            } else {
                                hadUnsupportedPreserved = true
                                blocks.add(RichBlock(type = BlockType.RAW_HTML_PRESERVED, rawHtml = node.outerHtml()))
                            }
                        }
                        "table" -> {
                            val rows = node.select("tr").map { tr ->
                                tr.select("th, td").map { it.text() }
                            }.filter { it.isNotEmpty() }
                            if (rows.isNotEmpty()) {
                                blocks.add(RichBlock(type = BlockType.TABLE, tableRows = rows))
                            } else {
                                hadUnsupportedPreserved = true
                                blocks.add(RichBlock(type = BlockType.RAW_HTML_PRESERVED, rawHtml = node.outerHtml()))
                            }
                        }
                        else -> {
                            hadUnsupportedPreserved = true
                            blocks.add(
                                RichBlock(
                                    type = BlockType.RAW_HTML_PRESERVED,
                                    rawHtml = node.outerHtml()
                                )
                            )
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

    private fun parseTextElement(type: BlockType, el: Element): RichBlock {
        val innerHtml = el.html()
        val hasMixedChildren = el.children().size > 1
        val link = el.selectFirst("a")?.attr("href")
        val style = InlineStyleSpan(
            bold = el.selectFirst("strong, b") != null && !hasMixedChildren,
            italic = el.selectFirst("em, i") != null && !hasMixedChildren,
            underline = el.selectFirst("u") != null && !hasMixedChildren,
            strikethrough = el.selectFirst("s, del, strike") != null && !hasMixedChildren,
            linkUrl = if (!hasMixedChildren) link else null
        )
        return RichBlock(
            type = type,
            text = el.text(),
            style = style,
            preservedInnerHtml = if (el.children().isNotEmpty()) innerHtml else ""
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

        // Tag balance scanner for common HTML tags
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

    fun sanitizeForSafePreview(html: String): String {
        val safelist = Safelist.relaxed()
            .addTags("figure", "figcaption", "s", "del", "hr")
            .addAttributes("img", "src", "alt", "title", "width", "height")
            .addAttributes("a", "href", "rel", "target")
        return Jsoup.clean(html, "", safelist, Document.OutputSettings().prettyPrint(false))
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun escapeAttr(text: String): String = escapeHtml(text).replace("\"", "&quot;")
}

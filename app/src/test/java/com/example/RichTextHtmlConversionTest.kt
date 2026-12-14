package com.example

import com.example.domain.editor.BlockType
import com.example.domain.editor.InlineStyleSpan
import com.example.domain.editor.RichBlock
import com.example.domain.editor.RichTextHtmlConverter
import com.example.domain.editor.TextAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextHtmlConversionTest {

    @Test
    fun `rich text blocks convert cleanly to html`() {
        val blocks = listOf(
            RichBlock(type = BlockType.H2, text = "বাংলা ও ইংরেজি শিরোনাম"),
            RichBlock(type = BlockType.PARAGRAPH, text = "Bold paragraph", style = InlineStyleSpan(bold = true)),
            RichBlock(type = BlockType.UNORDERED_LIST_ITEM, text = "Item A"),
            RichBlock(type = BlockType.UNORDERED_LIST_ITEM, text = "Item B"),
            RichBlock(type = BlockType.IMAGE, imageUrl = "https://example.com/a.webp", imageAlt = "Sample Chart")
        )
        val html = RichTextHtmlConverter.blocksToHtml(blocks)
        assertTrue(html.contains("<h2>বাংলা ও ইংরেজি শিরোনাম</h2>"))
        assertTrue(html.contains("<p><strong>Bold paragraph</strong></p>"))
        assertTrue(html.contains("<ul>"))
        assertTrue(html.contains("""<img src="https://example.com/a.webp" alt="Sample Chart" />"""))
    }

    @Test
    fun `selection-based inline formatting affects only selected range and preserves rest of paragraph`() {
        val block = RichBlock(
            type = BlockType.PARAGRAPH,
            text = "Learn technical SEO today."
        )
        // Format only "technical" [6, 15) as Bold + Italic
        val bolded = RichTextHtmlConverter.toggleInlineStyleInRange(block, 6, 15, toggleBold = true, toggleItalic = true)
        // Format only "SEO" [16, 19) as link
        val linked = RichTextHtmlConverter.applyLinkInRange(bolded, 16, 19, "https://example.com/seo")

        val html = RichTextHtmlConverter.blocksToHtml(listOf(linked))
        assertEquals(
            """<p>Learn <em><strong>technical</strong></em> <a href="https://example.com/seo">SEO</a> today.</p>""",
            html
        )

        // Round-trip back from HTML preserves exact spans
        val (roundTripped, preserved) = RichTextHtmlConverter.htmlToBlocks(html)
        assertFalse(preserved)
        assertEquals(1, roundTripped.size)
        assertEquals("Learn technical SEO today.", roundTripped[0].text)
        assertEquals(2, roundTripped[0].inlineSpans.size)
        assertTrue(roundTripped[0].inlineSpans[0].bold && roundTripped[0].inlineSpans[0].italic)
        assertEquals("https://example.com/seo", roundTripped[0].inlineSpans[1].linkUrl)
    }

    @Test
    fun `bengali unicode combining characters and text edits preserve inline spans accurately`() {
        val original = "বাংলায় এসইও টিউটোরিয়াল পড়ুন।"
        val targetWord = "এসইও"
        val start = original.indexOf(targetWord)
        val end = start + targetWord.length

        val initialBlock = RichBlock(type = BlockType.PARAGRAPH, text = original)
        val formatted = RichTextHtmlConverter.toggleInlineStyleInRange(
            initialBlock,
            start,
            end,
            toggleBold = true,
            toggleUnderline = true
        )

        // Insert a prefix word before the formatted Bengali span
        val edited = "আধুনিক $original"
        val delta = "আধুনিক ".length
        val shiftedSpans = RichTextHtmlConverter.adjustSpansForTextEdit(
            oldText = original,
            newText = edited,
            existingSpans = formatted.inlineSpans
        )
        assertEquals(1, shiftedSpans.size)
        assertEquals(start + delta, shiftedSpans[0].start)
        assertEquals(end + delta, shiftedSpans[0].end)
        assertEquals("এসইও", edited.substring(shiftedSpans[0].start, shiftedSpans[0].end))

        // Clear formatting strictly on a subrange
        val afterClear = RichTextHtmlConverter.clearFormattingInRange(
            formatted.copy(text = edited, inlineSpans = shiftedSpans),
            start + delta,
            end + delta
        )
        assertTrue(afterClear.inlineSpans.isEmpty())
    }

    @Test
    fun `nested lists blockquote figure caption table and alignment round-trip cleanly`() {
        val blocks = listOf(
            RichBlock(type = BlockType.H1, text = "Main Guide", alignment = TextAlignment.CENTER),
            RichBlock(type = BlockType.BLOCKQUOTE, text = "Content quality wins."),
            RichBlock(type = BlockType.ORDERED_LIST_ITEM, text = "Step 1", listNestLevel = 0),
            RichBlock(type = BlockType.UNORDERED_LIST_ITEM, text = "Sub bullet", listNestLevel = 1),
            RichBlock(type = BlockType.IMAGE, imageUrl = "https://cdn.site/pic.webp", imageAlt = "SEO Diagram", imageCaption = "Figure 1"),
            RichBlock(type = BlockType.TABLE, tableRows = listOf(listOf("Metric", "Target"), listOf("LCP", "< 2.5s")))
        )

        val html = RichTextHtmlConverter.blocksToHtml(blocks)
        assertTrue(html.contains("""style="text-align:center;""""))
        assertTrue(html.contains("<blockquote><p>Content quality wins.</p></blockquote>"))
        assertTrue(html.contains("<figcaption>Figure 1</figcaption>"))
        assertTrue(html.contains("<table>"))

        val (parsed, preserved) = RichTextHtmlConverter.htmlToBlocks(html)
        assertFalse(preserved)
        assertEquals(TextAlignment.CENTER, parsed[0].alignment)
        assertEquals(BlockType.BLOCKQUOTE, parsed[1].type)
        assertEquals(1, parsed[3].listNestLevel)
        assertEquals("Figure 1", parsed[4].imageCaption)
        assertEquals(2, parsed[5].tableRows.size)
    }

    @Test
    fun `html converts to rich blocks and preserves unsupported custom tags`() {
        val html = """
            <h2>Heading</h2>
            <p>Normal text</p>
            <div class="custom-callout">Custom Banner</div>
        """.trimIndent()
        val (blocks, preserved) = RichTextHtmlConverter.htmlToBlocks(html)
        assertTrue(preserved)
        assertEquals(3, blocks.size)
        assertEquals(BlockType.H2, blocks[0].type)
        assertEquals(BlockType.PARAGRAPH, blocks[1].type)
        assertEquals(BlockType.RAW_HTML_PRESERVED, blocks[2].type)
        assertTrue(blocks[2].rawHtml.contains("custom-callout"))
    }

    @Test
    fun `html validator catches unclosed and mismatched tags`() {
        val bad = "<div><p>Hello</div>"
        val res = RichTextHtmlConverter.validateHtml(bad)
        assertFalse(res.isValid)
        assertTrue(res.errors.isNotEmpty())
    }

    @Test
    fun `sanitization blocks javascript URIs, event handlers, and script tags across blocks and preview`() {
        val block = RichBlock(type = BlockType.PARAGRAPH, text = "Click me")
        val unsafeLinked = RichTextHtmlConverter.applyLinkInRange(block, 0, block.text.length, "java\nscript:alert(1)")
        assertTrue(unsafeLinked.inlineSpans.none { !it.linkUrl.isNullOrBlank() })

        val dirtyHtml = """
            <p><a href="javascript:alert(1)" onclick="evil()">Bad Link</a> and <a href="https://safe.example.com">Safe Link</a></p>
            <img src="javascript:alert(2)" onerror="alert(3)" alt="bad" />
            <div class="custom-callout" onclick="steal()">Banner<script>alert(4)</script></div>
        """.trimIndent()
        val sanitizedPreview = RichTextHtmlConverter.sanitizeForSafePreview(dirtyHtml)
        assertFalse(sanitizedPreview.contains("javascript:", ignoreCase = true))
        assertFalse(sanitizedPreview.contains("<script", ignoreCase = true))
        assertFalse(sanitizedPreview.contains("onerror", ignoreCase = true))
        assertFalse(sanitizedPreview.contains("onclick", ignoreCase = true))
        assertTrue(sanitizedPreview.contains("custom-callout"))
        assertTrue(sanitizedPreview.contains("https://safe.example.com"))

        val (blocks, _) = RichTextHtmlConverter.htmlToBlocks(dirtyHtml)
        val roundTripped = RichTextHtmlConverter.blocksToHtml(blocks)
        assertFalse(roundTripped.contains("javascript:", ignoreCase = true))
        assertFalse(roundTripped.contains("<script", ignoreCase = true))
        assertFalse(roundTripped.contains("onclick", ignoreCase = true))
    }
}

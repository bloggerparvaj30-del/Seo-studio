package com.example

import com.example.domain.editor.BlockType
import com.example.domain.editor.InlineStyleSpan
import com.example.domain.editor.RichBlock
import com.example.domain.editor.RichTextHtmlConverter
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
}

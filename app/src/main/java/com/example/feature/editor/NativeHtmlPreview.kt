package com.example.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.editor.BlockType
import com.example.domain.editor.RichBlock
import com.example.domain.editor.RichTextHtmlConverter

@Composable
fun NativeHtmlPreview(
    title: String,
    html: String,
    modifier: Modifier = Modifier
) {
    val sanitized = remember(html) { RichTextHtmlConverter.sanitizeForSafePreview(html) }
    val (blocks, _) = remember(sanitized) { RichTextHtmlConverter.htmlToBlocks(sanitized) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        }

        if (sanitized.isBlank()) {
            Text(
                text = "Nothing to preview yet. Write content in Rich Text or HTML Source mode.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            blocks.forEach { block ->
                PreviewBlockItem(block)
            }
        }
    }
}

@Composable
private fun PreviewBlockItem(block: RichBlock) {
    when (block.type) {
        BlockType.H1 -> Text(
            text = styledText(block),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        BlockType.H2 -> Text(
            text = styledText(block),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        BlockType.H3 -> Text(
            text = styledText(block),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        BlockType.PARAGRAPH -> Text(
            text = styledText(block),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        BlockType.BLOCKQUOTE -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    RoundedCornerShape(8.dp)
                )
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .height(22.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Text(
                text = styledText(block),
                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        BlockType.UNORDERED_LIST_ITEM -> Row(
            modifier = Modifier.padding(start = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("•", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(styledText(block), style = MaterialTheme.typography.bodyLarge)
        }
        BlockType.ORDERED_LIST_ITEM -> Row(
            modifier = Modifier.padding(start = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("›", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(styledText(block), style = MaterialTheme.typography.bodyLarge)
        }
        BlockType.DIVIDER -> HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.outline
        )
        BlockType.IMAGE -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AsyncImage(
                model = block.imageUrl,
                contentDescription = block.imageAlt.ifBlank { "Article image" },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop
            )
            if (block.imageAlt.isNotBlank()) {
                Text(
                    text = "ALT: ${block.imageAlt}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        BlockType.TABLE -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
        ) {
            block.tableRows.forEachIndexed { rIdx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (rIdx == 0) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .padding(8.dp)
                ) {
                    row.forEach { cell ->
                        Text(
                            text = cell,
                            style = if (rIdx == 0) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        BlockType.RAW_HTML_PRESERVED -> Text(
            text = block.rawHtml,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                .padding(8.dp)
        )
    }
}

@Composable
private fun styledText(block: RichBlock): AnnotatedString {
    val primary = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        append(block.text)
        val deco = when {
            block.style.underline && block.style.strikethrough -> TextDecoration.combine(
                listOf(TextDecoration.Underline, TextDecoration.LineThrough)
            )
            block.style.underline -> TextDecoration.Underline
            block.style.strikethrough -> TextDecoration.LineThrough
            !block.style.linkUrl.isNullOrBlank() -> TextDecoration.Underline
            else -> TextDecoration.None
        }
        addStyle(
            SpanStyle(
                fontWeight = if (block.style.bold) FontWeight.Bold else null,
                fontStyle = if (block.style.italic) FontStyle.Italic else null,
                textDecoration = deco,
                color = if (!block.style.linkUrl.isNullOrBlank()) primary else Color.Unspecified
            ),
            0,
            block.text.length
        )
    }
}

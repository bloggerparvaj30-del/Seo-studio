package com.example.feature.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.editor.BlockType
import com.example.domain.editor.RichBlock
import com.example.domain.editor.RichTextHtmlConverter
import com.example.domain.editor.TextAlignment
import com.example.ui.theme.MonoFontFamily

private enum class PreviewViewport {
    MOBILE,
    READER
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NativeHtmlPreview(
    title: String,
    html: String,
    slug: String = "",
    tags: List<String> = emptyList(),
    featuredImageUri: String = "",
    featuredImageAlt: String = "",
    wordCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val sanitized = remember(html) { RichTextHtmlConverter.sanitizeForSafePreview(html) }
    val (blocks, _) = remember(sanitized) { RichTextHtmlConverter.htmlToBlocks(sanitized) }

    var viewport by remember { mutableStateOf(PreviewViewport.MOBILE) }
    var paperLightMode by remember { mutableStateOf(true) }

    val pageSurface by animateColorAsState(
        targetValue = if (paperLightMode) Color(0xFFFFFFFF) else Color(0xFF0F172A),
        animationSpec = spring(),
        label = "preview_bg"
    )
    val pageText by animateColorAsState(
        targetValue = if (paperLightMode) Color(0xFF0F172A) else Color(0xFFF8FAFC),
        animationSpec = spring(),
        label = "preview_fg"
    )
    val pageMuted = if (paperLightMode) Color(0xFF64748B) else Color(0xFF94A3B8)
    val pageChrome = if (paperLightMode) Color(0xFFF1F5F9) else Color(0xFF1E293B)
    val pageOutline = if (paperLightMode) Color(0xFFE2E8F0) else Color(0xFF334155)
    val accentColor = MaterialTheme.colorScheme.primary

    val displaySlug = slug.trim().ifBlank { "post-preview" }
    val readMinutes = maxOf(1, (wordCount + 199) / 200)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EmulatorModeChip(
                        selected = viewport == PreviewViewport.MOBILE,
                        icon = Icons.Rounded.PhoneAndroid,
                        label = "Mobile",
                        onClick = { viewport = PreviewViewport.MOBILE },
                        modifier = Modifier.testTag("preview_viewport_mobile")
                    )
                    EmulatorModeChip(
                        selected = viewport == PreviewViewport.READER,
                        icon = Icons.Rounded.LaptopMac,
                        label = "Wide",
                        onClick = { viewport = PreviewViewport.READER },
                        modifier = Modifier.testTag("preview_viewport_wide")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EmulatorModeChip(
                        selected = paperLightMode,
                        icon = Icons.Rounded.LightMode,
                        label = "Paper",
                        onClick = { paperLightMode = true }
                    )
                    EmulatorModeChip(
                        selected = !paperLightMode,
                        icon = Icons.Rounded.DarkMode,
                        label = "Night",
                        onClick = { paperLightMode = false }
                    )
                }
            }
        }

        val frameShape = if (viewport == PreviewViewport.MOBILE) {
            RoundedCornerShape(28.dp)
        } else {
            RoundedCornerShape(16.dp)
        }
        val bezelPadding = if (viewport == PreviewViewport.MOBILE) 8.dp else 0.dp

        Surface(
            shape = frameShape,
            color = if (viewport == PreviewViewport.MOBILE) Color(0xFF0B1120) else pageSurface,
            border = BorderStroke(
                width = if (viewport == PreviewViewport.MOBILE) 2.dp else 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (viewport == PreviewViewport.MOBILE) {
                        Modifier.widthIn(max = 390.dp)
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(
                modifier = Modifier
                    .padding(bezelPadding)
                    .clip(if (viewport == PreviewViewport.MOBILE) RoundedCornerShape(22.dp) else frameShape)
                    .background(pageSurface)
            ) {
                if (viewport == PreviewViewport.MOBILE) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(pageChrome)
                            .padding(top = 8.dp, bottom = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(pageOutline)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(pageChrome)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pageSurface,
                        border = BorderStroke(1.dp, pageOutline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "yourblog.blogspot.com/$displaySlug.html",
                                style = MaterialTheme.typography.labelSmall,
                                color = pageMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = pageOutline)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tags.take(4).forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accentColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = tag.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = title.ifBlank { "Untitled Blog Post" },
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 32.sp
                        ),
                        color = if (title.isBlank()) pageMuted else pageText
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "B",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                        }
                        Text(
                            text = "Author • $readMinutes min read • $wordCount words",
                            style = MaterialTheme.typography.labelSmall,
                            color = pageMuted
                        )
                    }

                    val safeFeaturedUri = remember(featuredImageUri) {
                        RichTextHtmlConverter.sanitizeImageSrc(featuredImageUri)
                    }
                    if (safeFeaturedUri.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AsyncImage(
                                model = safeFeaturedUri,
                                contentDescription = featuredImageAlt.ifBlank { "Featured image" },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(pageChrome),
                                contentScale = ContentScale.Crop
                            )
                            if (featuredImageAlt.isNotBlank()) {
                                Text(
                                    text = featuredImageAlt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pageMuted
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = pageOutline.copy(alpha = 0.7f))

                    if (sanitized.isBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = pageChrome,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Nothing to preview yet. Write in Compose or HTML view to see a live blog preview here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = pageMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        blocks.forEachIndexed { index, block ->
                            val orderedNumber = if (block.type == BlockType.ORDERED_LIST_ITEM) {
                                var count = 1
                                var cursor = index - 1
                                while (cursor >= 0 &&
                                    blocks[cursor].type == BlockType.ORDERED_LIST_ITEM &&
                                    blocks[cursor].listNestLevel >= block.listNestLevel
                                ) {
                                    if (blocks[cursor].listNestLevel == block.listNestLevel) count++
                                    cursor--
                                }
                                count
                            } else 1

                            PreviewBlockItem(
                                block = block,
                                orderedNumber = orderedNumber,
                                textColor = pageText,
                                mutedColor = pageMuted,
                                chromeColor = pageChrome,
                                outlineColor = pageOutline,
                                accentColor = accentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmulatorModeChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PreviewBlockItem(
    block: RichBlock,
    orderedNumber: Int,
    textColor: Color,
    mutedColor: Color,
    chromeColor: Color,
    outlineColor: Color,
    accentColor: Color
) {
    val align = when (block.alignment) {
        TextAlignment.START -> TextAlign.Start
        TextAlignment.CENTER -> TextAlign.Center
        TextAlignment.END -> TextAlign.End
        TextAlignment.JUSTIFY -> TextAlign.Justify
    }

    when (block.type) {
        BlockType.H1 -> Text(
            text = buildStyledAnnotatedString(block, accentColor),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, textAlign = align),
            color = textColor,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        )
        BlockType.H2 -> Text(
            text = buildStyledAnnotatedString(block, accentColor),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, textAlign = align),
            color = textColor,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
        BlockType.H3 -> Text(
            text = buildStyledAnnotatedString(block, accentColor),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, textAlign = align),
            color = textColor,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
        )
        BlockType.PARAGRAPH -> Text(
            text = buildStyledAnnotatedString(block, accentColor),
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp, textAlign = align),
            color = textColor,
            modifier = Modifier.fillMaxWidth()
        )
        BlockType.BLOCKQUOTE -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(chromeColor)
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(end = 10.dp, top = 2.dp)
                    .width(3.dp)
                    .height(22.dp)
                    .background(accentColor, RoundedCornerShape(2.dp))
            )
            Text(
                text = buildStyledAnnotatedString(block, accentColor),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontStyle = FontStyle.Italic,
                    lineHeight = 25.sp,
                    textAlign = align
                ),
                color = textColor,
                modifier = Modifier.weight(1f)
            )
        }
        BlockType.UNORDERED_LIST_ITEM -> Row(
            modifier = Modifier.padding(start = (8 + block.listNestLevel * 18).dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (block.listNestLevel == 0) "•" else "◦",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = buildStyledAnnotatedString(block, accentColor),
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp, textAlign = align),
                color = textColor,
                modifier = Modifier.weight(1f)
            )
        }
        BlockType.ORDERED_LIST_ITEM -> Row(
            modifier = Modifier.padding(start = (8 + block.listNestLevel * 18).dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$orderedNumber.",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = buildStyledAnnotatedString(block, accentColor),
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp, textAlign = align),
                color = textColor,
                modifier = Modifier.weight(1f)
            )
        }
        BlockType.DIVIDER -> HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = outlineColor
        )
        BlockType.IMAGE -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val safeImgSrc = remember(block.imageUrl) { RichTextHtmlConverter.sanitizeImageSrc(block.imageUrl) }
            if (safeImgSrc.isNotBlank()) {
                AsyncImage(
                    model = safeImgSrc,
                    contentDescription = block.imageAlt.ifBlank { "Article image" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(chromeColor),
                    contentScale = ContentScale.Crop
                )
            }
            val displayCap = block.imageCaption.ifBlank { block.imageAlt }
            if (displayCap.isNotBlank()) {
                Text(
                    text = displayCap,
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor
                )
            }
        }
        BlockType.TABLE -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, outlineColor, RoundedCornerShape(10.dp))
        ) {
            block.tableRows.forEachIndexed { rIdx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (rIdx == 0) chromeColor else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    row.forEach { cell ->
                        Text(
                            text = cell,
                            style = if (rIdx == 0) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (rIdx < block.tableRows.lastIndex) {
                    HorizontalDivider(color = outlineColor.copy(alpha = 0.6f))
                }
            }
        }
        BlockType.RAW_HTML_PRESERVED -> Text(
            text = block.rawHtml,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            color = mutedColor,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(chromeColor)
                .padding(10.dp)
        )
    }
}

fun buildStyledAnnotatedString(block: RichBlock, linkColor: Color): AnnotatedString {
    val spans = RichTextHtmlConverter.normalizedSpansForBlock(block)
    return buildAnnotatedString {
        append(block.text)
        for (span in spans) {
            val deco = when {
                span.underline && span.strikethrough -> TextDecoration.combine(
                    listOf(TextDecoration.Underline, TextDecoration.LineThrough)
                )
                span.underline -> TextDecoration.Underline
                span.strikethrough -> TextDecoration.LineThrough
                !span.linkUrl.isNullOrBlank() -> TextDecoration.Underline
                else -> TextDecoration.None
            }
            addStyle(
                SpanStyle(
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    textDecoration = deco,
                    color = if (!span.linkUrl.isNullOrBlank()) linkColor else Color.Unspecified
                ),
                span.start.coerceIn(0, block.text.length),
                span.end.coerceIn(0, block.text.length)
            )
        }
    }
}

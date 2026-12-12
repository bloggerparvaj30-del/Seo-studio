package com.example.feature.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

class HtmlSyntaxVisualTransformation(
    private val tagColor: Color,
    private val attrColor: Color,
    private val stringColor: Color,
    private val commentColor: Color
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        val annotated = buildAnnotatedString {
            append(source)

            // Comments
            Regex("<!--[\\s\\S]*?-->").findAll(source).forEach { m ->
                addStyle(SpanStyle(color = commentColor), m.range.first, m.range.last + 1)
            }

            // HTML tags & attributes
            Regex("<(/?[a-zA-Z][a-zA-Z0-9]*)([^>]*)>").findAll(source).forEach { m ->
                addStyle(
                    SpanStyle(color = tagColor, fontWeight = FontWeight.SemiBold),
                    m.range.first,
                    m.range.first + 1 + m.groupValues[1].length
                )
                addStyle(SpanStyle(color = tagColor), m.range.last, m.range.last + 1)

                val attrBlock = m.groupValues[2]
                val attrOffset = m.range.first + 1 + m.groupValues[1].length
                Regex("([a-zA-Z-:]+)\\s*=").findAll(attrBlock).forEach { am ->
                    addStyle(
                        SpanStyle(color = attrColor),
                        attrOffset + am.range.first,
                        attrOffset + am.range.last + 1
                    )
                }
                Regex("\"[^\"]*\"|'[^']*'").findAll(attrBlock).forEach { sm ->
                    addStyle(
                        SpanStyle(color = stringColor),
                        attrOffset + sm.range.first,
                        attrOffset + sm.range.last + 1
                    )
                }
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}

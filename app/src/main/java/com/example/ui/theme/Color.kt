package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Palette (from specification)
val LightBackground = Color(0xFFF8FAFC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF1F5F9)
val LightPrimary = Color(0xFF16A34A)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFDCFCE7)
val LightOnPrimaryContainer = Color(0xFF052E16)
val LightText = Color(0xFF111827)
val LightTextSecondary = Color(0xFF4B5563)
val LightOutline = Color(0xFFE2E8F0)

// Dark Palette (from specification)
val DarkBackground = Color(0xFF111827)
val DarkSurface = Color(0xFF1F2937)
val DarkSurfaceVariant = Color(0xFF283548)
val DarkPrimary = Color(0xFF22C55E)
val DarkOnPrimary = Color(0xFF052E16)
val DarkPrimaryContainer = Color(0xFF14532D)
val DarkOnPrimaryContainer = Color(0xFFDCFCE7)
val DarkText = Color(0xFFF9FAFB)
val DarkTextSecondary = Color(0xFF9CA3AF)
val DarkOutline = Color(0xFF374151)

// Pure Black AMOLED Palette (from specification)
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF0A0A0A)
val AmoledSurfaceVariant = Color(0xFF141414)
val AmoledPrimary = Color(0xFF22C55E)
val AmoledOnPrimary = Color(0xFF000000)
val AmoledPrimaryContainer = Color(0xFF0D3B1E)
val AmoledOnPrimaryContainer = Color(0xFFBBF7D0)
val AmoledText = Color(0xFFFFFFFF)
val AmoledTextSecondary = Color(0xFFA1A1AA)
val AmoledOutline = Color(0xFF222222)

// Semantic Status Tokens
val StatusPass = Color(0xFF16A34A)
val StatusPassContainerLight = Color(0xFFDCFCE7)
val StatusPassContainerDark = Color(0xFF14532D)

val StatusWarning = Color(0xFFD97706)
val StatusWarningContainerLight = Color(0xFFFEF3C7)
val StatusWarningContainerDark = Color(0xFF451A03)

val StatusError = Color(0xFFDC2626)
val StatusErrorContainerLight = Color(0xFFFEE2E2)
val StatusErrorContainerDark = Color(0xFF450A0A)

val StatusInfo = Color(0xFF2563EB)
val StatusInfoContainerLight = Color(0xFFDBEAFE)
val StatusInfoContainerDark = Color(0xFF172554)

// Syntax Highlighting Tokens
val CodeTagLight = Color(0xFF0F766E)
val CodeAttrLight = Color(0xFF9333EA)
val CodeStringLight = Color(0xFF15803D)
val CodeCommentLight = Color(0xFF64748B)

val CodeTagDark = Color(0xFF5EEAD4)
val CodeAttrDark = Color(0xFFD8B4FE)
val CodeStringDark = Color(0xFF86EFAC)
val CodeCommentDark = Color(0xFF94A3B8)

@Immutable
data class SeoSemanticColors(
    val pass: Color,
    val passContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val codeTag: Color,
    val codeAttr: Color,
    val codeString: Color,
    val codeComment: Color,
    val isAmoled: Boolean
)

val LightSeoSemanticColors = SeoSemanticColors(
    pass = StatusPass,
    passContainer = StatusPassContainerLight,
    warning = StatusWarning,
    warningContainer = StatusWarningContainerLight,
    error = StatusError,
    errorContainer = StatusErrorContainerLight,
    info = StatusInfo,
    infoContainer = StatusInfoContainerLight,
    codeTag = CodeTagLight,
    codeAttr = CodeAttrLight,
    codeString = CodeStringLight,
    codeComment = CodeCommentLight,
    isAmoled = false
)

val DarkSeoSemanticColors = SeoSemanticColors(
    pass = Color(0xFF22C55E),
    passContainer = StatusPassContainerDark,
    warning = Color(0xFFF59E0B),
    warningContainer = StatusWarningContainerDark,
    error = Color(0xFFF87171),
    errorContainer = StatusErrorContainerDark,
    info = Color(0xFF60A5FA),
    infoContainer = StatusInfoContainerDark,
    codeTag = CodeTagDark,
    codeAttr = CodeAttrDark,
    codeString = CodeStringDark,
    codeComment = CodeCommentDark,
    isAmoled = false
)

val AmoledSeoSemanticColors = DarkSeoSemanticColors.copy(isAmoled = true)

val LocalSeoSemanticColors = staticCompositionLocalOf { LightSeoSemanticColors }

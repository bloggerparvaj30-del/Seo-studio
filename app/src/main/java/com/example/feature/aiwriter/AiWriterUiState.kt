package com.example.feature.aiwriter

import com.example.core.database.entity.AiGenerationHistoryEntity
import com.example.core.preferences.AiProviderMode
import com.example.core.preferences.AppLanguage
import com.example.domain.ai.AiGeneratedArticle
import com.example.domain.ai.AiGenerationAction
import com.example.domain.ai.AiLanguage
import com.example.domain.ai.AiModelCatalog
import com.example.domain.ai.AiTone
import com.example.domain.ai.AiWordCountPreset
import com.example.domain.ai.AiWritingStyle
import com.example.domain.ai.WordCountValidation
import com.example.domain.model.Article

data class AiWriterUiState(
    val uiLanguage: AppLanguage = AppLanguage.ENGLISH,
    val targetArticleId: String? = null,
    val existingTargetArticle: Article? = null,
    val topic: String = "",
    val primaryKeyword: String = "",
    val secondaryKeywordsCsv: String = "",
    val language: AiLanguage = AiLanguage.ENGLISH,
    val wordCountPreset: AiWordCountPreset = AiWordCountPreset.WORDS_1000,
    val customWordCountText: String = "1200",
    val tone: AiTone = AiTone.INFORMATIVE,
    val audience: String = "",
    val writingStyle: AiWritingStyle = AiWritingStyle.BLOG_GUIDE,
    val additionalInstructions: String = "",
    val selectedExcerptForSectionAction: String = "",

    // Provider & consent settings
    val providerMode: AiProviderMode = AiProviderMode.FIREBASE_GEMINI,
    val backendEndpointUrl: String = "",
    val modelId: String = AiModelCatalog.FIREBASE_DEFAULT_MODEL,
    val consentGranted: Boolean = false,
    val consentDestinationKey: String = "",
    val showConsentDialog: Boolean = false,
    val showProviderSettingsSheet: Boolean = false,
    val showHistorySheet: Boolean = false,
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestError: Boolean = false,
    val providerSaveError: String? = null,

    // Generation state
    val isGenerating: Boolean = false,
    val activeAction: AiGenerationAction? = null,
    val streamingBuffer: String = "",
    val generatedArticle: AiGeneratedArticle? = null,
    val wordCountValidation: WordCountValidation? = null,
    val lastSnippetOutput: String? = null,
    val lastSnippetAction: AiGenerationAction? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val pendingInsertOverwriteConfirmation: Boolean = false,

    val history: List<AiGenerationHistoryEntity> = emptyList()
) {
    val effectiveWordCount: Int
        get() = wordCountPreset.words ?: customWordCountText.toIntOrNull()?.coerceIn(250, 5000) ?: 1000
}

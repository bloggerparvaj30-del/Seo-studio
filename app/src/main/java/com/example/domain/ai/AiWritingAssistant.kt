package com.example.domain.ai

import com.example.core.preferences.AiProviderMode
import com.example.core.preferences.UserPreferencesRepository
import com.example.domain.model.ContentLanguage
import com.example.domain.text.MultilingualTextProcessor
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiWritingAssistant @Inject constructor(
    private val firebaseAiProvider: FirebaseAiProvider,
    private val backendProxyAiProvider: BackendProxyAiProvider,
    private val promptBuilder: ArticlePromptBuilder,
    private val resultValidator: AiResultValidator,
    private val textProcessor: MultilingualTextProcessor,
    private val preferencesRepository: UserPreferencesRepository
) {

    suspend fun transformSelection(
        request: AiAssistRequest,
        overrideConfig: AiProviderConfig? = null,
        onStreamProgress: (String) -> Unit = {}
    ): String {
        val prefs = preferencesRepository.preferences.first()
        val config = overrideConfig ?: AiProviderConfig(
            mode = prefs.aiProviderMode,
            backendEndpointUrl = prefs.aiBackendEndpointUrl,
            modelId = prefs.aiModelId,
            consentGranted = prefs.aiConsentGranted,
            consentedDestinationKey = prefs.aiConsentDestinationKey
        )
        if (!config.hasValidConsentForDestination()) {
            throw AiProviderException.ConsentRequired(
                "Consent is required for ${AiDestinationConsent.destinationServiceName(config.mode)} before sending selected text."
            )
        }
        if (request.selectedText.isBlank()) {
            throw AiProviderException.InvalidResponse("Select text or focus a non-empty paragraph before using the AI Assistant.")
        }

        val provider = when (config.mode) {
            AiProviderMode.FIREBASE_GEMINI -> firebaseAiProvider
            AiProviderMode.BACKEND_GEMINI, AiProviderMode.BACKEND_OPENAI -> backendProxyAiProvider
        }

        val langCode = when (request.action) {
            AiAssistantAction.TRANSLATE_BN_TO_EN -> "en"
            AiAssistantAction.TRANSLATE_EN_TO_BN -> "bn"
            else -> if (textProcessor.detectLanguage(request.selectedText) == ContentLanguage.BENGALI) "bn" else "en"
        }

        val raw = provider.generateText(
            task = request.action.name.lowercase(),
            languageCode = langCode,
            prompt = promptBuilder.buildAssistantPrompt(request),
            systemInstruction = promptBuilder.buildAssistantSystemInstruction(),
            config = config,
            onStreamProgress = onStreamProgress
        )

        return resultValidator.validatePlainResult(raw)
    }
}

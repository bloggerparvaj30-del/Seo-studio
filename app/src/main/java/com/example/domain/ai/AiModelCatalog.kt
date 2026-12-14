package com.example.domain.ai

import com.example.core.preferences.AiProviderMode
import com.google.firebase.ai.type.ThinkingLevel
import java.net.URI

data class AiModelSpec(
    val id: String,
    val displayName: String,
    val providerMode: AiProviderMode,
    val thinkingLevel: ThinkingLevel? = null,
    val isDefault: Boolean = false
)

object AiModelCatalog {

    const val FIREBASE_DEFAULT_MODEL = "gemini-4-hydrogen"
    const val FIREBASE_FALLBACK_MODEL = "gemini-3.5-flash-lite"
    const val OPENAI_DEFAULT_MODEL = "gpt-4o-mini"

    val firebaseGeminiModels: List<AiModelSpec> = listOf(
        AiModelSpec(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen (Balanced)",
            providerMode = AiProviderMode.FIREBASE_GEMINI,
            thinkingLevel = ThinkingLevel.LOW,
            isDefault = true
        ),
        AiModelSpec(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite (Fast)",
            providerMode = AiProviderMode.FIREBASE_GEMINI,
            thinkingLevel = ThinkingLevel.MINIMAL
        ),
        AiModelSpec(
            id = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash (Speed + Quality)",
            providerMode = AiProviderMode.FIREBASE_GEMINI,
            thinkingLevel = ThinkingLevel.LOW
        ),
        AiModelSpec(
            id = "gemini-4-argon",
            displayName = "Gemini 4 Argon (High Reasoning)",
            providerMode = AiProviderMode.FIREBASE_GEMINI,
            thinkingLevel = ThinkingLevel.LOW
        )
    )

    val backendGeminiModels: List<AiModelSpec> = listOf(
        AiModelSpec("gemini-4-hydrogen", "Gemini 4 Hydrogen", AiProviderMode.BACKEND_GEMINI, isDefault = true),
        AiModelSpec("gemini-3.8-flash", "Gemini 3.8 Flash", AiProviderMode.BACKEND_GEMINI),
        AiModelSpec("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", AiProviderMode.BACKEND_GEMINI),
        AiModelSpec("gemini-4-argon", "Gemini 4 Argon", AiProviderMode.BACKEND_GEMINI),
        AiModelSpec("gemini-2.5-flash", "Gemini 2.5 Flash (Backend)", AiProviderMode.BACKEND_GEMINI),
        AiModelSpec("gemini-2.5-pro", "Gemini 2.5 Pro (Backend)", AiProviderMode.BACKEND_GEMINI)
    )

    val backendOpenAiModels: List<AiModelSpec> = listOf(
        AiModelSpec("gpt-4o-mini", "GPT-4o Mini (Fast)", AiProviderMode.BACKEND_OPENAI, isDefault = true),
        AiModelSpec("gpt-4o", "GPT-4o", AiProviderMode.BACKEND_OPENAI),
        AiModelSpec("gpt-4.1-mini", "GPT-4.1 Mini", AiProviderMode.BACKEND_OPENAI),
        AiModelSpec("gpt-4.1", "GPT-4.1", AiProviderMode.BACKEND_OPENAI),
        AiModelSpec("o4-mini", "o4-mini", AiProviderMode.BACKEND_OPENAI)
    )

    fun modelsFor(mode: AiProviderMode): List<AiModelSpec> = when (mode) {
        AiProviderMode.FIREBASE_GEMINI -> firebaseGeminiModels
        AiProviderMode.BACKEND_GEMINI -> backendGeminiModels
        AiProviderMode.BACKEND_OPENAI -> backendOpenAiModels
    }

    fun defaultModelFor(mode: AiProviderMode): String = when (mode) {
        AiProviderMode.FIREBASE_GEMINI -> FIREBASE_DEFAULT_MODEL
        AiProviderMode.BACKEND_GEMINI -> FIREBASE_DEFAULT_MODEL
        AiProviderMode.BACKEND_OPENAI -> OPENAI_DEFAULT_MODEL
    }

    fun validateModel(mode: AiProviderMode, requestedModel: String): String {
        val trimmed = requestedModel.trim()
        if (trimmed.isEmpty()) {
            return defaultModelFor(mode)
        }
        val catalog = modelsFor(mode)
        val match = catalog.firstOrNull { it.id.equals(trimmed, ignoreCase = true) }
        if (match != null) {
            return match.id
        }
        val allowed = catalog.joinToString(", ") { it.id }
        throw AiProviderException.InvalidModel(
            "Unsupported model \"$trimmed\" for ${mode.displayName}. Supported models: $allowed."
        )
    }

    fun thinkingLevelForFirebaseModel(validatedModelId: String): ThinkingLevel {
        val spec = firebaseGeminiModels.firstOrNull { it.id == validatedModelId }
            ?: throw AiProviderException.InvalidModel(
                "Unsupported Firebase AI Logic model \"$validatedModelId\". Supported models: ${
                    firebaseGeminiModels.joinToString(", ") { it.id }
                }."
            )
        return spec.thinkingLevel ?: ThinkingLevel.LOW
    }

    fun validateHttpsBackendEndpoint(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            throw AiProviderException.UnconfiguredEndpoint(
                "No secure AI backend proxy URL is configured. Enter your HTTPS backend endpoint in AI Settings or switch to Gemini (Firebase AI Logic)."
            )
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: throw AiProviderException.UnconfiguredEndpoint(
                "Invalid AI backend URL format. Enter a valid https:// URL."
            )
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            throw AiProviderException.UnconfiguredEndpoint(
                "AI backend endpoint must use https:// with a valid host to protect authentication tokens and article content."
            )
        }
        return trimmed
    }

    fun extractHostOrEmpty(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        return runCatching { URI(trimmed).host?.lowercase().orEmpty() }.getOrDefault("")
    }
}

package com.example.domain.ai

import android.content.Context
import android.util.Log
import com.example.core.preferences.AiProviderMode
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAiProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val promptBuilder: ArticlePromptBuilder,
    private val resultValidator: AiResultValidator
) : AiProvider {

    companion object {
        private const val TAG = "FirebaseAiProvider"
        private const val FALLBACK_MODEL = AiModelCatalog.FIREBASE_FALLBACK_MODEL
        private const val STRUCTURED_PRIMARY_TIMEOUT_MS = 75_000L
        private const val STRUCTURED_FALLBACK_TIMEOUT_MS = 90_000L
        private const val TEXT_PRIMARY_TIMEOUT_MS = 35_000L
        private const val TEXT_FALLBACK_TIMEOUT_MS = 45_000L
        private const val TEST_CONNECTION_TIMEOUT_MS = 18_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val structuredArticleSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string("SEO-friendly headline for the article"),
                "seoTitle" to Schema.string("Concise SEO title tag up to 60 characters"),
                "metaDescription" to Schema.string("Engaging meta description between 135 and 158 characters"),
                "slug" to Schema.string("Lowercase ASCII hyphenated URL slug"),
                "secondaryKeywords" to Schema.array(
                    items = Schema.string(),
                    description = "3 to 6 relevant secondary keywords"
                ),
                "htmlContent" to Schema.string(
                    "Clean semantic HTML article body using <h2>, <h3>, <p>, <ul>, <ol>, <li>, <strong>, <em>, <blockquote>, <table> without <h1>"
                )
            )
        )
    }

    override suspend fun generateStructuredArticle(
        request: AiArticleRequest,
        config: AiProviderConfig,
        onStreamProgress: (String) -> Unit
    ): AiGeneratedArticle {
        val selectedPrimary = AiModelCatalog.validateModel(AiProviderMode.FIREBASE_GEMINI, config.modelId)
        val primaryThinking = AiModelCatalog.thinkingLevelForFirebaseModel(selectedPrimary)
        ensureFirebaseInitialized()

        val systemText = promptBuilder.buildArticleSystemInstruction(request.language)
        val prompt = promptBuilder.buildStructuredArticlePrompt(request)

        val primary by lazy {
            buildModel(
                modelName = selectedPrimary,
                level = primaryThinking,
                systemInstructionText = systemText,
                structured = true
            )
        }
        val fallback by lazy {
            buildModel(
                modelName = FALLBACK_MODEL,
                level = AiModelCatalog.thinkingLevelForFirebaseModel(FALLBACK_MODEL),
                systemInstructionText = systemText,
                structured = true
            )
        }

        val (rawJson, modelUsed) = executeWithFallback(
            primary = primary,
            primaryName = selectedPrimary,
            fallback = fallback,
            fallbackName = FALLBACK_MODEL,
            allowFallback = selectedPrimary != FALLBACK_MODEL,
            primaryTimeoutMs = STRUCTURED_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = STRUCTURED_FALLBACK_TIMEOUT_MS
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                currentCoroutineContext().ensureActive()
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamProgress(buffer.toString())
                }
            }
            buffer.toString()
        }

        return resultValidator.parseAndValidateStructuredArticle(
            rawJsonOrText = rawJson,
            fallbackTopic = request.topic,
            fallbackKeyword = request.primaryKeyword,
            modelUsed = modelUsed,
            requestedWordCount = request.targetWordCount
        )
    }

    override suspend fun generateText(
        task: String,
        languageCode: String,
        prompt: String,
        systemInstruction: String,
        config: AiProviderConfig,
        onStreamProgress: (String) -> Unit
    ): String {
        val selectedPrimary = AiModelCatalog.validateModel(AiProviderMode.FIREBASE_GEMINI, config.modelId)
        val primaryThinking = AiModelCatalog.thinkingLevelForFirebaseModel(selectedPrimary)
        ensureFirebaseInitialized()

        val primary by lazy {
            buildModel(
                modelName = selectedPrimary,
                level = primaryThinking,
                systemInstructionText = systemInstruction,
                structured = false
            )
        }
        val fallback by lazy {
            buildModel(
                modelName = FALLBACK_MODEL,
                level = AiModelCatalog.thinkingLevelForFirebaseModel(FALLBACK_MODEL),
                systemInstructionText = systemInstruction,
                structured = false
            )
        }

        val (rawText, _) = executeWithFallback(
            primary = primary,
            primaryName = selectedPrimary,
            fallback = fallback,
            fallbackName = FALLBACK_MODEL,
            allowFallback = selectedPrimary != FALLBACK_MODEL,
            primaryTimeoutMs = TEXT_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = TEXT_FALLBACK_TIMEOUT_MS
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                currentCoroutineContext().ensureActive()
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamProgress(buffer.toString())
                }
            }
            buffer.toString()
        }

        return rawText.trim().also {
            if (it.isBlank()) {
                throw AiProviderException.InvalidResponse("Gemini returned an empty response.")
            }
        }
    }

    override suspend fun testConnection(config: AiProviderConfig): Result<String> = runCatching {
        val selectedModel = AiModelCatalog.validateModel(AiProviderMode.FIREBASE_GEMINI, config.modelId)
        ensureFirebaseInitialized()
        val probeModel = Firebase.ai.generativeModel(
            modelName = selectedModel,
            generationConfig = generationConfig {
                maxOutputTokens = 32
                thinkingConfig = thinkingConfig {
                    thinkingLevel = AiModelCatalog.thinkingLevelForFirebaseModel(selectedModel)
                }
            }
        )
        val response = withTimeout(TEST_CONNECTION_TIMEOUT_MS) {
            probeModel.generateContent("Reply with OK")
        }
        val reply = response.text?.trim().orEmpty()
        if (reply.isBlank()) {
            throw AiProviderException.InvalidResponse("Firebase AI Logic responded with an empty payload.")
        }
        "Connected • Firebase AI Logic ($selectedModel)"
    }.recoverCatching { err ->
        if (err is CancellationException && err !is TimeoutCancellationException) throw err
        throw mapFirebaseException(if (err is Exception) err else Exception(err))
    }

    private fun ensureFirebaseInitialized() {
        if (FirebaseApp.getApps(context).isEmpty()) {
            throw AiProviderException.AuthenticationError(
                "Firebase AI Logic is not initialized on this build. Check google-services.json or configure your secure backend endpoint in AI Settings."
            )
        }
    }

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String,
        structured: Boolean
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemInstructionText) },
            generationConfig = generationConfig {
                maxOutputTokens = if (structured) 16384 else 4096
                if (structured) {
                    responseMimeType = "application/json"
                    responseSchema = structuredArticleSchema
                }
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun executeWithFallback(
        primary: GenerativeModel,
        primaryName: String,
        fallback: GenerativeModel,
        fallbackName: String,
        allowFallback: Boolean,
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        block: suspend (GenerativeModel) -> String
    ): Pair<String, String> {
        try {
            val result = withTimeout(primaryTimeoutMs) { block(primary) }
            return result to primaryName
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (!allowFallback) {
                throw AiProviderException.Timeout("AI generation timed out. Please retry.", e)
            }
            Log.w(TAG, "Primary model $primaryName timed out; falling back to $fallbackName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!allowFallback || !isTransientAiFailure(e)) {
                throw mapFirebaseException(e)
            }
            Log.w(TAG, "Primary model $primaryName failed transiently; falling back to $fallbackName", e)
        }

        return try {
            val fallbackResult = withTimeout(fallbackTimeoutMs) { block(fallback) }
            fallbackResult to fallbackName
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.e(TAG, "Fallback model $fallbackName timed out", e)
            throw AiProviderException.Timeout("AI generation timed out. Please retry.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    private fun mapFirebaseException(e: Exception): AiProviderException {
        if (e is AiProviderException) return e
        Log.e(TAG, "Firebase AI Logic error", e)
        val msg = e.localizedMessage ?: "AI request failed."
        val lower = msg.lowercase()
        return when {
            e is QuotaExceededException || "429" in lower || "quota" in lower || "rate limit" in lower ->
                AiProviderException.RateLimited("AI quota or rate limit reached. Please wait a moment and retry.", e)
            e is RequestTimeoutException || "timeout" in lower ->
                AiProviderException.Timeout("AI request timed out. Please retry.", e)
            "app check" in lower || "403" in lower || "401" in lower || "permission" in lower ->
                AiProviderException.AuthenticationError("AI authorization/App Check failed: $msg", e)
            "network" in lower || "unable to resolve host" in lower || "connect" in lower ->
                AiProviderException.NetworkFailure("Network unavailable while contacting Gemini AI: $msg", e)
            else -> AiProviderException.InvalidResponse(msg, e)
        }
    }
}

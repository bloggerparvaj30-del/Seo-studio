package com.example.data.remote.ai

import android.content.Context
import com.example.core.preferences.AiProviderMode
import com.example.domain.ai.AiProviderException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiRemoteDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val aiApiService: AiApiService,
    private val moshi: Moshi
) {
    suspend fun executeBackendPrompt(
        endpointUrl: String,
        providerMode: AiProviderMode,
        modelId: String,
        task: String,
        languageCode: String,
        systemInstruction: String,
        prompt: String,
        responseFormat: String,
        targetWordCount: Int?
    ): BackendAiGenerateResponseDto {
        val cleanUrl = endpointUrl.trim()
        if (cleanUrl.isBlank()) {
            throw AiProviderException.UnconfiguredEndpoint(
                "No secure AI backend proxy URL is configured. Enter your HTTPS backend endpoint in AI Provider Settings or switch to Gemini (Firebase AI Logic)."
            )
        }
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            throw AiProviderException.UnconfiguredEndpoint(
                "AI backend endpoint must use HTTPS to protect authentication tokens and user content."
            )
        }

        val bearerAuth = resolveFirebaseBearerToken()
        val providerName = when (providerMode) {
            AiProviderMode.BACKEND_OPENAI -> "openai"
            AiProviderMode.BACKEND_GEMINI -> "gemini"
            AiProviderMode.FIREBASE_GEMINI -> "gemini"
        }
        val effectiveModel = modelId.trim().ifBlank {
            if (providerMode == AiProviderMode.BACKEND_OPENAI) "gpt-4o-mini" else "gemini-4-hydrogen"
        }

        return try {
            val response = aiApiService.generate(
                endpointUrl = cleanUrl,
                bearerAuth = bearerAuth,
                body = BackendAiGenerateRequestDto(
                    provider = providerName,
                    model = effectiveModel,
                    task = task,
                    language = languageCode,
                    systemInstruction = systemInstruction,
                    prompt = prompt,
                    responseFormat = responseFormat,
                    targetWordCount = targetWordCount
                )
            )
            if (response.isSuccessful && response.body() != null) {
                response.body()!!
            } else {
                val rawErr = response.errorBody()?.string()?.take(400).orEmpty()
                val parsedErr = runCatching {
                    moshi.adapter(BackendAiErrorDto::class.java).fromJson(rawErr)
                }.getOrNull()
                val errMsg = parsedErr?.message ?: parsedErr?.error ?: rawErr.ifBlank { response.message() }
                when (response.code()) {
                    401, 403 -> throw AiProviderException.AuthenticationError("Backend rejected request (${response.code()}): $errMsg")
                    429 -> throw AiProviderException.RateLimited("AI rate limit reached (HTTP 429): $errMsg")
                    503, 504 -> throw AiProviderException.Timeout("AI backend temporarily overloaded (${response.code()}): $errMsg")
                    else -> throw AiProviderException.InvalidResponse("AI backend error HTTP ${response.code()}: $errMsg")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiProviderException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw AiProviderException.Timeout("AI backend request timed out. Please retry.", e)
        } catch (e: IOException) {
            throw AiProviderException.NetworkFailure("Network connection failed while reaching AI backend: ${e.message}", e)
        } catch (e: Exception) {
            throw AiProviderException.InvalidResponse("Unexpected error parsing AI backend response: ${e.message}", e)
        }
    }

    private suspend fun resolveFirebaseBearerToken(): String? {
        return runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) return null
            val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
            if (!token.isNullOrBlank()) "Bearer $token" else null
        }.getOrNull()
    }
}

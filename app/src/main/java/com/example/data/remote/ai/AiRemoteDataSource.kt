package com.example.data.remote.ai

import android.content.Context
import com.example.core.preferences.AiProviderMode
import com.example.domain.ai.AiModelCatalog
import com.example.domain.ai.AiProviderException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

interface FirebaseIdTokenProvider {
    suspend fun requireBearerToken(forceRefresh: Boolean = false): String
}

@Singleton
class DefaultFirebaseIdTokenProvider @Inject constructor(
    @ApplicationContext private val context: Context
) : FirebaseIdTokenProvider {
    override suspend fun requireBearerToken(forceRefresh: Boolean): String {
        if (FirebaseApp.getApps(context).isEmpty()) {
            throw AiProviderException.AuthenticationError(
                "Firebase is not initialized on this build. Sign in or use a build with Firebase configured before calling an authenticated AI backend."
            )
        }
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw AiProviderException.AuthenticationError(
                "Google Sign-In is required before calling the authenticated AI backend."
            )

        val tokenResult = try {
            user.getIdToken(forceRefresh).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AiProviderException.AuthenticationError(
                "Failed to retrieve Firebase authentication token: ${e.localizedMessage ?: "Please sign in again."}",
                e
            )
        }

        val token = tokenResult?.token
        if (token.isNullOrBlank()) {
            throw AiProviderException.AuthenticationError(
                "Firebase returned an empty ID token. Please sign out and sign in again."
            )
        }
        return "Bearer $token"
    }
}

@Singleton
class AiRemoteDataSource @Inject constructor(
    private val aiApiService: AiApiService,
    private val moshi: Moshi,
    private val tokenProvider: FirebaseIdTokenProvider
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
        targetWordCount: Int?,
        onStreamProgress: (String) -> Unit = {}
    ): BackendAiGenerateResponseDto {
        val cleanUrl = AiModelCatalog.validateHttpsBackendEndpoint(endpointUrl)
        val effectiveModel = AiModelCatalog.validateModel(providerMode, modelId)
        val providerName = when (providerMode) {
            AiProviderMode.BACKEND_OPENAI -> "openai"
            AiProviderMode.BACKEND_GEMINI, AiProviderMode.FIREBASE_GEMINI -> "gemini"
        }

        val requestBody = BackendAiGenerateRequestDto(
            provider = providerName,
            model = effectiveModel,
            task = task,
            language = languageCode,
            systemInstruction = systemInstruction,
            prompt = prompt,
            responseFormat = responseFormat,
            targetWordCount = targetWordCount,
            stream = true
        )

        var bearerAuth = tokenProvider.requireBearerToken(forceRefresh = false)
        var retriedWithFreshToken = false

        while (true) {
            currentCoroutineContext().ensureActive()
            try {
                val response = aiApiService.generateStream(
                    endpointUrl = cleanUrl,
                    bearerAuth = bearerAuth,
                    body = requestBody
                )

                if (response.code() == 401 && !retriedWithFreshToken) {
                    response.errorBody()?.close()
                    retriedWithFreshToken = true
                    bearerAuth = tokenProvider.requireBearerToken(forceRefresh = true)
                    continue
                }

                if (!response.isSuccessful) {
                    val rawErr = response.errorBody()?.use { it.string().take(400) }.orEmpty()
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

                val body = response.body()
                    ?: throw AiProviderException.InvalidResponse("AI backend returned an empty response body.")
                val contentType = response.headers()["Content-Type"]
                    ?: body.contentType()?.toString().orEmpty()

                return if (contentType.contains("text/event-stream", ignoreCase = true)) {
                    parseSseResponse(body, effectiveModel, onStreamProgress)
                } else {
                    parseUnaryJsonResponse(body)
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
    }

    private suspend fun parseUnaryJsonResponse(body: ResponseBody): BackendAiGenerateResponseDto {
        val rawJson = withContext(Dispatchers.IO) {
            body.use { it.string() }
        }
        if (rawJson.isBlank()) {
            throw AiProviderException.InvalidResponse("AI backend returned an empty JSON payload.")
        }
        return moshi.adapter(BackendAiGenerateResponseDto::class.java).fromJson(rawJson)
            ?: throw AiProviderException.InvalidResponse("Unable to decode AI backend JSON response.")
    }

    private suspend fun parseSseResponse(
        body: ResponseBody,
        fallbackModel: String,
        onStreamProgress: (String) -> Unit
    ): BackendAiGenerateResponseDto = withContext(Dispatchers.IO) {
        val sseAdapter = moshi.adapter(BackendAiSseEventDto::class.java)
        val respAdapter = moshi.adapter(BackendAiGenerateResponseDto::class.java)
        val textBuffer = StringBuilder()
        var finalDto: BackendAiGenerateResponseDto? = null
        var modelUsed: String? = null

        body.use { responseBody ->
            BufferedReader(InputStreamReader(responseBody.byteStream(), Charsets.UTF_8)).use { reader ->
                val dataLines = mutableListOf<String>()
                var eventType: String? = null

                fun flushEvent(): Boolean {
                    if (dataLines.isEmpty()) {
                        eventType = null
                        return false
                    }
                    val payload = dataLines.joinToString("\n").trim()
                    dataLines.clear()
                    val currentEvent = eventType
                    eventType = null

                    if (payload == "[DONE]") {
                        return true
                    }

                    val sseEvent = runCatching { sseAdapter.fromJson(payload) }.getOrNull()
                    if (sseEvent != null) {
                        val effectiveType = (sseEvent.type ?: currentEvent).orEmpty().lowercase()
                        if (!sseEvent.modelUsed.isNullOrBlank()) {
                            modelUsed = sseEvent.modelUsed
                        }
                        if (effectiveType == "error" || !sseEvent.error.isNullOrBlank()) {
                            val errMsg = sseEvent.message ?: sseEvent.error ?: "Streaming error"
                            throw AiProviderException.InvalidResponse(errMsg)
                        }
                        val chunkText = sseEvent.delta?.takeIf { it.isNotEmpty() }
                            ?: if (effectiveType == "delta") sseEvent.text?.takeIf { it.isNotEmpty() } else null
                        if (!chunkText.isNullOrEmpty()) {
                            textBuffer.append(chunkText)
                            onStreamProgress(textBuffer.toString())
                        }
                        if (sseEvent.result != null) {
                            finalDto = sseEvent.result
                        } else if (effectiveType == "done" && !sseEvent.text.isNullOrBlank()) {
                            textBuffer.clear()
                            textBuffer.append(sseEvent.text)
                        }
                    } else {
                        val directDto = runCatching { respAdapter.fromJson(payload) }.getOrNull()
                        if (directDto != null && (!directDto.htmlContent.isNullOrBlank() || !directDto.text.isNullOrBlank())) {
                            finalDto = directDto
                        } else {
                            textBuffer.append(payload)
                            onStreamProgress(textBuffer.toString())
                        }
                    }
                    return false
                }

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    when {
                        line.isEmpty() -> if (flushEvent()) break
                        line.startsWith(":") -> Unit // SSE keepalive comment
                        line.startsWith("event:") -> eventType = line.removePrefix("event:").trim()
                        line.startsWith("data:") -> dataLines.add(line.removePrefix("data:").trimStart())
                    }
                }
                if (dataLines.isNotEmpty()) {
                    flushEvent()
                }
            }
        }

        finalDto ?: BackendAiGenerateResponseDto(
            text = textBuffer.toString(),
            modelUsed = modelUsed ?: fallbackModel
        )
    }
}

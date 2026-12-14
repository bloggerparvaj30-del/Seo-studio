package com.example.data.remote.ai

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Streaming
import retrofit2.http.Url

interface AiApiService {
    @POST
    suspend fun generate(
        @Url endpointUrl: String,
        @Header("Authorization") bearerAuth: String?,
        @Body body: BackendAiGenerateRequestDto
    ): Response<BackendAiGenerateResponseDto>

    @Streaming
    @POST
    suspend fun generateStream(
        @Url endpointUrl: String,
        @Header("Authorization") bearerAuth: String,
        @Header("Accept") accept: String = "text/event-stream, application/json",
        @Body body: BackendAiGenerateRequestDto
    ): Response<ResponseBody>
}

package com.example.data.remote.ai

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class BackendAiGenerateRequestDto(
    val provider: String,
    val model: String,
    val task: String,
    val language: String,
    val systemInstruction: String,
    val prompt: String,
    val responseFormat: String = "json",
    val targetWordCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class BackendAiGenerateResponseDto(
    val title: String? = null,
    val seoTitle: String? = null,
    val metaDescription: String? = null,
    val slug: String? = null,
    val secondaryKeywords: List<String>? = null,
    val htmlContent: String? = null,
    val text: String? = null,
    val modelUsed: String? = null
)

@JsonClass(generateAdapter = true)
data class BackendAiErrorDto(
    val error: String? = null,
    val message: String? = null,
    val code: String? = null
)

package com.example.data.remote.blogger

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class BloggerBlogListResponse(
    val items: List<BloggerBlogDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BloggerBlogDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val url: String? = null,
    val status: String? = null,
    val posts: BloggerCountDto? = null
)

@JsonClass(generateAdapter = true)
data class BloggerCountDto(
    val totalItems: Int = 0
)

@JsonClass(generateAdapter = true)
data class BloggerPostListResponse(
    val items: List<BloggerPostDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BloggerPostRequestDto(
    val kind: String = "blogger#post",
    val title: String,
    val content: String,
    val labels: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class BloggerPostDto(
    val id: String,
    val title: String? = null,
    val content: String? = null,
    val url: String? = null,
    val status: String? = null,
    val published: String? = null,
    val updated: String? = null,
    val labels: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleTokenResponseDto(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "expires_in") val expiresIn: Long = 3600,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "token_type") val tokenType: String? = null
)

@JsonClass(generateAdapter = true)
data class GoogleUserInfoDto(
    val email: String? = null,
    val name: String? = null
)

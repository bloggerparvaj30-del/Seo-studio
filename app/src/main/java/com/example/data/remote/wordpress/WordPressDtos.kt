package com.example.data.remote.wordpress

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class WpUserDto(
    val id: Long,
    val name: String = "",
    val slug: String = ""
)

@JsonClass(generateAdapter = true)
data class WpCategoryDto(
    val id: Long,
    val name: String,
    val slug: String = "",
    val count: Int = 0
)

@JsonClass(generateAdapter = true)
data class WpTagDto(
    val id: Long,
    val name: String,
    val slug: String = "",
    val count: Int = 0
)

@JsonClass(generateAdapter = true)
data class WpTagCreateRequestDto(
    val name: String
)

@JsonClass(generateAdapter = true)
data class WpPostCreateRequestDto(
    val title: String,
    val content: String,
    val status: String,
    val slug: String? = null,
    val excerpt: String? = null,
    val categories: List<Long>? = null,
    val tags: List<Long>? = null,
    @Json(name = "featured_media") val featuredMedia: Long? = null
)

@JsonClass(generateAdapter = true)
data class WpRenderedTextDto(
    val rendered: String = ""
)

@JsonClass(generateAdapter = true)
data class WpPostDto(
    val id: Long,
    val link: String? = null,
    val status: String? = null,
    val slug: String? = null,
    val date: String? = null,
    val title: WpRenderedTextDto? = null
)

@JsonClass(generateAdapter = true)
data class WpMediaDto(
    val id: Long,
    @Json(name = "source_url") val sourceUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class WpMediaMetaUpdateDto(
    @Json(name = "alt_text") val altText: String
)

@JsonClass(generateAdapter = true)
data class WpSeoMetaRequestDto(
    @Json(name = "post_id") val postId: Long,
    @Json(name = "seo_title") val seoTitle: String,
    @Json(name = "meta_description") val metaDescription: String,
    @Json(name = "canonical_url") val canonicalUrl: String,
    @Json(name = "focus_keyword") val focusKeyword: String
)

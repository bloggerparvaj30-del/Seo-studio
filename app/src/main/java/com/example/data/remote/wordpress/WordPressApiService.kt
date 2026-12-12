package com.example.data.remote.wordpress

import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

interface WordPressApiService {

    @GET
    suspend fun getCurrentUser(
        @Url url: String,
        @Header("Authorization") basicAuth: String
    ): Response<WpUserDto>

    @GET
    suspend fun getCategories(
        @Url url: String,
        @Header("Authorization") basicAuth: String
    ): Response<List<WpCategoryDto>>

    @GET
    suspend fun getTags(
        @Url url: String,
        @Header("Authorization") basicAuth: String
    ): Response<List<WpTagDto>>

    @POST
    suspend fun createTag(
        @Url url: String,
        @Header("Authorization") basicAuth: String,
        @Body body: WpTagCreateRequestDto
    ): Response<WpTagDto>

    @GET
    suspend fun getPosts(
        @Url url: String,
        @Header("Authorization") basicAuth: String
    ): Response<List<WpPostDto>>

    @POST
    suspend fun createOrUpdatePost(
        @Url url: String,
        @Header("Authorization") basicAuth: String,
        @Body body: WpPostCreateRequestDto
    ): Response<WpPostDto>

    @POST
    suspend fun uploadMedia(
        @Url url: String,
        @Header("Authorization") basicAuth: String,
        @Header("Content-Disposition") contentDisposition: String,
        @Body body: RequestBody
    ): Response<WpMediaDto>

    @POST
    suspend fun updateMediaAlt(
        @Url url: String,
        @Header("Authorization") basicAuth: String,
        @Body body: WpMediaMetaUpdateDto
    ): Response<WpMediaDto>

    @POST
    suspend fun pushOptionalSeoMeta(
        @Url url: String,
        @Header("Authorization") basicAuth: String,
        @Body body: WpSeoMetaRequestDto
    ): Response<Unit>
}

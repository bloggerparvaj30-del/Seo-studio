package com.example.data.remote.blogger

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface BloggerApiService {

    @GET("https://www.googleapis.com/oauth2/v2/userinfo")
    suspend fun getUserInfo(
        @Header("Authorization") bearerAuth: String
    ): Response<GoogleUserInfoDto>

    @GET("https://www.googleapis.com/blogger/v3/users/self/blogs")
    suspend fun getUserBlogs(
        @Header("Authorization") bearerAuth: String
    ): Response<BloggerBlogListResponse>

    @GET("https://www.googleapis.com/blogger/v3/blogs/{blogId}")
    suspend fun getBlog(
        @Header("Authorization") bearerAuth: String,
        @Path("blogId") blogId: String
    ): Response<BloggerBlogDto>

    @GET("https://www.googleapis.com/blogger/v3/blogs/{blogId}/posts")
    suspend fun getPosts(
        @Header("Authorization") bearerAuth: String,
        @Path("blogId") blogId: String,
        @Query("status") status: List<String> = listOf("live", "draft"),
        @Query("maxResults") maxResults: Int = 20
    ): Response<BloggerPostListResponse>

    @POST("https://www.googleapis.com/blogger/v3/blogs/{blogId}/posts")
    suspend fun createPost(
        @Header("Authorization") bearerAuth: String,
        @Path("blogId") blogId: String,
        @Query("isDraft") isDraft: Boolean,
        @Body body: BloggerPostRequestDto
    ): Response<BloggerPostDto>

    @PUT("https://www.googleapis.com/blogger/v3/blogs/{blogId}/posts/{postId}")
    suspend fun updatePost(
        @Header("Authorization") bearerAuth: String,
        @Path("blogId") blogId: String,
        @Path("postId") postId: String,
        @Body body: BloggerPostRequestDto
    ): Response<BloggerPostDto>

    @POST("https://www.googleapis.com/blogger/v3/blogs/{blogId}/posts/{postId}/publish")
    suspend fun publishDraftPost(
        @Header("Authorization") bearerAuth: String,
        @Path("blogId") blogId: String,
        @Path("postId") postId: String
    ): Response<BloggerPostDto>

    @FormUrlEncoded
    @POST("https://oauth2.googleapis.com/token")
    suspend fun exchangeAuthCode(
        @Field("code") code: String,
        @Field("client_id") clientId: String,
        @Field("redirect_uri") redirectUri: String,
        @Field("code_verifier") codeVerifier: String,
        @Field("grant_type") grantType: String = "authorization_code"
    ): Response<GoogleTokenResponseDto>

    @FormUrlEncoded
    @POST("https://oauth2.googleapis.com/token")
    suspend fun refreshAccessToken(
        @Field("refresh_token") refreshToken: String,
        @Field("client_id") clientId: String,
        @Field("grant_type") grantType: String = "refresh_token"
    ): Response<GoogleTokenResponseDto>
}

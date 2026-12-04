package com.example.mymangadexreader.data.secret

import com.google.gson.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface NhentaiApiService {

    @GET("api/v2/galleries")
    suspend fun getGalleries(
        @Query("page") page: Int = 1
    ): Response<NhentaiGalleryListResponse>

    @GET("api/v2/search")
    suspend fun searchGalleries(
        @Query("query") query: String,
        @Query("sort") sort: String = "date",
        @Query("page") page: Int = 1
    ): Response<NhentaiGalleryListResponse>

    @GET("api/v2/galleries/{id}")
    suspend fun getGalleryDetail(
        @Path("id") id: Long,
        @Query("include") include: String? = "comments"
    ): Response<NhentaiGalleryDto>

    @GET("api/v2/galleries/{id}/related")
    suspend fun getRelatedGalleries(
        @Path("id") id: Long
    ): Response<NhentaiRelatedResponse>

    @GET("api/v2/galleries/tagged")
    suspend fun getTaggedGalleries(
        @Query("tag_id") tagId: Long,
        @Query("sort") sort: String = "date",
        @Query("page") page: Int = 1
    ): Response<NhentaiGalleryListResponse>

    @GET("api/v2/galleries/random")
    suspend fun getRandomGallery(): Response<NhentaiGalleryDto>

    @GET("api/v2/tags/{tag_type}")
    suspend fun getTagsByType(
        @Path("tag_type") tagType: String,
        @Query("sort") sort: String = "popular",
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 100
    ): Response<NhentaiTagPaginatedResponse>

    @GET("api/v2/user")
    suspend fun getCurrentUser(
        @HeaderMap overrideHeaders: Map<String, String> = emptyMap()
    ): Response<NhentaiUserDto>

    @GET("api/v2/favorites")
    suspend fun getFavorites(
        @Query("page") page: Int = 1
    ): Response<NhentaiGalleryListResponse>

    @POST("api/v2/galleries/{id}/favorite")
    suspend fun toggleOrAddFavorite(
        @Path("id") id: Long
    ): Response<NhentaiFavoriteResponse>

    @DELETE("api/v2/galleries/{id}/favorite")
    suspend fun removeFavorite(
        @Path("id") id: Long
    ): Response<NhentaiFavoriteResponse>

    @GET("api/v2/blacklist")
    suspend fun getBlacklist(): Response<JsonElement>

    @GET("api/v2/blacklist/ids")
    suspend fun getBlacklistIds(): Response<JsonElement>

    @POST("api/v2/blacklist")
    suspend fun addBlacklistTag(
        @Body body: NhentaiBlacklistRequest
    ): Response<JsonElement>

    @DELETE("api/v2/blacklist/{id}")
    suspend fun removeBlacklistTag(
        @Path("id") tagId: Long
    ): Response<JsonElement>

    @POST("api/v2/galleries/{id}/comments")
    suspend fun postComment(
        @Path("id") galleryId: Long,
        @Body body: NhentaiCommentRequest
    ): Response<NhentaiCommentDto>

    @POST("api/v2/auth/refresh")
    suspend fun refreshToken(
        @Body body: NhentaiRefreshRequest
    ): Response<NhentaiAuthResponse>

    @GET("api/v2/cdn")
    suspend fun getCdnConfig(): Response<NhentaiCdnConfigResponse>

    @GET("api/v2/galleries/popular")
    suspend fun getPopularGalleries(): Response<List<NhentaiGalleryDto>>

    @GET("api/v2/favorites/random")
    suspend fun getRandomFavorite(): Response<JsonElement>

    @POST("api/v2/galleries/{id}/download")
    suspend fun getGalleryDownloadUrl(
        @Path("id") galleryId: Long
    ): Response<NhentaiDownloadResponse>

    @POST("api/v2/tags/search")
    suspend fun searchTags(
        @Body body: NhentaiTagSearchRequest
    ): Response<JsonElement>

    @GET("api/v2/tags/ids")
    suspend fun getTagsByIds(
        @Query("ids") ids: String
    ): Response<JsonElement>

    @GET("api/v2/galleries/{id}/comments")
    suspend fun getGalleryComments(
        @Path("id") galleryId: Long,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 25
    ): Response<JsonElement>

    @DELETE("api/v2/comments/{comment_id}")
    suspend fun deleteComment(
        @Path("comment_id") commentId: Long
    ): Response<NhentaiSuccessResponse>

    @POST("api/v2/comments/{comment_id}/flag")
    suspend fun flagComment(
        @Path("comment_id") commentId: Long,
        @Body body: NhentaiFlagCommentRequest
    ): Response<NhentaiSuccessResponse>

    @GET("api/v2/users/{user_id}/{slug}")
    suspend fun getPublicUserProfile(
        @Path("user_id") userId: Long,
        @Path("slug") slug: String
    ): Response<NhentaiPublicUserProfileDto>

    @GET("api/v2/galleries/{id}/suggestions")
    suspend fun getGallerySuggestions(
        @Path("id") galleryId: Long
    ): Response<JsonElement>

    @POST("api/v2/galleries/{id}/suggestions/{suggestion_id}/vote")
    suspend fun voteSuggestion(
        @Path("id") galleryId: Long,
        @Path("suggestion_id") suggestionId: String,
        @Body body: NhentaiSuggestionVoteRequest
    ): Response<NhentaiSuggestionDto>

    @GET("api/v2/user/keys")
    suspend fun getApiKeys(): Response<JsonElement>

    @POST("api/v2/user/keys")
    suspend fun createApiKey(
        @Body body: NhentaiCreateApiKeyRequest
    ): Response<NhentaiApiKeyDto>

    @DELETE("api/v2/user/keys/{key_id}")
    suspend fun revokeApiKey(
        @Path("key_id") keyId: String
    ): Response<NhentaiSuccessResponse>

    @GET("api/v2/auth/sessions")
    suspend fun getAuthSessions(): Response<JsonElement>

    @DELETE("api/v2/auth/sessions/{session_id}")
    suspend fun revokeSession(
        @Path("session_id") sessionId: String
    ): Response<NhentaiSuccessResponse>

    @POST("api/v2/auth/logout/all")
    suspend fun logoutAllSessions(): Response<NhentaiSuccessResponse>
}

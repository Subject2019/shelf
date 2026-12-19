package com.echoshelf.app.data

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface EchoShelfApi {
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): TokenResponse

    @POST("auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): TokenResponse

    @POST("auth/logout")
    suspend fun logout(@Body body: RefreshRequest)

    @GET("health")
    suspend fun health(): Health

    @GET("stats")
    suspend fun stats(@Query("days") days: Int = 7): ListeningStats

    @GET("books")
    suspend fun books(
        @Query("q") q: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 100,
    ): BookList

    @GET("books/{id}")
    suspend fun book(@Path("id") id: Int): BookDetail

    @GET("books/{id}/chapters")
    suspend fun chapters(
        @Path("id") id: Int,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 500,
    ): ChapterList

    @GET("series")
    suspend fun series(): SeriesList

    @GET("collections")
    suspend fun collections(@Query("book_id") bookId: Int? = null): CollectionList

    @POST("collections")
    suspend fun createCollection(@Body body: CollectionName): CollectionOut

    @GET("collections/{id}")
    suspend fun collection(@Path("id") id: Int): CollectionDetail

    @PATCH("collections/{id}")
    suspend fun updateCollection(@Path("id") id: Int, @Body body: CollectionName): CollectionOut

    @DELETE("collections/{id}")
    suspend fun deleteCollection(@Path("id") id: Int)

    @POST("collections/{id}/books")
    suspend fun addBookToCollection(
        @Path("id") id: Int,
        @Body body: CollectionBookCreate,
    ): CollectionOut

    @DELETE("collections/{id}/books/{bookId}")
    suspend fun removeBookFromCollection(
        @Path("id") id: Int,
        @Path("bookId") bookId: Int,
    )

    @GET("progress/recent")
    suspend fun recentProgress(@Query("limit") limit: Int = 10): RecentProgressList

    @GET("progress/{id}")
    suspend fun progress(@Path("id") id: Int): ProgressOut

    @PUT("progress/{id}")
    suspend fun putProgress(@Path("id") id: Int, @Body body: ProgressPut): ProgressResult

    @GET("progress/{id}/history")
    suspend fun progressHistory(@Path("id") id: Int): ProgressHistoryList

    @GET("books/{id}/bookmarks")
    suspend fun bookmarks(@Path("id") id: Int): List<Bookmark>

    @POST("books/{id}/bookmarks")
    suspend fun createBookmark(@Path("id") id: Int, @Body body: BookmarkCreate): Bookmark

    @PATCH("bookmarks/{id}")
    suspend fun updateBookmark(@Path("id") id: Int, @Body body: BookmarkUpdate): Bookmark

    @DELETE("bookmarks/{id}")
    suspend fun deleteBookmark(@Path("id") id: Int)
}

package com.example.vaku.data.remote

import com.example.vaku.data.remote.dto.image.CheckImagesRequest
import com.example.vaku.data.remote.dto.image.CheckImagesResponse
import com.example.vaku.data.remote.dto.image.ImageEncodeResponse
import com.example.vaku.data.remote.dto.image.PutTagsRequest
import com.example.vaku.data.remote.dto.image.RehashRequest
import com.example.vaku.data.remote.dto.image.RehashResponse
import com.example.vaku.data.remote.dto.image.SearchImagesRequest
import com.example.vaku.data.remote.dto.image.SearchImagesResponse
import com.example.vaku.data.remote.dto.image.SearchQuotaResponse
import com.example.vaku.data.remote.dto.image.TagsResponse
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Multipart
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query
import retrofit2.http.Part

interface VakuApi {

    @Multipart
    @POST("/images/upload")
    suspend fun uploadImages(
        // 'images' key matches the one expected by the server.
        @Part files: List<MultipartBody.Part>
    ): ImageEncodeResponse

    @POST("images/check")
    suspend fun checkImages(@Body request: CheckImagesRequest): CheckImagesResponse

    /** Permanently deletes everything the server saved for this user's photos. The account stays. */
    @DELETE("images/data")
    suspend fun deleteMyData(): Response<Unit>

    @POST("images/search")
    suspend fun searchImages(@Body request: SearchImagesRequest): SearchImagesResponse

    @GET("images/search/quota")
    suspend fun getSearchQuota(): SearchQuotaResponse

    /** Tags of the user's photos. [since] = server_time of the previous pull: only records changed after it. */
    @GET("images/tags")
    suspend fun getTags(@Query("since") since: Long? = null): TagsResponse

    /** Saves tags (batch). Answers with the final state of every item (the newest edit wins on the server). */
    @PUT("images/tags")
    suspend fun putTags(@Body request: PutTagsRequest): TagsResponse

    /** A photo was edited in place: give it its new hash (and optionally a new file name). */
    @POST("images/rehash")
    suspend fun rehash(@Body request: RehashRequest): RehashResponse
}
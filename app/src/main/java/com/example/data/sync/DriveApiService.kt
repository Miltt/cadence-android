package com.example.data.sync

import com.squareup.moshi.JsonClass
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class SyncSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val entries: List<SyncEntryDto> = emptyList(),
    val paymentMethods: List<SyncPaymentMethodDto>? = null
)

@JsonClass(generateAdapter = true)
data class SyncPaymentMethodDto(
    val id: String,
    val type: String,
    val institutionName: String = "",
    val accountLabel: String = "",
    val last4: String = "",
    val updatedAtEpochMs: Long = 0L,
    val isDeleted: Boolean = false
)

@JsonClass(generateAdapter = true)
data class SyncEntryDto(
    val syncId: String,
    val flowType: String,
    val entrySubtype: String,
    val name: String,
    val catalogKey: String? = null,
    val category: String,
    val amountCents: Long,
    val currencyCode: String,
    val billingCycle: String,
    val customCycleDays: Int,
    val nextBillingDateEpochDay: Long,
    val trialEndDateEpochDay: Long? = null,
    val reminderDaysBefore: Int,
    val remindersEnabled: Boolean,
    val status: String,
    val paymentMethodLabel: String,
    val colorHex: Long,
    val websiteUrl: String = "",
    val logoUrl: String = "",
    val notes: String,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean
)

@JsonClass(generateAdapter = true)
data class DriveFileListResponse(
    val files: List<DriveFileMeta> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DriveFileMeta(
    val id: String,
    val name: String? = null,
    val modifiedTime: String? = null
)

@JsonClass(generateAdapter = true)
data class DriveAboutResponse(
    val user: DriveUser? = null
)

@JsonClass(generateAdapter = true)
data class DriveUser(
    val emailAddress: String? = null,
    val displayName: String? = null
)

interface DriveApiService {

    @GET("drive/v3/about?fields=user(emailAddress,displayName)")
    suspend fun getAboutUser(
        @Header("Authorization") bearerToken: String
    ): Response<DriveAboutResponse>

    @GET("drive/v3/files")
    suspend fun listAppDataFiles(
        @Header("Authorization") bearerToken: String,
        @Query("spaces") spaces: String = "appDataFolder",
        @Query("q") query: String = "name = 'cadence_sync_v1.json' and trashed = false",
        @Query("fields") fields: String = "files(id,name,modifiedTime)"
    ): Response<DriveFileListResponse>

    @GET("drive/v3/files/{fileId}?alt=media")
    suspend fun downloadFileMedia(
        @Header("Authorization") bearerToken: String,
        @Path("fileId") fileId: String
    ): Response<ResponseBody>

    @POST("upload/drive/v3/files?uploadType=multipart")
    suspend fun createMultipartFile(
        @Header("Authorization") bearerToken: String,
        @Body body: RequestBody
    ): Response<DriveFileMeta>

    @PATCH("upload/drive/v3/files/{fileId}?uploadType=media")
    suspend fun updateFileMedia(
        @Header("Authorization") bearerToken: String,
        @Path("fileId") fileId: String,
        @Body body: RequestBody
    ): Response<DriveFileMeta>
}

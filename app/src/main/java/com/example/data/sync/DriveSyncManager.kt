package com.example.data.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.CashFlowRepository
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

sealed class DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome()
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthOutcome()
    data class Error(val message: String) : DriveAuthOutcome()
}

sealed class SyncOperationResult {
    data class Success(val message: String, val syncedAtMs: Long, val accountEmail: String?) : SyncOperationResult()
    data class Error(val message: String) : SyncOperationResult()
}

class DriveSyncManager(
    private val context: Context,
    private val cashFlowRepository: CashFlowRepository,
    private val preferencesRepository: UserPreferencesRepository
) {
    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val SNAPSHOT_FILENAME = "cadence_sync_v1.json"
    }

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val snapshotAdapter = moshi.adapter(SyncSnapshot::class.java).indent("  ")

    private val driveApi: DriveApiService by lazy {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(DriveApiService::class.java)
    }

    suspend fun requestDriveAuthorization(): DriveAuthOutcome = withContext(Dispatchers.IO) {
        try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
                .build()

            val result = Identity.getAuthorizationClient(context)
                .authorize(request)
                .await()

            when {
                result.hasResolution() && result.pendingIntent != null -> {
                    DriveAuthOutcome.NeedsConsent(result.pendingIntent!!)
                }
                !result.accessToken.isNullOrBlank() -> {
                    DriveAuthOutcome.Authorized(result.accessToken!!)
                }
                else -> {
                    DriveAuthOutcome.Error("Google Drive authorization returned no access token.")
                }
            }
        } catch (e: Exception) {
            DriveAuthOutcome.Error(
                e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Sign into a Google account on this device or use Export/Import JSON backup."
            )
        }
    }

    fun extractTokenFromConsentResult(data: Intent?): String? {
        return runCatching {
            Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
                .accessToken
        }.getOrNull()
    }

    suspend fun syncWithDrive(
        accessToken: String,
        restoreOnly: Boolean = false
    ): SyncOperationResult = withContext(Dispatchers.IO) {
        try {
            val bearer = "Bearer $accessToken"

            val email = runCatching {
                driveApi.getAboutUser(bearer).body()?.user?.emailAddress
            }.getOrNull()

            val listResp = driveApi.listAppDataFiles(bearer)
            if (!listResp.isSuccessful) {
                return@withContext SyncOperationResult.Error(
                    "Google Drive request failed (${listResp.code()}). Please reconnect and try again."
                )
            }

            val remoteFile = listResp.body()?.files?.firstOrNull()
            var mergedFromRemote = 0

            if (remoteFile != null) {
                val downloadResp = driveApi.downloadFileMedia(bearer, remoteFile.id)
                if (downloadResp.isSuccessful) {
                    val json = downloadResp.body()?.string()
                    if (!json.isNullOrBlank()) {
                        val remoteSnapshot = snapshotAdapter.fromJson(json)
                        if (remoteSnapshot != null) {
                            mergedFromRemote = cashFlowRepository.mergeSnapshot(remoteSnapshot)
                        }
                    }
                }
            } else if (restoreOnly) {
                val now = System.currentTimeMillis()
                preferencesRepository.updateDriveSyncState(email, now)
                return@withContext SyncOperationResult.Success(
                    message = "Connected to Google Drive. No previous Cadence backup was found yet.",
                    syncedAtMs = now,
                    accountEmail = email
                )
            }

            if (!restoreOnly) {
                val updatedSnapshot = cashFlowRepository.buildSyncSnapshot()
                val jsonPayload = snapshotAdapter.toJson(updatedSnapshot)
                val jsonMediaType = "application/json; charset=utf-8".toMediaType()
                val mediaBody = jsonPayload.toRequestBody(jsonMediaType)

                val uploadResp = if (remoteFile == null) {
                    val metadataJson = """{"name":"$SNAPSHOT_FILENAME","parents":["appDataFolder"]}"""
                    val metadataPart = MultipartBody.Part.createFormData(
                        "metadata",
                        null,
                        metadataJson.toRequestBody(jsonMediaType)
                    )
                    val mediaPart = MultipartBody.Part.createFormData(
                        "file",
                        SNAPSHOT_FILENAME,
                        mediaBody
                    )
                    driveApi.createMultipartFile(bearer, metadataPart, mediaPart)
                } else {
                    driveApi.updateFileMedia(bearer, remoteFile.id, mediaBody)
                }

                if (!uploadResp.isSuccessful) {
                    return@withContext SyncOperationResult.Error(
                        "Unable to upload backup to Drive (${uploadResp.code()})."
                    )
                }
            }

            val now = System.currentTimeMillis()
            preferencesRepository.updateDriveSyncState(email ?: "Google Drive connected", now)

            val summary = when {
                restoreOnly -> "Restored $mergedFromRemote updated records from Google Drive."
                mergedFromRemote > 0 -> "Synced with Drive ($mergedFromRemote records updated)."
                else -> "Backed up to Google Drive successfully."
            }
            SyncOperationResult.Success(summary, now, email)
        } catch (e: Exception) {
            SyncOperationResult.Error(
                e.localizedMessage ?: "Network error while syncing with Google Drive."
            )
        }
    }

    suspend fun disconnectDrive() {
        preferencesRepository.updateDriveSyncState(email = null, lastSyncEpochMs = null)
    }

    suspend fun exportBackupToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = cashFlowRepository.buildSyncSnapshot()
            val json = snapshotAdapter.toJson(snapshot)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Could not open destination file.")
            snapshot.entries.count { !it.isDeleted }
        }
    }

    suspend fun importBackupFromUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val json = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Could not read selected backup file.")
            val snapshot = snapshotAdapter.fromJson(json)
                ?: error("Backup file format is not valid Cadence JSON.")
            cashFlowRepository.mergeSnapshot(snapshot)
        }
    }
}

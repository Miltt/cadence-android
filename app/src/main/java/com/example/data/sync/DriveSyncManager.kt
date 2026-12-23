package com.example.data.sync

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.PaymentMethodType
import com.example.data.model.SavedPaymentMethod
import com.example.data.repository.CashFlowRepository
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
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
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.security.MessageDigest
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

    fun extractAuthorizationFromConsentResult(
        resultCode: Int,
        data: Intent?
    ): DriveAuthOutcome {
        if (data == null) {
            val sha1 = getAppSigningSha1()
            return if (resultCode == Activity.RESULT_CANCELED) {
                DriveAuthOutcome.Error(
                    buildString {
                        append("Google Drive sign-in was canceled or blocked before granting access.")
                        if (sha1 != null) {
                            append("\nIf you tapped an account and it closed right away, verify this app's SHA-1 is registered in Google Cloud OAuth credentials:\n")
                            append(sha1)
                        }
                    }
                )
            } else {
                DriveAuthOutcome.Error("Google Drive authorization returned no result (code $resultCode).")
            }
        }

        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                DriveAuthOutcome.Authorized(token)
            } else {
                DriveAuthOutcome.Error("Google Drive authorization returned no access token (result $resultCode).")
            }
        } catch (e: ApiException) {
            val sha1 = getAppSigningSha1()
            val rawMsg = e.localizedMessage.orEmpty()
            val isUnregistered = e.statusCode == CommonStatusCodes.DEVELOPER_ERROR ||
                e.statusCode == 28444 ||
                rawMsg.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true)
            val message = when {
                isUnregistered -> {
                    buildString {
                        append("This build's signing key is not registered in Google Cloud Console (code ${e.statusCode}). ")
                        append("Add an Android OAuth 2.0 Client ID for package:\n${context.packageName}")
                        if (sha1 != null) append("\nSHA-1:\n$sha1")
                        append("\nAlso confirm Google Drive API is enabled.")
                    }
                }
                e.statusCode == CommonStatusCodes.CANCELED -> {
                    buildString {
                        append("Google Drive access was canceled (code ${e.statusCode}).")
                        if (sha1 != null) append("\nIf you didn't cancel, verify SHA-1:\n$sha1")
                    }
                }
                e.statusCode == CommonStatusCodes.NETWORK_ERROR -> {
                    "Network error during Google Drive sign-in. Check your connection and try again."
                }
                else -> {
                    val raw = rawMsg.takeIf { it.isNotBlank() } ?: "status ${e.statusCode}"
                    "Google Drive authorization failed ($raw)."
                }
            }
            DriveAuthOutcome.Error(message)
        } catch (e: Exception) {
            DriveAuthOutcome.Error(
                e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Google Drive access was not granted."
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun getAppSigningSha1(): String? {
        return runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
            }
            val signature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo ?: return@runCatching null
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners.firstOrNull()
                } else {
                    signingInfo.signingCertificateHistory.firstOrNull()
                }
            } else {
                pkgInfo.signatures?.firstOrNull()
            } ?: return@runCatching null

            val digest = MessageDigest.getInstance("SHA-1").digest(signature.toByteArray())
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrNull()
    }

    private fun extractDriveErrorDetail(errorBody: String?): String? {
        if (errorBody.isNullOrBlank()) return null
        return runCatching {
            JSONObject(errorBody).optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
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
                val reason = extractDriveErrorDetail(listResp.errorBody()?.string())
                val suffix = reason?.let { ": $it" } ?: ". Please reconnect and try again."
                return@withContext SyncOperationResult.Error(
                    "Google Drive request failed (${listResp.code()})$suffix"
                )
            }

            val remoteFile = listResp.body()?.files?.firstOrNull()
            var mergedFromRemote = 0
            var remoteActiveCount = 0

            if (remoteFile != null) {
                val downloadResp = driveApi.downloadFileMedia(bearer, remoteFile.id)
                if (!downloadResp.isSuccessful) {
                    val reason = extractDriveErrorDetail(downloadResp.errorBody()?.string())
                    val suffix = reason?.let { ": $it" } ?: "."
                    return@withContext SyncOperationResult.Error(
                        "Unable to download backup from Drive (${downloadResp.code()})$suffix"
                    )
                }
                val json = downloadResp.body()?.string()
                if (!json.isNullOrBlank()) {
                    val remoteSnapshot = snapshotAdapter.fromJson(json)
                    if (remoteSnapshot != null) {
                        remoteActiveCount = remoteSnapshot.entries.count { !it.isDeleted }
                        mergedFromRemote = cashFlowRepository.mergeSnapshot(
                            remoteSnapshot,
                            overwriteLocalDeletions = restoreOnly
                        )
                        val remoteMethods = remoteSnapshot.paymentMethods?.map { it.toModel() }
                        if (!remoteMethods.isNullOrEmpty()) {
                            mergedFromRemote += preferencesRepository.mergePaymentMethods(
                                remoteMethods = remoteMethods,
                                overwriteLocalDeletions = restoreOnly
                            )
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

            var uploadedActiveCount = 0
            if (!restoreOnly) {
                val savedMethods = preferencesRepository.getAllPaymentMethods()
                val updatedSnapshot = cashFlowRepository.buildSyncSnapshot().copy(
                    paymentMethods = savedMethods.map { it.toSyncDto() }.ifEmpty { null }
                )
                uploadedActiveCount = updatedSnapshot.entries.count { !it.isDeleted }
                val jsonPayload = snapshotAdapter.toJson(updatedSnapshot)
                val jsonMediaType = "application/json; charset=utf-8".toMediaType()
                val mediaBody = jsonPayload.toRequestBody(jsonMediaType)

                val uploadResp = if (remoteFile == null) {
                    val metadataJson = """{"name":"$SNAPSHOT_FILENAME","parents":["appDataFolder"]}"""
                    val relatedBody = MultipartBody.Builder()
                        .setType("multipart/related".toMediaType())
                        .addPart(metadataJson.toRequestBody(jsonMediaType))
                        .addPart(mediaBody)
                        .build()
                    driveApi.createMultipartFile(bearer, relatedBody)
                } else {
                    driveApi.updateFileMedia(bearer, remoteFile.id, mediaBody)
                }

                if (!uploadResp.isSuccessful) {
                    val reason = extractDriveErrorDetail(uploadResp.errorBody()?.string())
                    val suffix = reason?.let { ": $it" } ?: "."
                    return@withContext SyncOperationResult.Error(
                        "Unable to upload backup to Drive (${uploadResp.code()})$suffix"
                    )
                }
            }

            val now = System.currentTimeMillis()
            preferencesRepository.updateDriveSyncState(email ?: "Google Drive connected", now)

            val summary = when {
                restoreOnly && mergedFromRemote > 0 ->
                    "Restored $mergedFromRemote record(s) from Drive backup ($remoteActiveCount active in cloud)."
                restoreOnly ->
                    "Already up to date ($remoteActiveCount active subscription(s) found in Drive backup)."
                mergedFromRemote > 0 ->
                    "Synced with Drive ($mergedFromRemote updated, $uploadedActiveCount active backed up)."
                else ->
                    "Backed up $uploadedActiveCount active subscription(s) to Drive (hidden app data)."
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
            val savedMethods = preferencesRepository.getAllPaymentMethods()
            val snapshot = cashFlowRepository.buildSyncSnapshot().copy(
                paymentMethods = savedMethods.map { it.toSyncDto() }.ifEmpty { null }
            )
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
            val entryCount = cashFlowRepository.mergeSnapshot(snapshot, overwriteLocalDeletions = true)
            val remoteMethods = snapshot.paymentMethods?.map { it.toModel() }
            val methodCount = if (!remoteMethods.isNullOrEmpty()) {
                preferencesRepository.mergePaymentMethods(
                    remoteMethods = remoteMethods,
                    overwriteLocalDeletions = true
                )
            } else {
                0
            }
            entryCount + methodCount
        }
    }

    private fun SavedPaymentMethod.toSyncDto(): SyncPaymentMethodDto = SyncPaymentMethodDto(
        id = id,
        type = type.name,
        institutionName = institutionName,
        accountLabel = accountLabel,
        last4 = last4,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted
    )

    private fun SyncPaymentMethodDto.toModel(): SavedPaymentMethod = SavedPaymentMethod(
        id = id,
        type = PaymentMethodType.fromStoredName(type),
        institutionName = institutionName,
        accountLabel = accountLabel,
        last4 = SavedPaymentMethod.normalizedLast4(last4),
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted
    )
}

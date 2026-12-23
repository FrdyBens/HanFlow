package com.example.data.backup

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class DriveBackupMetadata(
    val fileId: String,
    val name: String,
    val modifiedTimeMs: Long,
    val sizeBytes: Long
)

sealed class DriveAuthResult {
    data class Authorized(val accessToken: String) : DriveAuthResult()
    data class ResolutionRequired(val pendingIntent: PendingIntent) : DriveAuthResult()
    data class Error(val message: String) : DriveAuthResult()
}

/**
 * Least-privilege Google Drive AppData backup client.
 * Requests ONLY `https://www.googleapis.com/auth/drive.appdata` (never broad Drive access).
 * No OAuth client secrets are stored in code; user supplies their Web Client ID in Settings.
 */
class GoogleDriveBackupClient(
    private val context: Context
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /** Signs in via Jetpack Credential Manager and returns the user's Google account email. */
    suspend fun signInWithGoogle(activity: Activity, webClientId: String): Result<String> {
        val cleanClientId = webClientId.trim()
        if (cleanClientId.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Enter your Google OAuth Web Client ID first (tap the setup info icon for SHA-1 steps).")
            )
        }
        return try {
            val credentialManager = CredentialManager.create(activity)
            val option = GetSignInWithGoogleOption.Builder(cleanClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val response = credentialManager.getCredential(activity, request)
            val cred = response.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                Result.success(googleCred.id)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type returned."))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Google Sign-In was cancelled or failed."))
        }
    }

    /** Requests an OAuth2 access token strictly scoped to `drive.appdata`. */
    suspend fun authorizeDriveAppData(activity: Activity): DriveAuthResult =
        suspendCancellableCoroutine { cont ->
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
                .build()
            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (result.hasResolution()) {
                        val pi = result.pendingIntent
                        if (pi != null) {
                            cont.resume(DriveAuthResult.ResolutionRequired(pi))
                        } else {
                            cont.resume(DriveAuthResult.Error("Drive consent intent was unavailable."))
                        }
                    } else {
                        val token = result.accessToken
                        if (!token.isNullOrBlank()) {
                            cont.resume(DriveAuthResult.Authorized(token))
                        } else {
                            cont.resume(DriveAuthResult.Error("Empty Drive access token returned."))
                        }
                    }
                }
                .addOnFailureListener { err ->
                    cont.resume(DriveAuthResult.Error(err.message ?: "Drive authorization failed."))
                }
        }

    fun extractTokenFromActivityResult(data: Intent?): Result<String> {
        if (data == null) return Result.failure(IllegalStateException("Authorization cancelled."))
        return try {
            val authResult = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
            if (!token.isNullOrBlank()) Result.success(token)
            else Result.failure(IllegalStateException("No access token granted for drive.appdata."))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Failed to read authorization result."))
        }
    }

    suspend fun signOut() {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }

    suspend fun findLatestBackup(accessToken: String): Result<DriveBackupMetadata?> =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://www.googleapis.com/drive/v3/files" +
                    "?spaces=appDataFolder" +
                    "&q=name%3D%27${BackupManager.BACKUP_FILE_NAME}%27%20and%20trashed%3Dfalse" +
                    "&fields=files(id,name,modifiedTime,size)" +
                    "&orderBy=modifiedTime%20desc" +
                    "&pageSize=1"
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Drive HTTP ${res.code}: ${extractDriveError(body)}")
                        )
                    }
                    val files = JSONObject(body).optJSONArray("files")
                    if (files == null || files.length() == 0) {
                        return@withContext Result.success(null)
                    }
                    val f = files.getJSONObject(0)
                    val modifiedMs = runCatching {
                        Instant.parse(f.optString("modifiedTime")).toEpochMilli()
                    }.getOrDefault(0L)
                    Result.success(
                        DriveBackupMetadata(
                            fileId = f.getString("id"),
                            name = f.optString("name", BackupManager.BACKUP_FILE_NAME),
                            modifiedTimeMs = modifiedMs,
                            sizeBytes = f.optString("size", "0").toLongOrNull() ?: 0L
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Drive lookup failed: ${e.message ?: "Network error"}"))
            }
        }

    suspend fun uploadBackup(accessToken: String, jsonContent: String): Result<DriveBackupMetadata> =
        withContext(Dispatchers.IO) {
            try {
                val existing = findLatestBackup(accessToken).getOrNull()
                val jsonBytes = jsonContent.toByteArray(Charsets.UTF_8)
                val req = if (existing != null) {
                    Request.Builder()
                        .url("https://www.googleapis.com/upload/drive/v3/files/${existing.fileId}?uploadType=media&fields=id,name,modifiedTime,size")
                        .header("Authorization", "Bearer $accessToken")
                        .patch(jsonBytes.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                } else {
                    val metadata = JSONObject().apply {
                        put("name", BackupManager.BACKUP_FILE_NAME)
                        put("parents", org.json.JSONArray().put("appDataFolder"))
                    }.toString()
                    val body = MultipartBody.Builder()
                        .setType("multipart/related".toMediaType())
                        .addPart(metadata.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .addPart(jsonBytes.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                    Request.Builder()
                        .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,size")
                        .header("Authorization", "Bearer $accessToken")
                        .post(body)
                        .build()
                }
                httpClient.newCall(req).execute().use { res ->
                    val respBody = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Drive upload HTTP ${res.code}: ${extractDriveError(respBody)}")
                        )
                    }
                    val obj = JSONObject(respBody)
                    val modifiedMs = runCatching {
                        Instant.parse(obj.optString("modifiedTime")).toEpochMilli()
                    }.getOrDefault(System.currentTimeMillis())
                    Result.success(
                        DriveBackupMetadata(
                            fileId = obj.getString("id"),
                            name = obj.optString("name", BackupManager.BACKUP_FILE_NAME),
                            modifiedTimeMs = modifiedMs,
                            sizeBytes = obj.optString("size", jsonBytes.size.toString()).toLongOrNull()
                                ?: jsonBytes.size.toLong()
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Drive upload failed: ${e.message ?: "Network error"}"))
            }
        }

    suspend fun downloadBackup(accessToken: String, fileId: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Drive download HTTP ${res.code}: ${extractDriveError(body)}")
                        )
                    }
                    Result.success(body)
                }
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Drive download failed: ${e.message ?: "Network error"}"))
            }
        }

    private fun extractDriveError(raw: String): String {
        runCatching {
            val msg = JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
            if (msg.isNotBlank()) return msg
        }
        return raw.take(180).ifBlank { "Unknown Drive error" }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}

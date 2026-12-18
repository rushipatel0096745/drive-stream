package com.haircutstream.app.data.drive

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.haircutstream.app.data.auth.GoogleAuthManager
import com.haircutstream.app.data.model.AccountConfig
import com.haircutstream.app.data.model.DriveFolder
import com.haircutstream.app.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class GoogleDriveService(
    private val httpClient: OkHttpClient,
    private val authManager: GoogleAuthManager,
    private val gson: Gson = Gson()
) {
    private data class DriveFilesResponse(
        val files: List<DriveFileDto>? = null,
        val nextPageToken: String? = null
    )

    private data class DriveFileDto(
        val id: String,
        val name: String,
        val mimeType: String? = null,
        val size: String? = null,
        val modifiedTime: String? = null,
        val thumbnailLink: String? = null,
        @SerializedName("videoMediaMetadata")
        val videoMediaMetadata: VideoMediaMetadataDto? = null
    )

    private data class VideoMediaMetadataDto(
        val durationMillis: String? = null,
        val width: Int? = null,
        val height: Int? = null
    )

    suspend fun listFolders(accountEmail: String): Result<List<DriveFolder>> =
        withContext(Dispatchers.IO) {
            val query = "mimeType = 'application/vnd.google-apps.folder' and trashed = false"
            val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("fields", "files(id,name)")
                .addQueryParameter("orderBy", "name")
                .addQueryParameter("pageSize", "100")
                .build()

            executeAuthenticatedGet(accountEmail, url.toString()).map { body ->
                val parsed = gson.fromJson(body, DriveFilesResponse::class.java)
                parsed.files.orEmpty().map { DriveFolder(id = it.id, name = it.name) }
            }
        }

    suspend fun listVideos(config: AccountConfig): Result<List<VideoItem>> =
        withContext(Dispatchers.IO) {
            if (!config.isConfigured) {
                return@withContext Result.success(emptyList())
            }

            val allVideos = mutableListOf<VideoItem>()
            var pageToken: String? = null
            val query = "'${config.folderId}' in parents and mimeType contains 'video/' and trashed = false"

            do {
                val urlBuilder = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                    .addQueryParameter("q", query)
                    .addQueryParameter(
                        "fields",
                        "nextPageToken,files(id,name,mimeType,size,modifiedTime,thumbnailLink,videoMediaMetadata(durationMillis,width,height))"
                    )
                    .addQueryParameter("orderBy", "modifiedTime desc")
                    .addQueryParameter("pageSize", "100")

                if (pageToken != null) {
                    urlBuilder.addQueryParameter("pageToken", pageToken)
                }

                val result = executeAuthenticatedGet(config.accountEmail, urlBuilder.build().toString())
                if (result.isFailure) {
                    return@withContext Result.failure(result.exceptionOrNull()!!)
                }

                val parsed = gson.fromJson(result.getOrThrow(), DriveFilesResponse::class.java)
                parsed.files.orEmpty().forEach { dto ->
                    allVideos.add(
                        VideoItem(
                            id = dto.id,
                            title = cleanVideoTitle(dto.name),
                            rawFileName = dto.name,
                            channelSlot = config.slot,
                            accountEmail = config.accountEmail,
                            driveThumbnailUrl = upscaleDriveThumbnail(dto.thumbnailLink),
                            durationMillis = dto.videoMediaMetadata?.durationMillis?.toLongOrNull() ?: 0L,
                            sizeBytes = dto.size?.toLongOrNull() ?: 0L,
                            modifiedTime = dto.modifiedTime,
                            mimeType = dto.mimeType ?: "video/mp4"
                        )
                    )
                }
                pageToken = parsed.nextPageToken
            } while (pageToken != null)

            Result.success(allVideos)
        }

    private suspend fun executeAuthenticatedGet(accountEmail: String, url: String): Result<String> {
        val tokenResult = authManager.getAccessToken(accountEmail)
        if (tokenResult.isFailure) {
            return Result.failure(tokenResult.exceptionOrNull()!!)
        }
        var token = tokenResult.getOrThrow()

        repeat(2) { attempt ->
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.code == 401 && attempt == 0) {
                    val refreshed = authManager.refreshAccessToken(accountEmail, token)
                    if (refreshed.isFailure) {
                        return Result.failure(refreshed.exceptionOrNull()!!)
                    }
                    token = refreshed.getOrThrow()
                    return@use
                }
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    return Result.failure(
                        IOException("Drive API error ${response.code}: ${errBody.take(200)}")
                    )
                }
                return Result.success(response.body?.string().orEmpty())
            }
        }
        return Result.failure(IOException("Failed after token refresh"))
    }

    companion object {
        private val VIDEO_EXT_REGEX = Regex("""\.(mp4|mkv|webm|mov|avi|m4v|3gp|flv)$""", RegexOption.IGNORE_CASE)

        fun cleanVideoTitle(fileName: String): String {
            return fileName.replace(VIDEO_EXT_REGEX, "").trim()
        }

        private fun upscaleDriveThumbnail(url: String?): String? {
            if (url.isNullOrBlank()) return null
            return url.replace(Regex("=s\\d+$"), "=s640")
        }
    }
}

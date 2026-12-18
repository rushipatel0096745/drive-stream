package com.haircutstream.app.data.repository

import com.haircutstream.app.data.drive.GoogleDriveService
import com.haircutstream.app.data.model.AccountConfig
import com.haircutstream.app.data.model.ChannelSlot
import com.haircutstream.app.data.model.DriveFolder
import com.haircutstream.app.data.model.VideoItem
import com.haircutstream.app.data.prefs.AppPreferences
import com.haircutstream.app.data.youtube.YouTubeThumbnailService
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class LibraryLoadResult(
    val videos: List<VideoItem>,
    val errors: List<String>
)

class VideoRepository(
    private val prefs: AppPreferences,
    private val driveService: GoogleDriveService,
    private val youtubeService: YouTubeThumbnailService
) {
    fun getAccountConfig(slot: ChannelSlot): AccountConfig = prefs.getAccountConfig(slot)

    fun saveAccountConfig(config: AccountConfig) = prefs.saveAccountConfig(config)

    fun getYoutubeApiKey(): String = prefs.getYoutubeApiKey()

    fun saveYoutubeApiKey(apiKey: String) = prefs.saveYoutubeApiKey(apiKey)

    fun clearThumbnailCache() = prefs.clearThumbnailCache()

    suspend fun listFolders(accountEmail: String): Result<List<DriveFolder>> {
        return driveService.listFolders(accountEmail)
    }

    suspend fun loadAllVideos(): LibraryLoadResult = coroutineScope {
        val configs = ChannelSlot.entries.map { prefs.getAccountConfig(it) }
        val configured = configs.filter { it.isConfigured }

        if (configured.isEmpty()) {
            return@coroutineScope LibraryLoadResult(emptyList(), emptyList())
        }

        val errors = mutableListOf<String>()
        val rawVideos = configured.map { config ->
            async {
                val res = driveService.listVideos(config)
                if (res.isFailure) {
                    errors.add("${config.slot.displayName}: ${res.exceptionOrNull()?.message ?: "Unknown error"}")
                    emptyList()
                } else {
                    res.getOrThrow()
                }
            }
        }.awaitAll().flatten()

        // Resolve YouTube thumbnails concurrently with a bounded semaphore
        val semaphore = Semaphore(4)
        val enrichedVideos = rawVideos.map { video ->
            async {
                semaphore.withPermit {
                    val channelId = configured.firstOrNull { it.slot == video.channelSlot }?.youtubeChannelId.orEmpty()
                    val match = youtubeService.resolveThumbnail(video, channelId)
                    if (match != null) {
                        video.copy(
                            youtubeThumbnailUrl = match.thumbnailUrl,
                            youtubeVideoId = match.youtubeVideoId
                        )
                    } else {
                        video
                    }
                }
            }
        }.awaitAll()

        LibraryLoadResult(
            videos = enrichedVideos,
            errors = errors
        )
    }
}

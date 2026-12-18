package com.haircutstream.app.data.youtube

import com.google.gson.Gson
import com.haircutstream.app.data.model.VideoItem
import com.haircutstream.app.data.prefs.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class YouTubeThumbnailService(
    private val httpClient: OkHttpClient,
    private val prefs: AppPreferences,
    private val gson: Gson = Gson()
) {
    private data class SearchResponse(
        val items: List<SearchItem>? = null
    )

    private data class SearchItem(
        val id: VideoId? = null,
        val snippet: Snippet? = null
    )

    private data class VideoId(
        val videoId: String? = null
    )

    private data class Snippet(
        val title: String? = null,
        val channelTitle: String? = null,
        val thumbnails: Thumbnails? = null
    )

    private data class Thumbnails(
        val maxres: ThumbnailInfo? = null,
        val standard: ThumbnailInfo? = null,
        val high: ThumbnailInfo? = null,
        val medium: ThumbnailInfo? = null,
        val default: ThumbnailInfo? = null
    )

    private data class ThumbnailInfo(
        val url: String? = null
    )

    data class ThumbnailMatch(
        val thumbnailUrl: String,
        val youtubeVideoId: String?
    )

    suspend fun resolveThumbnail(
        video: VideoItem,
        youtubeChannelId: String
    ): ThumbnailMatch? = withContext(Dispatchers.IO) {
        val cacheKey = "${video.channelSlot.key}_${video.id}"
        prefs.getCachedThumbnail(cacheKey)?.let { (url, vid) ->
            return@withContext ThumbnailMatch(url, vid)
        }

        val apiKey = prefs.getYoutubeApiKey()
        if (apiKey.isBlank()) {
            return@withContext null
        }

        val queryText = if (youtubeChannelId.isNotBlank()) {
            video.title
        } else {
            "${video.title} ${video.channelSlot.defaultSearchQuery}"
        }

        val urlBuilder = "https://www.googleapis.com/youtube/v3/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("type", "video")
            .addQueryParameter("maxResults", "5")
            .addQueryParameter("q", queryText)
            .addQueryParameter("key", apiKey)

        if (youtubeChannelId.isNotBlank()) {
            urlBuilder.addQueryParameter("channelId", youtubeChannelId)
        }

        val request = Request.Builder().url(urlBuilder.build()).build()
        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val parsed = gson.fromJson(body, SearchResponse::class.java)
                val items = parsed.items.orEmpty()
                if (items.isEmpty()) return@withContext null

                val bestItem = pickBestMatch(items, video) ?: items.first()
                val vid = bestItem.id?.videoId
                val thumbUrl = bestItem.snippet?.thumbnails?.let { t ->
                    t.maxres?.url ?: t.standard?.url ?: t.high?.url ?: t.medium?.url ?: t.default?.url
                } ?: vid?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

                if (!thumbUrl.isNullOrBlank()) {
                    prefs.putCachedThumbnail(cacheKey, thumbUrl, vid)
                    ThumbnailMatch(thumbUrl, vid)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun pickBestMatch(items: List<SearchItem>, video: VideoItem): SearchItem? {
        val targetTitle = normalize(video.title)
        val targetChannel = normalize(video.channelSlot.displayName)

        return items.maxByOrNull { item ->
            var score = 0
            val itemTitle = normalize(item.snippet?.title.orEmpty())
            val itemChannel = normalize(item.snippet?.channelTitle.orEmpty())

            if (itemTitle == targetTitle) score += 100
            else if (itemTitle.contains(targetTitle) || targetTitle.contains(itemTitle)) score += 50

            if (itemChannel.contains(targetChannel)) score += 40
            score
        }
    }

    private fun normalize(text: String): String {
        return text.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
    }
}

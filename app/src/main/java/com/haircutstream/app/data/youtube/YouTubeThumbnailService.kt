package com.haircutstream.app.data.youtube

import com.google.gson.Gson
import com.haircutstream.app.data.model.VideoItem
import com.haircutstream.app.data.prefs.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

class YouTubeThumbnailService(
    private val httpClient: OkHttpClient,
    private val prefs: AppPreferences,
    private val gson: Gson = Gson()
) {
    private val channelIdCache = ConcurrentHashMap<String, String>()
    private data class SearchResponse(
        val items: List<SearchItem>? = null
    )

    private data class SearchItem(
        val id: VideoId? = null,
        val snippet: Snippet? = null
    )

    private data class VideoId(
        val videoId: String? = null,
        val channelId: String? = null
    )

    private data class ChannelListResponse(
        val items: List<ChannelItem>? = null
    )

    private data class ChannelItem(
        val id: String? = null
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
        youtubeChannelInput: String
    ): ThumbnailMatch? = withContext(Dispatchers.IO) {
        val cacheKey = "v2_${video.channelSlot.key}_${video.id}"
        prefs.getCachedThumbnail(cacheKey)?.let { (url, vid) ->
            return@withContext ThumbnailMatch(url, vid)
        }

        val apiKey = prefs.getYoutubeApiKey()
        if (apiKey.isBlank()) {
            return@withContext null
        }

        val cleanedTitle = cleanSearchTitle(video.title)
        val resolvedChannelId = resolveChannelId(youtubeChannelInput, apiKey)

        val queryText = if (!resolvedChannelId.isNullOrBlank()) {
            cleanedTitle
        } else {
            "$cleanedTitle ${video.channelSlot.defaultSearchQuery}"
        }

        val urlBuilder = "https://www.googleapis.com/youtube/v3/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("type", "video")
            .addQueryParameter("maxResults", "10")
            .addQueryParameter("q", queryText)
            .addQueryParameter("key", apiKey)

        if (!resolvedChannelId.isNullOrBlank()) {
            urlBuilder.addQueryParameter("channelId", resolvedChannelId)
        }

        val request = Request.Builder().url(urlBuilder.build()).build()
        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val parsed = gson.fromJson(body, SearchResponse::class.java)
                val items = parsed.items.orEmpty()
                if (items.isEmpty()) return@withContext null

                val bestItem = pickBestMatch(items, cleanedTitle, video.channelSlot.displayName, !resolvedChannelId.isNullOrBlank())
                    ?: return@withContext null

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

    private fun resolveChannelId(input: String, apiKey: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        // Direct UC... channel ID or URL containing /channel/UC...
        Regex("""(UC[a-zA-Z0-9_-]{20,})""").find(trimmed)?.groupValues?.getOrNull(1)?.let {
            return it
        }

        // @handle or URL containing /@handle
        val handle = Regex("""@([a-zA-Z0-9._-]+)""").find(trimmed)?.groupValues?.getOrNull(1)
            ?: return null

        channelIdCache[handle]?.let { return it }

        val url = "https://www.googleapis.com/youtube/v3/channels".toHttpUrl().newBuilder()
            .addQueryParameter("part", "id")
            .addQueryParameter("forHandle", handle)
            .addQueryParameter("key", apiKey)
            .build()

        return runCatching {
            httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val resolved = gson.fromJson(body, ChannelListResponse::class.java)
                    .items?.firstOrNull()?.id
                if (!resolved.isNullOrBlank()) {
                    channelIdCache[handle] = resolved
                }
                resolved
            }
        }.getOrNull()
    }

    private fun pickBestMatch(
        items: List<SearchItem>,
        cleanedTitle: String,
        channelDisplayName: String,
        isScopedToChannel: Boolean
    ): SearchItem? {
        val targetTitle = normalize(cleanedTitle)
        val targetWords = targetTitle.split(" ").filter { it.length > 1 }.toSet()
        val targetChannel = normalize(channelDisplayName)

        var bestItem: SearchItem? = null
        var bestScore = 0

        for (item in items) {
            val itemTitle = normalize(item.snippet?.title.orEmpty())
            val itemChannel = normalize(item.snippet?.channelTitle.orEmpty())
            val itemWords = itemTitle.split(" ").filter { it.length > 1 }.toSet()

            var score = 0
            if (itemTitle == targetTitle) {
                score += 120
            } else if (targetTitle.isNotEmpty() && (itemTitle.contains(targetTitle) || targetTitle.contains(itemTitle))) {
                score += 80
            } else if (targetWords.isNotEmpty()) {
                val overlap = targetWords.intersect(itemWords).size
                val ratio = overlap.toFloat() / targetWords.size.toFloat()
                score += (ratio * 70).toInt()
            }

            if (itemChannel == targetChannel) {
                score += 50
            } else if (itemChannel.contains(targetChannel)) {
                score += 30
            }

            if (score > bestScore) {
                bestScore = score
                bestItem = item
            }
        }

        // Only accept a match if it actually shares meaningful title/channel similarity;
        // otherwise return null so the card falls back to the real Drive video thumbnail.
        val minThreshold = if (isScopedToChannel) 35 else 65
        return if (bestScore >= minThreshold) bestItem else null
    }

    private fun cleanSearchTitle(rawTitle: String): String {
        return rawTitle
            .replace(Regex("""\[[^\]]*]|\([^)]*(720p|1080p|4k|hd|mp4)[^)]*\)""", RegexOption.IGNORE_CASE), " ")
            .replace('_', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun normalize(text: String): String {
        return text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

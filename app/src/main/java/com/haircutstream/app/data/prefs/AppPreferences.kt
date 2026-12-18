package com.haircutstream.app.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.haircutstream.app.BuildConfig
import com.haircutstream.app.data.model.AccountConfig
import com.haircutstream.app.data.model.ChannelSlot

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("haircut_stream_prefs", Context.MODE_PRIVATE)

    private val thumbCachePrefs: SharedPreferences =
        context.getSharedPreferences("haircut_stream_thumb_cache", Context.MODE_PRIVATE)

    fun getAccountConfig(slot: ChannelSlot): AccountConfig {
        val prefix = "slot_${slot.key}_"
        return AccountConfig(
            slot = slot,
            accountEmail = prefs.getString("${prefix}email", "") ?: "",
            folderId = prefs.getString("${prefix}folder_id", "") ?: "",
            folderName = prefs.getString("${prefix}folder_name", "") ?: "",
            youtubeChannelId = prefs.getString("${prefix}yt_channel_id", "") ?: ""
        )
    }

    fun saveAccountConfig(config: AccountConfig) {
        val prefix = "slot_${config.slot.key}_"
        prefs.edit()
            .putString("${prefix}email", config.accountEmail.trim())
            .putString("${prefix}folder_id", extractFolderId(config.folderId))
            .putString("${prefix}folder_name", config.folderName.trim())
            .putString("${prefix}yt_channel_id", config.youtubeChannelId.trim())
            .apply()
    }

    fun getYoutubeApiKey(): String {
        val saved = prefs.getString("youtube_api_key", "") ?: ""
        return saved.ifBlank { BuildConfig.DEFAULT_YOUTUBE_API_KEY }
    }

    fun saveYoutubeApiKey(apiKey: String) {
        prefs.edit().putString("youtube_api_key", apiKey.trim()).apply()
    }

    fun getCachedThumbnail(cacheKey: String): Pair<String, String?>? {
        val url = thumbCachePrefs.getString("url_$cacheKey", null) ?: return null
        val videoId = thumbCachePrefs.getString("vid_$cacheKey", null)
        return url to videoId
    }

    fun putCachedThumbnail(cacheKey: String, thumbnailUrl: String, youtubeVideoId: String?) {
        thumbCachePrefs.edit()
            .putString("url_$cacheKey", thumbnailUrl)
            .putString("vid_$cacheKey", youtubeVideoId)
            .apply()
    }

    fun clearThumbnailCache() {
        thumbCachePrefs.edit().clear().apply()
    }

    companion object {
        private val FOLDER_URL_REGEX = Regex("""/folders/([a-zA-Z0-9_-]+)""")
        private val QUERY_ID_REGEX = Regex("""[?&]id=([a-zA-Z0-9_-]+)""")

        fun extractFolderId(input: String): String {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return ""
            FOLDER_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            QUERY_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            return trimmed
        }
    }
}

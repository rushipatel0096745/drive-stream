package com.haircutstream.app.data.model

enum class ChannelSlot(
    val key: String,
    val displayName: String,
    val shortBadge: String,
    val defaultSearchQuery: String
) {
    INDIAN_GIRLS_HAIRCUT(
        key = "indian_girls_haircut",
        displayName = "Indian Girls Haircut",
        shortBadge = "IGH",
        defaultSearchQuery = "Indian Girls Haircut"
    ),
    GIRLS_HAIRCUT(
        key = "girls_haircut",
        displayName = "Girls Haircut",
        shortBadge = "GH",
        defaultSearchQuery = "Girls Haircut"
    )
}

data class AccountConfig(
    val slot: ChannelSlot,
    val accountEmail: String = "",
    val folderId: String = "",
    val folderName: String = "",
    val youtubeChannelId: String = ""
) {
    val isConfigured: Boolean
        get() = accountEmail.isNotBlank() && folderId.isNotBlank()
}

data class DriveFolder(
    val id: String,
    val name: String
)

data class VideoItem(
    val id: String,
    val title: String,
    val rawFileName: String,
    val channelSlot: ChannelSlot,
    val accountEmail: String,
    val driveThumbnailUrl: String?,
    val youtubeThumbnailUrl: String? = null,
    val youtubeVideoId: String? = null,
    val durationMillis: Long = 0L,
    val sizeBytes: Long = 0L,
    val modifiedTime: String? = null,
    val mimeType: String = "video/mp4"
) {
    val bestThumbnailUrl: String?
        get() = youtubeThumbnailUrl ?: driveThumbnailUrl

    val streamUrl: String
        get() = "https://www.googleapis.com/drive/v3/files/$id?alt=media"
}

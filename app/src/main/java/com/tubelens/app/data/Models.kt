package com.tubelens.app.data

import java.time.Instant

data class Video(
    val id: String,
    val title: String,
    val description: String,
    val channelId: String,
    val channelTitle: String,
    val publishedAt: Instant?,
    val tags: List<String>,
    val categoryId: String?,
    val thumbnailUrl: String?,
    val durationSec: Long,
    val views: Long,
    val likes: Long?,
    val comments: Long?,
    val hasCaptions: Boolean,
    val isHd: Boolean,
    val liveStatus: String,
    val language: String?,
) {
    val url: String get() = "https://www.youtube.com/watch?v=$id"
    val bestThumbnail: String get() = thumbnailUrl ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    /** Shorts can be up to 3 minutes long; the API doesn't flag them, so this is a guess. */
    val isLikelyShort: Boolean get() = durationSec in 1..180
}

data class Channel(
    val id: String,
    val title: String,
    val description: String,
    val handle: String?,
    val publishedAt: Instant?,
    val thumbnailUrl: String?,
    val country: String?,
    val subscribers: Long?,
    val totalViews: Long,
    val videoCount: Long,
    val uploadsPlaylistId: String?,
    val keywords: List<String>,
) {
    val url: String
        get() = if (handle != null) "https://www.youtube.com/$handle" else "https://www.youtube.com/channel/$id"
}

data class VideoReport(val video: Video, val channel: Channel?, val recent: List<Video>)

data class ChannelReport(val channel: Channel, val recent: List<Video>)

package com.tubelens.app.data

import android.content.Context
import com.tubelens.app.logic.KeywordReport
import com.tubelens.app.logic.KeywordScore
import com.tubelens.app.logic.Seo
import com.tubelens.app.logic.TitleMatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Combines API calls into the reports the screens show. Costs below are before caching. */
class Repo(private val api: YouTubeApi, private val context: Context) {

    private val lookups = Lookups(context)
    private val freeLookups get() = Prefs.freeLookups(context)

    /** ~4 units: video, channel, uploads playlist, recent videos. */
    suspend fun videoReport(id: String): VideoReport {
        val video = api.videos(listOf(id)).firstOrNull()
            ?: throw ApiError("Video not found. It may be private, deleted or unavailable in your region.")
        lookups.putVideo(video.title, video.channelTitle, video.id)
        lookups.putChannelByName(video.channelTitle, video.channelId)
        val channel = safely { api.channel(ChannelRef.Id(video.channelId)) }
        val recent = channel?.let { safely { api.recentUploads(it) } }.orEmpty()
        return VideoReport(video, channel, recent)
    }

    /** ~3 units. */
    suspend fun channelReport(ref: ChannelRef): ChannelReport {
        val channel = api.channel(ref) ?: throw ApiError("Channel not found.")
        val recent = safely { api.recentUploads(channel, 30) }.orEmpty()
        return ChannelReport(channel, recent)
    }

    /** ~102 units with the API search, ~2 with free lookups. Autocomplete ideas are free. */
    suspend fun keywordReport(keyword: String, region: String): KeywordReport = coroutineScope {
        val ideas = async { safely { keywordIdeas(keyword, region) }.orEmpty() }
        val videos = api.searchVideos(keyword, region, preferFree = freeLookups)
        val channels = safely { api.channelsByIds(videos.map { it.channelId }) }.orEmpty()
        KeywordScore.build(keyword, videos, channels, ideas.await())
    }

    /**
     * Finds the video ID for a title and channel read off the screen, cheapest way first:
     * 1. remembered from before (free)
     * 2. the channel's latest 50 uploads (1–2 units)
     * 3. youtube.com search page, if free lookups are on (1 unit)
     * 4. API search (100 units)
     */
    suspend fun resolveVideo(title: String, channel: String?, handle: String?): String {
        val owner = channel ?: handle
        lookups.video(title, owner)?.let { return it }
        val id = fromChannelUploads(title, channel, handle)
            ?: (if (freeLookups) fromWebSearch(title, channel) else null)
            ?: fromApiSearch(title, channel)
            ?: throw ApiError("Couldn't find this video. Tap Share → Analyze with TubeLens instead.")
        lookups.putVideo(title, owner, id)
        return id
    }

    private suspend fun findChannelId(name: String?, handle: String?): String? {
        if (!handle.isNullOrBlank()) {
            lookups.channelByHandle(handle)?.let { return it }
            safely { api.channel(ChannelRef.Handle(handle), allowSearch = false) }?.let {
                lookups.putChannelByHandle(handle, it.id)
                return it.id
            }
        }
        if (name.isNullOrBlank()) return null
        lookups.channelByName(name)?.let { return it }
        // Many handles are just the channel name without spaces ("T-Series" → @tseries). 1 unit to try.
        val guess = Seo.normalize(name).replace(" ", "")
        if (guess.length < 3) return null
        val found = safely { api.channel(ChannelRef.Handle(guess), allowSearch = false) } ?: return null
        if (Seo.normalize(found.title) != Seo.normalize(name)) return null
        lookups.putChannelByName(name, found.id)
        return found.id
    }

    private suspend fun fromChannelUploads(title: String, channel: String?, handle: String?): String? {
        val channelId = findChannelId(channel, handle) ?: return null
        val uploads = safely { api.uploadTitles(channelId) }.orEmpty()
        return TitleMatch.best(title, uploads)
    }

    private suspend fun fromWebSearch(title: String, channel: String?): String? {
        val ids = safely { api.webSearchIds("$title ${channel.orEmpty()}".trim()) }.orEmpty().take(5)
        if (ids.isEmpty()) return null
        val videos = safely { api.videos(ids) }.orEmpty()
        val sameChannel = videos.filter { channel == null || Seo.normalize(it.channelTitle) == Seo.normalize(channel) }
        return TitleMatch.best(title, sameChannel.map { it.id to it.title })
            ?: TitleMatch.best(title, videos.map { it.id to it.title })
    }

    private suspend fun fromApiSearch(title: String, channel: String?): String? {
        val hits = api.searchHits("$title ${channel.orEmpty()}".trim())
        val sameChannel = hits.filter { channel == null || Seo.normalize(it.channelTitle) == Seo.normalize(channel) }
        return TitleMatch.best(title, sameChannel.map { it.id to it.title })
            ?: TitleMatch.best(title, hits.map { it.id to it.title })
    }

    suspend fun trending(region: String, categoryId: String?): List<Video> = api.trending(region, categoryId)

    suspend fun suggestions(query: String, region: String): List<String> = api.suggestions(query, region)

    /** Autocomplete for the keyword plus common question/comparison patterns. */
    private suspend fun keywordIdeas(keyword: String, region: String): List<String> = coroutineScope {
        val k = keyword.trim()
        listOf(k, "how to $k", "$k for", "$k vs", "best $k", "$k tips")
            .map { seed -> async { safely { api.suggestions(seed, region) }.orEmpty() } }
            .awaitAll()
            .flatten()
            .map { it.trim() }
            .distinctBy { it.lowercase() }
            .filter { !it.equals(k, ignoreCase = true) }
            .take(30)
    }

    suspend fun testKey() {
        // "Me at the zoo", the first video on YouTube. Costs 1 unit.
        if (api.videos(listOf("jNQXAC9IVRw")).isEmpty()) throw ApiError("The key works but returned no data.")
    }

    fun clearSavedData() = lookups.clear()

    private suspend fun <T> safely(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

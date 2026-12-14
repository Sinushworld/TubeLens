package com.tubelens.app.data

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.tubelens.app.logic.Seo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant

class ApiError(message: String) : Exception(message)

/**
 * Thin client for the YouTube Data API v3 (public data, API key only) plus
 * YouTube's search autocomplete endpoint.
 */
class YouTubeApi(private val context: Context, private val cache: ApiCache) {

    data class SearchHit(val id: String, val title: String, val channelTitle: String)

    private val base = "https://www.googleapis.com/youtube/v3/"

    // ---------------------------------------------------------------- videos

    suspend fun videos(ids: List<String>): List<Video> {
        val unique = ids.filter { it.isNotBlank() }.distinct()
        if (unique.isEmpty()) return emptyList()
        val out = mutableListOf<Video>()
        for (chunk in unique.chunked(50)) {
            get("videos", mapOf("part" to VIDEO_PARTS, "id" to chunk.joinToString(",")))
                .optJSONArray("items")?.forEachObject { out += parseVideo(it) }
        }
        val order = unique.withIndex().associate { it.value to it.index }
        return out.sortedBy { order[it.id] ?: Int.MAX_VALUE }
    }

    suspend fun trending(region: String, categoryId: String?): List<Video> {
        val p = mutableMapOf(
            "part" to VIDEO_PARTS, "chart" to "mostPopular", "regionCode" to region, "maxResults" to "30",
        )
        if (categoryId != null) p["videoCategoryId"] = categoryId
        val out = mutableListOf<Video>()
        get("videos", p).optJSONArray("items")?.forEachObject { out += parseVideo(it) }
        return out
    }

    /**
     * Top results for a query. With [preferFree] it first tries youtube.com's search page
     * (no quota, 1 unit for details); otherwise, or if that fails, the API search (100 units + 1).
     */
    suspend fun searchVideos(query: String, region: String?, max: Int = 10, preferFree: Boolean = false): List<Video> {
        if (preferFree) {
            val ids = webSearchIds(query, region).take(max)
            if (ids.isNotEmpty()) {
                val found = videos(ids)
                if (found.isNotEmpty()) return found
            }
        }
        val p = mutableMapOf(
            "part" to "id", "type" to "video", "q" to query, "maxResults" to "$max", "order" to "relevance",
        )
        if (!region.isNullOrBlank()) p["regionCode"] = region
        val ids = mutableListOf<String>()
        get("search", p).optJSONArray("items")?.forEachObject { item ->
            item.optJSONObject("id")?.optString("videoId")?.takeIf { it.isNotEmpty() }?.let { ids += it }
        }
        return videos(ids)
    }

    /** API search returning titles directly. 100 units, so it's the last resort. */
    suspend fun searchHits(query: String, max: Int = 5): List<SearchHit> {
        val out = mutableListOf<SearchHit>()
        get(
            "search", mapOf("part" to "snippet", "type" to "video", "q" to query, "maxResults" to "$max"),
        ).optJSONArray("items")?.forEachObject { item ->
            val id = item.optJSONObject("id")?.optString("videoId").orEmpty()
            val sn = item.optJSONObject("snippet") ?: return@forEachObject
            if (id.isNotEmpty()) out += SearchHit(id, sn.optString("title"), sn.optString("channelTitle"))
        }
        return out
    }

    /**
     * Video IDs from youtube.com's public search page. Free (no API quota), but unofficial:
     * it can stop working if YouTube changes the page. Returns an empty list on any problem.
     */
    suspend fun webSearchIds(query: String, region: String? = null): List<String> = withContext(Dispatchers.IO) {
        val gl = if (region.isNullOrBlank()) "" else "&gl=${enc(region)}"
        val url = "https://www.youtube.com/results?search_query=${enc(query)}&hl=en$gl"
        val headers = mapOf("User-Agent" to DESKTOP_UA, "Accept-Language" to "en-US,en;q=0.9")
        val (code, body) = try {
            http(url, headers)
        } catch (e: ApiError) {
            return@withContext emptyList()
        }
        if (code !in 200..299) return@withContext emptyList()
        val main = WEB_VIDEO_RE.findAll(body).map { it.groupValues[1] }.distinct().toList()
        main.ifEmpty { WEB_ANY_ID_RE.findAll(body).map { it.groupValues[1] }.distinct().take(20).toList() }
    }

    // -------------------------------------------------------------- channels

    suspend fun channel(ref: ChannelRef, allowSearch: Boolean = true): Channel? {
        val p = mutableMapOf("part" to CHANNEL_PARTS)
        when (ref) {
            is ChannelRef.Id -> p["id"] = ref.id
            is ChannelRef.Handle -> p["forHandle"] = "@" + ref.handle.removePrefix("@")
            is ChannelRef.Username -> p["forUsername"] = ref.name
        }
        val found = get("channels", p).optJSONArray("items")?.optJSONObject(0)?.let { parseChannel(it) }
        if (found != null || ref is ChannelRef.Id || !allowSearch) return found

        // Old /c/ custom URLs and some usernames don't resolve directly: fall back to search.
        val name = when (ref) {
            is ChannelRef.Handle -> ref.handle
            is ChannelRef.Username -> ref.name
            is ChannelRef.Id -> return null
        }
        val id = searchChannelId(name) ?: return null
        return channel(ChannelRef.Id(id))
    }

    suspend fun channelsByIds(ids: List<String>): List<Channel> {
        val unique = ids.filter { it.isNotBlank() }.distinct()
        val out = mutableListOf<Channel>()
        for (chunk in unique.chunked(50)) {
            get("channels", mapOf("part" to "snippet,statistics", "id" to chunk.joinToString(",")))
                .optJSONArray("items")?.forEachObject { out += parseChannel(it) }
        }
        return out
    }

    private suspend fun searchChannelId(query: String): String? {
        val items = get(
            "search", mapOf("part" to "id", "type" to "channel", "q" to query, "maxResults" to "1"),
        ).optJSONArray("items")
        return items?.optJSONObject(0)?.optJSONObject("id")?.optString("channelId")?.takeIf { it.isNotEmpty() }
    }

    /** (videoId, title) for a channel's latest uploads. 1 unit for up to 50 videos. */
    suspend fun uploadTitles(channelId: String, max: Int = 50): List<Pair<String, String>> {
        if (!channelId.startsWith("UC")) return emptyList()
        val out = mutableListOf<Pair<String, String>>()
        get(
            "playlistItems",
            mapOf("part" to "snippet", "playlistId" to "UU" + channelId.drop(2), "maxResults" to "$max"),
        ).optJSONArray("items")?.forEachObject { item ->
            val sn = item.optJSONObject("snippet") ?: return@forEachObject
            val id = sn.optJSONObject("resourceId")?.optString("videoId").orEmpty()
            if (id.isNotEmpty()) out += id to sn.optString("title")
        }
        return out
    }

    suspend fun recentUploads(ch: Channel, max: Int = 25): List<Video> {
        val playlist = ch.uploadsPlaylistId
            ?: if (ch.id.startsWith("UC")) "UU" + ch.id.drop(2) else return emptyList()
        val items = try {
            get(
                "playlistItems",
                mapOf("part" to "contentDetails", "playlistId" to playlist, "maxResults" to "$max"),
            ).optJSONArray("items")
        } catch (e: ApiError) {
            return emptyList() // channels with no public uploads have no playlist
        }
        val ids = mutableListOf<String>()
        items?.forEachObject { item ->
            item.optJSONObject("contentDetails")?.optString("videoId")?.takeIf { it.isNotEmpty() }?.let { ids += it }
        }
        return videos(ids)
    }

    // ----------------------------------------------------------- autocomplete

    /** YouTube search autocomplete. Free: doesn't use API quota. */
    suspend fun suggestions(query: String, region: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=en" +
            "&gl=${enc(region)}&ie=utf-8&oe=utf-8&q=${enc(query)}"
        val (code, body) = http(url, mapOf("User-Agent" to "Mozilla/5.0 (Android) TubeLens"))
        if (code !in 200..299) return@withContext emptyList()
        val arr = try {
            JSONArray(body).optJSONArray(1)
        } catch (e: JSONException) {
            null
        } ?: return@withContext emptyList()
        List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
    }

    // ------------------------------------------------------------------ HTTP

    /**
     * One API call, through the on-phone cache. Fresh cached answers cost nothing; if YouTube
     * fails (no network, quota used up), an older cached answer is returned instead of an error.
     */
    private suspend fun get(path: String, params: Map<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val cacheKey = path + "?" + params.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }
        val cost = if (path == "search") 100 else 1
        cache.fresh(cacheKey, ttlFor(path, params))?.let { cached ->
            parseJson(cached)?.let {
                Quota.saved(context, cost)
                return@withContext it
            }
        }

        val key = Prefs.apiKey(context)
        if (key.isBlank()) throw ApiError("Add your free YouTube Data API key in Settings first.")
        val (code, body) = try {
            fetch(path, params, key)
        } catch (e: ApiError) {
            cache.stale(cacheKey)?.let { stale -> parseJson(stale)?.let { return@withContext it } }
            throw e
        }
        Quota.used(context, cost)
        if (code !in 200..299) {
            cache.stale(cacheKey)?.let { stale -> parseJson(stale)?.let { return@withContext it } }
            throw ApiError(friendlyError(code, body))
        }
        val json = parseJson(body) ?: throw ApiError("Unexpected response from YouTube.")
        cache.put(cacheKey, body)
        json
    }

    private fun ttlFor(path: String, params: Map<String, String>): Long = when (path) {
        "videos" -> if (params.containsKey("chart")) 20 * MINUTE else 30 * MINUTE
        "channels" -> 12 * HOUR
        "playlistItems" -> 2 * HOUR
        "search" -> 24 * HOUR
        else -> 30 * MINUTE
    }

    private fun parseJson(body: String): JSONObject? = try {
        JSONObject(body)
    } catch (e: JSONException) {
        null
    }

    private fun fetch(path: String, params: Map<String, String>, key: String): Pair<Int, String> {
        val query = (params + ("key" to key)).entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        val headers = buildMap {
            put("Accept", "application/json")
            // Lets keys restricted to Android apps work with this app's package + signing certificate.
            put("X-Android-Package", context.packageName)
            certSha1?.let { put("X-Android-Cert", it) }
        }
        return http("$base$path?$query", headers)
    }

    private fun http(url: String, headers: Map<String, String>): Pair<Int, String> {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw ApiError("Couldn't connect. Check your internet connection.")
        }
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { it.readBytes().toString(charsetOf(conn.contentType)) }.orEmpty()
            return code to body
        } catch (e: IOException) {
            throw ApiError("Network error. Check your internet connection and try again.")
        } finally {
            conn.disconnect()
        }
    }

    private fun charsetOf(contentType: String?): Charset {
        val name = contentType?.split(';')?.map { it.trim() }
            ?.firstOrNull { it.startsWith("charset=", ignoreCase = true) }
            ?.substringAfter('=')?.trim('"', ' ')
        return try {
            if (name.isNullOrBlank()) Charsets.UTF_8 else Charset.forName(name)
        } catch (e: Exception) {
            Charsets.UTF_8
        }
    }

    private fun friendlyError(code: Int, body: String): String {
        val err = try {
            JSONObject(body).optJSONObject("error")
        } catch (e: JSONException) {
            null
        }
        val reason = err?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty()
        val detail = err?.optJSONArray("details")?.optJSONObject(0)?.optString("reason").orEmpty()
        val message = err?.optString("message").orEmpty().replace(Regex("<[^>]+>"), "")
        return when {
            reason == "quotaExceeded" || reason == "dailyLimitExceeded" ->
                "Today's API quota is used up. It resets at midnight Pacific Time."
            reason == "keyInvalid" || detail == "API_KEY_INVALID" ->
                "Your API key isn't valid. Double-check it in Settings."
            reason == "accessNotConfigured" || detail == "SERVICE_DISABLED" ->
                "YouTube Data API v3 isn't enabled in this key's Google Cloud project."
            detail.startsWith("API_KEY_") || (reason == "forbidden" && message.contains("blocked", true)) ->
                "Your API key's restrictions are blocking TubeLens. Remove the app restriction on the key, " +
                    "or restrict it to YouTube Data API v3 only."
            code == 404 -> "Not found. It may be private, deleted or unavailable in your region."
            message.isNotBlank() -> message
            else -> "YouTube returned error $code."
        }
    }

    private val certSha1: String? by lazy {
        try {
            val pm = context.packageManager
            val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val sig = signatures?.firstOrNull() ?: return@lazy null
            MessageDigest.getInstance("SHA-1").digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
        } catch (e: Exception) {
            null
        }
    }

    // --------------------------------------------------------------- parsing

    private fun parseVideo(o: JSONObject): Video {
        val sn = o.optJSONObject("snippet") ?: JSONObject()
        val st = o.optJSONObject("statistics") ?: JSONObject()
        val cd = o.optJSONObject("contentDetails") ?: JSONObject()
        val tags = sn.optJSONArray("tags")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
        return Video(
            id = o.optString("id"),
            title = sn.optString("title"),
            description = sn.optString("description"),
            channelId = sn.optString("channelId"),
            channelTitle = sn.optString("channelTitle"),
            publishedAt = parseInstant(sn.optString("publishedAt")),
            tags = tags,
            categoryId = sn.optString("categoryId").ifEmpty { null },
            thumbnailUrl = bestThumbnail(sn.optJSONObject("thumbnails")),
            durationSec = parseDuration(cd.optString("duration")),
            views = st.optString("viewCount").toLongOrNull() ?: 0L,
            likes = st.optString("likeCount").toLongOrNull(),
            comments = st.optString("commentCount").toLongOrNull(),
            hasCaptions = cd.optString("caption") == "true",
            isHd = cd.optString("definition") == "hd",
            liveStatus = sn.optString("liveBroadcastContent"),
            language = sn.optString("defaultAudioLanguage").ifEmpty { sn.optString("defaultLanguage") }.ifEmpty { null },
        )
    }

    private fun parseChannel(o: JSONObject): Channel {
        val sn = o.optJSONObject("snippet") ?: JSONObject()
        val st = o.optJSONObject("statistics") ?: JSONObject()
        val uploads = o.optJSONObject("contentDetails")?.optJSONObject("relatedPlaylists")
            ?.optString("uploads")?.takeIf { it.isNotEmpty() }
        val keywords = o.optJSONObject("brandingSettings")?.optJSONObject("channel")?.optString("keywords").orEmpty()
        val hidden = st.optBoolean("hiddenSubscriberCount", false)
        val custom = sn.optString("customUrl").takeIf { it.isNotEmpty() }
        return Channel(
            id = o.optString("id"),
            title = sn.optString("title"),
            description = sn.optString("description"),
            handle = custom?.let { if (it.startsWith("@")) it else "@$it" },
            publishedAt = parseInstant(sn.optString("publishedAt")),
            thumbnailUrl = bestThumbnail(sn.optJSONObject("thumbnails")),
            country = sn.optString("country").ifEmpty { null },
            subscribers = if (hidden) null else st.optString("subscriberCount").toLongOrNull(),
            totalViews = st.optString("viewCount").toLongOrNull() ?: 0L,
            videoCount = st.optString("videoCount").toLongOrNull() ?: 0L,
            uploadsPlaylistId = uploads,
            keywords = Seo.splitKeywords(keywords),
        )
    }

    private fun bestThumbnail(thumbs: JSONObject?): String? =
        listOf("maxres", "standard", "high", "medium", "default").firstNotNullOfOrNull { size ->
            thumbs?.optJSONObject(size)?.optString("url")?.takeIf { it.isNotEmpty() }
        }

    private fun parseInstant(s: String): Instant? = try {
        if (s.isBlank()) null else Instant.parse(s)
    } catch (e: Exception) {
        null
    }

    private fun parseDuration(s: String): Long = try {
        if (s.isBlank()) 0L else Duration.parse(s).seconds
    } catch (e: Exception) {
        0L
    }

    private inline fun JSONArray.forEachObject(action: (JSONObject) -> Unit) {
        for (i in 0 until length()) optJSONObject(i)?.let(action)
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        private const val VIDEO_PARTS = "snippet,statistics,contentDetails"
        private const val CHANNEL_PARTS = "snippet,statistics,contentDetails,brandingSettings"
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
        private val WEB_VIDEO_RE = Regex("\"videoRenderer\":\\{\"videoId\":\"([A-Za-z0-9_-]{11})\"")
        private val WEB_ANY_ID_RE = Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"")
    }
}

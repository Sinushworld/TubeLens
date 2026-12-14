package com.tubelens.app.data

import java.net.URI
import java.net.URLDecoder

/** Something TubeLens can open a report for. */
sealed interface Target {
    data class VideoTarget(val id: String) : Target
    data class ChannelTarget(val ref: ChannelRef) : Target
    data class KeywordTarget(val query: String) : Target

    /** A video seen on screen by the bubble: we know its title and channel, not its ID yet. */
    data class LookupTarget(val title: String, val channel: String?, val handle: String?) : Target
}

sealed interface ChannelRef {
    data class Id(val id: String) : ChannelRef
    data class Handle(val handle: String) : ChannelRef
    data class Username(val name: String) : ChannelRef
}

/** Turns whatever the YouTube app (or the user) shares into a [Target]. */
object YtLinks {
    private val videoId = Regex("^[A-Za-z0-9_-]{11}$")
    private val channelId = Regex("^UC[A-Za-z0-9_-]{22}$")
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val bareUrl = Regex("""^(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/\S*""", RegexOption.IGNORE_CASE)

    /** Returns null when the text contains a link that isn't a recognisable YouTube link. */
    fun parse(input: String?): Target? {
        val text = input?.trim().orEmpty()
        if (text.isEmpty()) return null

        val url = urlRegex.find(text)?.value
        if (url != null) return parseUrl(url)

        bareUrl.find(text)?.value?.let { return parseUrl("https://$it") }

        if (channelId.matches(text)) return Target.ChannelTarget(ChannelRef.Id(text))
        if (text.startsWith("@") && text.length > 1 && !text.contains(' ')) {
            return Target.ChannelTarget(ChannelRef.Handle(text.drop(1)))
        }
        if (looksLikeVideoId(text)) return Target.VideoTarget(text)
        return Target.KeywordTarget(text)
    }

    /** An 11-character word could be a real word ("programming"), so ask for an ID-ish character too. */
    private fun looksLikeVideoId(text: String): Boolean =
        videoId.matches(text) &&
            (text.any { it.isDigit() || it == '_' || it == '-' } || text.count { it.isUpperCase() } >= 2)

    fun parseUrl(raw: String): Target? {
        val cleaned = raw.trimEnd('.', ',', ')', ']', '!', '?', ';')
        val uri = try {
            URI(cleaned)
        } catch (e: Exception) {
            return null
        }
        val host = uri.host?.lowercase() ?: return null
        val bare = host.removePrefix("www.").removePrefix("m.").removePrefix("music.")
        val segments = (uri.rawPath ?: "").split('/').filter { it.isNotEmpty() }.map(::decode)
        val query = parseQuery(uri.rawQuery)

        if (bare == "youtu.be") {
            return segments.firstOrNull()?.takeIf { videoId.matches(it) }?.let { Target.VideoTarget(it) }
        }
        if (bare != "youtube.com" && bare != "youtube-nocookie.com") return null

        query["v"]?.takeIf { videoId.matches(it) }?.let { return Target.VideoTarget(it) }

        val first = segments.getOrNull(0) ?: return null
        val second = segments.getOrNull(1)
        return when {
            first in setOf("shorts", "live", "embed", "v", "e") && second != null && videoId.matches(second) ->
                Target.VideoTarget(second)
            first == "channel" && second != null -> Target.ChannelTarget(ChannelRef.Id(second))
            first.startsWith("@") && first.length > 1 -> Target.ChannelTarget(ChannelRef.Handle(first.drop(1)))
            first == "user" && second != null -> Target.ChannelTarget(ChannelRef.Username(second))
            first == "c" && second != null -> Target.ChannelTarget(ChannelRef.Handle(second))
            else -> null
        }
    }

    private fun parseQuery(q: String?): Map<String, String> =
        q.orEmpty().split('&').mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else decode(part.substring(0, i)) to decode(part.substring(i + 1))
        }.toMap()

    private fun decode(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (e: Exception) {
        s
    }
}

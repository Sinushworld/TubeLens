package com.tubelens.app.logic

import kotlin.math.max

/** One piece of text read from the YouTube app's screen through Accessibility. */
data class ScreenNode(val text: String, val viewId: String? = null, val top: Int = 0, val left: Int = 0)

/** What TubeLens could work out about the video on screen, without any API call. */
data class ScreenVideo(
    val title: String,
    val channel: String?,
    val handle: String?,
    val views: Long?,
    val ageHours: Double?,
    val isShort: Boolean,
) {
    val signature: String get() = Seo.normalize(title) + "|" + Seo.normalize(channel ?: handle ?: "")
    val viewsPerHour: Double? get() = if (views != null && ageHours != null) views / max(1.0, ageHours) else null
}

/**
 * Finds the video title, channel, view count and age on YouTube's watch page (or a Short)
 * from the screen text. Works with the YouTube app in English. YouTube changes its layout
 * from time to time, so every rule here has a fallback and failing just means "no bubble".
 */
object ScreenReader {
    private const val NUM = """\d[\d.,]*\s?(?:k|m|b|lakh|crore|thousand|million|billion)?"""
    private val viewsRe = Regex("""(?i)(?:^|\s|·)(no|$NUM)\s+views?\b""")
    private val subsRe = Regex("""(?i)(?:^|\s)($NUM)\s+subscribers?\b""")
    private val ageRe = Regex(
        """(?i)\b(\d+)\s*(years?|yrs?|y|months?|mos?|mo|weeks?|wks?|w|days?|d|hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\s+ago\b""",
    )
    private val countRe = Regex("""^(\d[\d.,]*)\s?(k|m|b|lakh|crore|thousand|million|billion)?$""")
    private val handleRe = Regex("""^@[\p{L}\p{N}._-]{3,30}$""")
    private val timeRe = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
    private val titleIds = listOf("/title", "video_title", "metadata_title")

    private val uiWords = setOf(
        "subscribe", "subscribed", "join", "share", "remix", "download", "downloaded", "clip", "save", "saved",
        "like", "dislike", "comments", "more", "show less", "live chat", "thanks", "shorts", "home",
        "subscriptions", "you", "create", "library", "notifications", "search", "cast", "settings",
        "add comment", "reply", "sort", "up next", "autoplay", "captions", "report", "all", "related",
    )

    fun parse(nodes: List<ScreenNode>): ScreenVideo? {
        val items = nodes.filter { it.text.isNotBlank() && it.text.length <= 400 }
        // The channel row: "1.2M subscribers", or in newer layouts just a Subscribe button.
        val subsIdx = items.indexOfFirst { subsRe.containsMatchIn(it.text) && it.text.length < 90 }
        if (subsIdx >= 0) parseWatchPage(items, subsIdx)?.let { return it }
        val buttonIdx = items.indexOfFirst { Seo.normalize(it.text) == "subscribe" || Seo.normalize(it.text) == "subscribed" }
        if (buttonIdx > 0 && items.take(buttonIdx).any { viewsRe.containsMatchIn(it.text) }) {
            parseWatchPage(items, buttonIdx)?.let { return it }
        }
        return parseShort(items)
    }

    private fun parseWatchPage(items: List<ScreenNode>, subsIdx: Int): ScreenVideo? {
        val subs = items[subsIdx]

        // The "1.2M views · 3d ago" line sits just above the channel row.
        val viewLines = items.withIndex().filter { (_, n) -> viewsRe.containsMatchIn(n.text) && n.text.length < 160 }
        val viewsEntry = viewLines.filter { it.value.top <= subs.top && it.index < subsIdx }.maxByOrNull { it.value.top }
            ?: viewLines.lastOrNull { it.index < subsIdx }
        val viewsNode = viewsEntry?.value
        val views = viewsNode?.let { n -> viewsRe.find(n.text)?.groupValues?.get(1)?.let { parseCount(it) } }
        val age = viewsNode?.let { ageHours(it.text) }
            ?: viewsEntry?.let { e -> items.getOrNull(e.index + 1)?.text?.let { ageHours(it) } }

        // Title: right above the views line; otherwise a node with a title-like view id.
        val title = viewsEntry?.let { e ->
            (e.index - 1 downTo max(0, e.index - 4)).map { items[it] }.firstOrNull { isTitleLike(it.text) }?.text
        } ?: items.take(subsIdx).lastOrNull { n ->
            n.viewId?.let { id -> titleIds.any { id.endsWith(it) } } == true && isTitleLike(n.text)
        }?.text ?: return null

        // Channel: the name next to the subscriber count, or in the same text ("Name 1.2M subscribers").
        val match = subsRe.find(subs.text)
        val inline = match?.let { subs.text.substring(0, it.range.first).trim() }?.takeIf { isNameLike(it) }
        val channel = inline ?: (subsIdx - 1 downTo max(0, subsIdx - 3)).map { items[it] }
            .firstOrNull { isNameLike(it.text) && it.text != title && !viewsRe.containsMatchIn(it.text) }?.text

        return ScreenVideo(TitleMatch.clean(title), channel?.trim(), null, views, age, isShort = false)
    }

    private fun parseShort(items: List<ScreenNode>): ScreenVideo? {
        val onShorts = items.any { n ->
            n.viewId?.contains("reel", ignoreCase = true) == true || n.text.equals("Shorts", ignoreCase = true)
        }
        if (!onShorts) return null
        val hIdx = items.indexOfFirst { handleRe.matches(it.text.trim()) }
        if (hIdx < 0) return null
        val handle = items[hIdx].text.trim().drop(1)
        // The Short's caption sits next to the creator's handle.
        val title = ((hIdx + 1)..minOf(items.lastIndex, hIdx + 4)).map { items[it] }.firstOrNull { isTitleLike(it.text) }?.text
            ?: (hIdx - 1 downTo max(0, hIdx - 3)).map { items[it] }.firstOrNull { isTitleLike(it.text) }?.text
            ?: return null
        return ScreenVideo(TitleMatch.clean(title), null, handle, null, null, isShort = true)
    }

    fun parseCount(raw: String): Long? {
        val s = raw.trim().lowercase()
        if (s == "no") return 0
        val m = countRe.find(s) ?: return null
        val unit = m.groupValues[2]
        val mult = when (unit) {
            "k", "thousand" -> 1e3
            "m", "million" -> 1e6
            "b", "billion" -> 1e9
            "lakh" -> 1e5
            "crore" -> 1e7
            else -> 1.0
        }
        val n = if (unit.isEmpty()) m.groupValues[1].replace(",", "").toDoubleOrNull()
        else m.groupValues[1].replace(',', '.').toDoubleOrNull()
        return n?.let { (it * mult).toLong() }
    }

    fun ageHours(text: String): Double? {
        val m = ageRe.find(text) ?: return null
        val n = m.groupValues[1].toDouble()
        val u = m.groupValues[2].lowercase()
        val hours = when {
            u.startsWith("y") -> 24 * 365.0
            u.startsWith("mo") -> 24 * 30.0
            u.startsWith("w") -> 24 * 7.0
            u.startsWith("d") -> 24.0
            u.startsWith("h") -> 1.0
            u.startsWith("m") -> 1 / 60.0
            else -> 1 / 3600.0
        }
        return n * hours
    }

    private fun isInfoLine(t: String) =
        viewsRe.containsMatchIn(t) || subsRe.containsMatchIn(t) || ageRe.containsMatchIn(t)

    private fun isUi(t: String): Boolean {
        val n = Seo.normalize(t)
        return n.isEmpty() || n in uiWords || timeRe.matches(t.trim()) || countRe.matches(t.trim().lowercase())
    }

    private fun isTitleLike(t: String): Boolean {
        val s = t.trim()
        if (s.length < 4 || s.length > 300 || isUi(s) || isInfoLine(s)) return false
        if (s.startsWith("@")) return false
        if (s.split(Regex("\\s+")).all { it.startsWith("#") }) return false
        return s.any { it.isLetter() }
    }

    private fun isNameLike(t: String): Boolean {
        val s = t.trim()
        return s.length in 2..80 && !isUi(s) && !isInfoLine(s) && !s.startsWith("#") && s.any { it.isLetterOrDigit() }
    }
}

package com.tubelens.app.logic

import com.tubelens.app.data.Video
import kotlin.math.max

data class SeoCheck(val label: String, val passed: Boolean, val detail: String, val weight: Int)

data class SeoResult(val score: Int, val keyword: String, val checks: List<SeoCheck>)

/** A vidIQ-style SEO checklist scored out of 100 for one target keyword. */
object Seo {
    enum class Match { Exact, AllWords, None }

    private val nonWord = Regex("[^\\p{L}\\p{N}]+")
    private val timestamp = Regex("""(?:^|\s|\()(?:\d{1,2}:)?\d{1,2}:\d{2}(?=\s|$|\)|\.|,|-)""", RegexOption.MULTILINE)
    private val zeroTimestamp = Regex("""(?:^|\s|\()(?:0{1,2}:)?0?0:00(?=\s|$|\)|\.|,|-)""", RegexOption.MULTILINE)
    private val hashtag = Regex("""#[\p{L}\p{N}_]+""")
    private val keywordToken = Regex("\"([^\"]+)\"|(\\S+)")

    private val stopWords = setOf(
        "the", "and", "for", "with", "you", "your", "this", "that", "how", "what", "why", "are", "was",
        "from", "into", "out", "all", "new", "best", "top", "official", "video", "full", "part", "vs",
        "ever", "will", "can", "get", "got", "has", "have", "not", "but", "its", "our", "who", "his", "her",
    )

    fun normalize(s: String): String = s.lowercase().replace(nonWord, " ").trim()

    fun match(haystack: String, keyword: String): Match {
        val k = normalize(keyword)
        if (k.isEmpty()) return Match.None
        val h = " " + normalize(haystack) + " "
        if (h.contains(" $k ")) return Match.Exact
        val words = h.split(' ').toSet()
        return if (k.split(' ').all { it in words }) Match.AllWords else Match.None
    }

    /** First tag if there is one, otherwise the first few meaningful words of the title. */
    fun defaultKeyword(v: Video): String {
        v.tags.firstOrNull { it.isNotBlank() }?.let { return it.trim() }
        return normalize(v.title).split(' ')
            .filter { it.length > 2 && it !in stopWords && it.any(Char::isLetter) }
            .take(3)
            .joinToString(" ")
    }

    fun hashtags(v: Video): List<String> =
        hashtag.findAll(v.title + "\n" + v.description).map { it.value }.distinctBy { it.lowercase() }.toList()

    fun timestampCount(description: String): Int = timestamp.findAll(description).count()

    /** YouTube builds chapters when there are 3+ timestamps and the first is 0:00. */
    fun hasChapters(description: String): Boolean =
        timestampCount(description) >= 3 && zeroTimestamp.containsMatchIn(description)

    fun tagCharacters(tags: List<String>): Int = tags.sumOf { it.length } + max(0, tags.size - 1)

    /** Splits a channel's keyword string: words, or "quoted phrases". */
    fun splitKeywords(raw: String): List<String> =
        keywordToken.findAll(raw).map { m -> (m.groups[1]?.value ?: m.value).trim() }
            .filter { it.isNotEmpty() }.distinct().toList()

    fun verdict(score: Int): String = when {
        score >= 80 -> "Well optimised"
        score >= 60 -> "Good, with room to improve"
        score >= 40 -> "Needs work"
        else -> "Poorly optimised"
    }

    fun analyze(v: Video, keyword: String): SeoResult {
        val kw = keyword.trim()
        val hasKw = normalize(kw).isNotEmpty()
        val checks = mutableListOf<SeoCheck>()
        fun add(label: String, passed: Boolean, detail: String, weight: Int) {
            checks += SeoCheck(label, passed, detail, weight)
        }

        val titleMatch = match(v.title, kw)
        add(
            "Keyword in title", hasKw && titleMatch != Match.None,
            when {
                !hasKw -> "Set a target keyword above"
                titleMatch == Match.Exact -> "Exact phrase found"
                titleMatch == Match.AllWords -> "All the words are there, but not as an exact phrase"
                else -> "The keyword isn't in the title"
            },
            20,
        )

        val position = if (hasKw) normalize(v.title).indexOf(normalize(kw)) else -1
        add(
            "Keyword early in title", position in 0..20,
            if (position >= 0) "Starts at character ${position + 1}" else "Put the exact keyword near the start",
            5,
        )

        val titleLength = v.title.codePointCount(0, v.title.length)
        add("Title length", titleLength in 30..70, "$titleLength characters (aim for 30–70)", 10)

        val descHead = v.description.take(200)
        add(
            "Keyword early in description", hasKw && match(descHead, kw) != Match.None,
            if (hasKw && match(descHead, kw) != Match.None) "Found in the first 200 characters"
            else "Mention the keyword in the first 1–2 sentences",
            10,
        )

        val descLength = v.description.length
        add("Detailed description", descLength >= 250, "$descLength characters (aim for 250+)", 10)

        val stamps = timestampCount(v.description)
        add(
            "Chapters", hasChapters(v.description),
            when {
                hasChapters(v.description) -> "$stamps timestamps — chapters are on"
                stamps > 0 -> "$stamps timestamps, but chapters need 3+ starting at 0:00"
                else -> "No timestamps. Chapters help viewers and search"
            },
            5,
        )

        add("Has tags", v.tags.isNotEmpty(), if (v.tags.isEmpty()) "No tags" else "${v.tags.size} tags", 10)

        val tagMatch = hasKw && v.tags.any { match(it, kw) != Match.None }
        add("Keyword in tags", tagMatch, if (tagMatch) "Keyword is tagged" else "Add the keyword as a tag", 10)

        val tagChars = tagCharacters(v.tags)
        add("Tag volume", tagChars in 150..500, "$tagChars of 500 characters used", 5)

        val tagsCount = hashtags(v).size
        add(
            "Hashtags", tagsCount in 1..5,
            when {
                tagsCount == 0 -> "No hashtags. Add 1–3 relevant ones"
                tagsCount > 15 -> "$tagsCount hashtags. YouTube ignores them all past 15"
                tagsCount > 5 -> "$tagsCount hashtags. 1–5 is the sweet spot"
                else -> "$tagsCount hashtags"
            },
            5,
        )

        add(
            "Captions", v.hasCaptions,
            if (v.hasCaptions) "Uploaded captions found" else "No uploaded captions (auto-captions don't count)",
            5,
        )
        add("HD video", v.isHd, if (v.isHd) "HD" else "SD only", 5)

        return SeoResult(checks.filter { it.passed }.sumOf { it.weight }, kw, checks)
    }
}

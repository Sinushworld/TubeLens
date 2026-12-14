package com.tubelens.app.logic

import com.tubelens.app.data.Channel
import com.tubelens.app.data.Video
import java.time.Duration
import java.time.Instant
import kotlin.math.log10
import kotlin.math.roundToInt

data class KeywordReport(
    val keyword: String,
    val score: Int,
    /** 0..1, from how many views per day the top results pull in. */
    val demand: Double,
    /** 0..1, from the size of ranking channels and how many titles target the exact phrase. */
    val competition: Double,
    val medianViews: Double?,
    val medianViewsPerDay: Double?,
    val medianSubs: Double?,
    val exactTitleMatches: Int,
    val freshCount: Int,
    val total: Int,
    val topTags: List<Pair<String, Int>>,
    val videos: List<Video>,
    val subsByChannel: Map<String, Long?>,
    val ideas: List<String>,
)

/**
 * YouTube doesn't publish search volume, so like other tools this estimates a keyword's
 * opportunity from the videos that currently rank for it.
 */
object KeywordScore {
    fun build(
        keyword: String,
        videos: List<Video>,
        channels: List<Channel>,
        ideas: List<String> = emptyList(),
        now: Instant = Instant.now(),
    ): KeywordReport {
        val subs = channels.associate { it.id to it.subscribers }
        val medViews = Metrics.median(videos.map { it.views.toDouble() })
        val medPerDay = Metrics.median(videos.map { Metrics.viewsPerDay(it, now) })
        val medSubs = Metrics.median(videos.mapNotNull { subs[it.channelId]?.toDouble() })
        val exact = videos.count { Seo.match(it.title, keyword) == Seo.Match.Exact }
        val fresh = videos.count { it.publishedAt?.isAfter(now.minus(Duration.ofDays(182))) == true }

        val demand = clamp01(log10((medPerDay ?: 0.0) + 1) / 5.0)          // 100K views/day → 1.0
        val channelStrength = clamp01(log10((medSubs ?: 0.0) + 1) / 7.0)   // 10M subscribers → 1.0
        val titleTargeting = if (videos.isEmpty()) 0.0 else exact.toDouble() / videos.size
        val competition = 0.6 * channelStrength + 0.4 * titleTargeting

        val score = if (videos.isEmpty()) 0
        else (100 * (0.55 * demand + 0.45 * (1 - competition))).roundToInt().coerceIn(0, 100)

        val topTags = videos
            .flatMap { v -> v.tags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct() }
            .groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(25)
            .map { it.key to it.value }

        return KeywordReport(
            keyword = keyword,
            score = score,
            demand = demand,
            competition = competition,
            medianViews = medViews,
            medianViewsPerDay = medPerDay,
            medianSubs = medSubs,
            exactTitleMatches = exact,
            freshCount = fresh,
            total = videos.size,
            topTags = topTags,
            videos = videos,
            subsByChannel = subs,
            ideas = ideas,
        )
    }

    fun level(x: Double): String = when {
        x >= 0.66 -> "High"
        x >= 0.33 -> "Medium"
        else -> "Low"
    }

    fun verdict(score: Int): String = when {
        score >= 70 -> "Great opportunity"
        score >= 50 -> "Good opportunity"
        score >= 35 -> "Fair"
        else -> "Tough to rank"
    }

    private fun clamp01(x: Double) = x.coerceIn(0.0, 1.0)
}

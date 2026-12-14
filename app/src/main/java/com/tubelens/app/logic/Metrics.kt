package com.tubelens.app.logic

import com.tubelens.app.data.Video
import java.time.Duration
import java.time.Instant
import kotlin.math.max

/** Performance numbers derived from public video statistics. */
object Metrics {
    fun hoursSince(t: Instant?, now: Instant = Instant.now()): Double =
        if (t == null) 1.0 else max(1.0, Duration.between(t, now).toMinutes() / 60.0)

    fun viewsPerHour(v: Video, now: Instant = Instant.now()): Double = v.views / hoursSince(v.publishedAt, now)

    fun viewsPerDay(v: Video, now: Instant = Instant.now()): Double = viewsPerHour(v, now) * 24

    /** (likes + comments) as a percentage of views. */
    fun engagementRate(v: Video): Double? =
        if (v.views <= 0) null else ((v.likes ?: 0L) + (v.comments ?: 0L)) * 100.0 / v.views

    fun likeRate(v: Video): Double? {
        val likes = v.likes ?: return null
        return if (v.views <= 0) null else likes * 100.0 / v.views
    }

    fun commentRate(v: Video): Double? {
        val comments = v.comments ?: return null
        return if (v.views <= 0) null else comments * 100.0 / v.views
    }

    fun median(xs: List<Double>): Double? {
        if (xs.isEmpty()) return null
        val s = xs.sorted()
        val mid = s.size / 2
        return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2
    }

    /**
     * Typical views for the channel: the median of recent uploads that are at least two days old,
     * so brand-new uploads don't drag it down. Null when there isn't enough history.
     */
    fun baseline(recent: List<Video>, excludeId: String? = null, now: Instant = Instant.now()): Double? {
        val pool = recent
            .filter { it.id != excludeId && it.liveStatus != "upcoming" && hoursSince(it.publishedAt, now) >= 48 }
            .map { it.views.toDouble() }
        if (pool.size < 3) return null
        return median(pool)?.takeIf { it > 0 }
    }

    /** How many times the channel's typical views this video got (vidIQ calls this an outlier score). */
    fun outlier(v: Video, baseline: Double?): Double? = baseline?.let { v.views / it }

    fun uploadsPerWeek(recent: List<Video>, now: Instant = Instant.now()): Double? {
        val dates = recent.mapNotNull { it.publishedAt }.sorted()
        if (dates.size < 2) return null
        val spanDays = Duration.between(dates.first(), now).toHours() / 24.0
        if (spanDays <= 0) return null
        return dates.size / spanDays * 7
    }

    /** Videos published in the last 30 days and the views they have gathered so far. */
    fun last30Days(recent: List<Video>, now: Instant = Instant.now()): Pair<Int, Long> {
        val cutoff = now.minus(Duration.ofDays(30))
        val inWindow = recent.filter { it.publishedAt?.isAfter(cutoff) == true }
        return inWindow.size to inWindow.sumOf { it.views }
    }

    /** Rough creator earnings for [views] at a revenue-per-1,000-views range. */
    fun earnings(views: Long, rpmLow: Double, rpmHigh: Double): Pair<Double, Double> =
        views / 1000.0 * rpmLow to views / 1000.0 * rpmHigh
}

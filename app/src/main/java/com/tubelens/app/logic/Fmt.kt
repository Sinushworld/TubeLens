package com.tubelens.app.logic

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Number, date and money formatting used across the app. */
object Fmt {
    fun compact(n: Long?): String {
        if (n == null) return "—"
        val a = abs(n.toDouble())
        return when {
            a >= 1e9 -> short(n / 1e9) + "B"
            a >= 1e6 -> short(n / 1e6) + "M"
            a >= 1e3 -> short(n / 1e3) + "K"
            else -> n.toString()
        }
    }

    /** Like [compact] but keeps one decimal for small values (e.g. views per hour). */
    fun num(d: Double?): String {
        if (d == null || d.isNaN()) return "—"
        return when {
            abs(d) >= 1000 -> compact(d.roundToLong())
            abs(d) >= 10 -> d.roundToLong().toString()
            else -> String.format(Locale.US, "%.1f", d).removeSuffix(".0")
        }
    }

    private fun short(x: Double): String =
        if (abs(x) >= 100) String.format(Locale.US, "%.0f", x)
        else String.format(Locale.US, "%.1f", x).removeSuffix(".0")

    fun full(n: Long?): String = n?.let { String.format(Locale.US, "%,d", it) } ?: "—"

    fun pct(d: Double?, decimals: Int = 2): String =
        d?.let { String.format(Locale.US, "%.${decimals}f%%", it) } ?: "—"

    fun duration(sec: Long): String {
        if (sec <= 0) return "—"
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    fun age(t: Instant?, now: Instant = Instant.now()): String {
        if (t == null) return "—"
        val mins = Duration.between(t, now).toMinutes()
        val day = 60L * 24
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "${mins}m ago"
            mins < day -> "${mins / 60}h ago"
            mins < day * 30 -> "${mins / day}d ago"
            mins < day * 365 -> "${mins / (day * 30)}mo ago"
            else -> "${mins / (day * 365)}y ago"
        }
    }

    private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)

    fun date(t: Instant?): String =
        t?.atZone(ZoneId.systemDefault())?.toLocalDate()?.format(dateFormat) ?: "—"

    fun money(low: Double, high: Double): String = "$" + money(low) + " – $" + money(high)

    private fun money(x: Double): String =
        if (x < 10) String.format(Locale.US, "%.2f", x) else compact(x.roundToLong())

    fun multiple(x: Double?): String = when {
        x == null -> "—"
        x >= 10 -> String.format(Locale.US, "%.0fx", x)
        else -> String.format(Locale.US, "%.1fx", x)
    }
}

object Categories {
    private val names = mapOf(
        "1" to "Film & Animation", "2" to "Autos & Vehicles", "10" to "Music",
        "15" to "Pets & Animals", "17" to "Sports", "19" to "Travel & Events",
        "20" to "Gaming", "22" to "People & Blogs", "23" to "Comedy",
        "24" to "Entertainment", "25" to "News & Politics", "26" to "Howto & Style",
        "27" to "Education", "28" to "Science & Technology", "29" to "Nonprofits & Activism",
    )

    fun name(id: String?): String? = id?.let { names[it] }

    /** Categories offered as filters on the Trending tab (null = all). */
    val trendingFilters: List<Pair<String?, String>> = listOf(
        null to "All", "10" to "Music", "20" to "Gaming", "24" to "Entertainment",
        "17" to "Sports", "25" to "News", "27" to "Education", "28" to "Tech",
        "26" to "How-to", "23" to "Comedy",
    )
}

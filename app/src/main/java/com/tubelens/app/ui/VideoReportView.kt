package com.tubelens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tubelens.app.TubeLensApp
import com.tubelens.app.data.ChannelRef
import com.tubelens.app.data.Prefs
import com.tubelens.app.data.Target
import com.tubelens.app.data.VideoReport
import com.tubelens.app.logic.Categories
import com.tubelens.app.logic.Fmt
import com.tubelens.app.logic.Metrics
import com.tubelens.app.logic.Seo
import com.tubelens.app.logic.SeoCheck
import com.tubelens.app.logic.SeoResult
import com.tubelens.app.ui.theme.Good
import com.tubelens.app.ui.theme.Warn
import com.tubelens.app.ui.theme.outlierColor
import java.time.Instant
import java.util.Locale

@Composable
fun VideoReportView(videoId: String, onOpen: (Target) -> Unit) {
    val (state, retry) = loader(videoId) { TubeLensApp.repo.videoReport(videoId) }
    when (state) {
        is Load.Loading -> LoadingView("Analysing video…")
        is Load.Err -> ErrorView(state.message, retry)
        is Load.Ok -> VideoReportContent(state.value, onOpen)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoReportContent(r: VideoReport, onOpen: (Target) -> Unit) {
    val v = r.video
    val context = LocalContext.current
    val copy = rememberCopier()
    val now = remember { Instant.now() }
    val baseline = remember(r) { Metrics.baseline(r.recent, v.id, now) }
    val rpmLow = remember { Prefs.rpmLow(context) }
    val rpmHigh = remember { Prefs.rpmHigh(context) }
    var keyword by rememberSaveable(v.id) { mutableStateOf(Seo.defaultKeyword(v)) }
    val seo = remember(v, keyword) { Seo.analyze(v, keyword) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header ---------------------------------------------------------
        item {
            Column {
                Thumb(
                    v.bestThumbnail, Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    overlay = if (v.durationSec > 0) Fmt.duration(v.durationSec) else null,
                )
                Spacer(Modifier.height(12.dp))
                Text(v.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                val meta = buildList {
                    add(Fmt.age(v.publishedAt, now))
                    add(Fmt.date(v.publishedAt))
                    Categories.name(v.categoryId)?.let { add(it) }
                    if (v.isLikelyShort) add("Likely a Short")
                    if (v.liveStatus == "live") add("LIVE now")
                    if (v.liveStatus == "upcoming") add("Upcoming")
                }
                Text(
                    meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpen(Target.ChannelTarget(ChannelRef.Id(v.channelId))) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = r.channel?.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            v.channelTitle, style = MaterialTheme.typography.titleSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            r.channel?.subscribers?.let { "${Fmt.compact(it)} subscribers" } ?: "Subscribers hidden",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("Channel report ›", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Scorecard ------------------------------------------------------
        item {
            SectionCard("Scorecard") {
                val outlier = Metrics.outlier(v, baseline)
                val (low, high) = Metrics.earnings(v.views, rpmLow, rpmHigh)
                StatGrid(
                    listOf(
                        Stat("Views", Fmt.compact(v.views), Fmt.full(v.views)),
                        Stat("Views / hour", Fmt.num(Metrics.viewsPerHour(v, now)), "average since upload"),
                        Stat(
                            "Likes", v.likes?.let { Fmt.compact(it) } ?: "Hidden",
                            Metrics.likeRate(v)?.let { "${Fmt.pct(it)} of views" },
                        ),
                        Stat(
                            "Comments", v.comments?.let { Fmt.compact(it) } ?: "Off",
                            Metrics.commentRate(v)?.let { "${Fmt.pct(it, 3)} of views" },
                        ),
                        Stat("Engagement", Fmt.pct(Metrics.engagementRate(v)), "(likes + comments) ÷ views"),
                        Stat(
                            "Outlier score", Fmt.multiple(outlier),
                            baseline?.let { "vs ${Fmt.num(it)} typical views" } ?: "not enough channel history",
                            outlier?.let { outlierColor(it) } ?: Color.Unspecified,
                        ),
                        Stat(
                            "Est. earnings", Fmt.money(low, high),
                            "at ${rpmText(rpmLow, rpmHigh)} RPM" + if (v.isLikelyShort) ", Shorts earn far less" else "",
                        ),
                        Stat("Length", Fmt.duration(v.durationSec), v.language?.let { "language: $it" }),
                    ),
                )
            }
        }

        // SEO ------------------------------------------------------------
        item {
            SectionCard("SEO score") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScoreRing(seo.score, caption = "/ 100")
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Seo.verdict(seo.score), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "How well the title, description and tags target one keyword. Change the keyword to re-score.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = keyword, onValueChange = { keyword = it },
                    label = { Text("Target keyword") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                seo.checks.forEach { CheckRow(it) }
            }
        }

        // Tags -----------------------------------------------------------
        item {
            SectionCard(
                "Tags (${v.tags.size})",
                trailing = {
                    if (v.tags.isNotEmpty()) TextButton(onClick = { copy("Tags", v.tags.joinToString(", ")) }) { Text("Copy all") }
                },
            ) {
                if (v.tags.isEmpty()) {
                    Text(
                        "This video has no tags.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "${Seo.tagCharacters(v.tags)} of 500 characters · tap a tag to research it",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    ChipFlow(v.tags, onClick = { onOpen(Target.KeywordTarget(it)) })
                }
            }
        }

        // Description ----------------------------------------------------
        item {
            SectionCard(
                "Description",
                trailing = { TextButton(onClick = { copy("Description", v.description) }) { Text("Copy") } },
            ) {
                val hashtags = Seo.hashtags(v)
                Text(
                    "${v.description.length} characters · ${hashtags.size} hashtags · " +
                        "${Seo.timestampCount(v.description)} timestamps",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hashtags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    ChipFlow(hashtags)
                }
                Spacer(Modifier.height(8.dp))
                var expanded by remember { mutableStateOf(false) }
                Text(
                    v.description.ifBlank { "(no description)" }, style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 6, overflow = TextOverflow.Ellipsis,
                )
                if (v.description.length > 300 || v.description.count { it == '\n' } > 5) {
                    TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Show less" else "Show more") }
                }
            }
        }

        // Channel snapshot -----------------------------------------------
        r.channel?.let { ch ->
            item {
                SectionCard(
                    "Channel snapshot",
                    trailing = {
                        TextButton(onClick = { onOpen(Target.ChannelTarget(ChannelRef.Id(ch.id))) }) { Text("Full report") }
                    },
                ) {
                    StatGrid(
                        listOf(
                            Stat("Subscribers", ch.subscribers?.let { Fmt.compact(it) } ?: "Hidden"),
                            Stat("Videos", Fmt.compact(ch.videoCount)),
                            Stat("Typical views", Fmt.num(baseline), "median of recent uploads"),
                            Stat("Uploads / week", Metrics.uploadsPerWeek(r.recent, now)?.let { Fmt.num(it) } ?: "—"),
                        ),
                    )
                }
            }
        }

        // Actions --------------------------------------------------------
        item {
            SectionCard("Quick actions") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { copy("Title", v.title) }) { Text("Copy title") }
                    OutlinedButton(onClick = { context.openUrl(v.bestThumbnail) }) { Text("HD thumbnail") }
                    OutlinedButton(onClick = { context.openUrl(v.url) }) { Text("Open in YouTube") }
                    OutlinedButton(onClick = { context.shareText(reportText(r, seo, baseline, now)) }) { Text("Share report") }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(c: SeoCheck) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Icon(
            if (c.passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = if (c.passed) "Passed" else "Needs work",
            tint = if (c.passed) Good else Warn, modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(c.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(c.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "${c.weight} pts", style = MaterialTheme.typography.labelSmall,
            color = if (c.passed) Good else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

fun rpmText(low: Double, high: Double): String =
    "$" + String.format(Locale.US, "%.2f", low).removeSuffix("0").removeSuffix(".0") +
        "–$" + String.format(Locale.US, "%.2f", high).removeSuffix("0").removeSuffix(".0")

private fun reportText(r: VideoReport, seo: SeoResult, baseline: Double?, now: Instant): String {
    val v = r.video
    return buildString {
        appendLine("TubeLens report: ${v.title}")
        appendLine(v.url)
        appendLine()
        appendLine("Views: ${Fmt.full(v.views)} (${Fmt.num(Metrics.viewsPerHour(v, now))}/hour)")
        appendLine("Engagement: ${Fmt.pct(Metrics.engagementRate(v))}")
        Metrics.outlier(v, baseline)?.let { appendLine("Outlier score: ${Fmt.multiple(it)} the channel's typical views") }
        appendLine("SEO score: ${seo.score}/100 for \"${seo.keyword}\"")
        if (v.tags.isNotEmpty()) appendLine("Tags: ${v.tags.joinToString(", ")}")
    }.trim()
}

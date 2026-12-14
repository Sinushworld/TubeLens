package com.tubelens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tubelens.app.TubeLensApp
import com.tubelens.app.data.ChannelRef
import com.tubelens.app.data.ChannelReport
import com.tubelens.app.data.Prefs
import com.tubelens.app.data.Target
import com.tubelens.app.logic.Fmt
import com.tubelens.app.logic.Metrics
import com.tubelens.app.ui.theme.outlierColor
import java.time.Instant

@Composable
fun ChannelReportView(ref: ChannelRef, onOpen: (Target) -> Unit) {
    val (state, retry) = loader(ref) { TubeLensApp.repo.channelReport(ref) }
    when (state) {
        is Load.Loading -> LoadingView("Analysing channel…")
        is Load.Err -> ErrorView(state.message, retry)
        is Load.Ok -> ChannelReportContent(state.value, onOpen)
    }
}

@Composable
private fun ChannelReportContent(r: ChannelReport, onOpen: (Target) -> Unit) {
    val ch = r.channel
    val context = LocalContext.current
    val copy = rememberCopier()
    val now = remember { Instant.now() }
    val baseline = remember(r) { Metrics.baseline(r.recent, null, now) }
    val rpmLow = remember { Prefs.rpmLow(context) }
    val rpmHigh = remember { Prefs.rpmHigh(context) }
    var mostViewed by rememberSaveable { mutableStateOf(false) }
    val list = remember(r, mostViewed) { if (mostViewed) r.recent.sortedByDescending { it.views } else r.recent }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = ch.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(ch.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    val meta = listOfNotNull(ch.handle, ch.country, "joined ${Fmt.date(ch.publishedAt)}")
                    Text(
                        meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            SectionCard("Overview") {
                val (count30, views30) = Metrics.last30Days(r.recent, now)
                val (low, high) = Metrics.earnings(views30, rpmLow, rpmHigh)
                val subs = ch.subscribers
                StatGrid(
                    listOf(
                        Stat("Subscribers", subs?.let { Fmt.compact(it) } ?: "Hidden", subs?.let { Fmt.full(it) }),
                        Stat("Total views", Fmt.compact(ch.totalViews), Fmt.full(ch.totalViews)),
                        Stat("Videos", Fmt.compact(ch.videoCount)),
                        Stat(
                            "Avg views / video",
                            if (ch.videoCount > 0) Fmt.compact(ch.totalViews / ch.videoCount) else "—",
                            "all time",
                        ),
                        Stat("Typical views", Fmt.num(baseline), "median of recent uploads"),
                        Stat(
                            "Views ÷ subs",
                            if (baseline != null && subs != null && subs > 0) Fmt.pct(baseline * 100 / subs, 0) else "—",
                            "typical views as % of subscribers",
                        ),
                        Stat("Uploads / week", Metrics.uploadsPerWeek(r.recent, now)?.let { Fmt.num(it) } ?: "—"),
                        Stat("Last 30 days", "$count30 videos", "${Fmt.compact(views30)} views so far"),
                        Stat(
                            "Est. monthly earnings", Fmt.money(low, high),
                            "from last 30 days' uploads at ${rpmText(rpmLow, rpmHigh)} RPM",
                        ),
                    ),
                )
            }
        }

        if (ch.keywords.isNotEmpty()) {
            item {
                SectionCard(
                    "Channel keywords (${ch.keywords.size})",
                    trailing = { TextButton(onClick = { copy("Keywords", ch.keywords.joinToString(", ")) }) { Text("Copy") } },
                ) {
                    ChipFlow(ch.keywords, onClick = { onOpen(Target.KeywordTarget(it)) })
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Recent uploads", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                FilterChip(selected = !mostViewed, onClick = { mostViewed = false }, label = { Text("Newest") })
                FilterChip(selected = mostViewed, onClick = { mostViewed = true }, label = { Text("Most viewed") })
            }
        }

        if (list.isEmpty()) {
            item {
                Text(
                    "No public uploads found.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(list, key = { it.id }) { v ->
            val multiple = Metrics.outlier(v, baseline)
            VideoRow(
                v,
                onClick = { onOpen(Target.VideoTarget(v.id)) },
                badge = multiple?.let { Fmt.multiple(it) },
                badgeColor = multiple?.let { outlierColor(it) } ?: Color.Unspecified,
                extra = "${Fmt.num(Metrics.viewsPerDay(v, now))} views/day",
            )
        }

        item {
            OutlinedButton(onClick = { context.openUrl(ch.url) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open channel in YouTube")
            }
        }
    }
}

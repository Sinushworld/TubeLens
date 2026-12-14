package com.tubelens.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.tubelens.app.TubeLensApp
import com.tubelens.app.data.Prefs
import com.tubelens.app.data.Target
import com.tubelens.app.logic.Fmt
import com.tubelens.app.logic.KeywordScore
import com.tubelens.app.logic.Metrics
import com.tubelens.app.ui.theme.Bad
import com.tubelens.app.ui.theme.Good
import com.tubelens.app.ui.theme.Warn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Keyword research: free YouTube autocomplete as you type, and a competition
 * analysis of the top 10 results on demand (one search = ~100 quota units).
 */
@Composable
fun KeywordExplorer(
    initialQuery: String,
    autoAnalyze: Boolean,
    onOpen: (Target) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    val context = LocalContext.current
    val region = remember { Prefs.region(context) }
    val focus = LocalFocusManager.current
    var query by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var analyzed by rememberSaveable(initialQuery) {
        mutableStateOf(if (autoAnalyze && initialQuery.isNotBlank()) initialQuery.trim() else null)
    }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        suggestions = try {
            TubeLensApp.repo.suggestions(q, region)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    val pick: (String) -> Unit = { s ->
        query = s
        analyzed = s.trim()
        focus.clearFocus()
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        title?.let { heading ->
            item {
                Column {
                    Text(heading, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Find what people search on YouTube and how hard it is to rank. Region: $region",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Keyword or topic") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear") }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) pick(query) }),
            )
        }

        if (query.isNotBlank() && analyzed != query.trim()) {
            item {
                Column {
                    Button(onClick = { pick(query) }, modifier = Modifier.fillMaxWidth()) { Text("Analyze competition") }
                    Text(
                        "Checks the top 10 results: about 102 API units, or 2 with free lookups on. Repeats within 24 hours are free.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                    )
                }
            }
        }

        if (suggestions.isNotEmpty() && analyzed != query.trim()) {
            item {
                SectionCard("YouTube autocomplete") {
                    Text(
                        "What people type into YouTube search. Free, no quota used.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    suggestions.forEach { s ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { pick(s) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(s, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        analyzed?.let { kw ->
            item(key = "report-$kw") { KeywordReportBlock(kw, region, onOpen, pick) }
        }
    }
}

@Composable
private fun KeywordReportBlock(keyword: String, region: String, onOpen: (Target) -> Unit, onPick: (String) -> Unit) {
    val copy = rememberCopier()
    val (state, retry) = loader(keyword to region) { TubeLensApp.repo.keywordReport(keyword, region) }
    when (state) {
        is Load.Loading -> LoadingView("Analysing the top results for “$keyword”…")
        is Load.Err -> ErrorView(state.message, retry)
        is Load.Ok -> {
            val k = state.value
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionCard("Keyword score") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScoreRing(k.score, caption = "/ 100")
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("“${k.keyword}”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(KeywordScore.verdict(k.score), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Demand ${KeywordScore.level(k.demand)} · Competition ${KeywordScore.level(k.competition)}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    StatGrid(
                        listOf(
                            Stat(
                                "Demand", KeywordScore.level(k.demand),
                                "top results get ${Fmt.num(k.medianViewsPerDay)} views/day",
                                levelColor(k.demand, higherIsBetter = true),
                            ),
                            Stat(
                                "Competition", KeywordScore.level(k.competition),
                                "from channel size and exact-match titles",
                                levelColor(k.competition, higherIsBetter = false),
                            ),
                            Stat("Median views", Fmt.num(k.medianViews), "of the top ${k.total}"),
                            Stat("Median channel", Fmt.num(k.medianSubs), "subscribers"),
                            Stat("Exact-match titles", "${k.exactTitleMatches}/${k.total}", "titles using the exact phrase"),
                            Stat("Fresh results", "${k.freshCount}/${k.total}", "uploaded in the last 6 months"),
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Estimated from YouTube's current top ${k.total} results in $region. " +
                            "YouTube doesn't publish real search volume.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (k.topTags.isNotEmpty()) {
                    val counts = k.topTags.toMap()
                    SectionCard(
                        "Tags the top videos use",
                        trailing = {
                            TextButton(onClick = { copy("Tags", k.topTags.joinToString(", ") { it.first }) }) { Text("Copy") }
                        },
                    ) {
                        Text(
                            "Number = how many of the top ${k.total} use it. Tap to research.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        ChipFlow(k.topTags.map { it.first }, badge = { counts[it]?.toString() }, onClick = onPick)
                    }
                }

                if (k.ideas.isNotEmpty()) {
                    SectionCard("More keyword ideas") {
                        ChipFlow(k.ideas, onClick = onPick)
                    }
                }

                SectionCard("Top ranking videos") {
                    if (k.videos.isEmpty()) {
                        Text("No results.", style = MaterialTheme.typography.bodyMedium)
                    }
                    k.videos.forEachIndexed { i, v ->
                        VideoRow(
                            v,
                            onClick = { onOpen(Target.VideoTarget(v.id)) },
                            badge = "#${i + 1}",
                            extra = listOfNotNull(
                                "${Fmt.num(Metrics.viewsPerDay(v))}/day",
                                k.subsByChannel[v.channelId]?.let { "${Fmt.compact(it)} subs" },
                            ).joinToString(" · "),
                        )
                    }
                }
            }
        }
    }
}

private fun levelColor(x: Double, higherIsBetter: Boolean) = when (KeywordScore.level(x)) {
    "High" -> if (higherIsBetter) Good else Bad
    "Low" -> if (higherIsBetter) Bad else Good
    else -> Warn
}

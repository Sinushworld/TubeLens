package com.tubelens.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tubelens.app.TubeLensApp
import com.tubelens.app.data.Prefs
import com.tubelens.app.data.Target
import com.tubelens.app.data.YtLinks
import com.tubelens.app.logic.Categories
import com.tubelens.app.logic.Fmt
import com.tubelens.app.logic.Metrics
import com.tubelens.app.ui.theme.Bad
import com.tubelens.app.ui.theme.Good
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant

// ------------------------------------------------------------------- Analyze

@Composable
fun AnalyzeTab(onOpen: (Target) -> Unit, onKeyword: (String) -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    var input by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val hasKey = remember { Prefs.apiKey(context).isNotBlank() }

    fun go(text: String) {
        focus.clearFocus()
        when (val t = YtLinks.parse(text)) {
            null -> error = "That doesn't look like a YouTube video or channel link."
            is Target.KeywordTarget -> onKeyword(t.query)
            else -> {
                error = null
                onOpen(t)
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text("TubeLens", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Stats, SEO score, tags and keyword research for any YouTube video or channel.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!hasKey) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "One-time setup: add your free API key", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "TubeLens reads public YouTube data with your own key from Google. It takes about 2 minutes.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onSettings) { Text("Set up key") }
                }
            }
        }

        val currentError = error
        OutlinedTextField(
            value = input,
            onValueChange = { input = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Video or channel link, @handle, or keyword") },
            singleLine = true,
            isError = error != null,
            supportingText = currentError?.let { msg -> @Composable { Text(msg) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
            keyboardActions = KeyboardActions(onGo = { if (input.isNotBlank()) go(input) }),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val text = clipboard.getText()?.text.orEmpty()
                if (text.isBlank()) {
                    Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                } else {
                    input = text
                    go(text)
                }
            }, modifier = Modifier.weight(1f)) { Text("Paste & analyze") }
            Button(onClick = { go(input) }, enabled = input.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Analyze") }
        }

        SectionCard("Use it right inside YouTube") {
            Step(1, "Open any video or channel in the YouTube app.")
            Step(2, "Tap Share, then choose “Analyze with TubeLens”.")
            Step(3, "The report slides up over YouTube. Swipe back to keep watching.")
            Spacer(Modifier.height(4.dp))
            Text(
                "Tip: long-press TubeLens in the share sheet and pin it so it's always first.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard("Even faster: the bubble") {
            Text(
                "Turn on the TubeLens bubble and a button appears on every video you watch in YouTube.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onSettings) { Text("Set up the bubble") }
        }

        SectionCard("What you get") {
            listOf(
                "Views per hour, engagement rate and an outlier score vs the channel's typical video",
                "SEO score with a fix-it checklist for any target keyword",
                "The video's hidden tags, with one-tap copy",
                "Channel stats, upload rate and earnings estimates",
                "Keyword research with live YouTube autocomplete and a competition score",
                "What's trending in your country",
            ).forEach {
                Text("•  $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp))
            }
        }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(24.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$n", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// ------------------------------------------------------------------ Trending

@Composable
fun TrendingTab(onOpen: (Target) -> Unit) {
    val context = LocalContext.current
    val region = remember { Prefs.region(context) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val now = remember { Instant.now() }
    val (state, retry) = loader(region to category) { TubeLensApp.repo.trending(region, category) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Text("Trending", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "YouTube's most popular videos in $region right now. Change the region in Settings.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(Categories.trendingFilters) { (id, name) ->
                FilterChip(selected = category == id, onClick = { category = id }, label = { Text(name) })
            }
        }
        when (state) {
            is Load.Loading -> LoadingView("Loading trending videos…")
            is Load.Err -> ErrorView(state.message, retry)
            is Load.Ok -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                if (state.value.isEmpty()) {
                    item { ErrorView("Nothing trending in this category for $region.") }
                }
                items(state.value.size, key = { state.value[it].id }) { i ->
                    val v = state.value[i]
                    VideoRow(
                        v,
                        onClick = { onOpen(Target.VideoTarget(v.id)) },
                        badge = "#${i + 1}",
                        extra = "${Fmt.num(Metrics.viewsPerHour(v, now))} views/hour",
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Settings

@Composable
fun SettingsTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by rememberSaveable { mutableStateOf(Prefs.apiKey(context)) }
    var showKey by rememberSaveable { mutableStateOf(false) }
    var region by rememberSaveable { mutableStateOf(Prefs.region(context)) }
    var rpmLow by rememberSaveable { mutableStateOf(Prefs.rpmLow(context).toString()) }
    var rpmHigh by rememberSaveable { mutableStateOf(Prefs.rpmHigh(context).toString()) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testing by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        SectionCard("YouTube Data API key") {
            Text(
                "TubeLens reads public data with your own free key. It's stored only on this phone.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = key,
                onValueChange = { key = it.trim(); status = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("API key") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") } },
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    Prefs.setApiKey(context, key)
                    testing = true
                    status = null
                    scope.launch {
                        status = try {
                            TubeLensApp.repo.testKey()
                            true to "Key saved and working."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            false to (e.message ?: "The key didn't work.")
                        }
                        testing = false
                    }
                },
                enabled = key.isNotBlank() && !testing,
            ) { Text(if (testing) "Testing…" else "Save & test") }
            status?.let { (ok, msg) ->
                Spacer(Modifier.height(6.dp))
                Text(msg, color = if (ok) Good else Bad, style = MaterialTheme.typography.bodySmall)
            }
        }

        SectionCard("Get a free key (about 2 minutes)") {
            listOf(
                "Open Google Cloud Console and sign in with any Google account.",
                "Create a project (any name).",
                "Search for “YouTube Data API v3” and tap Enable.",
                "Go to APIs & Services → Credentials → Create credentials → API key.",
                "Copy the key and paste it above. Optional: restrict it to YouTube Data API v3.",
            ).forEachIndexed { i, s -> Step(i + 1, s) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                context.openUrl("https://console.cloud.google.com/apis/library/youtube.googleapis.com")
            }) { Text("Open Google Cloud Console") }
        }

        SectionCard("Region & earnings") {
            OutlinedTextField(
                value = region,
                onValueChange = { v -> region = v.filter { it.isLetter() }.take(2).uppercase() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Country code for trending & search (e.g. IN, US, GB)") },
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rpmLow, onValueChange = { rpmLow = it }, modifier = Modifier.weight(1f),
                    label = { Text("RPM low ($)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = rpmHigh, onValueChange = { rpmHigh = it }, modifier = Modifier.weight(1f),
                    label = { Text("RPM high ($)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            Text(
                "RPM is what a creator earns per 1,000 views after YouTube's share. It varies a lot by country and niche, " +
                    "so earnings are shown as a range.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                val low = rpmLow.toDoubleOrNull()
                val high = rpmHigh.toDoubleOrNull()
                when {
                    region.length != 2 -> Toast.makeText(context, "Region must be a 2-letter code", Toast.LENGTH_SHORT).show()
                    low == null || high == null || low < 0 || high < low ->
                        Toast.makeText(context, "Enter RPM as numbers, low ≤ high", Toast.LENGTH_SHORT).show()
                    else -> {
                        Prefs.setRegion(context, region)
                        Prefs.setRpm(context, low, high)
                        Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                    }
                }
            }) { Text("Save") }
        }

        BubbleCard()

        SavingsCard()

        Text(
            "TubeLens isn't affiliated with YouTube, Google or vidIQ. Scores and earnings are estimates.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
    }
}

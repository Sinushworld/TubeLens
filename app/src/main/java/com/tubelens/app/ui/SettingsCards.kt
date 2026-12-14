package com.tubelens.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tubelens.app.TubeLensApp
import com.tubelens.app.bubble.YouTubeWatcherService
import com.tubelens.app.data.Prefs
import com.tubelens.app.data.Quota
import com.tubelens.app.logic.Fmt
import com.tubelens.app.ui.theme.Good

/** Runs [block] now and every time the screen comes back to the front (e.g. back from system Settings). */
@Composable
private fun OnResume(block: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) block() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

@Composable
fun BubbleCard() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(YouTubeWatcherService.isEnabled(context)) }
    var showing by remember { mutableStateOf(Prefs.bubbleOn(context)) }
    var askConsent by remember { mutableStateOf(false) }
    OnResume { enabled = YouTubeWatcherService.isEnabled(context) }

    SectionCard("Bubble inside YouTube") {
        Text(
            "A small TubeLens button appears while you watch a video in the YouTube app, showing views per hour. " +
                "Tap it for the full report. No need to use Share.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (enabled) {
            Text("On", color = Good, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Show the bubble", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = showing, onCheckedChange = {
                    showing = it
                    Prefs.setBubbleOn(context, it)
                })
            }
            Text(
                "Drag it anywhere. Long-press, or drag it to the bottom, to hide it for the current video.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text("Turn off in Accessibility settings")
            }
        } else {
            Button(onClick = { askConsent = true }) { Text("Turn on the bubble") }
            Spacer(Modifier.height(10.dp))
            Text(
                "Option greyed out? Android blocks this for apps installed from a file. Open App info, tap ⋮ " +
                    "(top right), choose “Allow restricted settings”, then try again.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            }) { Text("Open App info") }
        }
    }

    if (askConsent) {
        AlertDialog(
            onDismissRequest = { askConsent = false },
            title = { Text("Let TubeLens read the YouTube screen?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("To show the bubble, TubeLens uses Android's Accessibility permission.")
                    Text("• It only reads the YouTube app: the video title, channel name, views and upload age.")
                    Text("• It doesn't read other apps, what you type, or your account.")
                    Text("• This stays on your phone. When you tap the bubble, the title and channel name are used to look the video up.")
                    Text("• Turn it off any time in Accessibility settings.")
                    Text("Next: find “TubeLens bubble” in the list (it may be under Installed or Downloaded apps) and switch it on.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    askConsent = false
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }) { Text("Agree & open settings") }
            },
            dismissButton = { TextButton(onClick = { askConsent = false }) { Text("Not now") } },
        )
    }
}

@Composable
fun SavingsCard() {
    val context = LocalContext.current
    val copy = rememberCopier()
    var free by remember { mutableStateOf(Prefs.freeLookups(context)) }
    var used by remember { mutableIntStateOf(Quota.usedToday(context)) }
    var saved by remember { mutableIntStateOf(Quota.savedToday(context)) }
    OnResume {
        used = Quota.usedToday(context)
        saved = Quota.savedToday(context)
    }

    SectionCard("API usage") {
        StatGrid(
            listOf(
                Stat("Used today", Fmt.full(used.toLong()), "of ${Fmt.full(Quota.DAILY_LIMIT.toLong())} units"),
                Stat("Saved by cache", Fmt.full(saved.toLong()), "units not spent today", Good),
            ),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Resets at midnight Pacific Time. Reports are saved on your phone, so opening the same video, " +
                "channel or keyword again is free for a while, and still works if the quota runs out.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        listOf(
            "Video report" to "4 units",
            "Channel report" to "3 units",
            "Trending" to "1 unit",
            "Bubble video lookup" to "0–2 units usually, 100 at worst",
            "Keyword analysis" to if (free) "about 2 units" else "about 102 units",
            "Autocomplete, cached reports" to "free",
        ).forEach { (what, cost) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(what, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(cost, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Free lookups", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "Find videos through youtube.com's search page instead of the 100-unit API search. " +
                        "Unofficial: may stop working if YouTube changes its site, and isn't allowed by YouTube's " +
                        "terms, so don't enable it in a version you publish.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = free, onCheckedChange = {
                free = it
                Prefs.setFreeLookups(context, it)
            })
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                TubeLensApp.cache.clear()
                TubeLensApp.repo.clearSavedData()
                Toast.makeText(context, "Saved reports cleared", Toast.LENGTH_SHORT).show()
            }) { Text("Clear saved reports") }
        }
    }

    SectionCard("Bubble not appearing?") {
        Text(
            "The bubble reads YouTube's screen, which YouTube sometimes redesigns. It works with the YouTube app " +
                "in English. If it stops showing up, open a video in YouTube, come back here, tap below, and paste " +
                "the result to whoever maintains your copy of TubeLens so the screen reader can be updated.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            val dump = YouTubeWatcherService.lastScreen
            if (dump.isBlank()) {
                Toast.makeText(context, "Nothing read yet. Turn the bubble on and open a YouTube video first.", Toast.LENGTH_LONG).show()
            } else {
                copy("Screen read", dump)
            }
        }) { Text("Copy last YouTube screen read") }
    }
}

package com.tubelens.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.tubelens.app.data.Target
import com.tubelens.app.ui.AnalyzeTab
import com.tubelens.app.ui.KeywordExplorer
import com.tubelens.app.ui.ReportHost
import com.tubelens.app.ui.SettingsTab
import com.tubelens.app.ui.TrendingTab
import com.tubelens.app.ui.theme.TubeLensTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TubeLensTheme { MainApp() } }
    }
}

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Analyze", Icons.Filled.PlayArrow),
    Tab("Keywords", Icons.Filled.Search),
    Tab("Trending", Icons.Filled.Star),
    Tab("Settings", Icons.Filled.Settings),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainApp() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var keywordSeed by rememberSaveable { mutableStateOf("") }
    var detail by remember { mutableStateOf<Target?>(null) }
    val open: (Target) -> Unit = { detail = it }

    Scaffold(
        bottomBar = {
            if (detail == null) {
                NavigationBar {
                    tabs.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            when (tab) {
                0 -> AnalyzeTab(
                    onOpen = open,
                    onKeyword = { q -> keywordSeed = q; tab = 1 },
                    onSettings = { tab = 3 },
                )
                1 -> KeywordExplorer(keywordSeed, autoAnalyze = false, onOpen = open, title = "Keyword research")
                2 -> TrendingTab(onOpen = open)
                else -> SettingsTab()
            }
            detail?.let { target ->
                ReportHost(
                    initial = target,
                    onExit = { detail = null },
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                )
            }
        }
    }
}

package com.tubelens.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.tubelens.app.TubeLensApp
import com.tubelens.app.data.Target

/**
 * Shows a report and lets the user drill into related ones (video → channel → video …)
 * with a back stack. Used by the main app and the share-sheet overlay.
 */
@Composable
fun ReportHost(initial: Target, onExit: () -> Unit, modifier: Modifier = Modifier, closeAtRoot: Boolean = false) {
    val stack = remember(initial) { mutableStateListOf(initial) }
    val current = stack.last()
    val back: () -> Unit = {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else onExit()
    }
    BackHandler(onBack = back)

    Column(modifier) {
        DetailHeader(
            title = when (current) {
                is Target.VideoTarget, is Target.LookupTarget -> "Video report"
                is Target.ChannelTarget -> "Channel report"
                is Target.KeywordTarget -> "Keyword research"
            },
            onBack = back,
            showClose = closeAtRoot && stack.size == 1,
        )
        key(stack.size, current) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val open: (Target) -> Unit = { stack.add(it) }
                when (current) {
                    is Target.VideoTarget -> VideoReportView(current.id, open)
                    is Target.LookupTarget -> VideoLookupView(current, open)
                    is Target.ChannelTarget -> ChannelReportView(current.ref, open)
                    is Target.KeywordTarget -> KeywordExplorer(current.query, autoAnalyze = false, onOpen = open)
                }
            }
        }
    }
}

/** Finds the video the bubble saw on screen, then shows its normal report. */
@Composable
private fun VideoLookupView(t: Target.LookupTarget, onOpen: (Target) -> Unit) {
    val (state, retry) = loader(t) { TubeLensApp.repo.resolveVideo(t.title, t.channel, t.handle) }
    when (state) {
        is Load.Loading -> LoadingView("Finding “${t.title}”…")
        is Load.Err -> ErrorView(state.message, retry)
        is Load.Ok -> VideoReportView(state.value, onOpen)
    }
}

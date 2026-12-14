package com.tubelens.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tubelens.app.data.Target
import com.tubelens.app.data.YtLinks
import com.tubelens.app.ui.ErrorView
import com.tubelens.app.ui.ReportHost
import com.tubelens.app.ui.theme.TubeLensTheme

/**
 * Receives links shared from the YouTube app (Share → "Analyze with TubeLens")
 * or text selected anywhere, and shows the report as a sheet over the current app.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val text = when (intent?.action) {
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> intent?.getStringExtra(Intent.EXTRA_TEXT) ?: intent?.dataString
        }
        val bubbleTitle = intent?.getStringExtra(EXTRA_TITLE)
        val target = if (bubbleTitle != null) {
            Target.LookupTarget(bubbleTitle, intent.getStringExtra(EXTRA_CHANNEL), intent.getStringExtra(EXTRA_HANDLE))
        } else {
            YtLinks.parse(text)
        }
        setContent { TubeLensTheme { ShareSheet(target, onClose = { finish() }) } }
    }

    companion object {
        const val EXTRA_TITLE = "com.tubelens.app.extra.TITLE"
        const val EXTRA_CHANNEL = "com.tubelens.app.extra.CHANNEL"
        const val EXTRA_HANDLE = "com.tubelens.app.extra.HANDLE"
    }
}

@Composable
private fun ShareSheet(target: Target?, onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .statusBarsPadding(),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                // Swallow taps so they don't reach the scrim behind.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.navigationBarsPadding().imePadding()) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(width = 40.dp, height = 4.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)),
                    )
                }
                if (target == null) {
                    Spacer(Modifier.height(24.dp))
                    ErrorView("That doesn't look like a YouTube video or channel link.", onRetry = onClose, actionLabel = "Close")
                } else {
                    ReportHost(target, onExit = onClose, modifier = Modifier.weight(1f), closeAtRoot = true)
                }
            }
        }
    }
}

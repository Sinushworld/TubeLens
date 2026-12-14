package com.tubelens.app.bubble

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.tubelens.app.ShareActivity
import com.tubelens.app.data.Prefs
import com.tubelens.app.logic.Fmt
import com.tubelens.app.logic.ScreenNode
import com.tubelens.app.logic.ScreenReader
import com.tubelens.app.logic.ScreenVideo

/**
 * Watches the YouTube app only (see res/xml/youtube_watcher.xml) and shows the TubeLens bubble
 * on a video's watch page. Screen text is read and processed on the phone; nothing leaves the
 * phone until the user taps the bubble, and then only the video's title and channel name.
 */
class YouTubeWatcherService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val rect = Rect()
    private var bubble: BubbleController? = null
    private var current: ScreenVideo? = null
    private var dismissed: String? = null
    private var misses = 0

    private val scan = Runnable { scanScreen() }

    /** The service only gets YouTube's events, so check every so often that YouTube is still in front. */
    private val foregroundCheck = object : Runnable {
        override fun run() {
            if (bubble?.isShowing != true) return
            if (rootInActiveWindow?.packageName?.toString() != YOUTUBE) bubble?.hide()
            else handler.postDelayed(this, 1500)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        bubble = BubbleController(this, onTap = ::openReport, onDismiss = ::dismissCurrent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() != YOUTUBE) return
        // YouTube fires many events while playing; wait for the screen to settle.
        handler.removeCallbacks(scan)
        handler.postDelayed(scan, 600)
    }

    private fun scanScreen() {
        val root = rootInActiveWindow
        if (!Prefs.bubbleOn(this) || root == null || root.packageName?.toString() != YOUTUBE) {
            bubble?.hide()
            return
        }
        val nodes = ArrayList<ScreenNode>()
        collect(root, nodes, 0)
        val video = ScreenReader.parse(nodes)
        lastScreen = dump(nodes, video)

        if (video == null) {
            // Scrolling comments or opening a menu hides the details briefly; don't flicker.
            if (++misses >= 4) {
                bubble?.hide()
                current = null
            }
            return
        }
        misses = 0
        current = video
        if (video.signature == dismissed) {
            bubble?.hide()
            return
        }
        bubble?.show(label(video))
        handler.removeCallbacks(foregroundCheck)
        handler.postDelayed(foregroundCheck, 1500)
    }

    private fun label(v: ScreenVideo): String =
        v.viewsPerHour?.let { "≈${Fmt.num(it)}/hr" } ?: "TubeLens"

    private fun collect(node: AccessibilityNodeInfo?, out: MutableList<ScreenNode>, depth: Int) {
        if (node == null || depth > 50 || out.size > 1200) return
        if (!node.isVisibleToUser) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.isNotEmpty() || desc.isNotEmpty()) {
            node.getBoundsInScreen(rect)
            val id = node.viewIdResourceName
            if (text.isNotEmpty()) out += ScreenNode(text, id, rect.top, rect.left)
            if (desc.isNotEmpty() && desc != text) out += ScreenNode(desc, id, rect.top, rect.left)
        }
        for (i in 0 until node.childCount) collect(node.getChild(i), out, depth + 1)
    }

    private fun openReport() {
        val v = current ?: return
        bubble?.hide()
        val intent = Intent(this, ShareActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ShareActivity.EXTRA_TITLE, v.title)
            .putExtra(ShareActivity.EXTRA_CHANNEL, v.channel)
            .putExtra(ShareActivity.EXTRA_HANDLE, v.handle)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            // Nothing sensible to do from a background service.
        }
    }

    private fun dismissCurrent() {
        dismissed = current?.signature
        bubble?.hide()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        bubble?.hide()
        bubble = null
        super.onDestroy()
    }

    companion object {
        const val YOUTUBE = "com.google.android.youtube"

        /** What the bubble last read from YouTube, kept in memory only, for Settings → "Copy screen read". */
        @Volatile
        var lastScreen: String = ""
            private set

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val me = ComponentName(context, YouTubeWatcherService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        private fun dump(nodes: List<ScreenNode>, video: ScreenVideo?): String = buildString {
            appendLine("Result: ${video ?: "no video found"}")
            appendLine("---")
            nodes.take(250).forEach { n ->
                append(n.top).append(" | ").append(n.viewId?.substringAfter(":id/") ?: "-").append(" | ")
                appendLine(n.text.replace('\n', ' ').take(120))
            }
        }
    }
}

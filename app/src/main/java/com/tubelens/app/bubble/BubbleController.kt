package com.tubelens.app.bubble

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import com.tubelens.app.data.Prefs
import kotlin.math.abs

/**
 * The small floating pill shown over YouTube. Tap: open the report. Drag: move it.
 * Long-press or drag to the bottom edge: hide it for this video.
 *
 * Uses an accessibility overlay window, so no "draw over other apps" permission is needed.
 */
class BubbleController(
    private val context: Context,
    private val onTap: () -> Unit,
    private val onDismiss: () -> Unit,
) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val metrics get() = context.resources.displayMetrics
    private var view: TextView? = null

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = Prefs.bubbleX(context, metrics.widthPixels - dp(120))
        y = Prefs.bubbleY(context, (metrics.heightPixels * 0.45).toInt())
    }

    val isShowing: Boolean get() = view != null

    fun show(label: String) {
        val v = view ?: createView().also {
            try {
                wm.addView(it, params)
                view = it
            } catch (e: Exception) {
                return
            }
        }
        if (v.text != label) v.text = label
    }

    fun hide() {
        view?.let { v ->
            try {
                wm.removeView(v)
            } catch (e: Exception) {
                // Already gone.
            }
        }
        view = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createView(): TextView = TextView(context).apply {
        setTextColor(Color.WHITE)
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(14), dp(9), dp(14), dp(9))
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(0xF2FF5A3C.toInt())
            setStroke(dp(1), 0x40FFFFFF)
        }
        elevation = dp(6).toFloat()
        contentDescription = "Open TubeLens report for this video"
        setOnTouchListener(DragListener())
    }

    private inner class DragListener : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var downAt = 0L
        private var dragging = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = e.rawX
                    touchY = e.rawY
                    downAt = e.eventTime
                    dragging = false
                    v.alpha = 0.85f
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - touchX
                    val dy = e.rawY - touchY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        update()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.alpha = 1f
                    when {
                        dragging && e.rawY > metrics.heightPixels - dp(110) -> {
                            params.x = startX
                            params.y = startY
                            onDismiss()
                        }
                        dragging -> snapToEdge(v)
                        e.eventTime - downAt > 600 -> onDismiss()
                        else -> onTap()
                    }
                }
                MotionEvent.ACTION_CANCEL -> v.alpha = 1f
            }
            return true
        }
    }

    private fun snapToEdge(v: View) {
        val w = metrics.widthPixels
        params.x = if (params.x + v.width / 2 < w / 2) dp(8) else w - v.width - dp(8)
        params.y = params.y.coerceIn(dp(40), metrics.heightPixels - dp(160))
        update()
        Prefs.setBubblePosition(context, params.x, params.y)
    }

    private fun update() {
        view?.let { v ->
            try {
                wm.updateViewLayout(v, params)
            } catch (e: Exception) {
                // View was removed meanwhile.
            }
        }
    }

    private fun dp(value: Int): Int = (value * metrics.density).toInt()
}

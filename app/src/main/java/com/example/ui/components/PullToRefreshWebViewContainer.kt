package com.example.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Lightweight zero-dependency FrameLayout that adds a smooth pull-to-refresh gesture
 * over a WebView. Only intercepts downward vertical drags when the page is already
 * scrolled to the top, letting normal scrolling and horizontal carousels pass through.
 */
class PullToRefreshWebViewContainer(
    context: Context,
    val webView: WebView,
    private val triggerThresholdPx: Float = 150f * context.resources.displayMetrics.density / 2f,
    private val maxPullPx: Float = 210f * context.resources.displayMetrics.density / 2f,
    private val onPullProgress: (Float) -> Unit,
    private val onRefresh: () -> Unit
) : FrameLayout(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var startX = 0f
    private var startY = 0f
    private var lastPull = 0f
    private var isDraggingDown = false
    var isRefreshing: Boolean = false

    init {
        addView(
            webView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    private fun isAtTop(): Boolean = webView.scrollY <= 4 && !webView.canScrollVertically(-1)

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (isRefreshing) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                lastPull = 0f
                isDraggingDown = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isAtTop()) {
                    isDraggingDown = false
                    return false
                }
                val dx = ev.x - startX
                val dy = ev.y - startY
                if (dy > touchSlop && dy > abs(dx) * 1.4f) {
                    isDraggingDown = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDraggingDown = false
                if (lastPull > 0f) {
                    lastPull = 0f
                    onPullProgress(0f)
                }
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!isDraggingDown) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dy = (ev.y - startY).coerceAtLeast(0f)
                val damped = (dy * 0.48f).coerceAtMost(maxPullPx)
                lastPull = damped
                onPullProgress(damped)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val shouldRefresh = lastPull >= triggerThresholdPx
                isDraggingDown = false
                lastPull = 0f
                parent?.requestDisallowInterceptTouchEvent(false)
                if (shouldRefresh) {
                    onPullProgress(triggerThresholdPx)
                    onRefresh()
                } else {
                    onPullProgress(0f)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isDraggingDown = false
                lastPull = 0f
                parent?.requestDisallowInterceptTouchEvent(false)
                onPullProgress(0f)
                return true
            }
        }
        return super.onTouchEvent(ev)
    }
}
